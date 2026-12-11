package cn.aip.auth.service.impl;

import cn.aip.auth.entity.AigcUser;
import cn.aip.auth.mapper.AigcUserMapper;
import cn.aip.auth.service.AigcUserService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 用户 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Primary
@Service
public class AigcUserServiceImpl extends ServiceImpl<AigcUserMapper, AigcUser> implements AigcUserService {
}
