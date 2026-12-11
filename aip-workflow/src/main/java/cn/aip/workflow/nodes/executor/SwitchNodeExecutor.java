package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.runtime.TemplateRenderer;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 选择器执行器 — 按分支优先级顺序匹配条件，输出 branchId（branch_0..branch_n，否则 else）。
 *
 * <p>条件表达式形如 {@code {{node.start.x}} > 10}，多条件经编译期展开为单条件列表
 * （且/或在 conditions 元素内以 {@code &&}/{@code ||} 连接）。
 */
@org.springframework.stereotype.Component
public class SwitchNodeExecutor implements NodeExecutor {

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        Object conditionsObj = inputs.get("conditions");
        List<String> conditions = conditionsObj instanceof List<?> list
                ? list.stream().map(String::valueOf).toList() : List.of();

        Map<String, Object> outputs = new HashMap<>();
        for (int i = 0; i < conditions.size(); i++) {
            if (evaluate(conditions.get(i), ctx)) {
                outputs.put("branchId", "branch_" + i);
                return outputs;
            }
        }
        outputs.put("branchId", "else");
        return outputs;
    }

    /**
     * 求值单条条件（支持 && / || 连接多个比较）。
     * 比较形如 {@code <左值> <运算符> <右值>}，运算符：== != > >= < <= 包含 不包含。
     */
    public boolean evaluate(String condition, ExecutionContext ctx) {
        if (condition == null || condition.isBlank()) {
            return false;
        }
        // 先渲染 {{}} 引用
        String rendered = TemplateRenderer.render(condition, ctx.getTemplateContext());
        for (String connector : new String[]{"||", "&&"}) {
            if (rendered.contains(connector)) {
                String[] parts = rendered.split(java.util.regex.Pattern.quote(connector));
                boolean any = connector.equals("||");
                for (String part : parts) {
                    boolean result = evaluateSimple(part.trim(), ctx);
                    if (connector.equals("||")) {
                        any = any || result;
                    } else {
                        any = any && result;
                    }
                }
                return any;
            }
        }
        return evaluateSimple(rendered.trim(), ctx);
    }

    private boolean evaluateSimple(String expr, ExecutionContext ctx) {
        String[] operators = {"==", "!=", ">=", "<=", "包含", "不包含", ">", "<"};
        for (String op : operators) {
            int idx = expr.indexOf(op);
            if (idx <= 0) {
                continue;
            }
            String left = expr.substring(0, idx).trim().strip();
            String right = expr.substring(idx + op.length()).trim().strip();
            return compare(left, op, right);
        }
        // 无运算符：非空即真
        return !expr.isBlank() && !"false".equalsIgnoreCase(expr);
    }

    private boolean compare(String left, String op, String right) {
        // 去引号
        left = left.replaceAll("^['\"]|['\"]$", "");
        right = right.replaceAll("^['\"]|['\"]$", "");
        BigDecimal ln = toNumber(left);
        BigDecimal rn = toNumber(right);
        int cmp = 0;
        boolean numeric = ln != null && rn != null;
        if (numeric) {
            cmp = ln.compareTo(rn);
        } else {
            cmp = left.compareTo(right);
        }
        boolean contains = left.contains(right);
        return switch (op) {
            case "==" -> numeric ? cmp == 0 : left.equals(right);
            case "!=" -> numeric ? cmp != 0 : !left.equals(right);
            case ">" -> cmp > 0;
            case ">=" -> cmp >= 0;
            case "<" -> cmp < 0;
            case "<=" -> cmp <= 0;
            case "包含" -> contains;
            case "不包含" -> !contains;
            default -> false;
        };
    }

    private BigDecimal toNumber(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Override
    public NodeType type() {
        return NodeType.SWITCH;
    }
}
