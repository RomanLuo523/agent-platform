package cn.aip.aigc.biz.mapper;

import cn.aip.aigc.biz.entity.AigcWorkflowRun;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 工作流运行记录数据访问接口。
 *
 * @author agent-platform Team
 * @since 2026/11/27
 */
@Mapper
public interface AigcWorkflowRunMapper extends BaseMapper<AigcWorkflowRun> {
}
