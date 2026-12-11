package cn.aip.core.runtime.factory;

import cn.hutool.core.util.StrUtil;
import cn.aip.aigc.biz.entity.AigcAgent;
import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.support.ModelConfigSupport;
import cn.aip.common.ai.enums.AiProviderType;
import cn.aip.common.exception.BizException;
import cn.aip.core.support.CoreErrorCode;
import cn.aip.monitor.model.ModelCallMetadata;
import cn.aip.monitor.model.ModelCallScene;
import cn.aip.monitor.service.ModelCallRecorder;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import org.springframework.stereotype.Component;

/**
 * Spring AI 模型工厂。
 *
 * <p>统一通过 OpenAI 兼容协议构建所有提供商的 ChatModel / EmbeddingModel，
 * 区别仅在于 baseUrl 与 apiKey。每次调用通过 {@link ModelCallRecorder} 记录消耗。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SpringAiModelFactory {

    private static final String EMPTY_API_KEY = "EMPTY_API_KEY";
    /** 判定 baseUrl 是否已自带版本段（/v1、/v3、/v4 等）。 */
    private static final java.util.regex.Pattern VERSION_SEGMENT =
            java.util.regex.Pattern.compile(".*/v\\d+$");
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final ModelCallRecorder modelCallRecorder;

    private final ConcurrentMap<String, StreamingChatModel> chatModelCache = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, EmbeddingModel> embeddingModelCache = new ConcurrentHashMap<>();

    public StreamingChatModel getStreamingChatModel(AigcModel model, AigcAgent agent, String scene) {
        AgentModelConfig config = parseAgentModelConfig(agent);
        cn.aip.core.runtime.AgentMetaSupport.ModelAdvanced advanced =
                cn.aip.core.runtime.AgentMetaSupport.modelAdvanced(
                        agent == null ? null : agent.getMetaJson());
        String cacheKey = String.join(":",
                model.getId(),
                String.valueOf(model.getUpdateTime()),
                String.valueOf(temperature(config, model)),
                String.valueOf(topP(config, model)),
                String.valueOf(maxTokens(config, model, advanced)),
                String.valueOf(presencePenalty(advanced)),
                String.valueOf(advanced.responseFormat()),
                String.valueOf(scene));
        return chatModelCache.computeIfAbsent(cacheKey,
                key -> createStreamingChatModel(model, config, advanced));
    }

    public StreamingChatModel getStreamingChatModel(AigcModel model, AigcAgent agent) {
        return getStreamingChatModel(model, agent, ModelCallScene.AGENT_CHAT);
    }

    public EmbeddingModel getEmbeddingModel(AigcModel model, String scene) {
        String cacheKey = model.getId() + ":" + model.getUpdateTime() + ":" + scene;
        return embeddingModelCache.computeIfAbsent(cacheKey, key -> createEmbeddingModel(model));
    }

    public EmbeddingModel getEmbeddingModel(AigcModel model) {
        return getEmbeddingModel(model, ModelCallScene.KNOWLEDGE_INDEX);
    }

    private StreamingChatModel createStreamingChatModel(AigcModel model, AgentModelConfig config) {
        return createStreamingChatModel(model, config,
                cn.aip.core.runtime.AgentMetaSupport.modelAdvanced(null));
    }

    private StreamingChatModel createStreamingChatModel(
            AigcModel model, AgentModelConfig config,
            cn.aip.core.runtime.AgentMetaSupport.ModelAdvanced advanced) {
        AiProviderType provider = AiProviderType.fromCode(model.getProvider());
        log.info("构建流式聊天模型，modelId={}, provider={}, model={}", model.getId(), provider, model.getModel());

        // Spring AI 2.1 的 OpenAiChatModel.builder().build() 会用 options 里的
        // apiKey/baseUrl 自建异步 client，缺 credential 会抛 "At least one credential source"
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder()
                .model(model.getModel())
                .apiKey(defaultApiKey(model))
                .baseUrl(resolveBaseUrl(model, provider))
                .temperature(temperature(config, model))
                .topP(topP(config, model))
                .maxTokens(maxTokens(config, model, advanced));
        // S4 §5.2：重复惩罚映射为 presence/frequency 同值（OpenAI 兼容端点通用）
        Double penalty = presencePenalty(advanced);
        if (penalty != null) {
            builder.presencePenalty(penalty).frequencyPenalty(penalty);
        }
        return OpenAiChatModel.builder()
                .openAiClient(buildClient(model, provider))
                .options(builder.build())
                .build();
    }

    /** 同步 ChatModel（摘要/记忆提取等后台任务使用，与流式模型同装配、独立缓存）。 */
    public ChatModel getChatModel(AigcModel model, String scene) {
        String cacheKey = model.getId() + ":" + model.getUpdateTime() + ":" + scene + ":sync";
        return (ChatModel) chatModelCache.computeIfAbsent(cacheKey,
                key -> createStreamingChatModel(model, AgentModelConfig.empty()));
    }

    private EmbeddingModel createEmbeddingModel(AigcModel model) {
        AiProviderType provider = AiProviderType.fromCode(model.getProvider());
        log.info("构建向量模型，modelId={}, provider={}, model={}", model.getId(), provider, model.getModel());
        OpenAiEmbeddingOptions.Builder options = OpenAiEmbeddingOptions.builder()
                .model(model.getModel());
        // 维度必须与向量库表的列维度一致，配置了才下发，避免服务端默认维度不匹配
        Integer dimension = ModelConfigSupport.resolveDimension(model);
        if (dimension != null && dimension > 0) {
            options.dimensions(dimension);
        }
        return OpenAiEmbeddingModel.builder()
                .openAiClient(buildClient(model, provider))
                .metadataMode(MetadataMode.EMBED)
                .options(options.build())
                .build();
    }

    /**
     * 构建 OpenAI 官方 SDK 客户端（Spring AI 2.x 基于 openai-java/OkHttp）。
     *
     * <p>SDK 直接在 baseUrl 后拼资源路径（如 {@code /chat/completions}），
     * 因此 baseUrl 必须自带版本段：缺失时补 {@code /v1}（OpenAI 兼容约定）。</p>
     */
    private OpenAIClient buildClient(AigcModel model, AiProviderType provider) {
        String baseUrl = resolveBaseUrl(model, provider);
        var builder = OpenAIOkHttpClient.builder()
                .apiKey(defaultApiKey(model));
        if (StrUtil.isNotBlank(baseUrl)) {
            builder.baseUrl(baseUrl);
        }
        return builder.build();
    }

    private String resolveBaseUrl(AigcModel model, AiProviderType provider) {
        String raw = StrUtil.isNotBlank(model.getBaseUrl())
                ? model.getBaseUrl().trim()
                : switch (provider) {
                    case DASHSCOPE -> "https://dashscope.aliyuncs.com/compatible-mode/v1";
                    case ZHIPU -> "https://open.bigmodel.cn/api/paas/v4";
                    case OLLAMA -> "http://localhost:11434/v1";
                    default -> null; // OpenAI / DeepSeek 使用 SDK 默认地址
                };
        return ensureOpenAiVersionSegment(raw);
    }

    /**
     * 保证 OpenAI 兼容端点根地址自带版本段（{@code /v1}、{@code /v3}、{@code /v4}…）。
     * 官方 SDK 在 baseUrl 后直接拼资源路径，缺版本段会 404。
     */
    private String ensureOpenAiVersionSegment(String baseUrl) {
        if (StrUtil.isBlank(baseUrl)) {
            return null;
        }
        String normalized = StrUtil.removeSuffix(baseUrl.trim(), "/");
        return VERSION_SEGMENT.matcher(normalized).matches()
                ? normalized
                : normalized + "/v1";
    }

    private String defaultApiKey(AigcModel model) {
        return StrUtil.isBlank(model.getApiKey()) ? EMPTY_API_KEY : model.getApiKey();
    }

    private Integer maxTokens(
            AgentModelConfig config, AigcModel model,
            cn.aip.core.runtime.AgentMetaSupport.ModelAdvanced advanced) {
        Integer fromAdvanced = advanced == null ? null : advanced.maxReplyTokens();
        return firstNonNull(config.maxOutputTokens(), fromAdvanced, model.getMaxToken());
    }

    /** 重复惩罚（metaJson.modelAdvanced.repetitionPenalty）映射 presence penalty。 */
    private Double presencePenalty(cn.aip.core.runtime.AgentMetaSupport.ModelAdvanced advanced) {
        return advanced == null ? null : advanced.repetitionPenalty();
    }

    private Double temperature(AgentModelConfig config, AigcModel model) {
        return firstNonNull(config.temperature(), model.getTemperature(), 0.7D);
    }

    private Double topP(AgentModelConfig config, AigcModel model) {
        return firstNonNull(config.topP(), model.getTopP(), 0.9D);
    }

    private AgentModelConfig parseAgentModelConfig(AigcAgent agent) {
        if (agent == null || StrUtil.isBlank(agent.getModelConfigJson())) {
            return AgentModelConfig.empty();
        }
        try {
            return OBJECT_MAPPER.readValue(agent.getModelConfigJson(), AgentModelConfig.class);
        } catch (Exception ex) {
            log.warn("解析 Agent 模型配置失败，agentId={}", agent.getId(), ex);
            return AgentModelConfig.empty();
        }
    }

    @SafeVarargs
    private <T> T firstNonNull(T... values) {
        for (T value : values) {
            if (value != null) return value;
        }
        return null;
    }

    private record AgentModelConfig(
            Double temperature,
            Double topP,
            Integer maxOutputTokens
    ) {
        private static AgentModelConfig empty() {
            return new AgentModelConfig(null, null, null);
        }
    }
}