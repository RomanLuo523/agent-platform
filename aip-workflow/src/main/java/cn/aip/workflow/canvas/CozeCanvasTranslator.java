package cn.aip.workflow.canvas;

import cn.aip.workflow.canvas.CozeCanvasModels.BlockInput;
import cn.aip.workflow.canvas.CozeCanvasModels.BlockInputValue;
import cn.aip.workflow.canvas.CozeCanvasModels.BlockInputReference;
import cn.aip.workflow.canvas.CozeCanvasModels.CanvasEdge;
import cn.aip.workflow.canvas.CozeCanvasModels.CanvasNode;
import cn.aip.workflow.canvas.CozeCanvasModels.InputParameter;
import cn.aip.workflow.canvas.CozeCanvasModels.NodeData;
import cn.aip.workflow.canvas.CozeCanvasModels.OutputVariable;
import cn.aip.workflow.canvas.CozeCanvasModels.SettingOnError;
import cn.aip.workflow.canvas.CozeCanvasModels.SelectorBranch;
import cn.aip.workflow.canvas.CozeCanvasModels.NodeInputs;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Coze 画布 JSON → 内部执行模型翻译器。
 *
 * <p>把 Coze 画布结构（CozeCanvasModels.Canvas）翻译为现有执行内核的
 * {@link WorkflowDefinition}，复用已验证的 NodeExecutor 体系。
 * Coze 节点类型 Key → 内部 NodeType 的映射在此收敛。
 *
 * <p>变量引用模型对齐：Coze 的
 * {@code input.value = {type:"ref", content:{blockID, name, path}}} ↔ 内部 upstreamRef
 * {@code node.<blockID>.<name>}（嵌套路径展开为模板取值）。
 */
@Slf4j
public final class CozeCanvasTranslator {

    private CozeCanvasTranslator() {
    }

    /** Coze 类型 Key → 内部 NodeType 名。 */
    private static final Map<String, String> TYPE_MAP = new LinkedHashMap<>();

    static {
        TYPE_MAP.put(CozeNodeType.ENTRY, "START");
        TYPE_MAP.put(CozeNodeType.PLUGIN, "PLUGIN");
        TYPE_MAP.put(CozeNodeType.EXIT, "END");
        TYPE_MAP.put(CozeNodeType.LLM, "LLM");
        TYPE_MAP.put(CozeNodeType.CODE_RUNNER, "CODE");
        TYPE_MAP.put(CozeNodeType.KNOWLEDGE_RETRIEVER, "KB_SEARCH");
        TYPE_MAP.put(CozeNodeType.SELECTOR, "SWITCH");
        TYPE_MAP.put(CozeNodeType.SUB_WORKFLOW, "SUB_WORKFLOW");
        TYPE_MAP.put(CozeNodeType.OUTPUT_EMITTER, "END");
        TYPE_MAP.put(CozeNodeType.TEXT_PROCESSOR, "TEXT_PROCESS");
        TYPE_MAP.put(CozeNodeType.QUESTION_ANSWER, "QUESTION");
        TYPE_MAP.put(CozeNodeType.BREAK, "BREAK");
        TYPE_MAP.put(CozeNodeType.VARIABLE_ASSIGNER_WITHIN_LOOP, "VAR_ASSIGN");
        TYPE_MAP.put(CozeNodeType.LOOP, "LOOP");
        TYPE_MAP.put(CozeNodeType.INTENT_DETECTOR, "INTENT");
        TYPE_MAP.put(CozeNodeType.KNOWLEDGE_INDEXER, "KB_WRITE");
        TYPE_MAP.put(CozeNodeType.BATCH, "BATCH");
        TYPE_MAP.put(CozeNodeType.CONTINUE, "CONTINUE");
        TYPE_MAP.put(CozeNodeType.VARIABLE_AGGREGATOR, "AGGREGATE");
        TYPE_MAP.put(CozeNodeType.VARIABLE_ASSIGNER, "VAR_ASSIGN");
        TYPE_MAP.put(CozeNodeType.DATABASE_CUSTOM_SQL, "SQL");
        TYPE_MAP.put(CozeNodeType.DATABASE_QUERY, "SQL");
        TYPE_MAP.put(CozeNodeType.DATABASE_UPDATE, "SQL");
        TYPE_MAP.put(CozeNodeType.DATABASE_DELETE, "SQL");
        TYPE_MAP.put(CozeNodeType.DATABASE_INSERT, "SQL");
        TYPE_MAP.put(CozeNodeType.HTTP_REQUESTER, "HTTP");
        TYPE_MAP.put(CozeNodeType.COMMENT, "COMMENT");
        TYPE_MAP.put(CozeNodeType.JSON_SERIALIZATION, "JSON_SERIALIZE");
        TYPE_MAP.put(CozeNodeType.JSON_DESERIALIZATION, "JSON_DESERIALIZE");
        TYPE_MAP.put(CozeNodeType.KNOWLEDGE_DELETER, "KB_DELETE");
        TYPE_MAP.put(CozeNodeType.IMAGE_GENERATE, "IMAGE_GEN");
    }

    /** 翻译整张画布。 */
    public static WorkflowDefinition translate(CozeCanvasModels.Canvas canvas) {
        WorkflowDefinition def = new WorkflowDefinition();
        def.setId("coze-" + System.identityHashCode(canvas));
        List<NodeDefinition> nodes = new ArrayList<>();
        List<WorkflowDefinition.Edge> edges = new ArrayList<>();

        // 顶层节点：Start 节点即内部 START；OutputEmitter 也映射为 END（对话流输出）
        for (CanvasNode cn : canvas.nodes) {
            nodes.add(translateNode(cn));
        }
        for (CanvasEdge ce : canvas.edges) {
            WorkflowDefinition.Edge edge = new WorkflowDefinition.Edge(ce.sourceNodeID, ce.targetNodeID);
            if (ce.sourcePortID != null && !ce.sourcePortID.isBlank()
                    && !"out".equals(ce.sourcePortID)) {
                edge.setSourcePort(ce.sourcePortID);
            }
            edges.add(edge);
        }

        def.setNodes(nodes);
        def.setEdges(edges);
        return def;
    }

    /** 单节点翻译：Coze 节点 → 内部 NodeDefinition。 */
    public static NodeDefinition translateNode(CanvasNode cn) {
        String cozeKey = CozeNodeType.fromCanvasType(cn.type);
        String internalType = TYPE_MAP.getOrDefault(cozeKey, cozeKey);
        NodeData data = cn.data;

        // LLM 节点使用子类型（多态序列化依赖具体类型）
        NodeDefinition def = "LLM".equals(internalType)
                ? new cn.aip.workflow.nodes.base.LLMNodeDefinition()
                : new NodeDefinition(NodeType.valueOf(internalType));
        def.setId(cn.id);
        if (data != null && data.nodeMeta != null) {
            def.setName(data.nodeMeta.title);
            def.setDescription(data.nodeMeta.description);
        } else {
            def.setName(internalType);
        }

        if (data == null) {
            return def;
        }

        // 输出变量 → 内部 outputParams
        for (OutputVariable v : defaultList(data.outputs)) {
            ParamDef p = new ParamDef(v.name, paramTypeOf(v.type));
            p.setRequired(Boolean.TRUE.equals(v.required));
            p.setDescription(v.description);
            p.setDefaultValue(v.defaultValue);
            def.addOutput(p);
        }

        NodeInputs inputs = data.inputs;
        if (inputs != null) {
            // 输入参数：Coze 引用/字面量 → 内部 upstreamRef/defaultValue
            for (InputParameter param : defaultList(inputs.inputParameters)) {
                ParamDef p = new ParamDef(param.name, ParamType.OBJECT);
                applyBlockInput(p, param.input);
                def.addInput(p);
            }
            // 结束节点「返回文本」：回答内容模板作为 content 入参（返回变量模式忽略 content）
            if ("useAnswerContent".equals(inputs.terminatePlan) && inputs.content != null) {
                ParamDef content = new ParamDef("content", ParamType.STRING);
                applyBlockInput(content, inputs.content);
                def.addInput(content);
            }
            // 插件节点：apiParam 标识 → pluginId/toolName 入参（执行器据此查插件工具）
            if (def.getType() == NodeType.PLUGIN && inputs.apiParam != null) {
                for (InputParameter param : defaultList(inputs.apiParam)) {
                    String text = refOrLiteralExpr(param);
                    switch (param.name) {
                        case "pluginID" -> def.addInput(ParamDef.of("pluginId", ParamType.STRING, true, "插件ID").setDefaultValue(text));
                        case "apiName" -> def.addInput(ParamDef.of("toolName", ParamType.STRING, true, "工具名称").setDefaultValue(text));
                        default -> { /* apiID/pluginName/pluginVersion 冗余，工具由 pluginId+toolName 定位 */ }
                    }
                }
            }
            // 异常处理
            applyErrorPolicy(def, inputs.settingOnError);
            // 大模型参数（llmParam 列表 → LLMNodeDefinition 字段）
            applyLlmParam(def, cn, inputs.llmParam);
            // 选择器分支（conditions → SWITCH conditions）
            applySelector(def, inputs.branches);
            // HTTP
            applyHttp(def, inputs.httpMethod);
            // 代码
            applyCode(def, inputs.code);
            // 循环
            applyLoop(def, inputs.loop, cn);
        }

        // 内嵌块（LOOP/BATCH 的 blocks + edges）
        if (cn.blocks != null && !cn.blocks.isEmpty()) {
            List<NodeDefinition> blocks = new ArrayList<>();
            for (CanvasNode block : cn.blocks) {
                blocks.add(translateNode(block));
            }
            def.setBlocks(blocks);
            List<WorkflowDefinition.Edge> blockEdges = new ArrayList<>();
            for (CanvasEdge be : defaultList(cn.edges)) {
                WorkflowDefinition.Edge edge = new WorkflowDefinition.Edge(be.sourceNodeID, be.targetNodeID);
                if (be.sourcePortID != null && !be.sourcePortID.isBlank()) {
                    edge.setSourcePort(be.sourcePortID);
                }
                blockEdges.add(edge);
            }
            def.setBlockEdges(blockEdges);
        }

        return def;
    }

    /** Coze 值表达式 → 内部 upstreamRef / defaultValue。 */
    private static void applyBlockInput(ParamDef target, BlockInput input) {
        // 扁平值表达式（Coze BlockInput.create()：{type:'literal', content}，无 value 层）
        if (input != null && input.value == null && input.content != null) {
            target.setDefaultValue(input.content);
            return;
        }
        if (input == null || input.value == null) {
            return;
        }
        BlockInputValue value = input.value;
        if ("ref".equals(value.type) && value.content instanceof Map<?, ?> ref) {
            String blockId = String.valueOf(ref.get("blockID"));
            String name = String.valueOf(ref.get("name"));
            StringBuilder sb = new StringBuilder("node.").append(blockId).append(".").append(name);
            Object path = ref.get("path");
            if (path instanceof List<?> segments) {
                for (Object seg : segments) {
                    sb.append('.').append(seg);
                }
            }
            target.setUpstreamRef(sb.toString());
        } else {
            // literal：字面量/模板文本
            target.setDefaultValue(value.content);
        }
    }

    private static void applyErrorPolicy(NodeDefinition def, SettingOnError soe) {
        if (soe == null || !Boolean.TRUE.equals(soe.switchField) && soe.processType == null) {
            return;
        }
        cn.aip.workflow.nodes.ErrorPolicy policy = cn.aip.workflow.nodes.ErrorPolicy.defaults();
        Integer processType = soe.processType;
        if (processType != null) {
            policy.setFailureMode(switch (processType) {
                case 2 -> cn.aip.workflow.nodes.ErrorPolicy.FailureMode.RETURN_PRESET;
                case 3 -> cn.aip.workflow.nodes.ErrorPolicy.FailureMode.EXCEPTION_BRANCH;
                default -> cn.aip.workflow.nodes.ErrorPolicy.FailureMode.ABORT;
            });
        }
        if (soe.retryTimes != null && soe.retryTimes > 0) {
            policy.setRetryCount(soe.retryTimes.intValue());
        }
        if (soe.timeoutMs != null && soe.timeoutMs > 0) {
            policy.setOverallTimeoutSec((int) Math.min(soe.timeoutMs / 1000, 600));
        }
        // dataOnErr 的 JSON 由执行期解析后填入 presetOutput
        def.setErrorPolicy(policy);
    }

    @SuppressWarnings("unchecked")
    private static void applyLlmParam(NodeDefinition def, CanvasNode cn, List<Map<String, Object>> llmParam) {
        if (llmParam == null || llmParam.isEmpty() || !(def instanceof cn.aip.workflow.nodes.base.LLMNodeDefinition llm)) {
            return;
        }
        for (Map<String, Object> item : llmParam) {
            String name = String.valueOf(item.get("name"));
            Map<String, Object> input = (Map<String, Object>) item.get("input");
            // input.value = BlockInputValue {type, content}
            Object content = null;
            if (input != null && input.get("value") instanceof Map<?, ?> valueMap) {
                content = valueMap.get("content");
            }
            String text = content == null ? "" : String.valueOf(content);
            switch (name) {
                case "prompt" -> llm.setUserPrompt(text);
                case "systemPrompt" -> llm.setSystemPrompt(text);
                // Coze 画布字段是 modleName（上游拼写错误，前后端一致）；执行器按 id 或 model 名双重解析
                case "modleName", "modelName" -> llm.setModelId(text);
                default -> { /* enableChatHistory / chatHistoryRound 等暂存 */ }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void applySelector(NodeDefinition def, List<SelectorBranch> branches) {
        if (branches == null || branches.isEmpty()) {
            return;
        }
        List<String> conditions = new ArrayList<>();
        for (SelectorBranch branch : branches) {
            if (branch.condition == null || branch.condition.conditions == null) {
                continue;
            }
            List<String> parts = new ArrayList<>();
            for (var cond : branch.condition.conditions) {
                if (cond.left == null) {
                    continue;
                }
                String left = refOrLiteralExpr(cond.left);
                String right = cond.right == null ? "" : refOrLiteralExpr(cond.right);
                parts.add(left + " " + operatorSymbol(cond.operator) + " " + right);
            }
            String logic = branch.condition.logic != null && branch.condition.logic == 2 ? "&&" : "||";
            conditions.add(String.join(" " + logic + " ", parts));
        }
        def.addInput(new ParamDef("conditions", ParamType.ARRAY).setDefaultValue(conditions));
    }

    /** Param → 模板表达式（ref 取引用键、字面量取文本）。 */
    private static String refOrLiteralExpr(InputParameter param) {
        // 扁平值表达式（Coze BlockInput.create()：{type:'literal', content}，无 value 层）
        if (param.input != null && param.input.value == null && param.input.content != null) {
            return String.valueOf(param.input.content);
        }
        if (param.input != null && param.input.value != null) {
            BlockInputValue value = param.input.value;
            if ("ref".equals(value.type) && value.content instanceof Map<?, ?> ref) {
                String blockId = String.valueOf(ref.get("blockID"));
                String name = String.valueOf(ref.get("name"));
                return "{{node." + blockId + "." + name + "}}";
            }
            return String.valueOf(value.content);
        }
        return "";
    }

    private static String operatorSymbol(Integer operator) {
        if (operator == null) {
            return "==";
        }
        return switch (operator) {
            case 1 -> "==";
            case 2 -> "!=";
            case 3 -> "长度>";
            case 4 -> "长度>=";
            case 5 -> "长度<";
            case 6 -> "长度<=";
            case 7 -> "包含";
            case 8 -> "不包含";
            case 9 -> "为空";
            case 10 -> "不为空";
            case 11 -> "为真";
            case 12 -> "为假";
            case 13 -> ">";
            case 14 -> ">=";
            case 15 -> "<";
            case 16 -> "<=";
            default -> "==";
        };
    }

    private static void applyHttp(NodeDefinition def, Map<String, Object> http) {
        if (http == null) {
            return;
        }
        Object method = http.get("method");
        if (method != null) {
            def.addInput(new ParamDef("method", ParamType.STRING).setDefaultValue(String.valueOf(method)));
        }
        Object url = http.get("url");
        if (url != null) {
            def.addInput(new ParamDef("url", ParamType.STRING).setDefaultValue(String.valueOf(url)));
        }
    }

    private static void applyCode(NodeDefinition def, Map<String, Object> code) {
        if (code == null) {
            return;
        }
        Object language = code.get("language");
        Object content = code.get("code");
        if (language != null || content != null) {
            def.addInput(new ParamDef("language", ParamType.STRING).setDefaultValue(
                    language == null ? "python" : String.valueOf(language)));
            def.addInput(new ParamDef("code", ParamType.STRING).setDefaultValue(
                    content == null ? "" : String.valueOf(content)));
        }
    }

    private static void applyLoop(NodeDefinition def, Map<String, Object> loop, CanvasNode cn) {
        if (loop == null) {
            return;
        }
        Object loopType = loop.get("loopType");
        Object loopCount = loop.get("loopCount");
        if (loopType != null) {
            def.addInput(new ParamDef("loopType", ParamType.STRING).setDefaultValue(String.valueOf(loopType)));
        }
        if (loopCount instanceof Map<?, ?> countInput) {
            Object valueObj = countInput.get("value");
            Object content = valueObj instanceof Map<?, ?> v ? v.get("content") : null;
            def.addInput(new ParamDef("loopCount", ParamType.INTEGER).setDefaultValue(content));
        }
    }

    /** Coze VariableType → 内部 ParamType。 */
    private static ParamType paramTypeOf(String cozeType) {
        if (cozeType == null) {
            return ParamType.STRING;
        }
        return switch (cozeType) {
            case "integer" -> ParamType.INTEGER;
            case "float" -> ParamType.NUMBER;
            case "boolean" -> ParamType.BOOLEAN;
            case "object" -> ParamType.OBJECT;
            case "list" -> ParamType.ARRAY;
            default -> ParamType.STRING;
        };
    }

    private static <T> List<T> defaultList(List<T> list) {
        return list == null ? List.of() : list;
    }
}
