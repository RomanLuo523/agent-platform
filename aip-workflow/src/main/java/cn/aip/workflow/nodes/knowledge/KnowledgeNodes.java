package cn.aip.workflow.nodes.knowledge;

import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 知识与变量节点工厂 — 知识库读写、变量赋值、记忆读写。
 *
 * <p>知识库能力由 {@link cn.aip.workflow.nodes.ExecutionContext.KnowledgeService} 提供。
 */
public final class KnowledgeNodes {

    private KnowledgeNodes() {
    }

    public static NodeDefinition createKbSearchNode(String knowledgeId, int topK) {
        return new NodeDefinition(NodeType.KB_SEARCH)
                .setName("知识库检索")
                .setDescription("按语义检索知识库分段")
                .addInput(ParamDef.of("query", ParamType.STRING, true, "检索问题"))
                .addInput(ParamDef.of("knowledgeId", ParamType.STRING, true, "知识库 ID").setDefaultValue(knowledgeId))
                .addInput(ParamDef.of("topK", ParamType.INTEGER, false, "返回条数").setDefaultValue(topK))
                .addOutput(ParamDef.of("segments", ParamType.ARRAY, true, "命中的分段列表"));
    }

    public static NodeDefinition createKbWriteNode(String knowledgeId) {
        return new NodeDefinition(NodeType.KB_WRITE)
                .setName("知识库写入")
                .setDescription("向知识库写入内容")
                .addInput(ParamDef.of("knowledgeId", ParamType.STRING, true, "知识库 ID").setDefaultValue(knowledgeId))
                .addInput(ParamDef.of("content", ParamType.STRING, true, "待写入内容"))
                .addInput(ParamDef.of("metadata", ParamType.OBJECT, false, "分段元数据"))
                .addOutput(ParamDef.of("documentId", ParamType.STRING, true, "写入的文档 ID"));
    }

    public static NodeDefinition createKbDeleteNode() {
        return new NodeDefinition(NodeType.KB_DELETE)
                .setName("知识库删除")
                .setDescription("删除知识库中的文档（不可撤回）")
                .addInput(ParamDef.of("knowledgeId", ParamType.STRING, true, "知识库 ID"))
                .addInput(ParamDef.of("documentId", ParamType.STRING, true, "待删除文档 ID（多值取第一个）"))
                .addOutput(ParamDef.of("isSuccess", ParamType.BOOLEAN, true, "是否删除成功"));
    }

    /**
     * 变量赋值节点 — 写入流程变量，供后续节点引用。
     */
    public static NodeDefinition createVarAssignNode() {
        return new NodeDefinition(NodeType.VAR_ASSIGN)
                .setName("变量赋值")
                .setDescription("设置流程变量")
                .addInput(ParamDef.of("variableName", ParamType.STRING, true, "变量名"))
                .addInput(ParamDef.of("value", ParamType.OBJECT, true, "变量值"))
                .addOutput(ParamDef.of("value", ParamType.OBJECT, true, "赋值后的变量值"));
    }

    public static NodeDefinition createMemWriteNode() {
        return new NodeDefinition(NodeType.MEM_WRITE)
                .setName("记忆写入")
                .setDescription("写入长期记忆")
                .addInput(ParamDef.of("key", ParamType.STRING, true, "记忆键"))
                .addInput(ParamDef.of("value", ParamType.OBJECT, true, "记忆内容"))
                .addInput(ParamDef.of("scope", ParamType.STRING, false, "作用域：session/user").setDefaultValue("session"))
                .addOutput(ParamDef.of("success", ParamType.BOOLEAN, true, "是否写入成功"));
    }

    public static NodeDefinition createMemSearchNode(int topK) {
        return new NodeDefinition(NodeType.MEM_SEARCH)
                .setName("记忆检索")
                .setDescription("检索长期记忆")
                .addInput(ParamDef.of("query", ParamType.STRING, true, "检索内容"))
                .addInput(ParamDef.of("topK", ParamType.INTEGER, false, "返回条数").setDefaultValue(topK))
                .addOutput(ParamDef.of("memories", ParamType.ARRAY, true, "命中的记忆列表"));
    }

    /** 知识库写入节点（对齐 Coze KnowledgeIndexer）。 */
    public static NodeDefinition createKbWriteNode() {
        return new NodeDefinition(NodeType.KB_WRITE)
                .setName("知识库写入")
                .setDescription("把文本写入指定知识库并触发索引")
                .addInput(ParamDef.of("knowledgeId", ParamType.STRING, true, "知识库 ID"))
                .addInput(ParamDef.of("title", ParamType.STRING, false, "文档标题"))
                .addInput(ParamDef.of("content", ParamType.STRING, true, "写入文本（支持引用）"))
                .addOutput(ParamDef.of("docsId", ParamType.STRING, true, "生成的文档 ID"))
                .addOutput(ParamDef.of("success", ParamType.BOOLEAN, true, "是否提交成功"));
    }

    /** 数据库节点（SQL 自定义 / 增删改查共用形状，kind 用于目录展示区分）。 */
    public static NodeDefinition createSqlNode() {
        return createSqlNode("SQL");
    }

    public static NodeDefinition createSqlNode(String kind) {
        return new NodeDefinition(switch (kind) {
            case "INSERT" -> NodeType.INSERT;
            case "SELECT" -> NodeType.SELECT;
            case "UPDATE" -> NodeType.UPDATE;
            case "DELETE" -> NodeType.DELETE;
            default -> NodeType.SQL;
        })
                .setName(switch (kind) {
                    case "SELECT" -> "查询数据";
                    case "INSERT" -> "新增数据";
                    case "UPDATE" -> "更新数据";
                    case "DELETE" -> "删除数据";
                    default -> "SQL 自定义";
                })
                .setDescription("基于数据源配置执行 SQL（SELECT 查询，其余写操作）")
                .addInput(ParamDef.of("datasourceId", ParamType.STRING, true, "数据源 ID"))
                .addInput(ParamDef.of("sql", ParamType.STRING, true, "SQL 语句（支持引用变量）"))
                .addOutput(ParamDef.of("output", ParamType.OBJECT, true, "查询结果表或影响行数"));
    }
}