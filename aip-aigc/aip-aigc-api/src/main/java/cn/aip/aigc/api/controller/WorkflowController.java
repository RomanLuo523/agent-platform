package cn.aip.aigc.api.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.entity.AigcWorkflowRun;
import cn.aip.aigc.biz.service.AigcWorkflowRunService;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import cn.aip.common.core.ApiResponse;
import cn.aip.common.exception.BizException;
import cn.aip.workflow.WorkflowJson;
import cn.aip.workflow.catalog.WorkflowNodeCatalog;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.runtime.WorkflowPublishService;
import cn.aip.workflow.runtime.WorkflowRuntimeService;
import cn.aip.workflow.runtime.WorkflowValidationService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工作流控制器 — CRUD/发布/校验/节点目录/试运行/运行历史。
 */
@SaCheckPermission("aigc:workflow:list")
@RestController
@RequestMapping("/api/v1/workflow")
@RequiredArgsConstructor
@Slf4j
public class WorkflowController {

    private final AigcWorkflowService workflowService;
    private final AigcWorkflowRunService runService;
    private final WorkflowRuntimeService runtimeService;
    private final WorkflowPublishService publishService;
    private final WorkflowValidationService validationService;
    private final WorkflowNodeCatalog nodeCatalog;

    @GetMapping
    public ApiResponse<List<AigcWorkflow>> list() {
        return ApiResponse.success(workflowService.list(
                Wrappers.<AigcWorkflow>lambdaQuery().orderByDesc(AigcWorkflow::getUpdateTime)));
    }

    @GetMapping("/{id}")
    public ApiResponse<AigcWorkflow> detail(@PathVariable("id") String id) {
        return ApiResponse.success(workflowService.getById(id));
    }

    /** 创建：预置 Coze 画布格式的开始/结束节点（结构对齐 coze-studio 官方 entry_exit 示例）。 */
    @PostMapping
    public ApiResponse<AigcWorkflow> create(@RequestBody Map<String, String> body)
            throws com.fasterxml.jackson.core.JsonProcessingException {
        String name = body.getOrDefault("name", "");
        if (name.isBlank()) {
            throw new BizException("PARAM_INVALID", "工作流名称必填");
        }
        AigcWorkflow wf = new AigcWorkflow();
        wf.setName(name);
        wf.setDescription(body.get("description"));
        wf.setStatus("DRAFT");
        wf.setVersion(1);
        // 画布类型：1=对话流（画布内可使用对话流节点组，编辑器按 flow_mode 渲染）
        wf.setFlowMode("1".equals(body.getOrDefault("flowMode", "0")) ? 1 : 0);
        wf.setDefinitionJson(WorkflowJson.WORKFLOW_MAPPER.writeValueAsString(initialCanvas()));
        workflowService.save(wf);
        return ApiResponse.success(wf);
    }

    /** 初始画布：Start(1) → End(2)，节点数据结构与 Coze 编辑器注册表一致。 */
    private static Map<String, Object> initialCanvas() {
        // 开始节点：nodeMeta + outputs（供下游引用）+ trigger_parameters
        Map<String, Object> startData = new LinkedHashMap<>();
        startData.put("nodeMeta", Map.of(
                "title", "开始",
                "description", "工作流的起始节点，用于设定启动工作流需要的信息",
                "icon", "/flow-static/icons/start.png",
                "subTitle", ""));
        startData.put("outputs", List.of(Map.of(
                "name", "input",
                "type", "string",
                "required", false,
                "description", "工作流入参")));
        startData.put("trigger_parameters", List.of());
        Map<String, Object> start = new LinkedHashMap<>();
        start.put("id", "100001");
        start.put("type", "1");
        start.put("meta", Map.of("position", Map.of("x", 120, "y", 220)));
        start.put("data", startData);
        start.put("blocks", List.of());

        // 结束节点：inputParameters（值表达式支持 引用变量/固定值 切换）
        // + terminatePlan（返回变量模式）+ content（回答内容模板）
        Map<String, Object> outputParam = new LinkedHashMap<>();
        outputParam.put("name", "output");
        Map<String, Object> outputInput = new LinkedHashMap<>();
        outputInput.put("type", "string");
        outputInput.put("value", Map.of(
                "type", "literal",
                "content", "",
                "rawMeta", Map.of("type", 1)));
        outputParam.put("input", outputInput);
        Map<String, Object> endInputs = new LinkedHashMap<>();
        endInputs.put("inputParameters", List.of(outputParam));
        endInputs.put("terminatePlan", "returnVariables");
        endInputs.put("streamingOutput", false);
        endInputs.put("content", Map.of(
                "type", "string",
                "value", Map.of("type", "literal", "content", "")));
        Map<String, Object> endData = new LinkedHashMap<>();
        endData.put("nodeMeta", Map.of(
                "title", "结束",
                "description", "工作流的最终节点，用于返回工作流运行后的结果信息",
                "icon", "/flow-static/icons/end.png",
                "subTitle", ""));
        endData.put("inputs", endInputs);
        Map<String, Object> end = new LinkedHashMap<>();
        end.put("id", "100002");
        end.put("type", "2");
        end.put("meta", Map.of("position", Map.of("x", 560, "y", 220)));
        end.put("data", endData);
        end.put("blocks", List.of());

        Map<String, Object> canvas = new LinkedHashMap<>();
        canvas.put("nodes", List.of(start, end));
        canvas.put("edges", List.of(Map.of(
                "sourceNodeID", "100001",
                "targetNodeID", "100002",
                "sourcePortID", "")));
        canvas.put("versions", Map.of());
        return canvas;
    }

    /** 更新：名称/描述/草稿画布（不触碰发布快照与版本）。 */
    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id,
            @RequestBody AigcWorkflow payload) {
        AigcWorkflow existing = workflowService.getById(id);
        if (existing == null) {
            throw new BizException("WORKFLOW_NOT_FOUND", "工作流不存在");
        }
        existing.setName(payload.getName() == null ? existing.getName() : payload.getName());
        existing.setDescription(payload.getDescription() == null
                ? existing.getDescription() : payload.getDescription());
        if (payload.getDefinitionJson() != null) {
            existing.setDefinitionJson(payload.getDefinitionJson());
        }
        return ApiResponse.success(workflowService.updateById(existing));
    }

    /** 删除：级联删除运行记录（绑定解除由前端确认 + Agent 侧按 ID 失配自然失效）。 */
    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> delete(@PathVariable("id") String id) {
        runService.remove(Wrappers.<AigcWorkflowRun>lambdaQuery()
                .eq(AigcWorkflowRun::getWorkflowId, id));
        return ApiResponse.success(workflowService.removeById(id));
    }

    /** 发布/停用：校验 → 快照冻结 → 版本+1。 */
    @PostMapping("/{id}/publish")
    public ApiResponse<AigcWorkflow> publish(@PathVariable("id") String id,
            @RequestBody Map<String, String> body) {
        AigcWorkflow wf = workflowService.getById(id);
        if (wf == null) {
            throw new BizException("WORKFLOW_NOT_FOUND", "工作流不存在");
        }
        String action = body.getOrDefault("action", "PUBLISH");
        if ("DISABLE".equals(action)) {
            publishService.disable(wf);
        } else {
            publishService.publish(wf, body.get("versionNote"));
        }
        workflowService.updateById(wf);
        return ApiResponse.success(wf);
    }

    @PostMapping("/{id}/validate")
    public ApiResponse<WorkflowValidationService.ValidationResult> validate(
            @PathVariable("id") String id) {
        AigcWorkflow wf = workflowService.getById(id);
        if (wf == null) {
            throw new BizException("WORKFLOW_NOT_FOUND", "工作流不存在");
        }
        try {
            WorkflowDefinition definition = runtimeService.parseDefinitionAny(wf.getDefinitionJson());
            definition.setId(id);
            return ApiResponse.success(validationService.validate(definition));
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("画布定义解析失败，workflowId={}", id, ex);
            throw new BizException("WORKFLOW_VALIDATE_FAILED", "画布解析失败，请检查流程定义");
        }
    }

    @GetMapping("/catalog")
    public ApiResponse<List<WorkflowNodeCatalog.NodeCatalogItem>> catalog() {
        return ApiResponse.success(nodeCatalog.list());
    }

    /**
     * 试运行（SSE）：逐节点事件 + 落运行记录。
     * body.stopAtNodeId 非空时「试运行到本节点」（节点卡片上的 ▶）：跑到该节点即止，返回其输出。
     */
    @PostMapping(value = "/{id}/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> run(@PathVariable("id") String id,
            @RequestBody Map<String, Object> body) {
        AigcWorkflow wf = workflowService.getById(id);
        if (wf == null) {
            throw new BizException("WORKFLOW_NOT_FOUND", "工作流不存在");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> inputs = (Map<String, Object>) body.getOrDefault("inputs", Map.of());
        Object stopAt = body.get("stopAtNodeId");
        return runtimeService.streamRun(wf, inputs, null,
                stopAt == null || String.valueOf(stopAt).isBlank() ? null : String.valueOf(stopAt));
    }

    @GetMapping("/{id}/runs")
    public ApiResponse<List<AigcWorkflowRun>> runs(@PathVariable("id") String id) {
        return ApiResponse.success(runService.list(Wrappers.<AigcWorkflowRun>lambdaQuery()
                .eq(AigcWorkflowRun::getWorkflowId, id)
                .orderByDesc(AigcWorkflowRun::getCreateTime)
                .last("limit 50")));
    }
}
