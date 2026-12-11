package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcMessage;
import cn.aip.aigc.biz.mapper.AigcMessageMapper;
import cn.aip.aigc.biz.service.AigcMessageService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 消息 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcMessageServiceImpl extends ServiceImpl<AigcMessageMapper, AigcMessage> implements AigcMessageService {
}
