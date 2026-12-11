package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcPlugin;
import cn.aip.aigc.biz.mapper.AigcPluginMapper;
import cn.aip.aigc.biz.service.AigcPluginService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * 插件 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Primary
@Service
public class AigcPluginServiceImpl extends ServiceImpl<AigcPluginMapper, AigcPlugin> implements AigcPluginService {
}
