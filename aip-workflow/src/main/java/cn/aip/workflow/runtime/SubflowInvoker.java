package cn.aip.workflow.runtime;

import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.ExecutionContext;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 子流程调用器 — @Lazy 委托运行时，打破 执行器→运行时→编译器→执行器 的装配环。
 */
@Component
@RequiredArgsConstructor
public class SubflowInvoker implements cn.aip.workflow.nodes.executor.SubflowRunner {

    private final @Lazy WorkflowRuntimeService runtimeService;

    @Override
    public Map<String, Object> runSubflow(String workflowId, boolean useSnapshot,
            Map<String, Object> inputs, ExecutionContext ctx) {
        return runtimeService.runSubflow(workflowId, useSnapshot, inputs, ctx);
    }

    @Override
    public Map<String, Object> runInline(WorkflowDefinition body, Map<String, Object> inputs,
            ExecutionContext ctx) {
        return runtimeService.runInline(body, inputs, ctx);
    }
}
