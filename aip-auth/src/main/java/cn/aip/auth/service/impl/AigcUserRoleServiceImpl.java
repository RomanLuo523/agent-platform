package cn.aip.auth.service.impl;

import cn.aip.auth.entity.AigcUserRole;
import cn.aip.auth.mapper.AigcUserRoleMapper;
import cn.aip.auth.service.AigcUserRoleService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 用户角色关联 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcUserRoleServiceImpl extends ServiceImpl<AigcUserRoleMapper, AigcUserRole> implements AigcUserRoleService {
}
