package cn.aip.auth.service.impl;

import cn.aip.auth.entity.AigcRole;
import cn.aip.auth.mapper.AigcRoleMapper;
import cn.aip.auth.service.AigcRoleService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 角色 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcRoleServiceImpl extends ServiceImpl<AigcRoleMapper, AigcRole> implements AigcRoleService {
}
