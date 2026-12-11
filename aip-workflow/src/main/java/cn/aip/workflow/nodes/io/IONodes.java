package cn.aip.workflow.nodes.io;

import cn.aip.workflow.nodes.FlowType;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 输入输出节点工厂 — 仅对话流可用。
 */
public final class IONodes {

    private IONodes() {
    }

    /**
     * 输入节点 — 中断流程，等待用户补充输入后继续。
     */
    public static NodeDefinition createInputNode(String prompt) {
        return new NodeDefinition(NodeType.INPUT)
                .setName("输入")
                .setDescription("向用户追问，等待补充输入后继续")
                .setFlowCompatibility(FlowType.CHATFLOW)
                .setInterrupt(true)
                .addInput(ParamDef.of("prompt", ParamType.STRING, false, "追问话术").setDefaultValue(prompt))
                .addOutput(ParamDef.of("userInput", ParamType.STRING, true, "用户补充的输入"));
    }

    /**
     * 输出节点 — 向用户流式输出中间内容，流程继续向下执行。
     */
    public static NodeDefinition createOutputNode(String content) {
        return new NodeDefinition(NodeType.OUTPUT)
                .setName("输出")
                .setDescription("向用户输出中间内容")
                .setFlowCompatibility(FlowType.CHATFLOW)
                .addInput(ParamDef.of("content", ParamType.STRING, true, "输出内容，支持 {{变量}} 引用")
                        .setDefaultValue(content));
    }
}