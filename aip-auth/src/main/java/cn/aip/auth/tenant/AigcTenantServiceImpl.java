package cn.aip.auth.tenant;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class AigcTenantServiceImpl extends ServiceImpl<AigcTenantMapper, AigcTenant>
        implements AigcTenantService {
}
