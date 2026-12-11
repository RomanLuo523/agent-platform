package cn.aip.aigc.biz.mapper;

import cn.aip.aigc.biz.entity.AigcVectorStore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 向量库 Mapper。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Mapper
public interface AigcVectorStoreMapper extends BaseMapper<AigcVectorStore> {
}
