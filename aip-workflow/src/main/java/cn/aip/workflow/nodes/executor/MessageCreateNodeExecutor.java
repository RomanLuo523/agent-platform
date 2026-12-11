package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcMessage;
import cn.aip.aigc.biz.service.AigcMessageService;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Map;

/**
 * 创建消息节点 — 向会话写入消息（对齐 Coze CreateMessage）。
 */
@Component
@RequiredArgsConstructor
public class MessageCreateNodeExecutor implements NodeExecutor {

    private final AigcMessageService messageService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String conversationId = str(inputs.get("conversationId"));
        if (conversationId == null) {
            conversationId = ctx.getConversationId();
        }
        String content = str(inputs.get("content"));
        if (conversationId == null || content == null) {
            throw new IllegalArgumentException("创建消息节点缺少 conversationId/content");
        }
        AigcMessage message = new AigcMessage();
        message.setConversationId(conversationId);
        message.setAgentId(ctx.getWorkflowId());
        message.setRole(str(inputs.get("role")) == null ? "assistant" : str(inputs.get("role")));
        message.setMessage(content);
        messageService.save(message);
        return Map.of("messageId", message.getId(), "success", true);
    }

    private static String str(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    @Override
    public NodeType type() {
        return NodeType.MESSAGE_CREATE;
    }
}
