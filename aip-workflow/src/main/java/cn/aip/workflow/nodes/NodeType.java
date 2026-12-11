package cn.aip.workflow.nodes;

/**
 * 节点类型 — 参考 Coze 全量节点。
 *
 * <p>每个类型归属一个 {@link NodeCategory}，并声明是否仅对话流可用。
 */
public enum NodeType {

    // 基础
    START, END, LLM, PLUGIN, SUB_WORKFLOW,
    // 逻辑
    CODE, SWITCH, INTENT, LOOP, BATCH, AGGREGATE, ASYNC,
    // 输入输出
    INPUT, OUTPUT,
    // 知识与变量
    KB_SEARCH, KB_WRITE, KB_DELETE, VAR_ASSIGN, MEM_WRITE, MEM_SEARCH,
    // 数据库
    SQL, INSERT, SELECT, UPDATE, DELETE,
    // 组件
    HTTP, QUESTION, TEXT_PROCESS, JSON_SERIALIZE, JSON_DESERIALIZE,
    // 图像
    IMG_GEN, CANVAS, IMG_PLUGIN,
    // 音视频
    VIDEO_GEN, VIDEO_EXTRACT_AUDIO, VIDEO_EXTRACT_FRAME,
    // 会话
    SESSION_CREATE, SESSION_MODIFY, SESSION_DELETE, SESSION_LIST,
    // 历史
    HISTORY_QUERY, HISTORY_CLEAR,
    // 消息
    MESSAGE_CREATE, MESSAGE_MODIFY, MESSAGE_DELETE, MESSAGE_LIST,
    // 触发器
    TRIGGER_SET, TRIGGER_QUERY, TRIGGER_DELETE,
    // Coze 1:1 新增（对齐 coze-studio NodeType；SQL 数据库组已有）
    BREAK, CONTINUE, IMAGE_GEN, COMMENT;

    public NodeCategory getCategory() {
        return switch (this) {
            case START, END, LLM, PLUGIN, SUB_WORKFLOW -> NodeCategory.BASE;
            case CODE, SWITCH, INTENT, LOOP, BATCH, AGGREGATE, ASYNC, BREAK, CONTINUE -> NodeCategory.LOGIC;
            case INPUT, OUTPUT -> NodeCategory.IO;
            case KB_SEARCH, KB_WRITE, KB_DELETE, VAR_ASSIGN, MEM_WRITE, MEM_SEARCH -> NodeCategory.KNOWLEDGE;
            case SQL, INSERT, SELECT, UPDATE, DELETE -> NodeCategory.DATABASE;
            case HTTP, QUESTION, TEXT_PROCESS, JSON_SERIALIZE, JSON_DESERIALIZE -> NodeCategory.COMPONENT;
            case IMG_GEN, IMAGE_GEN, CANVAS, IMG_PLUGIN -> NodeCategory.IMAGE;
            case VIDEO_GEN, VIDEO_EXTRACT_AUDIO, VIDEO_EXTRACT_FRAME -> NodeCategory.AV;
            case SESSION_CREATE, SESSION_MODIFY, SESSION_DELETE, SESSION_LIST -> NodeCategory.SESSION;
            case HISTORY_QUERY, HISTORY_CLEAR -> NodeCategory.HISTORY;
            case MESSAGE_CREATE, MESSAGE_MODIFY, MESSAGE_DELETE, MESSAGE_LIST -> NodeCategory.MESSAGE;
            case TRIGGER_SET, TRIGGER_QUERY, TRIGGER_DELETE -> NodeCategory.TRIGGER;
            case COMMENT -> NodeCategory.IO;
        };
    }

    /**
     * 是否仅对话流可用 —— 这类节点依赖会话上下文，转为工作流时会被禁用。
     */
    public boolean isChatflowOnly() {
        return switch (this) {
            case INPUT, OUTPUT,
                 SESSION_CREATE, SESSION_MODIFY, SESSION_DELETE, SESSION_LIST,
                 HISTORY_QUERY, HISTORY_CLEAR,
                 MESSAGE_CREATE, MESSAGE_MODIFY, MESSAGE_DELETE, MESSAGE_LIST -> true;
            default -> false;
        };
    }
}