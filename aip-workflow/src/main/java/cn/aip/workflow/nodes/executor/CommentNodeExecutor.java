package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 注释节点 — 仅画布展示说明，执行为无操作直通（对齐 Coze Comment）。
 */
@Component
public class CommentNodeExecutor implements NodeExecutor {

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        return Map.of();
    }

    @Override
    public NodeType type() {
        return NodeType.COMMENT;
    }
}
