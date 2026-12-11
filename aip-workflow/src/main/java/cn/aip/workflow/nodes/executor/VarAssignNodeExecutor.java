package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;

import java.util.Map;
import java.util.Set;

/**
 * 变量赋值执行器 — 写流程变量（var.&lt;name&gt;）。
 *
 * <p>系统变量（sys.*）只读，赋值直接拒绝。
 */
@org.springframework.stereotype.Component
public class VarAssignNodeExecutor implements NodeExecutor {

    /** 只读系统变量名。 */
    public static final Set<String> SYSTEM_VARS = Set.of("userId", "conversationId", "runId");

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String name = String.valueOf(inputs.get("variableName"));
        if (SYSTEM_VARS.contains(name)) {
            throw new IllegalArgumentException("不允许对系统变量赋值: " + name);
        }
        Object value = inputs.get("value");
        // 字符串值支持 {{}} 引用（对齐其他执行器）
        if (value instanceof String s) {
            value = cn.aip.workflow.runtime.TemplateRenderer.render(s, ctx.getTemplateContext());
        }
        ctx.setVar(name, value);
        return Map.of("value", value == null ? "" : value);
    }

    @Override
    public NodeType type() {
        return NodeType.VAR_ASSIGN;
    }
}
