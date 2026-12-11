package cn.aip.workflow.nodes;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 节点定义 — 所有节点类型的公共基类。
 *
 * <p>节点自身的配置（如 HTTP 的 url、CODE 的代码、SQL 的语句）统一表达为
 * {@link #inputParams} 中带 {@code defaultValue} 的参数；需要上游数据时改用
 * {@code upstreamRef}。这样执行器只需读取 inputs 即可，无需各类型专属的配置容器。
 * 例外是 LLM 节点，其结构化配置见
 * {@link cn.aip.workflow.nodes.base.LLMNodeDefinition}。
 *
 * <p>JSON 序列化以 {@code type} 字段为多态判别符（EXISTING_PROPERTY），
 * LLM 子类型字段不丢；其余类型统一反序列化为基类。
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXISTING_PROPERTY, property = "type",
        defaultImpl = NodeDefinition.class, visible = true)
@JsonSubTypes({
        @JsonSubTypes.Type(value = cn.aip.workflow.nodes.base.LLMNodeDefinition.class, name = "LLM"),
})
public class NodeDefinition {

    private String id = UUID.randomUUID().toString();
    private NodeType type;
    private String name;
    private String description;
    private List<ParamDef> inputParams = new ArrayList<>();
    private List<ParamDef> outputParams = new ArrayList<>();
    private ErrorPolicy errorPolicy = ErrorPolicy.defaults();
    private BatchConfig batchConfig;
    private FlowType flowCompatibility = FlowType.BOTH;
    private boolean interrupt;          // 是否中断等待外部输入（HITL）
    private BillingType billingType = BillingType.FREE;
    private boolean disabled;           // 在当前流程形态下不可用（见 FlowConverter）

    /** 内嵌子节点（LOOP/BATCH 的循环体/批处理体，对齐 Coze 画布 blocks）。 */
    private List<NodeDefinition> blocks = new ArrayList<>();
    /** 内嵌子节点之间的连线（对齐 Coze 画布 blocks[].edges）。 */
    private List<cn.aip.workflow.flow.WorkflowDefinition.Edge> blockEdges = new ArrayList<>();

    public NodeDefinition() {
    }

    public NodeDefinition(NodeType type) {
        this.type = type;
        this.name = type.name();
    }

    public NodeDefinition addInput(ParamDef param) {
        this.inputParams.add(param);
        return this;
    }

    public NodeDefinition addOutput(ParamDef param) {
        this.outputParams.add(param);
        return this;
    }

    /**
     * 复制节点 —— 流程转换时避免修改源流程。
     *
     * <p>参数列表是新的可变列表，但 {@link ParamDef} 实例共享：转换只增删列表元素，
     * 不修改参数本身。子类若有专属字段必须覆写本方法。
     */
    public NodeDefinition copy() {
        return copyTo(new NodeDefinition());
    }

    protected NodeDefinition copyTo(NodeDefinition target) {
        target.id = this.id;
        target.type = this.type;
        target.name = this.name;
        target.description = this.description;
        target.inputParams = new ArrayList<>(this.inputParams);
        target.outputParams = new ArrayList<>(this.outputParams);
        target.errorPolicy = this.errorPolicy;
        target.batchConfig = this.batchConfig;
        target.flowCompatibility = this.flowCompatibility;
        target.interrupt = this.interrupt;
        target.billingType = this.billingType;
        target.disabled = this.disabled;
        target.blocks = new ArrayList<>(this.blocks);
        target.blockEdges = new ArrayList<>(this.blockEdges);
        return target;
    }

    public String getId() { return id; }
    public NodeDefinition setId(String id) { this.id = id; return this; }
    public NodeType getType() { return type; }
    public NodeDefinition setType(NodeType type) { this.type = type; return this; }
    public String getName() { return name; }
    public NodeDefinition setName(String name) { this.name = name; return this; }
    public String getDescription() { return description; }
    public NodeDefinition setDescription(String description) { this.description = description; return this; }
    public List<ParamDef> getInputParams() { return inputParams; }
    public NodeDefinition setInputParams(List<ParamDef> inputParams) { this.inputParams = inputParams; return this; }
    public List<ParamDef> getOutputParams() { return outputParams; }
    public NodeDefinition setOutputParams(List<ParamDef> outputParams) { this.outputParams = outputParams; return this; }
    public ErrorPolicy getErrorPolicy() { return errorPolicy; }
    public NodeDefinition setErrorPolicy(ErrorPolicy errorPolicy) { this.errorPolicy = errorPolicy; return this; }
    public BatchConfig getBatchConfig() { return batchConfig; }
    public NodeDefinition setBatchConfig(BatchConfig batchConfig) { this.batchConfig = batchConfig; return this; }
    public FlowType getFlowCompatibility() { return flowCompatibility; }
    public NodeDefinition setFlowCompatibility(FlowType flowCompatibility) { this.flowCompatibility = flowCompatibility; return this; }
    public boolean isInterrupt() { return interrupt; }
    public NodeDefinition setInterrupt(boolean interrupt) { this.interrupt = interrupt; return this; }
    public BillingType getBillingType() { return billingType; }
    public NodeDefinition setBillingType(BillingType billingType) { this.billingType = billingType; return this; }
    public boolean isDisabled() { return disabled; }
    public NodeDefinition setDisabled(boolean disabled) { this.disabled = disabled; return this; }
    public List<NodeDefinition> getBlocks() { return blocks; }
    public NodeDefinition setBlocks(List<NodeDefinition> blocks) { this.blocks = blocks; return this; }
    public List<cn.aip.workflow.flow.WorkflowDefinition.Edge> getBlockEdges() { return blockEdges; }
    public NodeDefinition setBlockEdges(List<cn.aip.workflow.flow.WorkflowDefinition.Edge> blockEdges) {
        this.blockEdges = blockEdges;
        return this;
    }
}