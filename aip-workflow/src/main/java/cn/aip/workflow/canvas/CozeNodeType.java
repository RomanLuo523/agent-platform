package cn.aip.workflow.canvas;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Coze 节点类型常量（对齐 node_meta.go NodeType 常量 + 数字 ID 映射）。
 *
 * <p>画布 JSON 的 node.type 用数字 ID 的字符串形式（如 "1"=开始）。
 */
public final class CozeNodeType {

    private CozeNodeType() {
    }

    // 节点类型 Key（对齐 Go 常量名）
    public static final String ENTRY = "Entry";
    public static final String EXIT = "Exit";
    public static final String LLM = "LLM";
    public static final String PLUGIN = "Plugin";
    public static final String CODE_RUNNER = "CodeRunner";
    public static final String KNOWLEDGE_RETRIEVER = "KnowledgeRetriever";
    public static final String SELECTOR = "Selector";
    public static final String SUB_WORKFLOW = "SubWorkflow";
    public static final String DATABASE_CUSTOM_SQL = "DatabaseCustomSQL";
    public static final String OUTPUT_EMITTER = "OutputEmitter";
    public static final String TEXT_PROCESSOR = "TextProcessor";
    public static final String QUESTION_ANSWER = "QuestionAnswer";
    public static final String BREAK = "Break";
    public static final String VARIABLE_ASSIGNER_WITHIN_LOOP = "VariableAssignerWithinLoop";
    public static final String LOOP = "Loop";
    public static final String INTENT_DETECTOR = "IntentDetector";
    public static final String KNOWLEDGE_INDEXER = "KnowledgeIndexer";
    public static final String BATCH = "Batch";
    public static final String CONTINUE = "Continue";
    public static final String INPUT_RECEIVER = "InputReceiver";
    public static final String COMMENT = "Comment";
    public static final String VARIABLE_AGGREGATOR = "VariableAggregator";
    public static final String MESSAGE_LIST = "MessageList";
    public static final String CLEAR_CONVERSATION_HISTORY = "ClearConversationHistory";
    public static final String CREATE_CONVERSATION = "CreateConversation";
    public static final String VARIABLE_ASSIGNER = "VariableAssigner";
    public static final String DATABASE_UPDATE = "DatabaseUpdate";
    public static final String DATABASE_QUERY = "DatabaseQuery";
    public static final String DATABASE_DELETE = "DatabaseDelete";
    public static final String HTTP_REQUESTER = "HTTPRequester";
    public static final String DATABASE_INSERT = "DatabaseInsert";
    public static final String CONVERSATION_UPDATE = "ConversationUpdate";
    public static final String CONVERSATION_DELETE = "ConversationDelete";
    public static final String CONVERSATION_LIST = "ConversationList";
    public static final String CONVERSATION_HISTORY = "ConversationHistory";
    public static final String CREATE_MESSAGE = "CreateMessage";
    public static final String EDIT_MESSAGE = "EditMessage";
    public static final String DELETE_MESSAGE = "DeleteMessage";
    public static final String JSON_SERIALIZATION = "JsonSerialization";
    public static final String JSON_DESERIALIZATION = "JsonDeserialization";
    public static final String KNOWLEDGE_DELETER = "KnowledgeDeleter";
    public static final String LAMBDA = "Lambda";
    public static final String IMAGE_GENERATE = "ImageGenerate";

    /** 数字 ID → 类型 Key（画布 JSON node.type 用）。 */
    public static final Map<String, String> BY_ID = new LinkedHashMap<>();

    /** 类型 Key → 数字 ID。 */
    public static final Map<String, String> IDS = new LinkedHashMap<>();

    static {
        register(1, ENTRY);
        register(2, EXIT);
        register(3, LLM);
        register(4, PLUGIN);
        register(5, CODE_RUNNER);
        register(6, KNOWLEDGE_RETRIEVER);
        register(8, SELECTOR);
        register(9, SUB_WORKFLOW);
        register(12, DATABASE_CUSTOM_SQL);
        register(13, OUTPUT_EMITTER);
        register(15, TEXT_PROCESSOR);
        register(18, QUESTION_ANSWER);
        register(19, BREAK);
        register(20, VARIABLE_ASSIGNER_WITHIN_LOOP);
        register(21, LOOP);
        register(22, INTENT_DETECTOR);
        register(27, KNOWLEDGE_INDEXER);
        register(28, BATCH);
        register(29, CONTINUE);
        register(30, INPUT_RECEIVER);
        register(31, COMMENT);
        register(32, VARIABLE_AGGREGATOR);
        register(37, MESSAGE_LIST);
        register(38, CLEAR_CONVERSATION_HISTORY);
        register(39, CREATE_CONVERSATION);
        register(40, VARIABLE_ASSIGNER);
        register(42, DATABASE_UPDATE);
        register(43, DATABASE_QUERY);
        register(44, DATABASE_DELETE);
        register(45, HTTP_REQUESTER);
        register(46, DATABASE_INSERT);
        register(51, CONVERSATION_UPDATE);
        register(52, CONVERSATION_DELETE);
        register(53, CONVERSATION_LIST);
        register(54, CONVERSATION_HISTORY);
        register(55, CREATE_MESSAGE);
        register(56, EDIT_MESSAGE);
        register(57, DELETE_MESSAGE);
        register(58, JSON_SERIALIZATION);
        register(59, JSON_DESERIALIZATION);
        register(60, KNOWLEDGE_DELETER);
        register(16, IMAGE_GENERATE);
    }

    private static void register(int id, String key) {
        BY_ID.put(String.valueOf(id), key);
        IDS.put(key, String.valueOf(id));
    }

    /** 数字 ID 字符串 → 类型 Key；未知返回原值。 */
    public static String fromCanvasType(String canvasType) {
        return BY_ID.getOrDefault(canvasType, canvasType);
    }

    /** 类型 Key → 数字 ID 字符串（画布 JSON 存储形式）；未知返回原值。 */
    public static String toCanvasType(String key) {
        return IDS.getOrDefault(key, key);
    }

    /** 工作流里程碑启用的 28 种节点（对话流/触发器/插件节点除外）。 */
    public static final java.util.Set<String> WORKFLOW_ENABLED = java.util.Set.of(
            ENTRY, EXIT, LLM, CODE_RUNNER, KNOWLEDGE_RETRIEVER, SELECTOR,
            SUB_WORKFLOW, OUTPUT_EMITTER, TEXT_PROCESSOR, QUESTION_ANSWER,
            BREAK, VARIABLE_ASSIGNER_WITHIN_LOOP, LOOP, INTENT_DETECTOR,
            KNOWLEDGE_INDEXER, BATCH, CONTINUE, VARIABLE_AGGREGATOR,
            VARIABLE_ASSIGNER, DATABASE_CUSTOM_SQL, DATABASE_UPDATE,
            DATABASE_QUERY, DATABASE_DELETE, DATABASE_INSERT,
            HTTP_REQUESTER, COMMENT, JSON_SERIALIZATION, JSON_DESERIALIZATION,
            KNOWLEDGE_DELETER, IMAGE_GENERATE);
}
