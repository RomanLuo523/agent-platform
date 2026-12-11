package cn.aip.workflow;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.ErrorPolicy;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import cn.aip.workflow.nodes.executor.EndNodeExecutor;
import cn.aip.workflow.nodes.executor.StartNodeExecutor;
import cn.aip.workflow.nodes.executor.VarAssignNodeExecutor;
import cn.aip.workflow.runtime.NodeExecutorRegistry;
import cn.aip.workflow.runtime.WorkflowGraphCompiler;
import cn.aip.workflow.runtime.WorkflowRuntimeService;
import com.alibaba.cloud.ai.graph.OverAllState;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 运行时服务自检：异常策略、reactor 线程安全、执行配额。
 */
class WorkflowRuntimeServiceTest {

    /** 测试用执行器：直接抛错，冒充 VAR_ASSIGN。 */
    static class FailingExecutor implements NodeExecutor {

        @Override
        public NodeType type() {
            return NodeType.VAR_ASSIGN;
        }

        @Override
        public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs,
                cn.aip.workflow.nodes.ExecutionContext ctx) {
            throw new IllegalStateException("boom");
        }
    }

    private WorkflowDefinition linearDefinition(ErrorPolicy failPolicy) {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("wf-fail");

        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");

        NodeDefinition fail = new NodeDefinition(NodeType.VAR_ASSIGN);
        fail.setId("fail");
        fail.addInput(new ParamDef("variableName", ParamType.STRING).setDefaultValue("x"));
        fail.addInput(new ParamDef("value", ParamType.OBJECT).setDefaultValue("1"));
        fail.setErrorPolicy(failPolicy);

        NodeDefinition end = new NodeDefinition(NodeType.END);
        end.setId("end");
        end.addInput(new ParamDef("content", ParamType.STRING).setDefaultValue("done"));

        def.getNodes().add(start);
        def.getNodes().add(fail);
        def.getNodes().add(end);
        def.getEdges().add(new WorkflowDefinition.Edge("start", "fail"));
        def.getEdges().add(new WorkflowDefinition.Edge("fail", "end"));
        return def;
    }

    private AigcWorkflow workflowOf(WorkflowDefinition def) {
        AigcWorkflow wf = new AigcWorkflow();
        wf.setId(def.getId());
        wf.setName("测试流程");
        try {
            wf.setDefinitionJson(WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(def));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return wf;
    }

    private WorkflowRuntimeService runtime(NodeExecutorRegistry registry, int maxNodeExecutions) {
        return new WorkflowRuntimeService(
                new WorkflowGraphCompiler(registry), null, null, maxNodeExecutions);
    }

    @Test
    void returnPresetContinuesFlow() {
        ErrorPolicy policy = ErrorPolicy.defaults()
                .setFailureMode(ErrorPolicy.FailureMode.RETURN_PRESET)
                .setPresetOutput(new java.util.HashMap<>(Map.of("value", "默认")));
        AigcWorkflow wf = workflowOf(linearDefinition(policy));

        OverAllState state = runtime(new NodeExecutorRegistry(List.of(
                new StartNodeExecutor(), new FailingExecutor(), new EndNodeExecutor())), 100)
                .invoke(wf, Map.of(), "t1", false);

        assertThat(state.value("node.fail.value").orElse(null)).isEqualTo("默认");
        assertThat(state.value("node.fail.isSuccess").orElse(null)).isEqualTo(false);
        assertThat(String.valueOf(state.value("node.fail.errorBody").orElse(""))).contains("boom");
        assertThat(state.value("node.end.output").orElse(null)).isEqualTo("done");
    }

    @Test
    void invokeIsSafeOnReactorThread() {
        ErrorPolicy policy = ErrorPolicy.defaults()
                .setFailureMode(ErrorPolicy.FailureMode.RETURN_PRESET)
                .setPresetOutput(new java.util.HashMap<>(Map.of("value", "默认")));
        AigcWorkflow wf = workflowOf(linearDefinition(policy));
        WorkflowRuntimeService service = runtime(new NodeExecutorRegistry(List.of(
                new StartNodeExecutor(), new FailingExecutor(), new EndNodeExecutor())), 100);

        // reactor 线程上直接 invoke：内部必须切到 boundedElastic，不得抛 block() 不支持异常
        OverAllState state = Mono.fromCallable(() -> service.invoke(wf, Map.of(), "t2", false))
                .subscribeOn(Schedulers.parallel())
                .block();

        assertThat(state).isNotNull();
        assertThat(state.value("node.end.output").orElse(null)).isEqualTo("done");
    }

    @Test
    void nodeExecutionQuotaExceeded() {
        AigcWorkflow wf = workflowOf(linearDefinition(ErrorPolicy.defaults()));
        WorkflowRuntimeService service = runtime(new NodeExecutorRegistry(List.of(
                new StartNodeExecutor(), new VarAssignNodeExecutor(), new EndNodeExecutor())), 2);

        assertThatThrownBy(() -> service.invoke(wf, Map.of(), "t3", false))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("配额");
    }
}
