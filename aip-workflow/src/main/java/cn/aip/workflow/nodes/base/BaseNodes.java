package cn.aip.workflow.nodes.base;

import cn.aip.workflow.nodes.BillingType;
import cn.aip.workflow.nodes.ErrorPolicy;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 基础节点工厂 — 开始/结束/大模型/插件/子流程。
 */
public final class BaseNodes {

    /** 对话流开始节点的内置输出：用户本轮输入。 */
    public static final String START_USER_INPUT = "USER_INPUT";
    /** 对话流开始节点的内置输出：会话名称。 */
    public static final String START_CONVERSATION_NAME = "CONVERSATION_NAME";

    private BaseNodes() {
    }

    /**
     * 开始节点 — 工作流形态下由使用者声明输入参数；
     * 对话流形态下额外内置 {@value #START_USER_INPUT} 与 {@value #START_CONVERSATION_NAME}。
     */
    public static NodeDefinition createStartNode() {
        return new NodeDefinition(NodeType.START)
                .setName("开始")
                .setDescription("流程入口，向下游提供输入参数");
    }

    public static NodeDefinition createEndNode(String content) {
        return new NodeDefinition(NodeType.END)
                .setName("结束")
                .setDescription("流程出口，返回最终结果")
                .addInput(ParamDef.of("content", ParamType.STRING, false, "回答内容，支持 {{变量}} 引用")
                        .setDefaultValue(content))
                .addOutput(ParamDef.of("output", ParamType.STRING, true, "最终输出"));
    }

    /**
     * 大模型节点 — 按 Token 计费。技能、视觉输入、输出格式等通过链式 setter 追加。
     */
    public static LLMNodeDefinition createLLMNode(String modelId, String systemPrompt, String userPrompt) {
        LLMNodeDefinition node = new LLMNodeDefinition();
        node.setName("大模型")
                .setDescription("调用大模型生成内容")
                .setBillingType(BillingType.TOKEN)
                .setErrorPolicy(ErrorPolicy.defaults().setFirstTokenTimeoutSec(10))
                .addOutput(ParamDef.of("output", ParamType.STRING, true, "模型输出"));
        return node.setModelId(modelId)
                .setSystemPrompt(systemPrompt)
                .setUserPrompt(userPrompt);
    }

    public static NodeDefinition createPluginNode(String pluginId, String toolName) {
        return new NodeDefinition(NodeType.PLUGIN)
                .setName("插件")
                .setDescription("调用外部插件工具")
                .setBillingType(BillingType.PLUGIN)
                .addInput(ParamDef.of("pluginId", ParamType.STRING, true, "插件 ID").setDefaultValue(pluginId))
                .addInput(ParamDef.of("toolName", ParamType.STRING, true, "工具名称").setDefaultValue(toolName))
                .addOutput(ParamDef.of("output", ParamType.OBJECT, true, "插件返回结果"));
    }

    public static NodeDefinition createSubWorkflowNode(String workflowId) {
        return new NodeDefinition(NodeType.SUB_WORKFLOW)
                .setName("子流程")
                .setDescription("调用另一个已发布的流程")
                .addInput(ParamDef.of("workflowId", ParamType.STRING, true, "被调用流程 ID").setDefaultValue(workflowId))
                .addOutput(ParamDef.of("output", ParamType.OBJECT, true, "子流程输出"));
    }
}