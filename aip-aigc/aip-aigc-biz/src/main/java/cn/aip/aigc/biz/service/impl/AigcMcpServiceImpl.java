package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcMcp;
import cn.aip.aigc.biz.mapper.AigcMcpMapper;
import cn.aip.aigc.biz.service.AigcMcpService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * MCP Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcMcpServiceImpl extends ServiceImpl<AigcMcpMapper, AigcMcp> implements AigcMcpService {
}
