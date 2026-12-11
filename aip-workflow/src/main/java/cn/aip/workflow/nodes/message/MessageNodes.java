package cn.aip.workflow.nodes.message;

import cn.aip.workflow.nodes.FlowType;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 消息节点工厂 — 仅对话流可用。
 */
public final class MessageNodes {

    private MessageNodes() {
    }

    public static NodeDefinition createMessageCreateNode(String role) {
        return chatflow(new NodeDefinition(NodeType.MESSAGE_CREATE)
                .setName("创建消息")
                .setDescription("向会话写入一条消息")
                .addInput(ParamDef.of("sessionId", ParamType.STRING, false, "会话 ID，默认当前会话"))
                .addInput(ParamDef.of("role", ParamType.STRING, true, "角色：user/assistant/system").setDefaultValue(role))
                .addInput(ParamDef.of("content", ParamType.STRING, true, "消息内容"))
                .addOutput(ParamDef.of("messageId", ParamType.STRING, true, "新消息 ID")));
    }

    public static NodeDefinition createMessageModifyNode() {
        return chatflow(new NodeDefinition(NodeType.MESSAGE_MODIFY)
                .setName("修改消息")
                .setDescription("修改指定消息内容")
                .addInput(ParamDef.of("messageId", ParamType.STRING, true, "消息 ID"))
                .addInput(ParamDef.of("content", ParamType.STRING, true, "新消息内容"))
                .addOutput(ParamDef.of("success", ParamType.BOOLEAN, true, "是否修改成功")));
    }

    public static NodeDefinition createMessageDeleteNode() {
        return chatflow(new NodeDefinition(NodeType.MESSAGE_DELETE)
                .setName("删除消息")
                .setDescription("删除指定消息")
                .addInput(ParamDef.of("messageId", ParamType.STRING, true, "消息 ID"))
                .addOutput(ParamDef.of("success", ParamType.BOOLEAN, true, "是否删除成功")));
    }

    public static NodeDefinition createMessageListNode(int limit) {
        return chatflow(new NodeDefinition(NodeType.MESSAGE_LIST)
                .setName("消息列表")
                .setDescription("查询会话的消息列表")
                .addInput(ParamDef.of("sessionId", ParamType.STRING, false, "会话 ID，默认当前会话"))
                .addInput(ParamDef.of("limit", ParamType.INTEGER, false, "返回条数上限").setDefaultValue(limit))
                .addOutput(ParamDef.of("messages", ParamType.ARRAY, true, "消息列表")));
    }

    private static NodeDefinition chatflow(NodeDefinition node) {
        return node.setFlowCompatibility(FlowType.CHATFLOW);
    }
}