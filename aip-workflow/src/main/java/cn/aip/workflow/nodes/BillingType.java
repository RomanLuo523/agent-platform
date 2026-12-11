package cn.aip.workflow.nodes;

/**
 * 计费类型。
 */
public enum BillingType {

    /** 不计费 */
    FREE,
    /** 按 Token 计费（大模型类节点） */
    TOKEN,
    /** 按插件调用计费（插件/图像/音视频类节点） */
    PLUGIN
}