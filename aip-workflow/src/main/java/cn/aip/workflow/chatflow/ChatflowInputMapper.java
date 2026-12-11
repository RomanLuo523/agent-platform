package cn.aip.workflow.chatflow;

import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 对话流入参映射：把 Agent 对话请求转成对话流开始节点声明的输入变量。
 *
 * <p>背景：{@code WorkflowGraphCompiler.seedInputs} 按开始节点「声明的输出变量名」取值
 * （{@code inputs.get(param.getName())}），而对话流画布的开始节点变量名由用户定义
 * （Coze 默认 {@code USER_INPUT}、工作流默认画布为 {@code input}，还可加自定义变量）。
 * 执行器若写死键名，用户输入在对话流里就是 null。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/10
 */
public final class ChatflowInputMapper {

    /** Coze 对话流开始节点的默认用户输入变量名。 */
    public static final String USER_INPUT = "USER_INPUT";

    private ChatflowInputMapper() {
    }

    /**
     * 构造对话流输入：用户输入填充开始节点声明的输入变量；{@code extra} 提供系统变量
     * （如 CONVERSATION_NAME），<b>同键时以显式传入的值为准</b>——用户输入只补未给出的变量。
     *
     * @param startNode  对话流开始节点（可为 null）
     * @param userMessage 用户本轮输入
     * @param extra       系统变量（可为 null）
     */
    public static Map<String, Object> buildInputs(NodeDefinition startNode, String userMessage,
                                                  Map<String, Object> extra) {
        Map<String, Object> inputs = new LinkedHashMap<>();
        if (startNode != null && startNode.getOutputParams() != null) {
            for (ParamDef param : startNode.getOutputParams()) {
                inputs.put(param.getName(), userMessage);
            }
        }
        if (extra != null) {
            inputs.putAll(extra);
        }
        return inputs;
    }

    /** 从画布定义中找出开始节点（Coze 画布里类型为 "1" 的节点）；找不到返回 null。 */
    public static NodeDefinition findStartNode(Map<String, Object> canvas) {
        Map<?, ?> node = findCanvasNode(canvas, COZE_TYPE_START);
        return node == null ? null : toStartNode(node);
    }

    /**
     * 从画布定义中找出结束节点 ID（Coze 画布里类型为 "2" 的节点）；找不到返回 null。
     *
     * @param canvas 画布 JSON（{nodes, edges}）
     */
    public static String findEndNodeId(Map<String, Object> canvas) {
        Map<?, ?> node = findCanvasNode(canvas, COZE_TYPE_END);
        Object id = node == null ? null : node.get("id");
        return id == null ? null : String.valueOf(id);
    }

    /**
     * 提取对话流的回复：优先运行时给出的顶层 {@code output}，否则取<b>结束节点</b>的输出。
     *
     * <p>只取结束节点——对话流以结束节点作为智能体的回复（Coze 语义）。不能把所有
     * {@code node.*} 拼接：那会把用户输入和中间节点的半成品一起当成回复发给用户。</p>
     *
     * @param state     工作流执行后的状态
     * @param endNodeId 结束节点 ID（null 时仅尝试顶层 output）
     */
    public static String extractReply(Map<String, Object> state, String endNodeId) {
        if (state == null || state.isEmpty()) {
            return "";
        }
        Object top = state.get("output");
        if (top != null && !String.valueOf(top).isBlank()) {
            return String.valueOf(top);
        }
        if (endNodeId == null) {
            return "";
        }
        String prefix = "node." + endNodeId + ".";
        Object reply = state.get(prefix + "output");
        if (reply == null) {
            // 结束节点按「返回变量」模式声明了多个输出时，取其第一个有值的输出
            for (Map.Entry<String, Object> entry : state.entrySet()) {
                if (entry.getKey().startsWith(prefix) && entry.getValue() != null) {
                    reply = entry.getValue();
                    break;
                }
            }
        }
        return reply == null ? "" : String.valueOf(reply);
    }

    private static final String COZE_TYPE_START = "1";
    private static final String COZE_TYPE_END = "2";

    /** 按 Coze 节点类型（数字 ID 字符串）在画布顶层节点中查找；找不到返回 null。 */
    private static Map<?, ?> findCanvasNode(Map<String, Object> canvas, String cozeType) {
        if (canvas == null) {
            return null;
        }
        Object nodes = canvas.get("nodes");
        if (!(nodes instanceof Iterable<?> iterable)) {
            return null;
        }
        for (Object item : iterable) {
            if (item instanceof Map<?, ?> node && cozeType.equals(String.valueOf(node.get("type")))) {
                return node;
            }
        }
        return null;
    }

    /** 把 Coze 画布开始节点的 outputs 声明转成内部 NodeDefinition（仅取变量名）。 */
    private static NodeDefinition toStartNode(Map<?, ?> node) {
        NodeDefinition start = new NodeDefinition(NodeType.START);
        Object id = node.get("id");
        start.setId(id == null ? "start" : String.valueOf(id));
        Object data = node.get("data");
        if (data instanceof Map<?, ?> dataMap) {
            Object outputs = dataMap.get("outputs");
            if (outputs instanceof Iterable<?> list) {
                for (Object output : list) {
                    if (output instanceof Map<?, ?> outputMap && outputMap.get("name") != null) {
                        start.addOutput(new ParamDef(String.valueOf(outputMap.get("name")),
                                cn.aip.workflow.nodes.ParamDef.ParamType.STRING));
                    }
                }
            }
        }
        return start;
    }
}
