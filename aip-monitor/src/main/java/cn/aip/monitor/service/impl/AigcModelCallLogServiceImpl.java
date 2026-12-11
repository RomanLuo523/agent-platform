package cn.aip.monitor.service.impl;

import cn.aip.monitor.entity.AigcModelCallLog;
import cn.aip.monitor.mapper.AigcModelCallLogMapper;
import cn.aip.monitor.service.AigcModelCallLogService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 模型调用日志 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/9/26
 */
@Primary
@Service
public class AigcModelCallLogServiceImpl
        extends ServiceImpl<AigcModelCallLogMapper, AigcModelCallLog>
        implements AigcModelCallLogService {
}
