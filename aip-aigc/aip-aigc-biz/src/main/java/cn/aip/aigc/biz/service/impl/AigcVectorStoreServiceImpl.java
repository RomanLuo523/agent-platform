package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcVectorStore;
import cn.aip.aigc.biz.mapper.AigcVectorStoreMapper;
import cn.aip.aigc.biz.service.AigcVectorStoreService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 向量库 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcVectorStoreServiceImpl extends ServiceImpl<AigcVectorStoreMapper, AigcVectorStore> implements AigcVectorStoreService {
}
