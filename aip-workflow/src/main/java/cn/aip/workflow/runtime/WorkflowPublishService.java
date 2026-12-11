package cn.aip.workflow.runtime;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.workflow.WorkflowJson;
import cn.aip.workflow.flow.WorkflowDefinition;
import org.springframework.stereotype.Component;

/**
 * 发布服务 — 校验 → 快照冻结 → 状态流转。
 *
 * <p>发布 = 把当前草稿 definition_json 冻结进 published_definition_json、
 * version+1、记录 versionNote；保存草稿不动快照（工具调用永远执行快照）。
 */
@Component
public class WorkflowPublishService {

    private final WorkflowValidationService validationService;

    public WorkflowPublishService(WorkflowValidationService validationService) {
        this.validationService = validationService;
    }

    /**
     * 发布：校验通过后冻结快照。校验失败抛 IllegalArgument（message=错误清单）。
     */
    public void publish(AigcWorkflow workflow, String versionNote) {
        if (versionNote == null || versionNote.isBlank()) {
            throw new IllegalArgumentException("版本描述必填");
        }
        WorkflowDefinition definition = parse(workflow.getDefinitionJson());
        definition.setId(workflow.getId());
        WorkflowValidationService.ValidationResult result = validationService.validate(definition);
        if (result.hasErrors()) {
            String messages = result.errors().stream()
                    .map(WorkflowValidationService.ValidationIssue::message)
                    .reduce((a, b) -> a + "；" + b)
                    .orElse("校验未通过");
            throw new IllegalArgumentException("校验未通过: " + messages);
        }
        workflow.setPublishedDefinitionJson(workflow.getDefinitionJson());
        workflow.setStatus("PUBLISHED");
        workflow.setVersion((workflow.getVersion() == null ? 1 : workflow.getVersion()) + 1);
        workflow.setVersionNote(versionNote);
    }

    /** 停用：工具立即不暴露。 */
    public void disable(AigcWorkflow workflow) {
        workflow.setStatus("DISABLED");
    }

    private WorkflowDefinition parse(String json) {
        try {
            return WorkflowJson.WORKFLOW_MAPPER.readValue(json, WorkflowDefinition.class);
        } catch (Exception ex) {
            throw new IllegalArgumentException("流程定义解析失败: " + ex.getMessage(), ex);
        }
    }
}
