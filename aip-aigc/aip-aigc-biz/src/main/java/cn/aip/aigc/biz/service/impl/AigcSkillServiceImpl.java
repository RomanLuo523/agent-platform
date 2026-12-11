package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcSkill;
import cn.aip.aigc.biz.mapper.AigcSkillMapper;
import cn.aip.aigc.biz.service.AigcSkillService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * Skill 服务实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcSkillServiceImpl extends ServiceImpl<AigcSkillMapper, AigcSkill> implements AigcSkillService {
}
