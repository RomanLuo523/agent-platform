package cn.aip.workflow.runtime;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.workflow.WorkflowJson;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 工作流工具化实现 — 每个已发布工作流一个 ToolCallback。
 *
 * <p>工具名 = workflow_ + 拼音净化 + 短哈希；描述照 Coze 建议（清晰的名称与描述
 * 帮助大模型理解功能）；inputSchema 由 START 输入参数生成；call → 运行时
 * invoke(发布快照) → END 输出 JSON 返回。
 */
@Component
@Slf4j
public class WorkflowToolProviderImpl implements cn.aip.core.runtime.workflow.WorkflowToolProvider {

    private final WorkflowRuntimeService runtimeService;

    public WorkflowToolProviderImpl(WorkflowRuntimeService runtimeService) {
        this.runtimeService = runtimeService;
    }

    @Override
    public List<ToolCallback> buildToolCallbacks(List<AigcWorkflow> workflows) {
        List<ToolCallback> callbacks = new ArrayList<>();
        for (AigcWorkflow workflow : workflows) {
            try {
                if (!"PUBLISHED".equals(workflow.getStatus())
                        || workflow.getPublishedDefinitionJson() == null) {
                    continue;
                }
                callbacks.add(new WorkflowToolCallback(workflow, runtimeService));
            } catch (Exception ex) {
                log.warn("工作流工具化失败，跳过，workflowId={}", workflow.getId(), ex);
            }
        }
        return callbacks;
    }

    /** 工具名净化：workflow_ 前缀 + 名称中的英数字（中文剥离）+ 哈希后缀保证唯一。 */
    static String toolName(String workflowName, String workflowId) {
        String latin = (workflowName == null ? "" : workflowName)
                .replaceAll("[^a-zA-Z0-9]+", "_").toLowerCase();
        if (latin.isBlank() || "_".equals(latin)) {
            latin = "wf";
        }
        String hash = Integer.toHexString(Math.abs(
                (workflowId == null ? "" : workflowId).hashCode()));
        if (hash.length() > 8) {
            hash = hash.substring(0, 8);
        }
        String name = ("workflow_" + latin + "_" + hash).replaceAll("_+", "_");
        return name.length() > 64 ? name.substring(0, 64) : name;
    }

    /** 单个工作流的工具回调。 */
    static class WorkflowToolCallback implements ToolCallback {

        private final AigcWorkflow workflow;
        private final WorkflowRuntimeService runtimeService;
        private final ToolDefinition definition;

        WorkflowToolCallback(AigcWorkflow workflow, WorkflowRuntimeService runtimeService) {
            this.workflow = workflow;
            this.runtimeService = runtimeService;
            this.definition = buildDefinition(workflow);
        }

        private ToolDefinition buildDefinition(AigcWorkflow wf) {
            StringBuilder desc = new StringBuilder("执行工作流「")
                    .append(wf.getName()).append("」。");
            if (wf.getDescription() != null && !wf.getDescription().isBlank()) {
                desc.append(wf.getDescription()).append("。");
            }
            desc.append("入参：");
            try {
                WorkflowDefinition def = WorkflowJson.WORKFLOW_MAPPER.readValue(
                        wf.getPublishedDefinitionJson(), WorkflowDefinition.class);
                NodeDefinition start = def.getNodes().stream()
                        .filter(n -> n.getType() == NodeType.START).findFirst().orElse(null);
                if (start != null) {
                    for (ParamDef param : start.getOutputParams()) {
                        desc.append(param.getName())
                                .append("(").append(param.getParamType()).append(")")
                                .append(param.isRequired() ? "[必填]" : "")
                                .append(param.getDescription() == null ? "" : "：" + param.getDescription())
                                .append("；");
                    }
                }
            } catch (Exception ex) {
                log.warn("解析工作流入参失败，workflowId={}", wf.getId(), ex);
            }
            return ToolDefinition.builder()
                    .name(toolName(wf.getName(), wf.getId()))
                    .description(desc.toString())
                    .inputSchema(buildSchema(wf))
                    .build();
        }

        private String buildSchema(AigcWorkflow wf) {
            StringBuilder schema = new StringBuilder("{\"type\":\"object\",\"properties\":{");
            List<String> required = new ArrayList<>();
            try {
                WorkflowDefinition def = WorkflowJson.WORKFLOW_MAPPER.readValue(
                        wf.getPublishedDefinitionJson(), WorkflowDefinition.class);
                NodeDefinition start = def.getNodes().stream()
                        .filter(n -> n.getType() == NodeType.START).findFirst().orElse(null);
                if (start != null) {
                    for (ParamDef param : start.getOutputParams()) {
                        schema.append("\"").append(param.getName()).append("\":{\"type\":\"")
                                .append(jsonType(param.getParamType())).append("\"");
                        if (param.getDescription() != null) {
                            schema.append(",\"description\":\"")
                                    .append(param.getDescription().replace("\"", "'")).append("\"");
                        }
                        schema.append("}");
                        if (param.isRequired()) {
                            required.add(param.getName());
                        }
                        if (param != start.getOutputParams().get(start.getOutputParams().size() - 1)) {
                            schema.append(",");
                        }
                    }
                }
            } catch (Exception ex) {
                log.warn("生成工作流 schema 失败，workflowId={}", wf.getId(), ex);
            }
            schema.append("}");
            if (!required.isEmpty()) {
                schema.append(",\"required\":[").append(required.stream()
                        .map(r -> "\"" + r + "\"").reduce((a, b) -> a + "," + b).orElse("")).append("]");
            }
            schema.append("}");
            return schema.toString();
        }

        private String jsonType(ParamDef.ParamType type) {
            if (type == null) {
                return "string";
            }
            return switch (type) {
                case INTEGER -> "integer";
                case NUMBER -> "number";
                case BOOLEAN -> "boolean";
                case OBJECT, ARRAY, FILE, IMAGE -> "object";
                default -> "string";
            };
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public String call(String toolInput) {
            long startTime = System.currentTimeMillis();
            try {
                JsonNode inputs = WorkflowJson.WORKFLOW_MAPPER.readTree(toolInput);
                Map<String, Object> args = WorkflowJson.WORKFLOW_MAPPER.convertValue(inputs, Map.class);
                Map<String, Object> outputs = runtimeService.runSubflow(
                        workflow.getId(), true, args, new cn.aip.workflow.nodes.ExecutionContext());
                runtimeService.recordAgentRun(workflow, args, outputs,
                        System.currentTimeMillis() - startTime, null);
                // 返回 END 输出 JSON
                return WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(outputs);
            } catch (Exception ex) {
                log.warn("工作流工具调用失败，workflowId={}", workflow.getId(), ex);
                runtimeService.recordAgentRun(workflow, Map.of(), null,
                        System.currentTimeMillis() - startTime, ex.getMessage());
                return "{\"isSuccess\":false,\"errorBody\":\"" + ex.getMessage() + "\"}";
            }
        }
    }
}
