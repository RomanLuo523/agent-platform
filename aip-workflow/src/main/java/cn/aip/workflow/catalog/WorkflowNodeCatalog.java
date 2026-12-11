package cn.aip.workflow.catalog;

import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import cn.aip.workflow.nodes.base.BaseNodes;
import cn.aip.workflow.nodes.component.ComponentNodes;
import cn.aip.workflow.nodes.knowledge.KnowledgeNodes;
import cn.aip.workflow.nodes.logic.LogicNodes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 节点目录 — 编辑器节点面板的数据源。
 *
 * <p>QUESTION 灰置（enabled=false）：随 M2 checkpoint 实现。
 */
@org.springframework.stereotype.Component
public class WorkflowNodeCatalog {

    /** 目录项。 */
    public record NodeCatalogItem(
            String type,
            String category,
            String label,
            boolean enabled,
            List<ParamDef> inputParams,
            List<ParamDef> outputParams
    ) {
    }

    private static final Map<NodeType, Supplier<NodeDefinition>> FACTORIES = new LinkedHashMap<>();

    static {
        FACTORIES.put(NodeType.START, BaseNodes::createStartNode);
        FACTORIES.put(NodeType.END, () -> BaseNodes.createEndNode(""));
        FACTORIES.put(NodeType.LLM, () -> BaseNodes.createLLMNode(null, null, ""));
        FACTORIES.put(NodeType.SUB_WORKFLOW, () -> BaseNodes.createSubWorkflowNode(null));
        FACTORIES.put(NodeType.CODE, () -> LogicNodes.createCodeNode("python", ""));
        FACTORIES.put(NodeType.SWITCH, () -> LogicNodes.createSwitchNode(List.of()));
        FACTORIES.put(NodeType.INTENT, () -> LogicNodes.createIntentNode(null, List.of()));
        FACTORIES.put(NodeType.LOOP, () -> LogicNodes.createLoopNode(null));
        FACTORIES.put(NodeType.BATCH, () -> LogicNodes.createBatchNode(null, 200, 10));
        FACTORIES.put(NodeType.AGGREGATE, LogicNodes::createAggregateNode);
        FACTORIES.put(NodeType.VAR_ASSIGN, KnowledgeNodes::createVarAssignNode);
        FACTORIES.put(NodeType.KB_SEARCH, () -> KnowledgeNodes.createKbSearchNode(null, 5));
        FACTORIES.put(NodeType.KB_DELETE, KnowledgeNodes::createKbDeleteNode);
        FACTORIES.put(NodeType.HTTP, () -> ComponentNodes.createHttpNode("GET", ""));
        FACTORIES.put(NodeType.TEXT_PROCESS, () -> ComponentNodes.createTextProcessNode(""));
        FACTORIES.put(NodeType.JSON_SERIALIZE, ComponentNodes::createJsonSerializeNode);
        FACTORIES.put(NodeType.JSON_DESERIALIZE, ComponentNodes::createJsonDeserializeNode);
        FACTORIES.put(NodeType.QUESTION, () -> ComponentNodes.createQuestionNode(""));
        FACTORIES.put(NodeType.PLUGIN, () -> BaseNodes.createPluginNode(null, null));
        // —— Coze 节点全量补齐（注释/循环控制/知识库写入/数据库组/图像生成）——
        FACTORIES.put(NodeType.COMMENT, () -> new NodeDefinition(NodeType.COMMENT)
                .setName("注释").setDescription("用于在画布上添加说明（不参与执行）"));
        FACTORIES.put(NodeType.BREAK, () -> new NodeDefinition(NodeType.BREAK)
                .setName("终止循环").setDescription("立即终止当前所在的循环，跳出循环体"));
        FACTORIES.put(NodeType.CONTINUE, () -> new NodeDefinition(NodeType.CONTINUE)
                .setName("继续循环").setDescription("终止当前循环，执行下次循环"));
        FACTORIES.put(NodeType.KB_WRITE, () -> KnowledgeNodes.createKbWriteNode());
        FACTORIES.put(NodeType.SQL, () -> KnowledgeNodes.createSqlNode());
        FACTORIES.put(NodeType.INSERT, () -> KnowledgeNodes.createSqlNode("INSERT"));
        FACTORIES.put(NodeType.SELECT, () -> KnowledgeNodes.createSqlNode("SELECT"));
        FACTORIES.put(NodeType.UPDATE, () -> KnowledgeNodes.createSqlNode("UPDATE"));
        FACTORIES.put(NodeType.DELETE, () -> KnowledgeNodes.createSqlNode("DELETE"));
        FACTORIES.put(NodeType.IMAGE_GEN, () -> ComponentNodes.createImageGenNode());
        // —— 对话流节点组（会话/历史/消息）——
        FACTORIES.put(NodeType.SESSION_CREATE, () -> new NodeDefinition(NodeType.SESSION_CREATE)
                .setName("创建会话").setDescription("对话流中动态创建新会话")
                .addInput(ParamDef.of("title", ParamType.STRING, false, "会话标题"))
                .addOutput(ParamDef.of("conversationId", ParamType.STRING, true, "新会话 ID")));
        FACTORIES.put(NodeType.SESSION_LIST, () -> new NodeDefinition(NodeType.SESSION_LIST)
                .setName("查询会话列表").setDescription("查询当前工作流下的会话列表")
                .addInput(ParamDef.of("limit", ParamType.INTEGER, false, "返回条数").setDefaultValue(20))
                .addOutput(ParamDef.of("conversations", ParamType.ARRAY, true, "会话列表")));
        FACTORIES.put(NodeType.SESSION_DELETE, () -> new NodeDefinition(NodeType.SESSION_DELETE)
                .setName("删除会话").setDescription("删除指定会话")
                .addInput(ParamDef.of("conversationId", ParamType.STRING, true, "会话 ID")));
        FACTORIES.put(NodeType.HISTORY_QUERY, () -> new NodeDefinition(NodeType.HISTORY_QUERY)
                .setName("查询会话历史").setDescription("取最近 N 条消息供 LLM 引用")
                .addInput(ParamDef.of("conversationId", ParamType.STRING, false, "会话 ID（缺省取当前会话）"))
                .addInput(ParamDef.of("limit", ParamType.INTEGER, false, "条数").setDefaultValue(10))
                .addOutput(ParamDef.of("messages", ParamType.ARRAY, true, "历史消息列表")));
        FACTORIES.put(NodeType.MESSAGE_CREATE, () -> new NodeDefinition(NodeType.MESSAGE_CREATE)
                .setName("创建消息").setDescription("向会话写入消息")
                .addInput(ParamDef.of("conversationId", ParamType.STRING, false, "会话 ID（缺省取当前会话）"))
                .addInput(ParamDef.of("role", ParamType.STRING, false, "角色：user/assistant"))
                .addInput(ParamDef.of("content", ParamType.STRING, true, "消息内容"))
                .addOutput(ParamDef.of("messageId", ParamType.STRING, true, "消息 ID")));
    }

    /** 返回节点目录（含灰置项，enabled=false 仅 QUESTION/PLUGIN）。 */
    public List<NodeCatalogItem> list() {
        return FACTORIES.entrySet().stream()
                .map(entry -> {
                    NodeDefinition def = entry.getValue().get();
                    boolean enabled = entry.getKey() != NodeType.QUESTION;
                    return new NodeCatalogItem(
                            entry.getKey().name(),
                            entry.getKey().getCategory().name(),
                            def.getName(),
                            enabled,
                            def.getInputParams(),
                            def.getOutputParams());
                })
                .toList();
    }
}
