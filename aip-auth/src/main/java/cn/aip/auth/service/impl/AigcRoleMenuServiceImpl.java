package cn.aip.auth.service.impl;

import cn.aip.auth.entity.AigcRoleMenu;
import cn.aip.auth.mapper.AigcRoleMenuMapper;
import cn.aip.auth.service.AigcRoleMenuService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 角色菜单关联 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcRoleMenuServiceImpl extends ServiceImpl<AigcRoleMenuMapper, AigcRoleMenu> implements AigcRoleMenuService {
}
