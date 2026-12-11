package cn.aip.aigc.biz.mapper;

import cn.aip.aigc.biz.entity.AigcPrompt;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 提示词 Mapper。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Mapper
public interface AigcPromptMapper extends BaseMapper<AigcPrompt> {
}
