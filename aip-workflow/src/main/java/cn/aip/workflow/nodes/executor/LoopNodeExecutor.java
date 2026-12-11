package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import lombok.Setter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 循环节点执行器（对齐 Coze 循环节点）：对数组逐项/按指定次数，串行执行循环体。
 *
 * <p>循环体优先取节点内嵌块（画布 blocks + blockEdges）；未配置内嵌块时回退为
 * 引用子工作流（workflowId）。每轮以 item/index 作为块 START 输入，
 * 块内节点可引用外层变量。</p>
 */
@Component
public class LoopNodeExecutor implements NodeExecutor {

    public static final int MAX_LOOP_COUNT = 1000;
    public static final int DEFAULT_LOOP_COUNT = 10;

    @Setter
    private SubflowRunner subflowRunner;

    /** Spring 装配经 @Lazy 代理注入，打破 执行器→运行时→编译器→执行器 装配环。 */
    @org.springframework.beans.factory.annotation.Autowired
    public void setSubflowRunner(@org.springframework.context.annotation.Lazy
            @org.springframework.beans.factory.annotation.Qualifier("subflowInvoker") SubflowRunner subflowRunner) {
        this.subflowRunner = subflowRunner;
    }

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        if (subflowRunner == null) {
            throw new IllegalStateException("循环执行器未绑定子流程运行器");
        }
        List<?> items = LoopBatchSupport.resolveItems(inputs.get("items"), MAX_LOOP_COUNT);
        boolean inline = node.getBlocks() != null && !node.getBlocks().isEmpty();
        String workflowId = inputs.get("workflowId") == null ? null : String.valueOf(inputs.get("workflowId"));
        if (!inline && (workflowId == null || workflowId.isBlank())) {
            throw new IllegalStateException("循环节点未配置循环体（画布内未添加节点，也未选择循环体工作流）");
        }
        WorkflowDefinition body = inline ? LoopBatchSupport.toDefinition(node) : null;

        List<Map<String, Object>> results = new ArrayList<>();
        int index = 0;
        for (Object item : items) {
            Map<String, Object> args = new HashMap<>();
            args.put("item", item);
            args.put("index", index);
            Map<String, Object> outputs;
            try {
                outputs = inline
                        ? subflowRunner.runInline(body, args, ctx)
                        : subflowRunner.runSubflow(workflowId, false, args, ctx);
            } catch (LoopControlException.Break ex) {
                // 终止循环（Coze「终止循环」节点）：已完成的轮次保留
                break;
            } catch (LoopControlException.Continue ex) {
                // 继续循环（Coze「继续循环」节点）：跳过本轮
                index++;
                continue;
            }
            Map<String, Object> row = new HashMap<>(outputs);
            row.put("index", index);
            results.add(row);
            index++;
        }
        return Map.of("results", results);
    }

    @Override
    public NodeType type() {
        return NodeType.LOOP;
    }
}
