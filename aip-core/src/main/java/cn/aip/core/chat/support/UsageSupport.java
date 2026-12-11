package cn.aip.core.chat.support;

import org.springframework.ai.chat.metadata.Usage;

/**
 * Token 用量读取工具。
 *
 * <p>本仓库同时存在 spring-ai 1.0.0-M5 与 1.1.2 的 {@code Usage} 定义：
 * 前者 {@code getPromptTokens()} 返回 {@code Long}、输出用 {@code getGenerationTokens()}；
 * 后者均返回 {@code Integer} 且方法名为 {@code getCompletionTokens()}。
 * 编译期与运行期可能解析到不同版本，直接调用会在运行时抛 {@code NoSuchMethodError}，
 * 因此统一按方法名反射读取并兼容两种返回类型。</p>
 *
 * @author agent-platform Team
 * @since 2026/11/26
 */
public final class UsageSupport {

    private UsageSupport() {
    }

    public static Integer promptTokens(Usage usage) {
        return read(usage, "getPromptTokens");
    }

    public static Integer completionTokens(Usage usage) {
        Integer value = read(usage, "getCompletionTokens");
        return value != null ? value : read(usage, "getGenerationTokens");
    }

    public static Integer totalTokens(Usage usage) {
        return read(usage, "getTotalTokens");
    }

    private static Integer read(Object target, String methodName) {
        if (target == null) {
            return null;
        }
        try {
            Object value = target.getClass().getMethod(methodName).invoke(target);
            return value instanceof Number number ? number.intValue() : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
