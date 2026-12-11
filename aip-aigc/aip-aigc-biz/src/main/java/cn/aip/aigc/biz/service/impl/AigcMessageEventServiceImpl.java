package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcMessageEvent;
import cn.aip.aigc.biz.mapper.AigcMessageEventMapper;
import cn.aip.aigc.biz.service.AigcMessageEventService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 消息事件 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/4/6
 */
@Primary
@Service
public class AigcMessageEventServiceImpl extends ServiceImpl<AigcMessageEventMapper, AigcMessageEvent>
        implements AigcMessageEventService {
}
