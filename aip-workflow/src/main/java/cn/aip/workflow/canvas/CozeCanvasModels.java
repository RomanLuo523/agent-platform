package cn.aip.workflow.canvas;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Coze 画布数据模型（1:1 翻译 coze-studio backend/domain/workflow/entity/vo/canvas.go）。
 *
 * <p>存储直接采用 Coze 画布 JSON 结构，可无损导入 Coze 导出的工作流。
 * 节点 type 为 Coze 数字 ID 的字符串形式（如 "1"=开始、"3"=大模型）。
 */
public final class CozeCanvasModels {

    private CozeCanvasModels() {
    }

    /** 画布（对齐 vo.Canvas）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Canvas {
        public List<CanvasNode> nodes = new ArrayList<>();
        public List<CanvasEdge> edges = new ArrayList<>();
        public Map<String, String> versions; // 例：{"loop":"v2"}
    }

    /** 画布节点（对齐 vo.Node）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CanvasNode {
        public String id;
        /** Coze 节点元数据数字 ID 的字符串形式（"1"=开始、"3"=大模型…） */
        public String type;
        /** 位置等画布元数据 */
        public NodeMetaFE meta;
        public NodeData data;
        /** 循环/批处理体内嵌节点 */
        public List<CanvasNode> blocks;
        /** 体内连线 */
        public List<CanvasEdge> edges;
        /** 节点 schema 版本（如 loop v2） */
        public String version;
    }

    /** 前端元数据（位置/尺寸）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NodeMetaFE {
        public Map<String, Object> position;
        public Map<String, Object> size;
    }

    /** 连线（对齐 vo.Edge）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CanvasEdge {
        public String sourceNodeID;
        public String targetNodeID;
        public String sourcePortID;
        public String targetPortID;
    }

    /** 节点配置（对齐 vo.Data：公共部分 + 每种节点专属块）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NodeData {
        public NodeMeta nodeMeta;
        public List<OutputVariable> outputs;
        public NodeInputs inputs;
        /** 节点 schema 版本 */
        public String version;
    }

    /** 卡片头部元数据（对齐 nodeMeta FE）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NodeMeta {
        public String title;
        public String description;
        public String icon;
        public String subTitle;
    }

    /** 节点输入集合（对齐 vo.Inputs）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NodeInputs {
        public List<InputParameter> inputParameters = new ArrayList<>();
        public SettingOnError settingOnError;
        public NodeBatch batch;
        /** 大模型参数（llmParam: SimpleLLMParam 列表） */
        public List<Map<String, Object>> llmParam;
        /** 结束节点终止计划：returnVariables / useAnswerContent */
        public String terminatePlan;
        /** 结束节点「返回文本」模式的回答内容模板（{{变量名}} 引用本节点输出变量） */
        public BlockInput content;
        /** 插件节点 API 标识（apiID/apiName/pluginID/pluginName/pluginVersion） */
        public List<InputParameter> apiParam;
        /** 输出节点：流式开关 */
        public Boolean streamingOutput;
        /** 会话历史（对话流） */
        public Map<String, Object> chatHistorySetting;
        /** 选择器分支 */
        public List<SelectorBranch> branches;
        /** 意图列表 */
        public List<Map<String, Object>> intents;
        /** HTTP 专属（method/url/header/body） */
        public Map<String, Object> httpMethod;
        /** 代码专属 */
        public Map<String, Object> code;
        /** 文本处理专属（method/concatParams/splitParams） */
        public Map<String, Object> textProcessor;
        /** 知识库专属（datasetParam + strategyParam） */
        public Map<String, Object> datasetParam;
        /** 变量聚合分组（mergeGroups） */
        public List<Map<String, Object>> mergeGroups;
        /** 变量赋值（variableTypeMap） */
        public Map<String, Object> variableTypeMap;
        /** 循环专属（loopType/loopCount/variableParameters） */
        public Map<String, Object> loop;
        /** 批处理专属（batchSize/concurrentSize，对齐 vo.Batch） */
        public Map<String, Object> batchBody;
        /** 数据库专属（databaseInfoID/condition/fieldInfo…，各类 DB 节点共用） */
        public Map<String, Object> database;
        /** 注释内容 */
        public String note;
    }

    /** 输入参数（对齐 vo.Param：name + input 值表达式）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class InputParameter {
        public String name;
        public BlockInput input;
        /** 赋值节点左值 */
        public BlockInput left;
        /** 赋值节点右值 */
        public BlockInput right;
        /** 聚合节点变量组 */
        public List<BlockInput> variables;
    }

    /** 输出变量（对齐 vo.Variable）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class OutputVariable {
        public String name;
        /** string/integer/float/boolean/object/list */
        public String type;
        public Boolean required;
        /** 辅助类型（文件细分） */
        public Integer assistType;
        /** 对象子字段 / 数组元素类型 */
        public Object schema;
        public String description;
        public Boolean readOnly;
        public Object defaultValue;
    }

    /** 块输入（对齐 vo.BlockInput：类型 + 值）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class BlockInput {
        /** string/integer/float/boolean/object/list */
        public String type;
        public Integer assistType;
        public Object schema;
        public BlockInputValue value;
        /** 扁平值表达式的字面量（Coze BlockInput.create() 生成 {type, content}，无 value 层） */
        public Object content;
    }

    /** 块输入值（对齐 vo.BlockInputValue：literal | ref | object_ref）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class BlockInputValue {
        /** literal | ref | object_ref */
        public String type;
        /** 字面量文本（模板），或 ref 时为 null */
        public Object content;
        /** ref 的 rawMeta */
        public Object rawMeta;
    }

    /** 引用（对齐 vo.BlockInputReference + vo.Reference）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class BlockInputReference {
        /** 来源节点 ID；全局变量时为空 */
        public String blockID;
        public String name;
        /** 嵌套路径（对象子字段、数组下标） */
        public List<String> path;
        /** block-output | global_variable_app | global_variable_system | global_variable_user */
        public String source;
    }

    /** 选择器分支（对齐 vo.Selector）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SelectorBranch {
        public ConditionBlock condition;
    }

    public static class ConditionBlock {
        /** 1=或 2=且（对齐 LogicType OR/AND） */
        public Integer logic;
        public List<ConditionItem> conditions;
    }

    /** 单条条件（对齐 vo.Condition）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ConditionItem {
        /** 1== 2!= 3长度> 4长度>= 5长度< 6长度<= 7包含 8不包含 9为空 10不为空 11为真 12为假 13> 14>= 15< 16<= */
        public Integer operator;
        public InputParameter left;
        public InputParameter right;
    }

    /** 异常处理（对齐 vo.SettingOnError）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SettingOnError {
        public String dataOnErr;
        public Boolean switchField;
        /** 1 中断 2 返回设定内容 3 异常分支 */
        public Integer processType;
        public Integer retryTimes;
        public Long timeoutMs;
        /** 备用大模型参数（LLM 节点） */
        public String backupLLMParam;
    }

    /** 批量配置（对齐 vo.NodeBatch + vo.Batch）。 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NodeBatch {
        public Boolean batchEnable;
        public Long batchSize;
        public Long concurrentSize;
        public List<InputParameter> inputLists;
    }

    /** 文本处理方法：concat | split（对齐 vo.TextProcessingMethod）。 */
    public static final String TEXT_CONCAT = "concat";
    public static final String TEXT_SPLIT = "split";

    /** 循环类型：array | count | infinite（对齐 vo.LoopType）。 */
    public static final String LOOP_ARRAY = "array";
    public static final String LOOP_COUNT = "count";
    public static final String LOOP_INFINITE = "infinite";

    /** 结束节点终止计划（对齐 vo.TerminatePlan）。 */
    public static final String TERMINATE_RETURN_VARIABLES = "returnVariables";
    public static final String TERMINATE_USE_ANSWER = "useAnswerContent";
}
