package cn.aip.auth.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 全局鉴权拦截 — 除登录/公钥/OpenAI 兼容端点（凭 Agent API Key 鉴权）外，
 * 所有 /api/** 均需登录态。
 */
@Configuration
public class SaTokenAuthConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 租户上下文先行写入/清理（多租户行级隔离数据源）
        registry.addInterceptor(new TenantContextInterceptor())
                .addPathPatterns("/api/**");
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()))
                .addPathPatterns("/api/**")
                // OpenAI 兼容端点在 /v1（不走本拦截器），此处绝不能放行 /api/v1/chat/completions：
                // 那是前端内部聊天入口，放行等于免登录调用任意 Agent
                .excludePathPatterns(
                        "/api/v1/auth/login",
                        "/api/v1/auth/public-key"
                );
    }
}
