package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.WorkflowJson;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;

import java.util.Map;

/**
 * JSON 反序列化执行器 — json(String) → output(Object)。
 */
@org.springframework.stereotype.Component
public class JsonDeserializeNodeExecutor implements NodeExecutor {

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        Object json = inputs.get("json");
        if (json == null || String.valueOf(json).isBlank()) {
            return Map.of("value", null);
        }
        try {
            return Map.of("value", WorkflowJson.WORKFLOW_MAPPER.readValue(String.valueOf(json), Object.class));
        } catch (Exception ex) {
            throw new IllegalArgumentException("JSON 反序列化失败: " + ex.getMessage(), ex);
        }
    }

    @Override
    public NodeType type() {
        return NodeType.JSON_DESERIALIZE;
    }
}
