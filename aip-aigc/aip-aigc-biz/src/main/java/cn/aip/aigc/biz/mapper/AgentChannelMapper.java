package cn.aip.aigc.biz.mapper;

import cn.aip.aigc.biz.entity.AigcAgentChannel;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * Agent 发布渠道 Mapper。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Mapper
public interface AgentChannelMapper extends BaseMapper<AigcAgentChannel> {
}
