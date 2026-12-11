package cn.aip.workflow.nodes.database;

import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 数据库节点工厂 — 自定义 SQL 与增删改查。
 *
 * <p>执行器须使用参数绑定传入 conditions/values，不得拼接 SQL 字面量。
 */
public final class DatabaseNodes {

    private DatabaseNodes() {
    }

    /**
     * 自定义 SQL 节点 — 语句在沙箱中执行，参见
     * {@link cn.aip.agent.tool.SandboxTool}。
     */
    public static NodeDefinition createSqlNode(String sql) {
        return new NodeDefinition(NodeType.SQL)
                .setName("SQL")
                .setDescription("在沙箱中执行自定义 SQL")
                .addInput(ParamDef.of("sql", ParamType.STRING, true, "SQL 语句").setDefaultValue(sql))
                .addInput(ParamDef.of("params", ParamType.OBJECT, false, "绑定参数"))
                .addOutput(ParamDef.of("rows", ParamType.ARRAY, true, "结果行"));
    }

    public static NodeDefinition createInsertNode(String table) {
        return new NodeDefinition(NodeType.INSERT)
                .setName("新增数据")
                .setDescription("插入一条记录")
                .addInput(ParamDef.of("table", ParamType.STRING, true, "表名").setDefaultValue(table))
                .addInput(ParamDef.of("record", ParamType.OBJECT, true, "待插入记录"))
                .addOutput(ParamDef.of("id", ParamType.STRING, true, "新记录主键"));
    }

    public static NodeDefinition createSelectNode(String table, int limit) {
        return new NodeDefinition(NodeType.SELECT)
                .setName("查询数据")
                .setDescription("按条件查询记录")
                .addInput(ParamDef.of("table", ParamType.STRING, true, "表名").setDefaultValue(table))
                .addInput(ParamDef.of("conditions", ParamType.OBJECT, false, "查询条件"))
                .addInput(ParamDef.of("limit", ParamType.INTEGER, false, "返回条数上限").setDefaultValue(limit))
                .addOutput(ParamDef.of("rows", ParamType.ARRAY, true, "结果行"));
    }

    public static NodeDefinition createUpdateNode(String table) {
        return new NodeDefinition(NodeType.UPDATE)
                .setName("更新数据")
                .setDescription("按条件更新记录")
                .addInput(ParamDef.of("table", ParamType.STRING, true, "表名").setDefaultValue(table))
                .addInput(ParamDef.of("conditions", ParamType.OBJECT, true, "更新条件，必填以免全表更新"))
                .addInput(ParamDef.of("values", ParamType.OBJECT, true, "待更新字段"))
                .addOutput(ParamDef.of("affectedRows", ParamType.INTEGER, true, "受影响行数"));
    }

    public static NodeDefinition createDeleteNode(String table) {
        return new NodeDefinition(NodeType.DELETE)
                .setName("删除数据")
                .setDescription("按条件删除记录")
                .addInput(ParamDef.of("table", ParamType.STRING, true, "表名").setDefaultValue(table))
                .addInput(ParamDef.of("conditions", ParamType.OBJECT, true, "删除条件，必填以免全表删除"))
                .addOutput(ParamDef.of("affectedRows", ParamType.INTEGER, true, "受影响行数"));
    }
}