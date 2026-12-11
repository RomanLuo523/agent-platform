package cn.aip.workflow;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import cn.aip.workflow.nodes.base.LLMNodeDefinition;
import cn.aip.workflow.runtime.WorkflowPublishService;
import cn.aip.workflow.runtime.WorkflowValidationService;
import cn.aip.workflow.runtime.WorkflowValidationService.ValidationResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 发布校验自检：结构错误、跨流程循环引用、发布快照冻结。
 */
class WorkflowValidationServiceTest {

    private WorkflowDefinition parse(String json) throws Exception {
        return WorkflowJson.WORKFLOW_MAPPER.readValue(json, WorkflowDefinition.class);
    }

    private String json(WorkflowDefinition def) throws Exception {
        return WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(def);
    }

    @Test
    void unconnectedNodeAndMissingModelAreErrors() throws Exception {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("wf-v");

        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");

        LLMNodeDefinition llm = new LLMNodeDefinition();
        llm.setId("llm"); // 未选模型

        NodeDefinition orphan = new NodeDefinition(NodeType.HTTP);
        orphan.setId("orphan"); // 无入边且非 START → 未连接

        def.getNodes().add(start);
        def.getNodes().add(llm);
        def.getNodes().add(orphan);
        def.getEdges().add(new WorkflowDefinition.Edge("start", "llm"));

        WorkflowValidationService service = new WorkflowValidationService(mock(AigcWorkflowService.class));
        ValidationResult result = service.validate(def);

        assertThat(result.errors()).hasSize(2);
        assertThat(result.errors()).anySatisfy(i -> {
            assertThat(i.nodeId()).isEqualTo("llm");
            assertThat(i.message()).contains("模型");
        });
        assertThat(result.errors()).anySatisfy(i -> {
            assertThat(i.nodeId()).isEqualTo("orphan");
            assertThat(i.message()).contains("未连接");
        });
    }

    @Test
    void crossWorkflowReferenceCycleIsError() throws Exception {
        // A 的 SUB_WORKFLOW 引用 B；B 的 SUB_WORKFLOW 引用回 A
        WorkflowDefinition a = new WorkflowDefinition();
        a.setId("wf-a");
        NodeDefinition aStart = new NodeDefinition(NodeType.START);
        aStart.setId("a-start");
        NodeDefinition aSub = new NodeDefinition(NodeType.SUB_WORKFLOW);
        aSub.setId("a-sub");
        aSub.addInput(new ParamDef("workflowId", ParamType.STRING).setDefaultValue("wf-b"));
        NodeDefinition aEnd = new NodeDefinition(NodeType.END);
        aEnd.setId("a-end");
        a.getNodes().add(aStart);
        a.getNodes().add(aSub);
        a.getNodes().add(aEnd);
        a.getEdges().add(new WorkflowDefinition.Edge("a-start", "a-sub"));
        a.getEdges().add(new WorkflowDefinition.Edge("a-sub", "a-end"));

        WorkflowDefinition b = new WorkflowDefinition();
        b.setId("wf-b");
        NodeDefinition bStart = new NodeDefinition(NodeType.START);
        bStart.setId("b-start");
        NodeDefinition bSub = new NodeDefinition(NodeType.SUB_WORKFLOW);
        bSub.setId("b-sub");
        bSub.addInput(new ParamDef("workflowId", ParamType.STRING).setDefaultValue("wf-a"));
        NodeDefinition bEnd = new NodeDefinition(NodeType.END);
        bEnd.setId("b-end");
        b.getNodes().add(bStart);
        b.getNodes().add(bSub);
        b.getNodes().add(bEnd);
        b.getEdges().add(new WorkflowDefinition.Edge("b-start", "b-sub"));
        b.getEdges().add(new WorkflowDefinition.Edge("b-sub", "b-end"));

        AigcWorkflow entityA = new AigcWorkflow();
        entityA.setId("wf-a");
        entityA.setDefinitionJson(json(a));
        AigcWorkflow entityB = new AigcWorkflow();
        entityB.setId("wf-b");
        entityB.setDefinitionJson(json(b));
        AigcWorkflowService workflowService = mock(AigcWorkflowService.class);
        when(workflowService.getById("wf-a")).thenReturn(entityA);
        when(workflowService.getById("wf-b")).thenReturn(entityB);

        WorkflowValidationService service = new WorkflowValidationService(workflowService);
        ValidationResult result = service.validate(a);

        assertThat(result.errors()).anySatisfy(i -> assertThat(i.message()).contains("循环"));
    }

    @Test
    void publishFreezesSnapshotAndDraftEditDoesNotLeak() throws Exception {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("wf-p");
        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");
        NodeDefinition end = new NodeDefinition(NodeType.END);
        end.setId("end");
        end.addInput(new ParamDef("content", ParamType.STRING).setDefaultValue("v1"));
        def.getNodes().add(start);
        def.getNodes().add(end);
        def.getEdges().add(new WorkflowDefinition.Edge("start", "end"));

        AigcWorkflow wf = new AigcWorkflow();
        wf.setId("wf-p");
        wf.setName("快照测试");
        wf.setStatus("DRAFT");
        wf.setVersion(1);
        wf.setDefinitionJson(json(def));

        WorkflowPublishService publishService = new WorkflowPublishService(
                new WorkflowValidationService(mock(AigcWorkflowService.class)));
        publishService.publish(wf, "首次发布");

        String frozen = wf.getPublishedDefinitionJson();
        assertThat(frozen).contains("v1");
        assertThat(wf.getStatus()).isEqualTo("PUBLISHED");
        assertThat(wf.getVersion()).isEqualTo(2);
        assertThat(wf.getVersionNote()).isEqualTo("首次发布");

        // 保存草稿：改 definition_json 不影响快照
        wf.setDefinitionJson(wf.getDefinitionJson().replace("v1", "v2-draft"));
        assertThat(wf.getPublishedDefinitionJson()).isEqualTo(frozen);
    }
}
