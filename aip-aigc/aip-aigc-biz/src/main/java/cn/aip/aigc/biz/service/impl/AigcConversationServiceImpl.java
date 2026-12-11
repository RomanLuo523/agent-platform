package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcConversation;
import cn.aip.aigc.biz.mapper.AigcConversationMapper;
import cn.aip.aigc.biz.service.AigcConversationService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 对话窗口 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcConversationServiceImpl extends ServiceImpl<AigcConversationMapper, AigcConversation> implements AigcConversationService {
}
