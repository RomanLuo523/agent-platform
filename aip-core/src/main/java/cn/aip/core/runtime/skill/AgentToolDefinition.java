package cn.aip.core.runtime.skill;

import org.springframework.ai.tool.ToolCallback;

/**
 * Agent 运行时工具定义。
 *
 * <p>包装 Spring AI 的 {@link ToolCallback}，以便交给模型做工具调用。</p>
 *
 * @param callback 工具回调
 * @author agent-platform Team
 * @since 2026/3/25
 */
public record AgentToolDefinition(ToolCallback callback) {

    public String name() {
        return callback.getToolDefinition().name();
    }

    public String description() {
        return callback.getToolDefinition().description();
    }
}
