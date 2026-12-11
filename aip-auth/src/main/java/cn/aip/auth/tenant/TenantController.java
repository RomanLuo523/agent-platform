package cn.aip.auth.tenant;

import cn.aip.common.core.ApiResponse;
import cn.aip.common.exception.BizException;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 租户管理控制器（多租户 M2）。 */
@RestController
@RequestMapping("/api/v1/tenants")
@RequiredArgsConstructor
public class TenantController {

    private final AigcTenantService aigcTenantService;

    @GetMapping
    public ApiResponse<List<AigcTenant>> list() {
        return ApiResponse.success(aigcTenantService.lambdaQuery()
                .orderByDesc(AigcTenant::getCreateTime).list());
    }

    @PostMapping
    public ApiResponse<Boolean> create(@RequestBody AigcTenant tenant) {
        if (tenant.getId() == null || tenant.getId().isBlank()
                || tenant.getName() == null || tenant.getName().isBlank()) {
            throw new BizException("PARAM_INVALID", "租户标识与名称必填");
        }
        tenant.setStatus(tenant.getStatus() == null ? 1 : tenant.getStatus());
        return ApiResponse.success(aigcTenantService.save(tenant));
    }

    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id, @RequestBody AigcTenant payload) {
        payload.setId(id);
        return ApiResponse.success(aigcTenantService.updateById(payload));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> remove(@PathVariable("id") String id) {
        if ("default".equals(id)) {
            throw new BizException("TENANT_PROTECTED", "默认租户不可删除");
        }
        return ApiResponse.success(aigcTenantService.removeById(id));
    }
}
