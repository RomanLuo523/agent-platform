package cn.aip.workflow.runtime;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.workflow.WorkflowJson;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.base.LLMNodeDefinition;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 发布校验服务 — features.md §6 的 13 条规则（ERROR 阻断发布 / WARNING 提示）。
 */
@Component
public class WorkflowValidationService {

    /** 只读系统变量名（与 VarAssignNodeExecutor.SYSTEM_VARS 一致）。 */
    private static final Set<String> SYSTEM_VARS = Set.of("userId", "conversationId", "runId");

    /** 校验问题。 */
    public record ValidationIssue(String nodeId, String level, String message) {
    }

    /** 校验结果。 */
    public record ValidationResult(List<ValidationIssue> errors, List<ValidationIssue> warnings) {
        public boolean hasErrors() {
            return !errors.isEmpty();
        }
    }

    private final AigcWorkflowLookup workflowLookup;

    public WorkflowValidationService(AigcWorkflowLookup workflowLookup) {
        this.workflowLookup = workflowLookup;
    }

    /** 便捷构造：直接用 AigcWorkflowService（IService.getById 天然匹配 lookup 接口）。 */
    @org.springframework.beans.factory.annotation.Autowired
    public WorkflowValidationService(
            cn.aip.aigc.biz.service.AigcWorkflowService workflowService) {
        this(workflowService::getById);
    }

    /** 子流程定义查询（跨流程引用检查用）。 */
    public interface AigcWorkflowLookup {
        AigcWorkflow getById(String id);
    }

    public ValidationResult validate(WorkflowDefinition definition) {
        List<ValidationIssue> errors = new ArrayList<>();
        List<ValidationIssue> warnings = new ArrayList<>();

        Map<String, NodeDefinition> nodes = new HashMap<>();
        Set<String> connected = new HashSet<>();
        Set<String> startIds = new HashSet<>();
        for (NodeDefinition node : definition.getNodes()) {
            nodes.put(node.getId(), node);
            if (node.getType() == NodeType.START) {
                startIds.add(node.getId());
            }
        }
        for (var edge : definition.getEdges()) {
            connected.add(edge.getFrom());
            connected.add(edge.getTo());
        }

        for (NodeDefinition node : definition.getNodes()) {
            // 规则1：未连接节点
            if (!startIds.contains(node.getId()) && !connected.contains(node.getId())) {
                errors.add(new ValidationIssue(node.getId(), "ERROR", "存在未连接的节点"));
            }
            // 规则3：LLM 未选模型
            if (node instanceof LLMNodeDefinition llm
                    && (llm.getModelId() == null || llm.getModelId().isBlank())) {
                errors.add(new ValidationIssue(node.getId(), "ERROR", "大模型节点未选择模型"));
            }
            // 规则11：END 无任何有效输入（内部风格 content 模板为空，或 Coze 风格 inputParameters 全空）
            if (node.getType() == NodeType.END) {
                boolean hasContent = node.getInputParams().stream()
                        .anyMatch(p -> "content".equals(p.getName())
                                && p.getDefaultValue() != null && !String.valueOf(p.getDefaultValue()).isBlank());
                // Coze 风格：inputParameters 带 ref 引用即有效
                boolean hasRefs = node.getInputParams().stream()
                        .anyMatch(p -> p.getUpstreamRef() != null && !p.getUpstreamRef().isBlank());
                if (!hasContent && !hasRefs) {
                    errors.add(new ValidationIssue(node.getId(), "ERROR", "结束节点内容为空"));
                }
            }
            // 规则10：VAR_ASSIGN 目标为系统变量
            if (node.getType() == NodeType.VAR_ASSIGN) {
                node.getInputParams().stream()
                        .filter(p -> "variableName".equals(p.getName()))
                        .map(ParamDef::getDefaultValue)
                        .filter(v -> v != null && SYSTEM_VARS.contains(String.valueOf(v)))
                        .forEach(v -> errors.add(new ValidationIssue(node.getId(), "ERROR",
                                "不允许对系统变量赋值: " + v)));
            }
            // 规则12：AGGREGATE 同组变量类型不一致（占位：V1 弱校验略过类型推导）
        }

        // 规则4/5：并行分叉汇聚与并行路径条件边（对齐 graph-core compile 硬约束，提前给用户反馈）
        validateParallel(definition, nodes, errors);

        // 规则6：条件边指向条件节点（SWITCH/INTENT 直连 SWITCH/INTENT）
        for (var edge : definition.getEdges()) {
            NodeDefinition from = nodes.get(edge.getFrom());
            NodeDefinition to = nodes.get(edge.getTo());
            if (from != null && to != null && edge.getSourcePort() != null
                    && (to.getType() == NodeType.SWITCH || to.getType() == NodeType.INTENT)) {
                errors.add(new ValidationIssue(from.getId(), "ERROR",
                        "条件节点不能直接连接另一个条件节点（需插入中间节点）"));
            }
        }

        // 规则7/8：跨流程循环引用与子流程存在性
        validateReferences(definition, nodes, errors, new HashSet<>());

        // 规则13：引用合法性——upstreamRef 指向的节点必须存在于画布
        for (NodeDefinition node : definition.getNodes()) {
            for (ParamDef param : node.getInputParams()) {
                String ref = param.getUpstreamRef();
                if (ref == null || ref.isBlank() || ref.startsWith("input.")
                        || ref.startsWith("var.") || ref.startsWith("sys.")) {
                    continue;
                }
                String refNodeId = ref.startsWith("node.") ? ref.substring("node.".length())
                        .split("\\.", 2)[0] : ref.split("\\.", 2)[0];
                if (!nodes.containsKey(refNodeId)) {
                    errors.add(new ValidationIssue(node.getId(), "ERROR",
                            "引用的节点不存在: " + refNodeId));
                }
            }
        }

        // 规则9：节点数上限
        if (definition.getNodes().size() > 1000) {
            errors.add(new ValidationIssue(null, "ERROR", "节点数量超出上限 1000"));
        }

        return new ValidationResult(errors, warnings);
    }

    private void validateParallel(WorkflowDefinition definition,
            Map<String, NodeDefinition> nodes, List<ValidationIssue> errors) {
        Map<String, List<String>> targetsBySource = new HashMap<>();
        for (var edge : definition.getEdges()) {
            targetsBySource.computeIfAbsent(edge.getFrom(), k -> new ArrayList<>()).add(edge.getTo());
        }
        for (Map.Entry<String, List<String>> entry : targetsBySource.entrySet()) {
            if (entry.getValue().size() > 1) {
                // 并行分叉：各分支必须汇聚到同一节点（沿下游找汇聚点，简化为直接后继的后继集合交集）
                Set<String> convergence = null;
                for (String target : entry.getValue()) {
                    Set<String> downstream = downstreamOf(target, definition, 2);
                    if (convergence == null) {
                        convergence = downstream;
                    } else {
                        convergence.retainAll(downstream);
                    }
                }
                if (convergence == null || convergence.isEmpty()) {
                    errors.add(new ValidationIssue(entry.getKey(), "ERROR",
                            "并行分叉未汇聚到同一节点"));
                }
            }
        }
    }

    /** 下游 N 层节点集合（含自身）。 */
    private Set<String> downstreamOf(String nodeId, WorkflowDefinition definition, int depth) {
        Set<String> result = new HashSet<>();
        result.add(nodeId);
        for (int i = 0; i < depth; i++) {
            Set<String> next = new HashSet<>(result);
            for (var edge : definition.getEdges()) {
                if (result.contains(edge.getFrom())) {
                    next.add(edge.getTo());
                }
            }
            result = next;
        }
        return result;
    }

    /** 跨流程引用 DFS：环检测 + 存在性检查。 */
    private void validateReferences(WorkflowDefinition definition, Map<String, NodeDefinition> nodes,
            List<ValidationIssue> errors, Set<String> visiting) {
        String selfId = definition.getId();
        if (selfId != null && !visiting.add(selfId)) {
            errors.add(new ValidationIssue(null, "ERROR", "存在跨流程循环引用"));
            return;
        }
        try {
            for (NodeDefinition node : nodes.values()) {
                String refId = subflowRef(node);
                if (refId == null) {
                    continue;
                }
                AigcWorkflow referenced = workflowLookup.getById(refId);
                if (referenced == null) {
                    errors.add(new ValidationIssue(node.getId(), "ERROR",
                            "引用的子流程不存在: " + refId));
                    continue;
                }
                WorkflowDefinition referencedDef = parseQuietly(referenced.getDefinitionJson());
                if (referencedDef != null) {
                    validateReferences(referencedDef,
                            nodeMapOf(referencedDef), errors, visiting);
                }
            }
        } finally {
            if (selfId != null) {
                visiting.remove(selfId);
            }
        }
    }

    private String subflowRef(NodeDefinition node) {
        if (node.getType() != NodeType.SUB_WORKFLOW && node.getType() != NodeType.LOOP
                && node.getType() != NodeType.BATCH) {
            return null;
        }
        return node.getInputParams().stream()
                .filter(p -> "workflowId".equals(p.getName()))
                .map(ParamDef::getDefaultValue)
                .filter(v -> v != null && !String.valueOf(v).isBlank())
                .map(String::valueOf)
                .findFirst().orElse(null);
    }

    private WorkflowDefinition parseQuietly(String json) {
        try {
            return WorkflowJson.WORKFLOW_MAPPER.readValue(json, WorkflowDefinition.class);
        } catch (Exception ex) {
            return null;
        }
    }

    private Map<String, NodeDefinition> nodeMapOf(WorkflowDefinition def) {
        Map<String, NodeDefinition> map = new HashMap<>();
        for (NodeDefinition node : def.getNodes()) {
            map.put(node.getId(), node);
        }
        return map;
    }
}
