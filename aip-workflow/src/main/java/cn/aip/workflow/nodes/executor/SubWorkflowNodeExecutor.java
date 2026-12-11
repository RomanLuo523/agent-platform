package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import lombok.Setter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Map;

/**
 * 子流程执行器 — 按 workflowId 运行另一个已发布流程，状态透传。
 */
@Component
public class SubWorkflowNodeExecutor implements NodeExecutor {

    @Setter
    private SubflowRunner subflowRunner;

    /** Spring 装配经 @Lazy 代理注入，打破 装配环。 */
    @org.springframework.beans.factory.annotation.Autowired
    public void setSubflowRunner(@org.springframework.context.annotation.Lazy
            @org.springframework.beans.factory.annotation.Qualifier("subflowInvoker") SubflowRunner subflowRunner) {
        this.subflowRunner = subflowRunner;
    }

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        if (subflowRunner == null) {
            throw new IllegalStateException("子流程执行器未绑定子流程运行器");
        }
        String workflowId = String.valueOf(inputs.get("workflowId"));
        // 其余入参（映射后的业务参数）透传给子流程 START
        Map<String, Object> passThrough = new java.util.HashMap<>(inputs);
        passThrough.remove("workflowId");
        Map<String, Object> outputs = subflowRunner.runSubflow(workflowId, false, passThrough, ctx);
        return Map.of("output", outputs);
    }

    @Override
    public NodeType type() {
        return NodeType.SUB_WORKFLOW;
    }
}
