package cn.aip.workflow.nodes;

/**
 * 流程类型 — 节点可用的流程形态。
 */
public enum FlowType {

    /** 仅工作流 */
    WORKFLOW,
    /** 仅对话流 */
    CHATFLOW,
    /** 两者通用 */
    BOTH
}