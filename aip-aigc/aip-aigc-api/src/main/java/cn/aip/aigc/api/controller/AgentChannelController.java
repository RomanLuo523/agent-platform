package cn.aip.aigc.api.controller;

import cn.aip.aigc.biz.entity.AigcAgentChannel;
import cn.aip.aigc.biz.service.AgentChannelService;
import cn.aip.common.core.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Agent 发布渠道控制器（批次④）。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@RestController
@RequestMapping("/api/v1/agent-channel")
@RequiredArgsConstructor
@Slf4j
public class AgentChannelController {

    private final AgentChannelService agentChannelService;

    /** 查询指定 Agent 的渠道配置列表。 */
    @GetMapping
    public ApiResponse<List<AigcAgentChannel>> list(@RequestParam("agentId") String agentId) {
        return ApiResponse.success(agentChannelService.lambdaQuery()
                .eq(AigcAgentChannel::getAgentId, agentId)
                .orderByDesc(AigcAgentChannel::getCreateTime)
                .list());
    }

    /** 创建/更新渠道配置（按 agentId+channelType 唯一定位）。 */
    @PostMapping
    public ApiResponse<AigcAgentChannel> save(@RequestBody AigcAgentChannel payload) {
        log.info("保存发布渠道配置，agentId={}, channelType={}", payload.getAgentId(), payload.getChannelType());
        return ApiResponse.success(agentChannelService.upsert(payload));
    }

    /** 删除渠道配置。 */
    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> remove(@PathVariable("id") String id) {
        log.info("删除发布渠道配置，id={}", id);
        return ApiResponse.success(agentChannelService.removeById(id));
    }

    /** 校验渠道凭证有效性（真实换取厂商 token），返回更新后的绑定状态。 */
    @PostMapping("/{id}/verify")
    public ApiResponse<AigcAgentChannel> verify(@PathVariable("id") String id) {
        return ApiResponse.success(agentChannelService.verify(id));
    }
}
