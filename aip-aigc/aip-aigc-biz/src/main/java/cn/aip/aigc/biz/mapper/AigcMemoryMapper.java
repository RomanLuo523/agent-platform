package cn.aip.aigc.biz.mapper;

import cn.aip.aigc.biz.entity.AigcMemory;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * Agent 长期记忆 Mapper。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Mapper
public interface AigcMemoryMapper extends BaseMapper<AigcMemory> {
}
