package cn.aip.workflow;

import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.base.LLMNodeDefinition;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * WorkflowDefinition JSON 序列化自检：多态节点不丢子类字段。
 */
class WorkflowDefinitionJsonTest {

    @Test
    void llmNodeRoundTripKeepsSubclassFields() throws Exception {
        LLMNodeDefinition llm = new LLMNodeDefinition();
        llm.setId("llm-1");
        llm.setName("大模型");
        llm.setModelId("model-x");
        llm.setSystemPrompt("你是助手");

        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("wf-1");
        def.setName("测试流程");
        def.getNodes().add(llm);

        String json = WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(def);
        WorkflowDefinition parsed = WorkflowJson.WORKFLOW_MAPPER.readValue(json, WorkflowDefinition.class);

        Object node = parsed.getNodes().get(0);
        assertThat(node).as("LLM 节点反序列化后必须保留子类型").isInstanceOf(LLMNodeDefinition.class);
        assertThat(((LLMNodeDefinition) node).getModelId()).isEqualTo("model-x");
        assertThat(((LLMNodeDefinition) node).getSystemPrompt()).isEqualTo("你是助手");
    }

    @Test
    void paramDefDefaultValueMapRoundTrip() throws Exception {
        ParamDef param = new ParamDef("obj", ParamDef.ParamType.OBJECT);
        param.setDefaultValue(Map.of("k", "v"));

        String json = WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(param);
        ParamDef parsed = WorkflowJson.WORKFLOW_MAPPER.readValue(json, ParamDef.class);

        assertThat(parsed.getDefaultValue()).isEqualTo(Map.of("k", "v"));
    }
}
