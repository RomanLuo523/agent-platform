package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcVariable;
import cn.aip.aigc.biz.mapper.AigcVariableMapper;
import cn.aip.aigc.biz.service.AigcVariableService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/** Agent 变量 Service 实现。 */
@Service
public class AigcVariableServiceImpl extends ServiceImpl<AigcVariableMapper, AigcVariable>
        implements AigcVariableService {
}
