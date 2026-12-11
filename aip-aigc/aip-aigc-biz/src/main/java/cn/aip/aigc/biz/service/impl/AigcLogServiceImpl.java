package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcLog;
import cn.aip.aigc.biz.mapper.AigcLogMapper;
import cn.aip.aigc.biz.service.AigcLogService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 日志 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcLogServiceImpl extends ServiceImpl<AigcLogMapper, AigcLog> implements AigcLogService {
}
