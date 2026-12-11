package cn.aip.auth.config;

import cn.aip.common.tenant.TenantContext;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 租户上下文拦截器：请求线程写入（登录会话 extra 携带租户）、请求结束清理。
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
public class TenantContextInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        try {
            Object tenant = StpUtil.getExtra("tenantId");
            TenantContext.set(tenant == null ? "default" : String.valueOf(tenant));
        } catch (Exception ex) {
            TenantContext.set("default");
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        TenantContext.clear();
    }
}
