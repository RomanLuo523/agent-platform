package cn.aip.workflow.flow;

import cn.aip.workflow.nodes.FlowType;

/**
 * 对话流定义 — 图结构与工作流一致，区别在于运行于会话上下文中，
 * 因而可以使用输入/输出、会话、历史、消息类节点。
 *
 * @see FlowConverter
 */
public class ConversationFlowDefinition extends WorkflowDefinition {

    @Override
    public FlowType getFlowType() {
        return FlowType.CHATFLOW;
    }
}