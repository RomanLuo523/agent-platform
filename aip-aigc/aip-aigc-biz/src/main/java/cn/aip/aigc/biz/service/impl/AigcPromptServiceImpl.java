package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcPrompt;
import cn.aip.aigc.biz.mapper.AigcPromptMapper;
import cn.aip.aigc.biz.service.AigcPromptService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * 提示词 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Service
public class AigcPromptServiceImpl extends ServiceImpl<AigcPromptMapper, AigcPrompt> implements AigcPromptService {
}
