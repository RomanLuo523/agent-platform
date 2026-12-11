package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 循环/批处理执行器的公共逻辑：循环项归一化、内嵌块定义转换。
 */
final class LoopBatchSupport {

    private LoopBatchSupport() {
    }

    /** 数组原样；数字按次数展开（1~max）；其他按空数组。 */
    static List<?> resolveItems(Object itemsObj, int max) {
        if (itemsObj instanceof List<?> list) {
            return list;
        }
        if (itemsObj instanceof Number n) {
            int count = Math.max(1, Math.min(n.intValue(), max));
            List<Object> counted = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                counted.add(i);
            }
            return counted;
        }
        return List.of();
    }

    /**
     * 节点内嵌块 → 可编译的子定义。
     *
     * <p>注入虚拟 START（输出 item/index，供块内 {{input.item}} 引用）与虚拟 END；
     * 块内无入边节点自动连 START、无出边节点自动连 END。</p>
     */
    static WorkflowDefinition toDefinition(NodeDefinition node) {
        String startId = node.getId() + "-block-start";
        String endId = node.getId() + "-block-end";

        WorkflowDefinition body = new WorkflowDefinition();
        body.setId(node.getId() + "-body");
        body.setName(node.getName() == null ? node.getType().name() : node.getName());

        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId(startId);
        start.addOutput(new ParamDef("item", ParamType.OBJECT));
        start.addOutput(new ParamDef("index", ParamType.INTEGER));

        NodeDefinition end = new NodeDefinition(NodeType.END);
        end.setId(endId);
        end.addInput(new ParamDef("content", ParamType.STRING).setDefaultValue(""));

        List<NodeDefinition> nodes = new ArrayList<>();
        nodes.add(start);
        nodes.addAll(node.getBlocks());
        nodes.add(end);

        List<WorkflowDefinition.Edge> edges = new ArrayList<>(node.getBlockEdges());
        Set<String> hasIn = new HashSet<>();
        Set<String> hasOut = new HashSet<>();
        for (WorkflowDefinition.Edge edge : edges) {
            hasIn.add(edge.getTo());
            hasOut.add(edge.getFrom());
        }
        for (NodeDefinition block : node.getBlocks()) {
            if (!hasIn.contains(block.getId())) {
                edges.add(new WorkflowDefinition.Edge(startId, block.getId()));
            }
            if (!hasOut.contains(block.getId())) {
                edges.add(new WorkflowDefinition.Edge(block.getId(), endId));
            }
        }

        body.setNodes(nodes);
        body.setEdges(edges);
        return body;
    }

    static Map<String, Object> failedRow(int index, String message) {
        return Map.of("index", index, "isSuccess", false,
                "errorBody", message == null ? "执行失败" : message);
    }
}
