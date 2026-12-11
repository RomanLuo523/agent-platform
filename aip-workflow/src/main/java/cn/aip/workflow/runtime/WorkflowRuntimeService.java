package cn.aip.workflow.runtime;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.entity.AigcWorkflowRun;
import cn.aip.aigc.biz.service.AigcWorkflowRunService;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import cn.aip.workflow.WorkflowJson;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.RunnableConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;

/**
 * 工作流运行时服务 — 同步 invoke（工具调用）与 SSE streamRun（试运行），
 * 并实现 {@link cn.aip.workflow.nodes.executor.SubflowRunner} 供 LOOP/BATCH/SUB_WORKFLOW 调用。
 *
 * <p>每次运行新建 ExecutionContext 放入状态（_ctx 键）；编译图按 definitionJson 缓存复用
 * （graph-core 线程安全）。invoke 用 toFuture().join() 而非 block()——后者在 reactor
 * 非阻塞线程上抛异常，工具回调路径无法保证线程。子流程获得隔离子上下文，共享执行
 * 计数与嵌套深度（防环兜底）。
 */
@Component
@Slf4j
public class WorkflowRuntimeService implements cn.aip.workflow.nodes.executor.SubflowRunner {

    /** 子流程嵌套深度上限（防环兜底，发布校验是第一道拦截）。 */
    private static final int MAX_SUBFLOW_DEPTH = 8;
    /** 整体同步超时：10 分钟（对齐 Coze）。 */
    private static final Duration OVERALL_TIMEOUT = Duration.ofMinutes(10);
    /** 单次运行节点执行上限（对齐 Coze：含循环展开与子流程运行节点）。 */
    private static final int MAX_NODE_EXECUTIONS = 1000;

    private final WorkflowGraphCompiler compiler;
    private final AigcWorkflowService workflowService;
    private final AigcWorkflowRunService runService;
    private final int maxNodeExecutions;

    /** 编译缓存：definitionJson → CompiledGraph。 */
    private final ConcurrentMap<String, CompiledGraph> compileCache = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public WorkflowRuntimeService(WorkflowGraphCompiler compiler,
            AigcWorkflowService workflowService,
            AigcWorkflowRunService runService) {
        this(compiler, workflowService, runService, MAX_NODE_EXECUTIONS);
    }

    public WorkflowRuntimeService(WorkflowGraphCompiler compiler,
            AigcWorkflowService workflowService,
            AigcWorkflowRunService runService,
            int maxNodeExecutions) {
        this.compiler = compiler;
        this.workflowService = workflowService;
        this.runService = runService;
        this.maxNodeExecutions = maxNodeExecutions;
    }

    /**
     * 同步执行：返回终态。useSnapshot=true 执行发布快照（工具调用），false 执行草稿（试运行）。
     * 用 toFuture().join() 保证任意线程（含 reactor 非阻塞线程）可调用。
     */
    public OverAllState invoke(AigcWorkflow workflow, Map<String, Object> inputs,
            String threadId, boolean useSnapshot) {
        try {
            return Mono.fromCallable(() -> doInvoke(workflow, inputs, threadId, useSnapshot, null, null, null))
                    .subscribeOn(Schedulers.boundedElastic())
                    .toFuture()
                    .get(OVERALL_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ex) {
            Throwable cause = ex.getCause() instanceof RuntimeException re ? re : ex;
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException("流程执行失败: " + cause.getMessage(), cause);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("流程执行被中断", ex);
        }
    }

    /** 便捷入口：按工作流 ID 运行（LOOP/BATCH/SUB_WORKFLOW 子流程路径）。 */
    public OverAllState invokeById(String workflowId, Map<String, Object> inputs,
            String threadId, boolean useSnapshot) {
        AigcWorkflow workflow = workflowService.getById(workflowId);
        if (workflow == null) {
            throw new IllegalStateException("子流程不存在: " + workflowId);
        }
        if (useSnapshot && (workflow.getPublishedDefinitionJson() == null
                || workflow.getPublishedDefinitionJson().isBlank())) {
            throw new IllegalStateException("子流程尚未发布: " + workflowId);
        }
        return invoke(workflow, inputs, threadId, useSnapshot);
    }

    /**
     * {@link cn.aip.workflow.nodes.executor.SubflowRunner} 实现：
     * 子流程获得隔离子上下文（变量副本），共享执行计数与嵌套深度。
     */
    @Override
    public Map<String, Object> runSubflow(String workflowId, boolean useSnapshot,
            Map<String, Object> inputs, ExecutionContext parentCtx) {
        NodeRunner runner = runnerOf(parentCtx);
        runner.enterSubflow();
        try {
            AigcWorkflow workflow = workflowService.getById(workflowId);
            if (workflow == null) {
                throw new IllegalStateException("子流程不存在: " + workflowId);
            }
            String json = useSnapshot ? workflow.getPublishedDefinitionJson()
                    : workflow.getDefinitionJson();
            if (json == null || json.isBlank()) {
                throw new IllegalStateException(useSnapshot ? "子流程尚未发布: " + workflowId
                        : "子流程缺少画布定义: " + workflowId);
            }
            WorkflowDefinition definition = parseDefinitionAny(json);
            ExecutionContext childCtx = snapshotCtx(parentCtx, workflow.getId());
            OverAllState state = runDefinition(definition, inputs, childCtx,
                    "sub-" + UUID.randomUUID());
            return endOutputsOf(definition, state);
        } finally {
            runner.exitSubflow();
        }
    }

    /**
     * 内嵌块（LOOP/BATCH 循环体）：子上下文继承父模板上下文，
     * 块内节点经 upstreamRef 可引用外层节点输出。
     * 返回全部块内节点输出（键 = node.&lt;blockId&gt;.&lt;output&gt;，排除虚拟 START/END）。
     */
    @Override
    public Map<String, Object> runInline(WorkflowDefinition body, Map<String, Object> inputs,
            ExecutionContext parentCtx) {
        NodeRunner runner = runnerOf(parentCtx);
        runner.enterSubflow();
        try {
            ExecutionContext childCtx = snapshotCtx(parentCtx, body.getId());
            OverAllState state = runDefinition(body, inputs, childCtx,
                    "inline-" + UUID.randomUUID());
            Map<String, Object> outputs = new LinkedHashMap<>();
            state.data().forEach((key, value) -> {
                if (!key.startsWith("node.")) {
                    return;
                }
                // 排除虚拟 START/END 的键
                for (NodeDefinition blockNode : body.getNodes()) {
                    if ((blockNode.getType() == NodeType.START || blockNode.getType() == NodeType.END)
                            && key.startsWith("node." + blockNode.getId() + ".")) {
                        return;
                    }
                }
                outputs.put(key, value);
            });
            return outputs;
        } finally {
            runner.exitSubflow();
        }
    }

    private NodeRunner runnerOf(ExecutionContext ctx) {
        return ctx.getExtensions().get("runner") instanceof NodeRunner r
                ? r : new NodeRunner(new java.util.concurrent.atomic.AtomicInteger(), maxNodeExecutions);
    }

    /** END 节点输出（裸参数名 → 值），供 results 汇总。 */
    private Map<String, Object> endOutputsOf(WorkflowDefinition definition, OverAllState state) {
        String endId = definition.getNodes().stream()
                .filter(n -> n.getType() == NodeType.END)
                .map(NodeDefinition::getId)
                .findFirst().orElse("");
        Map<String, Object> outputs = new LinkedHashMap<>();
        String prefix = "node." + endId + ".";
        state.data().forEach((key, value) -> {
            if (key.startsWith(prefix)) {
                outputs.put(key.substring(prefix.length()), value);
            }
        });
        return outputs;
    }

    /** 子上下文：变量/模板上下文副本（子流程变量隔离），共享 runner（计数与深度贯通）。 */
    private ExecutionContext snapshotCtx(ExecutionContext parent, String workflowId) {
        ExecutionContext child = new ExecutionContext()
                .setWorkflowId(workflowId)
                .setRunId(parent.getRunId())
                .setUserId(parent.getUserId())
                .setConversationId(parent.getConversationId());
        child.getVars().putAll(parent.getVars());
        child.getTemplateContext().putAll(parent.getTemplateContext());
        Object runner = parent.getExtensions().get("runner");
        if (runner != null) {
            child.getExtensions().put("runner", runner);
        }
        return child;
    }

    /** 核心执行（调用线程内同步）：Coze 画布 JSON → 翻译 → 编译 → invoke。 */
    private OverAllState doInvoke(AigcWorkflow workflow, Map<String, Object> inputs,
            String threadId, boolean useSnapshot,
            java.util.function.Consumer<Map<String, Object>> events,
            List<Map<String, Object>> traces, String stopAtNodeId) {
        String definitionJson = useSnapshot
                ? workflow.getPublishedDefinitionJson()
                : workflow.getDefinitionJson();
        if (definitionJson == null || definitionJson.isBlank()) {
            throw new IllegalStateException(useSnapshot ? "工作流尚未发布" : "工作流缺少画布定义");
        }
        WorkflowDefinition definition = parseDefinitionAny(definitionJson);
        ExecutionContext ctx = new ExecutionContext()
                .setWorkflowId(workflow.getId())
                .setRunId(threadId);
        NodeRunner runner = new NodeRunner(new java.util.concurrent.atomic.AtomicInteger(),
                maxNodeExecutions, events, traces);
        runner.setStopAfterNodeId(stopAtNodeId);
        ctx.getExtensions().put("runner", runner);
        return runDefinition(definition, inputs, ctx, threadId);
    }

    /** 编译 + 种子 + 同步执行（调用线程内）。 */
    private OverAllState runDefinition(WorkflowDefinition definition, Map<String, Object> inputs,
            ExecutionContext ctx, String threadId) {
        CompiledGraph graph = compileCache.computeIfAbsent(
                WorkflowJson.writeValueAsStringQuietly(definition),
                json -> compiler.compile(definition));
        Map<String, Object> seeded = compiler.seedInputs(definition, inputs);
        try {
            // 上下文走 RunnableConfig.context：不参与状态序列化，节点间引用稳定
            RunnableConfig config = WorkflowGraphCompiler.configWithCtx(
                    RunnableConfig.builder().threadId(threadId).build(), ctx);
            Optional<OverAllState> result = graph.invoke(seeded, config);
            if (result.isEmpty()) {
                throw new IllegalStateException("流程未产生终态（可能被中断）");
            }
            return result.get();
        } catch (WorkflowGraphCompiler.StopRunException stop) {
            // 「试运行到本节点」：节点输出已并入状态，返回当前状态
            OverAllState stopped = (OverAllState) ctx.getExtensions().get("stopState");
            ctx.getExtensions().remove("stopState");
            if (stopped == null) {
                throw new IllegalStateException("流程在到达目标节点前结束");
            }
            return stopped;
        } catch (java.util.concurrent.CompletionException ex) {
            Throwable cause = ex.getCause() instanceof RuntimeException re ? re : ex;
            if (cause instanceof RuntimeException re) {
                throw re;
            }
            throw new IllegalStateException("流程执行失败: " + cause.getMessage(), cause);
        }
    }

    /**
     * 试运行 SSE：run_started → 逐节点 node_started/node_finished/node_failed → run_finished，
     * 结束落运行记录（trigger_type=TEST，含逐节点轨迹）。
     * FluxSink 天然串行化多线程 emission，LOOP/BATCH 并发节点的乱序事件可安全推送。
     */
    public Flux<ServerSentEvent<String>> streamRun(AigcWorkflow workflow,
            Map<String, Object> inputs, String userId, String stopAtNodeId) {
        String runId = UUID.randomUUID().toString();
        long startTime = System.currentTimeMillis();
        List<Map<String, Object>> traces = new java.util.concurrent.CopyOnWriteArrayList<>();
        return Flux.<ServerSentEvent<String>>create(sink -> {
            java.util.function.Consumer<Map<String, Object>> events = payload -> {
                Map<String, Object> data = new LinkedHashMap<>(payload);
                data.put("runId", runId);
                String event = String.valueOf(data.remove("event"));
                sink.next(sse(event, data));
            };
            Mono.fromRunnable(() -> {
                try {
                    OverAllState state = doInvoke(workflow, inputs, runId, false, events, traces,
                            stopAtNodeId);
                    Map<String, Object> outputs = nodeOutputs(state);
                    saveRun(workflow, runId, "TEST", inputs, "SUCCESS", outputs, traces,
                            System.currentTimeMillis() - startTime, null);
                    events.accept(eventOf("run_finished", Map.of(
                            "outputs", outputs,
                            "duration", System.currentTimeMillis() - startTime)));
                } catch (Throwable ex) {
                    log.warn("工作流试运行失败，workflowId={}", workflow.getId(), ex);
                    String message = String.valueOf(ex.getMessage());
                    saveRun(workflow, runId, "TEST", inputs, "FAILED", null, traces,
                            System.currentTimeMillis() - startTime, message);
                    // 未经节点包装器的失败（编译/校验/被中止）在此兜底通知前端
                    if (traces.isEmpty()) {
                        events.accept(eventOf("node_failed", Map.of("nodeId", "", "errorMessage", message)));
                    }
                    events.accept(eventOf("run_finished", Map.of(
                            "errorMessage", message,
                            "duration", System.currentTimeMillis() - startTime)));
                } finally {
                    sink.complete();
                }
            }).subscribeOn(Schedulers.boundedElastic()).subscribe();
        })
                .timeout(OVERALL_TIMEOUT)
                .onErrorResume(ex -> Flux.just(
                        sse("run_finished", Map.of(
                                "runId", runId,
                                "errorMessage", "运行超时（上限 10 分钟）",
                                "duration", System.currentTimeMillis() - startTime))))
                .startWith(sse("run_started", Map.of("runId", runId, "workflowId", workflow.getId())));
    }

    private Map<String, Object> eventOf(String event, Map<String, Object> data) {
        Map<String, Object> payload = new LinkedHashMap<>(data);
        payload.put("event", event);
        return payload;
    }

    /** 全部节点输出（node.* 键）。 */
    private Map<String, Object> nodeOutputs(OverAllState state) {
        Map<String, Object> outputs = new LinkedHashMap<>();
        if (state == null) {
            return outputs;
        }
        state.data().forEach((key, value) -> {
            if (key.startsWith("node.") || key.startsWith("var.")) {
                outputs.put(key, value);
            }
        });
        return outputs;
    }

    private void saveRun(AigcWorkflow workflow, String runId, String triggerType,
            Map<String, Object> inputs, String status, Map<String, Object> outputs,
            List<Map<String, Object>> traces, long duration, String errorMessage) {
        if (runService == null) {
            return;
        }
        try {
            AigcWorkflowRun run = new AigcWorkflowRun();
            run.setId(runId);
            run.setWorkflowId(workflow.getId());
            run.setTriggerType(triggerType);
            run.setStatus(status);
            run.setInputsJson(WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(inputs == null ? Map.of() : inputs));
            run.setOutputsJson(outputs == null ? null : WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(outputs));
            run.setNodeTracesJson(traces == null || traces.isEmpty() ? null
                    : WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(traces));
            run.setDuration(duration);
            run.setErrorMessage(errorMessage == null ? null
                    : errorMessage.substring(0, Math.min(errorMessage.length(), 1000)));
            runService.save(run);
        } catch (Exception ex) {
            log.warn("运行记录落库失败，runId={}", runId, ex);
        }
    }

    /** 工具调用落运行记录（trigger_type=AGENT）。 */
    public void recordAgentRun(AigcWorkflow workflow, Map<String, Object> inputs,
            Map<String, Object> outputs, long duration, String errorMessage) {
        saveRun(workflow, UUID.randomUUID().toString(), "AGENT", inputs,
                errorMessage == null ? "SUCCESS" : "FAILED", outputs, null, duration, errorMessage);
    }

    private WorkflowDefinition parse(String json) {
        try {
            return WorkflowJson.WORKFLOW_MAPPER.readValue(json, WorkflowDefinition.class);
        } catch (Exception ex) {
            throw new IllegalStateException("流程定义解析失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * 解析任意格式定义：Coze 画布 JSON（node.type 为数字 ID）先经 CozeCanvasTranslator
     * 翻译为内部模型；否则按内部 WorkflowDefinition 直接解析。
     */
    /** 公共入口：解析任意格式定义（Coze 画布 JSON 自动翻译）。 */
    public WorkflowDefinition parseDefinitionAny(String json) {
        if (isCozeCanvasJson(json)) {
            try {
                cn.aip.workflow.canvas.CozeCanvasModels.Canvas canvas =
                        WorkflowJson.WORKFLOW_MAPPER.readValue(json,
                                cn.aip.workflow.canvas.CozeCanvasModels.Canvas.class);
                WorkflowDefinition translated = cn.aip.workflow.canvas.CozeCanvasTranslator.translate(canvas);
                return translated;
            } catch (Exception ex) {
                throw new IllegalStateException("Coze 画布解析失败: " + ex.getMessage(), ex);
            }
        }
        return parse(json);
    }

    /** 判定是否 Coze 画布 JSON：首个 node.type 为纯数字（Coze 数字 ID）或含 nodeMeta 键。 */
    private boolean isCozeCanvasJson(String json) {
        try {
            com.fasterxml.jackson.databind.JsonNode root = WorkflowJson.WORKFLOW_MAPPER.readTree(json);
            com.fasterxml.jackson.databind.JsonNode nodes = root.get("nodes");
            if (nodes == null || !nodes.isArray() || nodes.isEmpty()) {
                return false;
            }
            for (com.fasterxml.jackson.databind.JsonNode node : nodes) {
                String type = node.path("type").asText("");
                if (!type.isBlank() && type.chars().allMatch(Character::isDigit)) {
                    return true;
                }
                if (node.has("data") && node.get("data").has("nodeMeta")) {
                    return true;
                }
            }
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    private ServerSentEvent<String> sse(String event, Map<String, Object> data) {
        try {
            return ServerSentEvent.builder(WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(data))
                    .event(event)
                    .build();
        } catch (Exception ex) {
            return ServerSentEvent.builder("{}").event(event).build();
        }
    }
}
