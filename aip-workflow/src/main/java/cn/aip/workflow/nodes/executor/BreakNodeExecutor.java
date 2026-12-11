package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 终止循环节点 — 抛控制信号终止所在循环（对齐 Coze Break，仅可在循环体内使用）。
 */
@Component
public class BreakNodeExecutor implements NodeExecutor {

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        throw new LoopControlException.Break();
    }

    @Override
    public NodeType type() {
        return NodeType.BREAK;
    }
}
