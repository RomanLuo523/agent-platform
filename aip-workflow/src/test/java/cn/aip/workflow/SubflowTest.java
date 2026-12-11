package cn.aip.workflow;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import cn.aip.workflow.nodes.executor.BatchNodeExecutor;
import cn.aip.workflow.nodes.executor.EndNodeExecutor;
import cn.aip.workflow.nodes.executor.LoopNodeExecutor;
import cn.aip.workflow.nodes.executor.StartNodeExecutor;
import cn.aip.workflow.nodes.executor.VarAssignNodeExecutor;
import cn.aip.workflow.runtime.NodeExecutorRegistry;
import cn.aip.workflow.runtime.WorkflowGraphCompiler;
import cn.aip.workflow.runtime.WorkflowRuntimeService;
import com.alibaba.cloud.ai.graph.OverAllState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 子流程自检：LOOP 逐项执行子流程、执行计数跨子流程累计。
 */
class SubflowTest {

    /** 子流程：START(item) → END("item={{input.item}}")。 */
    private AigcWorkflow subWorkflow() throws Exception {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("sub-wf");
        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("sub-start");
        start.addOutput(new ParamDef("item", ParamType.OBJECT));
        NodeDefinition end = new NodeDefinition(NodeType.END);
        end.setId("sub-end");
        end.addInput(new ParamDef("content", ParamType.STRING).setDefaultValue("item={{input.item}}"));
        def.getNodes().add(start);
        def.getNodes().add(end);
        def.getEdges().add(new WorkflowDefinition.Edge("sub-start", "sub-end"));

        AigcWorkflow wf = new AigcWorkflow();
        wf.setId("sub-wf");
        wf.setName("子流程");
        wf.setDefinitionJson(WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(def));
        return wf;
    }

    /** 主流程：START(items) → LOOP(引用 sub-wf) → END。 */
    private AigcWorkflow mainWorkflow(String loopType) throws Exception {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("wf-main");
        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");
        start.addOutput(new ParamDef("items", ParamType.ARRAY));
        NodeDefinition loop = new NodeDefinition("BATCH".equals(loopType) ? NodeType.BATCH : NodeType.LOOP);
        loop.setId("loop");
        loop.addInput(new ParamDef("items", ParamType.ARRAY).setUpstreamRef("start.items"));
        loop.addInput(new ParamDef("workflowId", ParamType.STRING).setDefaultValue("sub-wf"));
        NodeDefinition end = new NodeDefinition(NodeType.END);
        end.setId("end");
        end.addInput(new ParamDef("content", ParamType.STRING).setDefaultValue("done"));
        def.getNodes().add(start);
        def.getNodes().add(loop);
        def.getNodes().add(end);
        def.getEdges().add(new WorkflowDefinition.Edge("start", "loop"));
        def.getEdges().add(new WorkflowDefinition.Edge("loop", "end"));

        AigcWorkflow wf = new AigcWorkflow();
        wf.setId("wf-main");
        wf.setName("主流程");
        wf.setDefinitionJson(WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(def));
        return wf;
    }

    private WorkflowRuntimeService buildRuntime(int maxNodeExecutions,
            LoopNodeExecutor loop, BatchNodeExecutor batch) throws Exception {
        AigcWorkflowService workflowService = mock(AigcWorkflowService.class);
        when(workflowService.getById("sub-wf")).thenReturn(subWorkflow());
        WorkflowRuntimeService runtime = new WorkflowRuntimeService(
                new WorkflowGraphCompiler(new NodeExecutorRegistry(List.of(
                        new StartNodeExecutor(), new VarAssignNodeExecutor(),
                        new EndNodeExecutor(), loop, batch))),
                workflowService, null, maxNodeExecutions);
        loop.setSubflowRunner(runtime);
        batch.setSubflowRunner(runtime);
        return runtime;
    }

    @Test
    @SuppressWarnings("unchecked")
    void loopRunsSubflowPerItem() throws Exception {
        LoopNodeExecutor loop = new LoopNodeExecutor();
        BatchNodeExecutor batch = new BatchNodeExecutor();
        WorkflowRuntimeService runtime = buildRuntime(100, loop, batch);

        OverAllState state = runtime.invoke(mainWorkflow("LOOP"),
                Map.of("items", List.of(1, 2, 3)), "t1", false);

        List<Map<String, Object>> results = (List<Map<String, Object>>) (java.util.List<Map<String, Object>>) state.value("node.loop.results").orElse(List.of());
        assertThat(results).hasSize(3);
        assertThat(results.get(0)).containsEntry("output", "item=1");
        assertThat(results.get(2)).containsEntry("output", "item=3");
    }

    @Test
    @SuppressWarnings("unchecked")
    void batchRunsAllItemsConcurrently() throws Exception {
        LoopNodeExecutor loop = new LoopNodeExecutor();
        BatchNodeExecutor batch = new BatchNodeExecutor();
        WorkflowRuntimeService runtime = buildRuntime(100, loop, batch);

        OverAllState state = runtime.invoke(mainWorkflow("BATCH"),
                Map.of("items", List.of(1, 2, 3, 4)), "t2", false);

        List<Map<String, Object>> results = (List<Map<String, Object>>) (java.util.List<Map<String, Object>>) state.value("node.loop.results").orElse(List.of());
        assertThat(results).hasSize(4);
        assertThat(results).allSatisfy(r -> assertThat(r).containsKey("output"));
    }

    @Test
    void nodeCountIncludesSubflowExecutions() throws Exception {
        LoopNodeExecutor loop = new LoopNodeExecutor();
        BatchNodeExecutor batch = new BatchNodeExecutor();
        // 主流程 3 次执行 + 子流程 (START+END)×3 = 6，共 9；上限 8 必须抛配额异常
        WorkflowRuntimeService runtime = buildRuntime(8, loop, batch);

        assertThatThrownBy(() -> runtime.invoke(mainWorkflow("LOOP"),
                Map.of("items", List.of(1, 2, 3)), "t3", false))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("配额");
    }
}
