package cn.aip.workflow.nodes.session;

import cn.aip.workflow.nodes.FlowType;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 会话节点工厂 — 仅对话流可用。
 */
public final class SessionNodes {

    private SessionNodes() {
    }

    public static NodeDefinition createSessionCreateNode(String sessionName) {
        return chatflow(new NodeDefinition(NodeType.SESSION_CREATE)
                .setName("创建会话")
                .setDescription("新建一个会话")
                .addInput(ParamDef.of("sessionName", ParamType.STRING, false, "会话名称").setDefaultValue(sessionName))
                .addOutput(ParamDef.of("sessionId", ParamType.STRING, true, "新会话 ID")));
    }

    public static NodeDefinition createSessionModifyNode() {
        return chatflow(new NodeDefinition(NodeType.SESSION_MODIFY)
                .setName("修改会话")
                .setDescription("修改会话名称")
                .addInput(ParamDef.of("sessionId", ParamType.STRING, true, "会话 ID"))
                .addInput(ParamDef.of("sessionName", ParamType.STRING, true, "新会话名称"))
                .addOutput(ParamDef.of("success", ParamType.BOOLEAN, true, "是否修改成功")));
    }

    public static NodeDefinition createSessionDeleteNode() {
        return chatflow(new NodeDefinition(NodeType.SESSION_DELETE)
                .setName("删除会话")
                .setDescription("删除指定会话")
                .addInput(ParamDef.of("sessionId", ParamType.STRING, true, "会话 ID"))
                .addOutput(ParamDef.of("success", ParamType.BOOLEAN, true, "是否删除成功")));
    }

    public static NodeDefinition createSessionListNode(int limit) {
        return chatflow(new NodeDefinition(NodeType.SESSION_LIST)
                .setName("会话列表")
                .setDescription("查询当前用户的会话列表")
                .addInput(ParamDef.of("limit", ParamType.INTEGER, false, "返回条数上限").setDefaultValue(limit))
                .addOutput(ParamDef.of("sessions", ParamType.ARRAY, true, "会话列表")));
    }

    private static NodeDefinition chatflow(NodeDefinition node) {
        return node.setFlowCompatibility(FlowType.CHATFLOW);
    }
}