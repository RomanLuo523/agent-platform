package cn.aip.workflow.nodes.trigger;

import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 触发器节点工厂 — 定时/事件触发的增删查。
 */
public final class TriggerNodes {

    private TriggerNodes() {
    }

    /**
     * 设置触发器。
     *
     * @param cron 5 段 cron 表达式，按流程所属时区解释
     */
    public static NodeDefinition createTriggerSetNode(String cron, String workflowId) {
        return new NodeDefinition(NodeType.TRIGGER_SET)
                .setName("设置触发器")
                .setDescription("为流程创建定时触发")
                .addInput(ParamDef.of("cron", ParamType.STRING, true, "cron 表达式").setDefaultValue(cron))
                .addInput(ParamDef.of("workflowId", ParamType.STRING, true, "被触发流程 ID").setDefaultValue(workflowId))
                .addInput(ParamDef.of("payload", ParamType.OBJECT, false, "触发时传入的入参"))
                .addOutput(ParamDef.of("triggerId", ParamType.STRING, true, "触发器 ID"));
    }

    public static NodeDefinition createTriggerQueryNode() {
        return new NodeDefinition(NodeType.TRIGGER_QUERY)
                .setName("查询触发器")
                .setDescription("查询流程的触发器列表")
                .addInput(ParamDef.of("workflowId", ParamType.STRING, true, "流程 ID"))
                .addOutput(ParamDef.of("triggers", ParamType.ARRAY, true, "触发器列表"));
    }

    public static NodeDefinition createTriggerDeleteNode() {
        return new NodeDefinition(NodeType.TRIGGER_DELETE)
                .setName("删除触发器")
                .setDescription("删除指定触发器")
                .addInput(ParamDef.of("triggerId", ParamType.STRING, true, "触发器 ID"))
                .addOutput(ParamDef.of("success", ParamType.BOOLEAN, true, "是否删除成功"));
    }
}