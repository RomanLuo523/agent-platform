package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.mapper.AigcWorkflowMapper;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * 工作流定义服务实现。
 *
 * @author agent-platform Team
 * @since 2026/11/27
 */
@Primary
@Service
public class AigcWorkflowServiceImpl extends ServiceImpl<AigcWorkflowMapper, AigcWorkflow> implements AigcWorkflowService {
}
