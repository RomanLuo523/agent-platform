package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.mapper.AigcModelMapper;
import cn.aip.aigc.biz.service.AigcModelService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 模型 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcModelServiceImpl extends ServiceImpl<AigcModelMapper, AigcModel> implements AigcModelService {
}
