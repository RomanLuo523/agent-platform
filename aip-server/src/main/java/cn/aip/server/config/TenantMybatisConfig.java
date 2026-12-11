package cn.aip.server.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import cn.aip.common.tenant.TenantContext;
import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * 多租户行级隔离（MyBatis-Plus TenantLine 插件，代码零改造自动注入租户条件）。
 *
 * <p>租户来源：TenantContext（认证拦截器入口写入）。全局共享表（菜单/用户/角色/
 * 模型/OSS/向量库/调用日志/租户表）在 IGNORE_TABLES 中跳过。分页插件顺带补齐
 * （此前未配置，Page 查询未生效）。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@Configuration
public class TenantMybatisConfig {

    /** 全局共享表（不做租户隔离）。 */
    private static final List<String> IGNORE_TABLES = List.of(
            "aigc_menu", "aigc_user", "aigc_role", "aigc_role_menu", "aigc_user_role",
            "aigc_model", "aigc_oss", "aigc_vector_store", "aigc_model_call_log",
            "aigc_tenant");

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineHandler() {
            @Override
            public Expression getTenantId() {
                return new StringValue(TenantContext.get());
            }

            @Override
            public boolean ignoreTable(String tableName) {
                return IGNORE_TABLES.contains(tableName.toLowerCase());
            }
        }));
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(
                com.baomidou.mybatisplus.annotation.DbType.MYSQL));
        return interceptor;
    }
}
