package cn.aip.aigc.biz.service;

import cn.aip.aigc.biz.entity.AigcAgentChannel;
import com.baomidou.mybatisplus.spring.service.IService;

/**
 * Agent 发布渠道服务（批次④）。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
public interface AgentChannelService extends IService<AigcAgentChannel> {

    /** 创建或更新渠道配置：有 id 按 id 更新，否则按 agentId+channelType 唯一定位。 */
    AigcAgentChannel upsert(AigcAgentChannel payload);

    /** 校验渠道凭证有效性并落库 bind_status/bind_error。 */
    AigcAgentChannel verify(String id);
}
