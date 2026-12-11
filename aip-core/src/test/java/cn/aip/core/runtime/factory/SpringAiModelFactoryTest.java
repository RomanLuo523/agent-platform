package cn.aip.core.runtime.factory;

import cn.aip.aigc.biz.entity.AigcAgent;
import cn.aip.aigc.biz.entity.AigcModel;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * 模型工厂自检：Spring AI 2.1 的 OpenAiChatModel.builder().build() 会用
 * options 里的 apiKey 自建异步 client，options 缺 credential 会抛
 * "At least one credential source must be specified"（流内静默失败）。
 */
class SpringAiModelFactoryTest {

    private final SpringAiModelFactory factory = new SpringAiModelFactory(null);

    private AigcModel model(String provider, String baseUrl) {
        AigcModel model = new AigcModel();
        model.setId("m-1");
        model.setUpdateTime(System.currentTimeMillis());
        model.setModel("test-model");
        model.setProvider(provider);
        model.setApiKey("test-key-not-blank");
        model.setBaseUrl(baseUrl);
        model.setMaxToken(1024);
        model.setTemperature(0.7);
        model.setTopP(0.9);
        return model;
    }

    private AigcAgent agent() {
        AigcAgent agent = new AigcAgent();
        agent.setId("a-1");
        agent.setSystemPrompt("你是测试助手");
        return agent;
    }

    @Test
    void streamingChatModelBuildsWithoutCredentialErrorForOpenAiCompatibleProviders() {
        // 智谱（用户实测触发）
        assertThatCode(() -> factory.getStreamingChatModel(
                model("ZHIPU", "https://open.bigmodel.cn/api/paas/v4"), agent(), "AGENT_CHAT"))
                .doesNotThrowAnyException();
        // DeepSeek（同样受影响）
        assertThatCode(() -> factory.getStreamingChatModel(
                model("DEEPSEEK", "https://api.deepseek.com/v1"), agent(), "AGENT_CHAT"))
                .doesNotThrowAnyException();
        // 无 baseUrl 的 OpenAI 默认端点
        assertThatCode(() -> factory.getStreamingChatModel(
                model("OPENAI", null), agent(), "AGENT_CHAT"))
                .doesNotThrowAnyException();
    }

    @Test
    void embeddingModelBuildsWithoutCredentialError() {
        AigcModel embedding = model("DASHSCOPE", "https://dashscope.aliyuncs.com/compatible-mode/v1");
        assertThatCode(() -> factory.getEmbeddingModel(embedding, "KNOWLEDGE_INDEX"))
                .doesNotThrowAnyException();
    }
}
