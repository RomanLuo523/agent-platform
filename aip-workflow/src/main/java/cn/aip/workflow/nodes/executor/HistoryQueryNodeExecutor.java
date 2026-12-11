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
import java.util.List;

/**
 * 查询会话历史节点 — 取最近 N 条消息供 LLM 引用（对齐 Coze QueryConversationHistory）。
 */
@Component
@RequiredArgsConstructor
public class HistoryQueryNodeExecutor implements NodeExecutor {

    private final AigcMessageService messageService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String conversationId = str(inputs.get("conversationId"));
        if (conversationId == null) {
            conversationId = ctx.getConversationId();
        }
        if (conversationId == null) {
            return Map.of("messages", List.of());
        }
        Integer limit = inputs.get("limit") instanceof Number n ? n.intValue() : 10;
        List<?> messages = messageService.lambdaQuery()
                .eq(AigcMessage::getConversationId, conversationId)
                .orderByDesc(AigcMessage::getCreateTime)
                .last("LIMIT " + Math.min(limit, 50))
                .list()
                .stream().map(m -> Map.of(
                        "role", m.getRole() == null ? "" : m.getRole(),
                        "content", m.getMessage() == null ? "" : m.getMessage()))
                .toList();
        return Map.of("messages", messages);
    }

    private static String str(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    @Override
    public NodeType type() {
        return NodeType.HISTORY_QUERY;
    }
}
