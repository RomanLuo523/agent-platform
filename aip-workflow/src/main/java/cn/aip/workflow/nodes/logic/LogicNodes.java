package cn.aip.workflow.nodes.logic;

import cn.aip.workflow.nodes.BatchConfig;
import cn.aip.workflow.nodes.BillingType;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

import java.util.List;

/**
 * 逻辑节点工厂 — 代码/选择器/意图/循环/批处理/聚合/异步。
 */
public final class LogicNodes {

    private LogicNodes() {
    }

    /**
     * 代码节点 — 代码在隔离沙箱中执行，参见
     * {@link cn.aip.agent.tool.SandboxTool}。
     *
     * @param language python | shell | javascript
     */
    public static NodeDefinition createCodeNode(String language, String code) {
        return new NodeDefinition(NodeType.CODE)
                .setName("代码")
                .setDescription("在沙箱中执行代码并返回结果")
                .addInput(ParamDef.of("language", ParamType.STRING, true, "语言：python/shell/javascript")
                        .setDefaultValue(language))
                .addInput(ParamDef.of("code", ParamType.STRING, true, "待执行代码").setDefaultValue(code))
                .addOutput(ParamDef.of("output", ParamType.OBJECT, true, "代码输出"));
    }

    /**
     * 选择器节点 — 按顺序匹配条件表达式，命中即走对应分支。
     *
     * <p>分支端口名为 {@code branch_0 .. branch_n}，全部未命中走 {@code else}，
     * 与连线的 sourcePort 对应。
     */
    public static NodeDefinition createSwitchNode(List<String> expressions) {
        return new NodeDefinition(NodeType.SWITCH)
                .setName("选择器")
                .setDescription("按条件表达式路由到不同分支")
                .addInput(ParamDef.of("conditions", ParamType.ARRAY, true, "条件表达式列表，按顺序匹配")
                        .setDefaultValue(expressions))
                .addOutput(ParamDef.of("branchId", ParamType.STRING, true, "命中分支：branch_0..branch_n，否则 else"));
    }

    /**
     * 意图节点 — 由模型判定用户输入属于哪个预置意图，按 Token 计费。
     */
    public static NodeDefinition createIntentNode(String modelId, List<String> intents) {
        return new NodeDefinition(NodeType.INTENT)
                .setName("意图识别")
                .setDescription("识别用户输入所属意图")
                .setBillingType(BillingType.TOKEN)
                .addInput(ParamDef.of("query", ParamType.STRING, true, "用户输入"))
                .addInput(ParamDef.of("modelId", ParamType.STRING, true, "判定用模型").setDefaultValue(modelId))
                .addInput(ParamDef.of("intents", ParamType.ARRAY, true, "候选意图列表").setDefaultValue(intents))
                .addOutput(ParamDef.of("intentId", ParamType.STRING, true, "命中意图，未命中为 else"))
                .addOutput(ParamDef.of("reason", ParamType.STRING, false, "判定理由"));
    }

    /**
     * 循环节点 — 对数组逐项串行执行循环体子流程。
     */
    public static NodeDefinition createLoopNode(String bodyWorkflowId) {
        return new NodeDefinition(NodeType.LOOP)
                .setName("循环")
                .setDescription("对数组逐项执行循环体")
                .setBatchConfig(new BatchConfig())
                .addInput(ParamDef.of("items", ParamType.ARRAY, true, "待遍历数组"))
                .addInput(ParamDef.of("workflowId", ParamType.STRING, true, "循环体子流程 ID").setDefaultValue(bodyWorkflowId))
                .addOutput(ParamDef.of("results", ParamType.ARRAY, true, "每轮结果汇总"));
    }

    /**
     * 批处理节点 — 对数组并发执行，受 maxRuns / parallelism 限制。
     */
    public static NodeDefinition createBatchNode(String bodyWorkflowId, int maxRuns, int parallelism) {
        return new NodeDefinition(NodeType.BATCH)
                .setName("批处理")
                .setDescription("按并发度批量执行")
                .setBatchConfig(new BatchConfig(maxRuns, parallelism))
                .addInput(ParamDef.of("items", ParamType.ARRAY, true, "待处理数组"))
                .addInput(ParamDef.of("workflowId", ParamType.STRING, true, "批处理体子流程 ID").setDefaultValue(bodyWorkflowId))
                .addOutput(ParamDef.of("results", ParamType.ARRAY, true, "各项结果汇总"));
    }

    /**
     * 聚合节点 — 汇总多个并行分支的结果，未到达的分支为空值。
     */
    public static NodeDefinition createAggregateNode() {
        return new NodeDefinition(NodeType.AGGREGATE)
                .setName("聚合")
                .setDescription("汇总并行分支结果")
                .addInput(ParamDef.of("inputs", ParamType.ARRAY, true, "各分支结果"))
                .addOutput(ParamDef.of("aggregated", ParamType.ARRAY, true, "聚合后的结果"));
    }

    /**
     * 异步节点 — 触发子流程后立即返回任务 ID，不等待其完成。
     */
    public static NodeDefinition createAsyncNode(String workflowId) {
        return new NodeDefinition(NodeType.ASYNC)
                .setName("异步")
                .setDescription("异步触发子流程，不阻塞当前流程")
                .addInput(ParamDef.of("workflowId", ParamType.STRING, true, "异步子流程 ID").setDefaultValue(workflowId))
                .addInput(ParamDef.of("payload", ParamType.OBJECT, false, "传给子流程的入参"))
                .addOutput(ParamDef.of("taskId", ParamType.STRING, true, "异步任务 ID"));
    }
}