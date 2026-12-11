package cn.aip.workflow;

import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import cn.aip.workflow.nodes.executor.EndNodeExecutor;
import cn.aip.workflow.nodes.executor.StartNodeExecutor;
import cn.aip.workflow.nodes.executor.SwitchNodeExecutor;
import cn.aip.workflow.nodes.executor.VarAssignNodeExecutor;
import cn.aip.workflow.runtime.NodeExecutorRegistry;
import cn.aip.workflow.runtime.WorkflowGraphCompiler;
import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.OverAllState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 分支与条件边自检：选择器表达式求值 → 分支路由。
 */
class WorkflowBranchTest {

    private final WorkflowGraphCompiler compiler = new WorkflowGraphCompiler(new NodeExecutorRegistry(
            List.of(new StartNodeExecutor(), new SwitchNodeExecutor(),
                    new VarAssignNodeExecutor(), new EndNodeExecutor())));

    private WorkflowDefinition branchDefinition() {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("wf-branch");

        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");
        start.addOutput(new ParamDef("x", ParamType.INTEGER));

        NodeDefinition sw = new NodeDefinition(NodeType.SWITCH);
        sw.setId("sw");
        sw.addInput(new ParamDef("conditions", ParamType.ARRAY)
                .setDefaultValue(List.of("{{node.start.x}} > 10")));

        NodeDefinition branchA = new NodeDefinition(NodeType.VAR_ASSIGN);
        branchA.setId("a");
        branchA.addInput(new ParamDef("variableName", ParamType.STRING).setDefaultValue("hit"));
        branchA.addInput(new ParamDef("value", ParamType.OBJECT).setDefaultValue("A"));

        NodeDefinition branchB = new NodeDefinition(NodeType.VAR_ASSIGN);
        branchB.setId("b");
        branchB.addInput(new ParamDef("variableName", ParamType.STRING).setDefaultValue("hit"));
        branchB.addInput(new ParamDef("value", ParamType.OBJECT).setDefaultValue("B"));

        NodeDefinition end = new NodeDefinition(NodeType.END);
        end.setId("end");
        end.addInput(new ParamDef("content", ParamType.STRING).setDefaultValue("{{var.hit}}"));

        def.getNodes().add(start);
        def.getNodes().add(sw);
        def.getNodes().add(branchA);
        def.getNodes().add(branchB);
        def.getNodes().add(end);
        def.getEdges().add(new WorkflowDefinition.Edge("start", "sw"));
        def.getEdges().add(new WorkflowDefinition.Edge("sw", "a").setSourcePort("branch_0"));
        def.getEdges().add(new WorkflowDefinition.Edge("sw", "b").setSourcePort("else"));
        def.getEdges().add(new WorkflowDefinition.Edge("a", "end"));
        def.getEdges().add(new WorkflowDefinition.Edge("b", "end"));
        return def;
    }

    @Test
    void branchMatchesCondition() throws Exception {
        CompiledGraph graph = compiler.compile(branchDefinition());
        Optional<OverAllState> result = graph.invoke(cn.aip.workflow.runtime.WorkflowGraphCompiler.withCtx(compiler.seedInputs(branchDefinition(), Map.of("x", 20)), new cn.aip.workflow.nodes.ExecutionContext()));
        assertThat(result).isPresent();
        assertThat(result.get().value("node.end.output").orElse(null)).isEqualTo("A");
    }

    @Test
    void elseBranchWhenNoMatch() throws Exception {
        CompiledGraph graph = compiler.compile(branchDefinition());
        Optional<OverAllState> result = graph.invoke(cn.aip.workflow.runtime.WorkflowGraphCompiler.withCtx(compiler.seedInputs(branchDefinition(), Map.of("x", 1)), new cn.aip.workflow.nodes.ExecutionContext()));
        assertThat(result).isPresent();
        assertThat(result.get().value("node.end.output").orElse(null)).isEqualTo("B");
    }

    @Test
    void conditionOperatorContains() throws Exception {
        WorkflowDefinition def = branchDefinition();
        def.getNodes().get(1).getInputParams().get(0)
                .setDefaultValue(List.of("{{node.start.x}} 包含 key"));

        CompiledGraph graph = compiler.compile(def);
        Optional<OverAllState> result = graph.invoke(
                cn.aip.workflow.runtime.WorkflowGraphCompiler.withCtx(
                        compiler.seedInputs(def, Map.of("x", "monkey")),
                        new cn.aip.workflow.nodes.ExecutionContext()));
        assertThat(result).isPresent();
        assertThat(result.get().value("node.end.output").orElse(null)).isEqualTo("A");
    }
}
