package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.ExecutionContext;

import java.util.Map;

/**
 * 子流程运行器 — 供 LOOP/BATCH/SUB_WORKFLOW 执行器调用运行时（避免执行器→运行时构造循环依赖）。
 */
public interface SubflowRunner {

    /**
     * 运行子流程一次。
     *
     * @param workflowId  子流程 ID
     * @param useSnapshot true=发布快照（工具调用），false=草稿（试运行）
     * @param inputs      子流程 START 输入
     * @param ctx         父运行上下文（子流程获得隔离的子上下文，共享执行计数与深度）
     * @return 子流程 END 输出（裸参数名 → 值）
     */
    Map<String, Object> runSubflow(String workflowId, boolean useSnapshot,
            Map<String, Object> inputs, ExecutionContext ctx);

    /**
     * 运行内嵌块一次（LOOP/BATCH 循环体：画布里嵌在节点内部的 blocks 子图）。
     * 块内节点可以引用外层变量（子上下文继承父模板上下文）。
     *
     * @param body   块定义（nodes + edges）
     * @param inputs 块 START 输入（如 item/index）
     * @param ctx    父运行上下文
     * @return 块 END 输出（裸参数名 → 值）
     */
    Map<String, Object> runInline(WorkflowDefinition body, Map<String, Object> inputs, ExecutionContext ctx);
}
