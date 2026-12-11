package cn.aip.workflow.runtime;

import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 节点执行器注册表 — 按节点类型索引全部执行器。
 */
@org.springframework.stereotype.Component
public class NodeExecutorRegistry {

    private final Map<NodeType, NodeExecutor> executors = new HashMap<>();

    public NodeExecutorRegistry(List<NodeExecutor> executorList) {
        for (NodeExecutor executor : executorList) {
            executors.put(executor.type(), executor);
        }
    }

    /** 按类型取执行器；未注册抛非法状态。 */
    public NodeExecutor get(NodeType type) {
        NodeExecutor executor = executors.get(type);
        if (executor == null) {
            throw new IllegalStateException("节点执行器未注册: " + type);
        }
        return executor;
    }

    public boolean has(NodeType type) {
        return executors.containsKey(type);
    }
}
