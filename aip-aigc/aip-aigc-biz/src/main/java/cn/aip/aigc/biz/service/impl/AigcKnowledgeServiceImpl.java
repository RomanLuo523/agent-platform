package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcKnowledge;
import cn.aip.aigc.biz.mapper.AigcKnowledgeMapper;
import cn.aip.aigc.biz.service.AigcKnowledgeService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 知识库 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcKnowledgeServiceImpl extends ServiceImpl<AigcKnowledgeMapper, AigcKnowledge> implements AigcKnowledgeService {
}
