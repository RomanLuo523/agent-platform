package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcWorkflowRun;
import cn.aip.aigc.biz.mapper.AigcWorkflowRunMapper;
import cn.aip.aigc.biz.service.AigcWorkflowRunService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * 工作流运行记录服务实现。
 *
 * @author agent-platform Team
 * @since 2026/11/27
 */
@Primary
@Service
public class AigcWorkflowRunServiceImpl extends ServiceImpl<AigcWorkflowRunMapper, AigcWorkflowRun> implements AigcWorkflowRunService {
}
