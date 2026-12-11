package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcDocs;
import cn.aip.aigc.biz.mapper.AigcDocsMapper;
import cn.aip.aigc.biz.service.AigcDocsService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 文档 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcDocsServiceImpl extends ServiceImpl<AigcDocsMapper, AigcDocs> implements AigcDocsService {
}
