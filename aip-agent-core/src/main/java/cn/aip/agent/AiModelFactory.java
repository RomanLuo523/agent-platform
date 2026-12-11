package cn.aip.agent;

/**
 * 模型工厂接口 — 屏蔽 Spring AI Alibaba / OpenAI / DeepSeek 等提供商的差异。
 *
 * <p>实现类根据 provider 参数决定用 DashScopeChatModel 还是其他 ChatModel。
 */
public interface AiModelFactory {

    /**
     * 创建 ChatModel 实例。
     *
     * @param provider 提供商：dashscope / openai / deepseek
     * @param modelName 模型名称：qwen-max / gpt-4o / deepseek-chat
     * @return Spring AI ChatModel（org.springframework.ai.chat.model.ChatModel）
     */
    org.springframework.ai.chat.model.ChatModel createChatModel(String provider, String modelName);
}