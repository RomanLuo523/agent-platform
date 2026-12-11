package cn.aip.aigc.api.controller;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import cn.aip.common.core.ApiResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 插件被引用处查询控制器（§9 S5，删除保护用）。
 *
 * <p>路径对齐规范 {@code /api/v1/aigc/plugins}；插件 CRUD 本体在
 * {@link PluginController}（{@code /api/v1/plugin}）。权限策略与 PluginController
 * 一致（登录即可，无独立权限码）。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/11
 */
@RestController
@RequestMapping("/api/v1/aigc/plugins")
@RequiredArgsConstructor
@Slf4j
public class AigcPluginUsageController {

    private final AigcWorkflowService aigcWorkflowService;

    /** 引用项（id + 名称）。 */
    public record UsageRef(String id, String name) {
    }

    /** 插件引用统计。 */
    public record PluginUsage(List<UsageRef> agents, List<UsageRef> workflows) {
    }

    /**
     * 插件被引用处：扫描工作流画布「插件」节点（节点入参 pluginId，存于
     * definitionJson 与发布快照）。引用键为 JSON 串值形式精确匹配，避免 LIKE 误报。
     */
    @GetMapping("/{id}/usage")
    public ApiResponse<PluginUsage> usage(@PathVariable("id") String id) {
        String marker = "\"" + id + "\"";
        List<UsageRef> workflows = aigcWorkflowService.lambdaQuery()
                .and(w -> w.like(AigcWorkflow::getDefinitionJson, id)
                        .or().like(AigcWorkflow::getPublishedDefinitionJson, id))
                .list().stream()
                .filter(wf -> contains(wf.getDefinitionJson(), marker)
                        || contains(wf.getPublishedDefinitionJson(), marker))
                .map(wf -> new UsageRef(wf.getId(), wf.getName()))
                .toList();
        // TODO aigc_agent.metaJson 暂无插件引用键（Agent 仅挂 knowledgeIds/skillIds/mcpIds/workflowIds），
        //  待 Agent 侧插件挂载能力落地后在此补充扫描
        List<UsageRef> agents = List.of();
        log.info("查询插件引用，pluginId={}, agents={}, workflows={}", id, agents.size(), workflows.size());
        return ApiResponse.success(new PluginUsage(agents, workflows));
    }

    private static boolean contains(String value, String marker) {
        return value != null && value.contains(marker);
    }
}
