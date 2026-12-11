package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;

import java.util.Map;

/**
 * 开始节点执行器 — 空操作；输入在 seedInputs 阶段已写入状态。
 */
@org.springframework.stereotype.Component
public class StartNodeExecutor implements NodeExecutor {

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        return Map.of();
    }

    @Override
    public NodeType type() {
        return NodeType.START;
    }
}
