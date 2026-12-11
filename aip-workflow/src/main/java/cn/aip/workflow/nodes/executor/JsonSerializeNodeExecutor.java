package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.WorkflowJson;

import java.util.Map;

/**
 * JSON 序列化执行器 — 任意结构 → json(String)。
 */
@org.springframework.stereotype.Component
public class JsonSerializeNodeExecutor implements NodeExecutor {

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        Object value = inputs.get("value");
        try {
            return Map.of("json", WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(value));
        } catch (Exception ex) {
            throw new IllegalStateException("JSON 序列化失败: " + ex.getMessage(), ex);
        }
    }

    @Override
    public NodeType type() {
        return NodeType.JSON_SERIALIZE;
    }
}
