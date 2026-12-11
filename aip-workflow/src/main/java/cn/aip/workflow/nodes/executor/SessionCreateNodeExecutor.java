package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcConversation;
import cn.aip.aigc.biz.service.AigcConversationService;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Map;

/**
 * 创建会话节点 — 对话流中动态创建新会话（对齐 Coze CreateConversation）。
 */
@Component
@RequiredArgsConstructor
public class SessionCreateNodeExecutor implements NodeExecutor {

    private final AigcConversationService conversationService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String title = str(inputs.get("title"));
        AigcConversation conversation = new AigcConversation();
        conversation.setAgentId(ctx.getWorkflowId());
        conversation.setTitle(title == null ? "对话流会话" : title);
        conversationService.save(conversation);
        return Map.of("conversationId", conversation.getId(), "success", true);
    }

    private static String str(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    @Override
    public NodeType type() {
        return NodeType.SESSION_CREATE;
    }
}
