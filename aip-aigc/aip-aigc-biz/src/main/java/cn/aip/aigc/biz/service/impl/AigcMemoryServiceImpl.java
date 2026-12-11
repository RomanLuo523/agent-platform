package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcMemory;
import cn.aip.aigc.biz.mapper.AigcMemoryMapper;
import cn.aip.aigc.biz.service.AigcMemoryService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * Agent 长期记忆 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Service
public class AigcMemoryServiceImpl extends ServiceImpl<AigcMemoryMapper, AigcMemory> implements AigcMemoryService {
}
