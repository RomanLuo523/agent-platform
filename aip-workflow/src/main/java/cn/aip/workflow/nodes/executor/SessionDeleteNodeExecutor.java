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
 * 删除会话节点 — 删除指定会话（对齐 Coze DeleteConversation）。
 */
@Component
@RequiredArgsConstructor
public class SessionDeleteNodeExecutor implements NodeExecutor {

    private final AigcConversationService conversationService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String conversationId = str(inputs.get("conversationId"));
        if (conversationId == null) {
            throw new IllegalArgumentException("删除会话节点缺少 conversationId");
        }
        return Map.of("success", conversationService.removeById(conversationId));
    }

    private static String str(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    @Override
    public NodeType type() {
        return NodeType.SESSION_DELETE;
    }
}
