package cn.aip.workflow;

import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import cn.aip.workflow.nodes.executor.AggregateNodeExecutor;
import cn.aip.workflow.nodes.executor.JsonDeserializeNodeExecutor;
import cn.aip.workflow.nodes.executor.JsonSerializeNodeExecutor;
import cn.aip.workflow.nodes.executor.TextProcessNodeExecutor;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 纯逻辑执行器自检：聚合/文本处理/JSON 序列化，直接调用不建图。
 */
class SimpleNodeExecutorsTest {

    private final TextProcessNodeExecutor textExec = new TextProcessNodeExecutor();
    private final AggregateNodeExecutor aggregateExec = new AggregateNodeExecutor();
    private final JsonSerializeNodeExecutor serializeExec = new JsonSerializeNodeExecutor();
    private final JsonDeserializeNodeExecutor deserializeExec = new JsonDeserializeNodeExecutor();

    @Test
    void aggregateTakesFirstNonNullPerGroup() {
        NodeDefinition node = new NodeDefinition(NodeType.AGGREGATE);
        node.setId("agg");
        node.addInput(new ParamDef("value_0", ParamType.OBJECT));
        node.addInput(new ParamDef("value_1", ParamType.OBJECT));
        node.addInput(new ParamDef("groups", ParamType.ARRAY)
                .setDefaultValue(List.of(List.of("value_0", "value_1"), List.of("value_2"))));

        Map<String, Object> inputs = new HashMap<>();
        inputs.put("value_0", null);
        inputs.put("value_1", "a");
        inputs.put("groups", List.of(List.of("value_0", "value_1"), List.of("value_2")));

        Map<String, Object> outputs = aggregateExec.execute(node, inputs, null);
        assertThat(outputs).containsEntry("Group1", "a");
        // value_2 未提供，第二组为空
        assertThat(outputs).containsKey("Group2");
        assertThat(outputs.get("Group2")).isNull();
    }

    @Test
    void textProcessJoinsArrayWithComma() {
        Map<String, Object> outputs = textExec.execute(null,
                Map.of("operation", "join", "content", List.of("a", "b", "c")), null);
        assertThat(outputs).containsEntry("text", "a,b,c");
    }

    @Test
    void textProcessSplitsByMultiCharSeparator() {
        Map<String, Object> outputs = textExec.execute(null,
                Map.of("operation", "split", "content", "a,,b,,c", "separator", ",,"), null);
        assertThat(outputs.get("text")).isEqualTo(List.of("a", "b", "c"));
    }

    @Test
    void jsonSerializeAndDeserializeRoundTrip() {
        Map<String, Object> value = Map.of("k", "v");
        Map<String, Object> serialized = serializeExec.execute(null, Map.of("value", value), null);
        String json = (String) serialized.get("json");
        assertThat(json).contains("\"k\"").contains("\"v\"");

        Map<String, Object> deserialized = deserializeExec.execute(null, Map.of("json", json), null);
        assertThat(deserialized.get("value")).isEqualTo(Map.of("k", "v"));
    }
}
