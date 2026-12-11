package cn.aip.starter.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 安全响应头：nosniff / frame 拒绝 / referrer 策略 / 基础 CSP。
 *
 * <p>CSP 保留 style-src 'unsafe-inline'（Naive UI/vben 运行时内联样式）；
 * dev 环境额外允许 inline/eval（Vite HMR 必需），生产收紧为 script-src 'self'。
 */
@Component
@Order(Integer.MIN_VALUE + 100)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    private static final String CSP_PROD =
            "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                    + "img-src 'self' data: blob:; font-src 'self' data:; "
                    + "connect-src 'self'; frame-ancestors 'none'";

    private static final String CSP_DEV =
            "default-src 'self'; script-src 'self' 'unsafe-inline' 'unsafe-eval'; "
                    + "style-src 'self' 'unsafe-inline'; "
                    + "img-src 'self' data: blob:; font-src 'self' data:; "
                    + "connect-src 'self' ws: wss:; frame-ancestors 'none'";

    private final boolean dev;

    public SecurityHeadersFilter(org.springframework.core.env.Environment environment) {
        this.dev = environment.getActiveProfiles().length == 0
                || java.util.List.of(environment.getActiveProfiles()).contains("dev")
                || java.util.List.of(environment.getActiveProfiles()).contains("local");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("Content-Security-Policy", dev ? CSP_DEV : CSP_PROD);
        chain.doFilter(request, response);
    }
}
