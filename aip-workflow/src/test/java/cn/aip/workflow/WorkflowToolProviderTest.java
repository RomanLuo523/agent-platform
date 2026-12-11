package cn.aip.workflow;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import cn.aip.workflow.nodes.executor.EndNodeExecutor;
import cn.aip.workflow.nodes.executor.StartNodeExecutor;
import cn.aip.workflow.nodes.executor.VarAssignNodeExecutor;
import cn.aip.workflow.runtime.NodeExecutorRegistry;
import cn.aip.workflow.runtime.WorkflowGraphCompiler;
import cn.aip.workflow.runtime.WorkflowRuntimeService;
import cn.aip.workflow.runtime.WorkflowToolProviderImpl;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 工作流工具化自检：工具名/描述/schema 生成与调用返回 END 输出。
 */
class WorkflowToolProviderTest {

    private AigcWorkflow toolWorkflow() throws Exception {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("wf-tool");
        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");
        start.addOutput(new ParamDef("input", ParamType.STRING));
        NodeDefinition assign = new NodeDefinition(NodeType.VAR_ASSIGN);
        assign.setId("assign");
        assign.addInput(new ParamDef("variableName", ParamType.STRING).setDefaultValue("greeting"));
        assign.addInput(new ParamDef("value", ParamType.OBJECT).setUpstreamRef("start.input"));
        NodeDefinition end = new NodeDefinition(NodeType.END);
        end.setId("end");
        end.addInput(new ParamDef("content", ParamType.STRING).setDefaultValue("你好，{{var.greeting}}"));
        end.addInput(new ParamDef("echo", ParamType.STRING).setUpstreamRef("start.input"));
        def.getNodes().add(start);
        def.getNodes().add(assign);
        def.getNodes().add(end);
        def.getEdges().add(new WorkflowDefinition.Edge("start", "assign"));
        def.getEdges().add(new WorkflowDefinition.Edge("assign", "end"));

        String json = WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(def);
        AigcWorkflow wf = new AigcWorkflow();
        wf.setId("wf-tool");
        wf.setName("问候生成");
        wf.setDescription("根据输入生成问候语");
        wf.setStatus("PUBLISHED");
        wf.setDefinitionJson(json);
        wf.setPublishedDefinitionJson(json);
        return wf;
    }

    @Test
    void toolDefinitionCarriesNameDescriptionAndSchema() throws Exception {
        WorkflowRuntimeService runtime = new WorkflowRuntimeService(
                new WorkflowGraphCompiler(new NodeExecutorRegistry(List.of(
                        new StartNodeExecutor(), new VarAssignNodeExecutor(), new EndNodeExecutor()))),
                mock(AigcWorkflowService.class), null, 100);
        WorkflowToolProviderImpl provider = new WorkflowToolProviderImpl(runtime);

        List<ToolCallback> tools = provider.buildToolCallbacks(List.of(toolWorkflow()));

        assertThat(tools).hasSize(1);
        ToolCallback tool = tools.get(0);
        assertThat(tool.getToolDefinition().name()).startsWith("workflow_");
        assertThat(tool.getToolDefinition().description()).contains("问候生成").contains("input");
        assertThat(tool.getToolDefinition().inputSchema()).contains("input");
    }

    @Test
    void toolCallReturnsEndOutputs() throws Exception {
        AigcWorkflowService workflowService = mock(AigcWorkflowService.class);
        AigcWorkflow wf = toolWorkflow();
        when(workflowService.getById("wf-tool")).thenReturn(wf);
        WorkflowRuntimeService runtime = new WorkflowRuntimeService(
                new WorkflowGraphCompiler(new NodeExecutorRegistry(List.of(
                        new StartNodeExecutor(), new VarAssignNodeExecutor(), new EndNodeExecutor()))),
                workflowService, null, 100);
        WorkflowToolProviderImpl provider = new WorkflowToolProviderImpl(runtime);

        ToolCallback tool = provider.buildToolCallbacks(List.of(wf)).get(0);
        String result = tool.call("{\"input\":\"世界\"}");

        assertThat(result).contains("你好，世界");
    }
}
