package cn.aip.common.tenant;

/** 租户上下文（请求线程级；由认证拦截器入口写入，请求结束清理）。 */
public final class TenantContext {

    private static final ThreadLocal<String> TENANT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(String tenantId) {
        TENANT.set(tenantId == null || tenantId.isBlank() ? "default" : tenantId);
    }

    /** 无上下文时回退 default 租户（内部服务调用场景）。 */
    public static String get() {
        String tenant = TENANT.get();
        return tenant == null || tenant.isBlank() ? "default" : tenant;
    }

    public static void clear() {
        TENANT.remove();
    }
}
