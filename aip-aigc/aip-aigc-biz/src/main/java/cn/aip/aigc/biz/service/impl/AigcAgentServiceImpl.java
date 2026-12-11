package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcAgent;
import cn.aip.aigc.biz.mapper.AigcAgentMapper;
import cn.aip.aigc.biz.service.AigcAgentService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * Agent 服务实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcAgentServiceImpl extends ServiceImpl<AigcAgentMapper, AigcAgent> implements AigcAgentService {
}
