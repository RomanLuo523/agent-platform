package cn.aip.workflow.runtime;

import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncEdgeAction;
import com.alibaba.cloud.ai.graph.action.AsyncNodeActionWithConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 图编译器 — WorkflowDefinition → graph-core CompiledGraph。
 *
 * <p>每个 NodeDefinition 包装成一个节点动作：求值入参（字面量 defaultValue 或
 * upstreamRef 引用）→ 调 NodeExecutor → 输出写 node.&lt;id&gt;.&lt;name&gt; 键。
 * 边按输出端口编译（对齐 Coze 连线语义）：带 sourcePort 的分支边 → 条件边
 * （action 从状态读 branchId/classificationId 路由）；同一输出端口连多条 → 并行扇出。
 *
 * <p>编译结果线程安全可复用（graph-core 内部存工厂不存实例）；每次运行的
 * ExecutionContext 由 {@link WorkflowRuntimeService} 放入种子状态的 {@value #CTX_KEY} 键。
 */
@org.springframework.stereotype.Component
public class WorkflowGraphCompiler {

    private static final Logger log = LoggerFactory.getLogger(WorkflowGraphCompiler.class);
    /** 图级步数上限（对齐单次运行 1000 节点配额；graph-core 默认 100 会截断长流程）。 */
    private static final int MAX_GRAPH_STEPS = 1000;
    /** 状态里存放 ExecutionContext 的保留键。 */
    public static final String CTX_KEY = "_ctx";

    private final NodeExecutorRegistry registry;

    public WorkflowGraphCompiler(NodeExecutorRegistry registry) {
        this.registry = registry;
    }

    /**
     * 编译流程定义。未知执行器 / 断言失败立即抛错（fail-fast）。
     */
    public CompiledGraph compile(WorkflowDefinition definition) {
        try {
            StateGraph graph = new StateGraph();
            Map<String, NodeDefinition> nodes = new LinkedHashMap<>();
            for (NodeDefinition node : definition.getNodes()) {
                nodes.put(node.getId(), node);
                if (!registry.has(node.getType())) {
                    throw new IllegalStateException("节点执行器未注册: " + node.getType());
                }
                graph.addNode(node.getId(), AsyncNodeActionWithConfig.node_async(
                        (state, config) -> executeNode(node, state, config)));
            }

            NodeDefinition startNode = definition.getNodes().stream()
                    .filter(n -> n.getType() == NodeType.START)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("缺少开始节点"));
            graph.addEdge(StateGraph.START, startNode.getId());

            // 按源节点分组：有分支端口 → 条件边；否则逐条固定边（多条即并行扇出）
            Map<String, List<WorkflowDefinition.Edge>> bySource = new LinkedHashMap<>();
            for (WorkflowDefinition.Edge edge : definition.getEdges()) {
                bySource.computeIfAbsent(edge.getFrom(), k -> new ArrayList<>()).add(edge);
            }
            for (Map.Entry<String, List<WorkflowDefinition.Edge>> entry : bySource.entrySet()) {
                String source = entry.getKey();
                List<WorkflowDefinition.Edge> edges = entry.getValue();
                boolean branchEdges = edges.stream().anyMatch(e -> e.getSourcePort() != null);
                if (branchEdges) {
                    Map<String, String> mappings = new HashMap<>();
                    for (WorkflowDefinition.Edge edge : edges) {
                        String port = edge.getSourcePort() == null ? "out" : edge.getSourcePort();
                        mappings.put(port, edge.getTo());
                    }
                    graph.addConditionalEdges(source, AsyncEdgeAction.edge_async(
                            state -> routeOf(nodes.get(source), state)), mappings);
                } else {
                    for (WorkflowDefinition.Edge edge : edges) {
                        graph.addEdge(source, edge.getTo());
                    }
                }
            }

            // 无出边节点 → END
            for (String nodeId : nodes.keySet()) {
                if (!StateGraph.END.equals(nodeId) && !bySource.containsKey(nodeId)) {
                    graph.addEdge(nodeId, StateGraph.END);
                }
            }

            // 不注册检查点保存器：默认 MemorySaver 会在每个节点后经 Jackson 深拷贝状态，
            // 破坏 _ctx 的引用语义（NodeRunner/ExecutionContext 被序列化成 Map），
            // 且缓存的 CompiledGraph 会无限堆积检查点。V1 不用中断恢复，无需检查点。
            return graph.compile(com.alibaba.cloud.ai.graph.CompileConfig.builder()
                    .saverConfig(com.alibaba.cloud.ai.graph.checkpoint.config.SaverConfig.builder().build())
                    .recursionLimit(MAX_GRAPH_STEPS)
                    .build());
        } catch (com.alibaba.cloud.ai.graph.exception.GraphStateException ex) {
            throw new IllegalStateException("流程图编译失败: " + ex.getMessage(), ex);
        }
    }

    /** 分支节点的路由值：SWITCH 输出 branch_0..branch_n/else；INTENT 输出序号（1 起，0=未命中）。 */
    private String routeOf(NodeDefinition source, OverAllState state) {
        if (source.getType() == NodeType.INTENT) {
            Object raw = state.value("node." + source.getId() + ".classificationId").orElse(null);
            int index = raw instanceof Number n ? n.intValue() : 0;
            return index <= 0 ? "else" : "branch_" + (index - 1);
        }
        Optional<String> branch = state.value("node." + source.getId() + ".branchId");
        return branch.orElse("else");
    }

    /**
     * 生成 invoke 初始状态：开始节点输出键（node.&lt;startId&gt;.&lt;param&gt;）
     * 与 input.&lt;param&gt; 别名（供 {{input.x}} 引用与循环体 item/index 传递）。
     */
    public Map<String, Object> seedInputs(WorkflowDefinition definition, Map<String, Object> inputs) {
        Map<String, Object> seeded = new HashMap<>();
        NodeDefinition startNode = definition.getNodes().stream()
                .filter(n -> n.getType() == NodeType.START)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("缺少开始节点"));
        for (ParamDef param : startNode.getOutputParams()) {
            Object value = inputs.get(param.getName());
            seeded.put("node." + startNode.getId() + "." + param.getName(), value);
            seeded.put("input." + param.getName(), value);
        }
        return seeded;
    }

    /**
     * 节点动作：求值入参 → 执行 → 输出写键。
     * 上下文里挂了 NodeRunner（运行时）时附加计数/事件/轨迹/异常策略；裸编译执行时只执行。
     */
    public Map<String, Object> executeNode(NodeDefinition node, OverAllState state) {
        return executeNode(node, state, null);
    }

    public Map<String, Object> executeNode(NodeDefinition node, OverAllState state,
            com.alibaba.cloud.ai.graph.RunnableConfig config) {
        ExecutionContext ctx = ctxOf(state, config);
        // 把状态键同步进模板上下文（node.*/input.*/var.*），保证 {{}} 引用可见
        state.data().forEach((key, value) -> {
            if (!CTX_KEY.equals(key)) {
                ctx.getTemplateContext().put(key, value);
            }
        });
        NodeRunner runner = ctx.getExtensions().get("runner") instanceof NodeRunner r ? r : null;
        // 系统变量（sys.*，只读）注入模板上下文
        if (ctx.getUserId() != null) {
            ctx.getTemplateContext().put("sys.userId", ctx.getUserId());
        }
        if (ctx.getConversationId() != null) {
            ctx.getTemplateContext().put("sys.conversationId", ctx.getConversationId());
        }
        if (ctx.getRunId() != null) {
            ctx.getTemplateContext().put("sys.runId", ctx.getRunId());
        }
        if (runner != null) {
            runner.countNode(node);
            runner.onStart(node);
        }
        Map<String, Object> inputs = resolveInputs(node, state, ctx);
        NodeExecutor executor = registry.get(node.getType());
        long startTime = System.currentTimeMillis();
        try {
            Map<String, Object> outputs = executor.execute(node, inputs, ctx);
            Map<String, Object> stateUpdate = toStateUpdate(node, ctx, outputs);
            // 流程变量落状态（var.*），供终态读取与 {{var.x}} 跨节点引用
            for (Map.Entry<String, Object> var : ctx.getVars().entrySet()) {
                stateUpdate.put("var." + var.getKey(), var.getValue());
            }
            if (runner != null) {
                runner.onFinish(node, inputs, outputs, System.currentTimeMillis() - startTime);
                // 「试运行到本节点」：把本节点输出并入状态后中止流程
                if (runner.isStopAfter(node)) {
                    state.updateState(stateUpdate);
                    ctx.getExtensions().put("stopState", state);
                    throw new StopRunException(node.getId());
                }
            }
            return stateUpdate;
        } catch (StopRunException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            if (runner != null) {
                Map<String, Object> preset = runner.onNodeError(node, inputs, ex,
                        System.currentTimeMillis() - startTime);
                return toStateUpdate(node, ctx, preset);
            }
            throw ex;
        }
    }

    private Map<String, Object> toStateUpdate(NodeDefinition node, ExecutionContext ctx,
            Map<String, Object> outputs) {
        Map<String, Object> stateUpdate = new HashMap<>();
        if (outputs != null) {
            for (Map.Entry<String, Object> entry : outputs.entrySet()) {
                ctx.putNodeOutput(node.getId(), entry.getKey(), entry.getValue());
                // 状态键走命名空间，避免多节点同输出名相互覆盖
                stateUpdate.put("node." + node.getId() + "." + entry.getKey(), entry.getValue());
            }
        }
        return stateUpdate;
    }

    /**
     * 入参求值：upstreamRef 引用优先（"节点ID.输出名"→状态键 node.&lt;id&gt;.&lt;name&gt;；
     * "input.x"/"var.x" 原样），其次 defaultValue。
     * 状态里取不到时回退模板上下文——循环体/批处理体内嵌块可以引用外层节点输出。
     */
    private Map<String, Object> resolveInputs(NodeDefinition node, OverAllState state, ExecutionContext ctx) {
        Map<String, Object> inputs = new HashMap<>();
        for (ParamDef param : node.getInputParams()) {
            String ref = param.getUpstreamRef();
            if (ref != null && !ref.isBlank()) {
                String stateKey = ref.startsWith("input.") || ref.startsWith("var.") || ref.startsWith("sys.")
                        || ref.startsWith("node.")
                        ? ref : "node." + ref;
                Object value = state.value(stateKey).orElse(null);
                if (value == null) {
                    value = ctx.getTemplateContext().get(stateKey);
                }
                inputs.put(param.getName(), value);
            } else {
                inputs.put(param.getName(), param.getDefaultValue());
            }
        }
        return inputs;
    }

    /**
     * 取运行上下文：优先 RunnableConfig.context（不参与状态序列化/深拷贝，引用稳定），
     * 其次种子状态里的 _ctx（直接编译执行的测试路径）。
     */
    public static ExecutionContext ctxOf(OverAllState state, com.alibaba.cloud.ai.graph.RunnableConfig config) {
        Object ctx = config == null ? null : config.context().get(CTX_KEY);
        if (!(ctx instanceof ExecutionContext) && state != null) {
            ctx = state.value(CTX_KEY).orElse(null);
        }
        if (ctx instanceof ExecutionContext ec) {
            return ec;
        }
        return new ExecutionContext();
    }

    /** 把运行上下文放进 RunnableConfig.context（供节点动作取用）。 */
    public static com.alibaba.cloud.ai.graph.RunnableConfig configWithCtx(
            com.alibaba.cloud.ai.graph.RunnableConfig config, ExecutionContext ctx) {
        config.context().put(CTX_KEY, ctx);
        return config;
    }

    /** 把运行上下文放进状态（供节点动作取用）。 */
    public static Map<String, Object> withCtx(Map<String, Object> seeded, ExecutionContext ctx) {
        Map<String, Object> m = new HashMap<>(seeded);
        m.put(CTX_KEY, ctx);
        return m;
    }

    /** 「试运行到本节点」中止信号（非失败）。 */
    public static class StopRunException extends RuntimeException {

        public StopRunException(String nodeId) {
            super("stopped after node: " + nodeId);
            setStackTrace(new StackTraceElement[0]);
        }
    }
}
