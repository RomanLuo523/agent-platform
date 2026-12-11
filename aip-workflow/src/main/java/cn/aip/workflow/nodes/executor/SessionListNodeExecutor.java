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
import java.util.List;

/**
 * 会话列表节点 — 查询当前工作流下的会话列表（对齐 Coze QueryConversationList）。
 */
@Component
@RequiredArgsConstructor
public class SessionListNodeExecutor implements NodeExecutor {

    private final AigcConversationService conversationService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        Integer limit = inputs.get("limit") instanceof Number n ? n.intValue() : 20;
        List<?> list = conversationService.lambdaQuery()
                .eq(AigcConversation::getAgentId, ctx.getWorkflowId())
                .orderByDesc(AigcConversation::getUpdateTime)
                .last("LIMIT " + Math.min(limit, 100))
                .list()
                .stream().map(c -> Map.of(
                        "id", c.getId(),
                        "title", c.getTitle() == null ? "" : c.getTitle()))
                .toList();
        return Map.of("conversations", list);
    }

    private static String str(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    @Override
    public NodeType type() {
        return NodeType.SESSION_LIST;
    }
}
