package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 继续循环节点 — 抛控制信号跳过本轮进入下一次循环（对齐 Coze Continue）。
 */
@Component
public class ContinueNodeExecutor implements NodeExecutor {

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        throw new LoopControlException.Continue();
    }

    @Override
    public NodeType type() {
        return NodeType.CONTINUE;
    }
}
