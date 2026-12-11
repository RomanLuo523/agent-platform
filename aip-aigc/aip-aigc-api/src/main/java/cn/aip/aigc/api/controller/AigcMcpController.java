package cn.aip.aigc.api.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import cn.aip.aigc.biz.entity.AigcMcp;
import cn.aip.aigc.biz.event.McpConfigChangedEvent;
import cn.aip.aigc.biz.service.AigcMcpService;
import cn.aip.common.core.ApiResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * MCP 管理控制器。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@SaCheckPermission("aigc:mcp:list")
@RestController
@RequestMapping("/api/v1/aigc/mcp")
@RequiredArgsConstructor
@Slf4j
public class AigcMcpController {

    private final AigcMcpService aigcMcpService;
    private final ApplicationEventPublisher eventPublisher;

    @GetMapping
    public ApiResponse<List<AigcMcp>> list() {
        List<AigcMcp> mcps = aigcMcpService.lambdaQuery().orderByDesc(AigcMcp::getCreateTime).list();
        // headers/mcpJson 可能携带鉴权凭证，出参一律脱敏
        mcps.forEach(this::maskSecrets);
        return ApiResponse.success(mcps);
    }

    @GetMapping("/{id}")
    public ApiResponse<AigcMcp> detail(@PathVariable("id") String id) {
        AigcMcp mcp = aigcMcpService.getById(id);
        if (mcp != null) {
            maskSecrets(mcp);
        }
        return ApiResponse.success(mcp);
    }

    @PostMapping
    public ApiResponse<Boolean> create(@RequestBody AigcMcp mcp) {
        log.info("新增MCP配置，name={}", mcp.getName());
        return ApiResponse.success(aigcMcpService.save(mcp));
    }

    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id, @RequestBody AigcMcp mcp) {
        mcp.setId(id);
        // 掩码/空白表示未修改，保留库中原值
        AigcMcp existing = aigcMcpService.getById(id);
        if (existing != null) {
            mcp.setHeaders(cn.aip.common.core.crypto.SecretMasker.resolveIncoming(mcp.getHeaders(), existing.getHeaders()));
            mcp.setMcpJson(cn.aip.common.core.crypto.SecretMasker.resolveIncoming(mcp.getMcpJson(), existing.getMcpJson()));
        }
        log.info("更新MCP配置，id={}", id);
        boolean updated = aigcMcpService.updateById(mcp);
        // 通知运行时立即停用旧连接（主动暂停），下次调用按新配置重建
        eventPublisher.publishEvent(new McpConfigChangedEvent(id));
        return ApiResponse.success(updated);
    }

    /** 凭证字段脱敏。 */
    private void maskSecrets(AigcMcp mcp) {
        mcp.setHeaders(cn.aip.common.core.crypto.SecretMasker.mask(mcp.getHeaders()));
        mcp.setMcpJson(cn.aip.common.core.crypto.SecretMasker.mask(mcp.getMcpJson()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> remove(@PathVariable("id") String id) {
        log.info("删除MCP配置，id={}", id);
        boolean removed = aigcMcpService.removeById(id);
        eventPublisher.publishEvent(new McpConfigChangedEvent(id));
        return ApiResponse.success(removed);
    }
}
