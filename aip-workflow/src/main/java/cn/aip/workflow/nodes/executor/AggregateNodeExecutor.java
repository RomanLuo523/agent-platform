package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 变量聚合执行器 — 分组聚合：每组按变量顺序取第一个非空值，输出 Group1/Group2…（对齐 Coze）。
 *
 * <p>分组经 inputs 里的 groups 列表声明（元素=组内 inputs 键名列表）；
 * 并行分叉场景下各分支输出已按 node.&lt;id&gt;.&lt;out&gt; 写入模板上下文，
 * 由编译器在入参求值时以 upstreamRef 带入 value_0/value_1…。
 */
@org.springframework.stereotype.Component
public class AggregateNodeExecutor implements NodeExecutor {

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        Object groupsObj = inputs.get("groups");
        List<List<String>> groups = new java.util.ArrayList<>();
        if (groupsObj instanceof List<?> raw) {
            for (Object g : raw) {
                if (g instanceof List<?> keys) {
                    groups.add(keys.stream().map(String::valueOf).toList());
                } else {
                    groups.add(List.of(String.valueOf(g)));
                }
            }
        }
        if (groups.isEmpty()) {
            // 无显式分组：把 value_0..value_n 归入同一组
            List<String> group = new java.util.ArrayList<>();
            for (int i = 0; ; i++) {
                if (!inputs.containsKey("value_" + i)) {
                    break;
                }
                group.add("value_" + i);
            }
            if (!group.isEmpty()) {
                groups.add(group);
            }
        }

        Map<String, Object> outputs = new LinkedHashMap<>();
        int index = 1;
        for (List<String> group : groups) {
            Object picked = null;
            for (String key : group) {
                Object value = inputs.get(key);
                if (value != null && !(value instanceof String s && s.isEmpty())) {
                    picked = value;
                    break;
                }
            }
            outputs.put("Group" + index, picked);
            index++;
        }
        return outputs;
    }

    @Override
    public NodeType type() {
        return NodeType.AGGREGATE;
    }
}
