package cn.aip.workflow;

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
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.OverAllState;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 图编译器自检：线性流程 编译→执行→状态键布局。
 */
class WorkflowGraphCompilerTest {

    private final WorkflowGraphCompiler compiler = new WorkflowGraphCompiler(
            new NodeExecutorRegistry(java.util.List.of(
                    new StartNodeExecutor(), new VarAssignNodeExecutor(), new EndNodeExecutor())));

    @Test
    void compileAndInvokeLinearWorkflow() throws Exception {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("wf-1");
        def.setName("线性流程");

        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");
        start.addOutput(new ParamDef("input", ParamType.STRING));

        NodeDefinition assign = new NodeDefinition(NodeType.VAR_ASSIGN);
        assign.setId("assign");
        assign.addInput(new ParamDef("variableName", ParamType.STRING).setDefaultValue("greeting"));
        assign.addInput(new ParamDef("value", ParamType.OBJECT).setUpstreamRef("start.input"));

        NodeDefinition end = new NodeDefinition(NodeType.END);
        end.setId("end");
        end.addInput(new ParamDef("content", ParamType.STRING)
                .setDefaultValue("你好，{{var.greeting}}"));

        def.getNodes().add(start);
        def.getNodes().add(assign);
        def.getNodes().add(end);
        def.getEdges().add(new WorkflowDefinition.Edge("start", "assign"));
        def.getEdges().add(new WorkflowDefinition.Edge("assign", "end"));

        CompiledGraph graph = compiler.compile(def);
        Map<String, Object> seeded = compiler.seedInputs(def, Map.of("input", "世界"));

        Optional<OverAllState> result = graph.invoke(cn.aip.workflow.runtime.WorkflowGraphCompiler.withCtx(seeded, new cn.aip.workflow.nodes.ExecutionContext()));

        assertThat(result).isPresent();
        assertThat(result.get().value("node.end.output").orElse(null)).isEqualTo("你好，世界");
        assertThat(result.get().value("var.greeting").orElse(null)).isEqualTo("世界");
    }

    @Test
    void seedInputsBindsStartOutputsAndInputAliases() {
        WorkflowDefinition def = new WorkflowDefinition();
        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");
        start.addOutput(new ParamDef("input", ParamType.STRING));
        start.addOutput(new ParamDef("count", ParamType.INTEGER));
        def.getNodes().add(start);

        Map<String, Object> seeded = compiler.seedInputs(def, Map.of("input", "世界", "count", 3));

        assertThat(seeded).containsEntry("node.start.input", "世界")
                .containsEntry("input.input", "世界")
                .containsEntry("node.start.count", 3);
    }
}
