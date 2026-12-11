package cn.aip.workflow.nodes.history;

import cn.aip.workflow.nodes.FlowType;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 历史节点工厂 — 仅对话流可用。
 */
public final class HistoryNodes {

    private HistoryNodes() {
    }

    public static NodeDefinition createHistoryQueryNode(int limit) {
        return new NodeDefinition(NodeType.HISTORY_QUERY)
                .setName("查询历史")
                .setDescription("查询会话的历史消息")
                .setFlowCompatibility(FlowType.CHATFLOW)
                .addInput(ParamDef.of("sessionId", ParamType.STRING, false, "会话 ID，默认当前会话"))
                .addInput(ParamDef.of("limit", ParamType.INTEGER, false, "返回条数上限").setDefaultValue(limit))
                .addOutput(ParamDef.of("messages", ParamType.ARRAY, true, "历史消息列表"));
    }

    public static NodeDefinition createHistoryClearNode() {
        return new NodeDefinition(NodeType.HISTORY_CLEAR)
                .setName("清空历史")
                .setDescription("清空会话的历史消息")
                .setFlowCompatibility(FlowType.CHATFLOW)
                .addInput(ParamDef.of("sessionId", ParamType.STRING, true, "会话 ID"))
                .addOutput(ParamDef.of("success", ParamType.BOOLEAN, true, "是否清空成功"));
    }
}