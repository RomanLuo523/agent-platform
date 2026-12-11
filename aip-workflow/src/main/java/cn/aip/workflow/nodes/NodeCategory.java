package cn.aip.workflow.nodes;

/**
 * 节点分类 — 参考 Coze 节点面板分组。
 */
public enum NodeCategory {

    /** 基础：开始/结束/大模型/插件/子流程 */
    BASE,
    /** 逻辑：代码/选择器/意图/循环/批处理/聚合/异步 */
    LOGIC,
    /** 输入输出（仅对话流） */
    IO,
    /** 知识与变量：知识库/变量赋值/记忆 */
    KNOWLEDGE,
    /** 数据库 */
    DATABASE,
    /** 组件：HTTP/问答/文本处理/JSON */
    COMPONENT,
    /** 图像 */
    IMAGE,
    /** 音视频 */
    AV,
    /** 会话（仅对话流） */
    SESSION,
    /** 历史（仅对话流） */
    HISTORY,
    /** 消息（仅对话流） */
    MESSAGE,
    /** 触发器 */
    TRIGGER
}