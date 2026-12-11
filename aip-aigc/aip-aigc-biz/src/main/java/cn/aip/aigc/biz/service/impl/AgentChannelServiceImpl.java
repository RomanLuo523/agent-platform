package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcAgentChannel;
import cn.aip.aigc.biz.mapper.AgentChannelMapper;
import cn.aip.aigc.biz.service.AgentChannelService;
import cn.aip.aigc.biz.service.channel.AgentChannelTypes;
import cn.aip.aigc.biz.service.channel.AgentChannelVerifier;
import cn.aip.common.exception.BizException;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Agent 发布渠道服务实现（批次④）。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AgentChannelServiceImpl extends ServiceImpl<AgentChannelMapper, AigcAgentChannel>
        implements AgentChannelService {

    private final AgentChannelVerifier verifier;
    private final ObjectMapper objectMapper;

    @Override
    public AigcAgentChannel upsert(AigcAgentChannel payload) {
        if (!AgentChannelTypes.isSupported(payload.getChannelType())) {
            throw new BizException("CHANNEL_TYPE_INVALID", "不支持的渠道类型: " + payload.getChannelType());
        }
        if (payload.getAgentId() == null || payload.getAgentId().isBlank()) {
            throw new BizException("CHANNEL_AGENT_REQUIRED", "agentId 不能为空");
        }
        AigcAgentChannel target;
        if (payload.getId() != null && !payload.getId().isBlank()) {
            target = getById(payload.getId());
            if (target == null) {
                throw new BizException("CHANNEL_NOT_FOUND", "渠道配置不存在: " + payload.getId());
            }
        } else {
            target = lambdaQuery()
                    .eq(AigcAgentChannel::getAgentId, payload.getAgentId())
                    .eq(AigcAgentChannel::getChannelType, payload.getChannelType())
                    .one();
            if (target == null) {
                target = new AigcAgentChannel();
                target.setAgentId(payload.getAgentId());
                target.setChannelType(payload.getChannelType());
                target.setBindStatus("PENDING");
            }
        }
        target.setEnabled(payload.getEnabled() == null ? 1 : payload.getEnabled());
        boolean configChanged = payload.getConfigJson() != null
                && !payload.getConfigJson().equals(target.getConfigJson());
        if (payload.getConfigJson() != null) {
            target.setConfigJson(payload.getConfigJson());
        }
        // 配置变更后回到待绑定，需重新校验
        if (configChanged) {
            target.setBindStatus("PENDING");
            target.setBindError(null);
        }
        saveOrUpdate(target);
        return target;
    }

    @Override
    public AigcAgentChannel verify(String id) {
        AigcAgentChannel channel = getById(id);
        if (channel == null) {
            throw new BizException("CHANNEL_NOT_FOUND", "渠道配置不存在: " + id);
        }
        AgentChannelVerifier.VerifyResult result =
                verifier.verify(channel.getChannelType(), parseConfig(channel.getConfigJson()));
        // 显式写 NULL：updateById 默认跳过 null 字段，残留的旧 bind_error 会在成功后仍被展示
        lambdaUpdate()
                .eq(AigcAgentChannel::getId, id)
                .set(AigcAgentChannel::getBindStatus, result.bindStatus())
                .set(AigcAgentChannel::getBindError, result.bindError())
                .update();
        channel.setBindStatus(result.bindStatus());
        channel.setBindError(result.bindError());
        log.info("渠道凭证校验完成，id={}, channelType={}, status={}", id, channel.getChannelType(), result.bindStatus());
        return channel;
    }

    /** 渠道配置 JSON → 扁平字符串 Map，失败按空配置处理（由校验器报缺字段）。 */
    private Map<String, String> parseConfig(String configJson) {
        if (configJson == null || configJson.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> raw = objectMapper.readValue(configJson, new TypeReference<>() {
            });
            Map<String, String> config = new LinkedHashMap<>();
            raw.forEach((key, value) -> {
                if (value != null) {
                    config.put(key, String.valueOf(value));
                }
            });
            return config;
        } catch (Exception ex) {
            log.warn("渠道配置解析失败，按空配置处理: {}", ex.getMessage());
            return Map.of();
        }
    }
}
