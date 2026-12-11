package cn.aip.agent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 默认模型工厂实现。
 *
 * <p>通过反射创建 Spring AI Alibaba 的 DashScopeChatModel，
 * 避免编译期強依赖 DashScope SDK 的内部包结构。
 *
 * <p>shortcut: 当前使用反射方式接入 DashScope，后续升级到 Spring AI Alibaba
 * 正式 API 后替换为直接调用。
 */
public class DefaultAiModelFactory implements AiModelFactory {

    private static final Logger log = LoggerFactory.getLogger(DefaultAiModelFactory.class);

    @Override
    public org.springframework.ai.chat.model.ChatModel createChatModel(String provider, String modelName) {
        if ("dashscope".equalsIgnoreCase(provider)) {
            return createDashScopeChatModel(modelName);
        }
        throw new IllegalArgumentException("Unsupported model provider: " + provider);
    }

    /**
     * 通过反射创建 DashScopeChatModel。
     * Spring AI Alibaba 的 Maven 坐标：
     * {@code com.alibaba.cloud.ai:dashscope-spring-boot-starter}
     */
    private org.springframework.ai.chat.model.ChatModel createDashScopeChatModel(String modelName) {
        String apiKey = System.getenv("AI_DASHSCOPE_API_KEY");
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("AI_DASHSCOPE_API_KEY environment variable is not set");
        }

        try {
            // 反射创建 DashScopeApi
            Class<?> apiClass = Class.forName("com.alibaba.cloud.ai.dashscope.api.DashScopeApi");
            Object api = apiClass.getConstructor(String.class).newInstance(apiKey);

            // 反射创建 DashScopeChatModel
            Class<?> chatModelClass = Class.forName(
                    "com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel");
            var chatModel = (org.springframework.ai.chat.model.ChatModel)
                    chatModelClass.getConstructor(apiClass).newInstance(api);

            log.info("[model] Created DashScope chat model: {}", modelName);
            return chatModel;
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to create DashScopeChatModel. "
                    + "Make sure spring-ai-alibaba-starter-dashscope is on the classpath.", e);
        }
    }
}