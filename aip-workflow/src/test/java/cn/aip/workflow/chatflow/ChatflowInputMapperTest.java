package cn.aip.workflow.chatflow;

import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 对话流入参映射自检。
 *
 * <p>回归背景：seedInputs 按开始节点「声明的输出变量名」取值；对话流画布的开始节点
 * 变量名由用户定义（USER_INPUT / input / 自定义），若执行器写死键名则用户输入丢失。</p>
 */
class ChatflowInputMapperTest {

    private static NodeDefinition start(String... outputNames) {
        NodeDefinition start = new NodeDefinition(NodeType.START);
        start.setId("start");
        for (String name : outputNames) {
            start.addOutput(new ParamDef(name, ParamType.STRING));
        }
        return start;
    }

    @Test
    void mapsUserMessageToWhicheverInputVariableTheStartNodeDeclares() {
        // Coze 对话流默认变量名
        assertThat(ChatflowInputMapper.buildInputs(start("USER_INPUT"), "退款怎么办", null))
                .containsEntry("USER_INPUT", "退款怎么办");
        // 工作流默认画布的变量名
        assertThat(ChatflowInputMapper.buildInputs(start("input"), "退款怎么办", null))
                .containsEntry("input", "退款怎么办");
    }

    @Test
    void aliasesTheSameMessageToEveryDeclaredInputVariable() {
        // 开始节点同时声明多个输入变量时（历史/自定义），用户输入应每个都拿得到
        Map<String, Object> inputs = ChatflowInputMapper.buildInputs(
                start("USER_INPUT", "query", "user_input"), "你好", null);
        assertThat(inputs).containsEntry("USER_INPUT", "你好")
                .containsEntry("query", "你好")
                .containsEntry("user_input", "你好");
    }

    @Test
    void explicitSystemVariableIsNotOverwrittenByUserMessage() {
        // Coze 语义：CONVERSATION_NAME 是系统变量（对话流绑定的会话名），不是用户输入。
        // 调用方显式传入的值优先，用户输入只填充未显式给出的变量。
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("CONVERSATION_NAME", "售后会话");
        Map<String, Object> inputs = ChatflowInputMapper.buildInputs(
                start("USER_INPUT", "CONVERSATION_NAME"), "在吗", extra);
        assertThat(inputs).containsEntry("USER_INPUT", "在吗")
                .containsEntry("CONVERSATION_NAME", "售后会话");
    }

    @Test
    void userMessageFillsEveryVariableNotExplicitlyProvided() {
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("CONVERSATION_NAME", "售后会话");
        Map<String, Object> inputs = ChatflowInputMapper.buildInputs(
                start("USER_INPUT", "query"), "真正的问题", extra);
        assertThat(inputs).containsEntry("USER_INPUT", "真正的问题")
                .containsEntry("query", "真正的问题");
    }

    @Test
    void returnsEmptyMapWhenStartNodeDeclaresNoInput() {
        assertThat(ChatflowInputMapper.buildInputs(start(), "你好", null)).isEmpty();
    }

    @Test
    void nullStartNodeYieldsEmptyRatherThanThrowing() {
        assertThat(ChatflowInputMapper.buildInputs(null, "你好", null)).isEmpty();
    }

    // ---- findStartNode：从 Coze 画布 JSON 定位开始节点并读出变量名 ----

    private static Map<String, Object> canvasNode(String id, String type, String... outputNames) {
        java.util.List<Map<String, Object>> outputs = new java.util.ArrayList<>();
        for (String name : outputNames) {
            outputs.add(Map.of("name", name, "type", "string"));
        }
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("id", id);
        node.put("type", type);
        node.put("data", Map.of("outputs", outputs));
        return node;
    }

    @Test
    void findsStartNodeAndReadsDeclaredInputNamesFromRealCanvasShape() {
        // 对应库中真实对话流画布：type "1"=开始，"2"=结束，"3"=大模型
        Map<String, Object> canvas = Map.of("nodes", java.util.List.of(
                canvasNode("100001", "1", "input"),
                canvasNode("145302", "3"),
                canvasNode("100002", "2")));

        NodeDefinition start = ChatflowInputMapper.findStartNode(canvas);

        assertThat(start).isNotNull();
        assertThat(start.getType()).isEqualTo(NodeType.START);
        // 关键回归：变量名必须来自画布声明，而不是写死
        assertThat(ChatflowInputMapper.buildInputs(start, "帮我退款", null))
                .containsOnlyKeys("input")
                .containsEntry("input", "帮我退款");
    }

    @Test
    void findsStartNodeWithCozeDefaultUserInputVariable() {
        Map<String, Object> canvas = Map.of("nodes", java.util.List.of(
                canvasNode("start", "1", "USER_INPUT", "CONVERSATION_NAME")));

        NodeDefinition start = ChatflowInputMapper.findStartNode(canvas);

        assertThat(ChatflowInputMapper.buildInputs(start, "在吗", null))
                .containsKeys("USER_INPUT", "CONVERSATION_NAME");
    }

    @Test
    void returnsNullWhenCanvasHasNoStartNode() {
        assertThat(ChatflowInputMapper.findStartNode(null)).isNull();
        assertThat(ChatflowInputMapper.findStartNode(Map.of())).isNull();
        assertThat(ChatflowInputMapper.findStartNode(Map.of("nodes", java.util.List.of(
                canvasNode("x", "3"))))).isNull();
    }

    // ---- 回复提取：只取结束节点输出，不能把其他节点（含用户输入）拼进回复 ----

    @Test
    void findsEndNodeIdFromCanvas() {
        Map<String, Object> canvas = Map.of("nodes", java.util.List.of(
                canvasNode("100001", "1", "input"),
                canvasNode("145302", "3"),
                canvasNode("100002", "2")));
        assertThat(ChatflowInputMapper.findEndNodeId(canvas)).isEqualTo("100002");
    }

    @Test
    void endNodeIdIsNullWhenCanvasHasNoEndNode() {
        assertThat(ChatflowInputMapper.findEndNodeId(null)).isNull();
        assertThat(ChatflowInputMapper.findEndNodeId(Map.of("nodes", java.util.List.of(
                canvasNode("100001", "1", "input"))))).isNull();
    }

    @Test
    void extractReplyUsesOnlyEndNodeOutputAndIgnoresUserInputAndOtherNodes() {
        // 回归背景：旧实现无顶层 output 时把所有 node.* 拼接，
        // 导致每条回复前面多一行用户自己的输入。
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("node.100001.input", "暗号是石榴");            // 开始节点 = 用户输入
        state.put("node.145302.output", "中间大模型节点的草稿");   // 中间节点
        state.put("node.100002.output", "ECHO>>>暗号是石榴<<<");  // 结束节点 = 真正回复
        assertThat(ChatflowInputMapper.extractReply(state, "100002"))
                .isEqualTo("ECHO>>>暗号是石榴<<<");
    }

    @Test
    void extractReplyFallsBackToLegacyTopLevelOutputKey() {
        // 兼容：若运行时直接给出顶层 output，优先使用
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("output", "顶层回复");
        state.put("node.100002.output", "结束节点回复");
        assertThat(ChatflowInputMapper.extractReply(state, "100002")).isEqualTo("顶层回复");
    }

    @Test
    void extractReplyReturnsEmptyWhenNothingUsable() {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("node.100001.input", "只有用户输入，没有结束节点输出");
        assertThat(ChatflowInputMapper.extractReply(state, "100002")).isEmpty();
        assertThat(ChatflowInputMapper.extractReply(null, "100002")).isEmpty();
    }

    @Test
    void extractReplyHandlesEndNodeReturningNamedVariablesWithoutOutputKey() {
        // 结束节点「返回变量」模式：没有名为 output 的键，按声明顺序取第一个有值的输出
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("node.100001.input", "用户输入");
        state.put("node.100002.answer", "最终答案");
        state.put("node.100002.detail", "补充说明");
        assertThat(ChatflowInputMapper.extractReply(state, "100002")).isEqualTo("最终答案");
    }
}
