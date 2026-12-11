package cn.aip.aigc.biz.service.catalog;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcModelService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 厂商官方模型目录服务：按模型配置的 baseUrl/apiKey 拉取厂商模型列表。
 *
 * <p>OpenAI 兼容协议统一走 {@code GET {baseUrl}/models}（data[].id）；
 * Ollama 走 {@code GET {baseUrl}/api/tags}（models[].name）。拉取失败返回空列表，
 * 前端降级为本地推荐清单 + 手动输入。</p>
 */
@Slf4j
@Service
public class ModelCatalogService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    /** 判定 baseUrl 是否已自带版本段（/v1、/v3、/v4 等），对齐 SpringAiModelFactory。 */
    private static final java.util.regex.Pattern VERSION_SEGMENT =
            java.util.regex.Pattern.compile(".*/v\\d+$");
    /** 连通性测试失败信息截断长度（厂商错误响应体可能很长，且防止意外带出敏感内容）。 */
    private static final int FAILURE_MESSAGE_MAX_LENGTH = 300;

    /** 连通性测试入参：临时模型配置（不落库，apiKey 为明文，不回显、不打日志）。 */
    public record ModelConnectionTestRequest(
            String provider, String baseUrl, String apiKey, String model, String type) {
    }

    /** 连通性测试结果。 */
    public record ModelConnectionTestResult(boolean success, long latencyMs, String message) {
    }

    private final RestClient restClient;
    private final AigcModelService aigcModelService;

    public ModelCatalogService(AigcModelService aigcModelService) {
        this.aigcModelService = aigcModelService;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /** 按模型配置拉取厂商模型代号列表；配置缺失或厂商不可达时返回空列表。 */
    public List<String> listRemoteModels(String modelId) {
        AigcModel model = aigcModelService.getById(modelId);
        if (model == null || isBlank(model.getBaseUrl())) {
            return List.of();
        }
        boolean ollama = "OLLAMA".equalsIgnoreCase(trimToEmpty(model.getProvider()));
        String base = removeSuffix(model.getBaseUrl().trim(), "/");
        String url = ollama ? base + "/api/tags" : base + "/models";
        try {
            String body = restClient.get()
                    .uri(url)
                    .headers(headers -> {
                        if (!isBlank(model.getApiKey())) {
                            headers.setBearerAuth(model.getApiKey());
                        }
                    })
                    .retrieve()
                    .body(String.class);
            List<String> ids = parseModelIds(model.getProvider(), body);
            log.info("拉取厂商模型目录成功，modelId={}, count={}", modelId, ids.size());
            return ids;
        } catch (Exception ex) {
            log.warn("拉取厂商模型目录失败，modelId={}, url={}，原因：{}", modelId, url, ex.getMessage());
            return List.of();
        }
    }

    /**
     * 模型连通性测试：按临时配置直连厂商 OpenAI 兼容端点发一次最小请求（不落库）。
     *
     * <p>type=EMBEDDING(S) 走 {@code /embeddings}，其余走 {@code /chat/completions}
     * （max_tokens=1）；复用构造时的 RestClient（连接 5s + 读 10s）。任何异常都视为
     * 连接失败并返回原因，不向上抛。日志只记 provider/model/耗时，不打印 apiKey。</p>
     */
    public ModelConnectionTestResult testConnection(ModelConnectionTestRequest request) {
        String base = ensureVersionSegment(request.baseUrl());
        String type = trimToEmpty(request.type()).toUpperCase();
        boolean embedding = "EMBEDDING".equals(type) || "EMBEDDINGS".equals(type);
        String url = base + (embedding ? "/embeddings" : "/chat/completions");
        Map<String, Object> body = embedding
                ? Map.of("model", request.model(), "input", List.of("ping"))
                : Map.of("model", request.model(),
                        "messages", List.of(Map.of("role", "user", "content", "ping")),
                        "max_tokens", 1);
        long start = System.currentTimeMillis();
        try {
            restClient.post()
                    .uri(url)
                    .headers(headers -> {
                        if (!isBlank(request.apiKey())) {
                            headers.setBearerAuth(request.apiKey());
                        }
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            long latency = System.currentTimeMillis() - start;
            log.info("模型连通性测试成功，provider={}, model={}, latencyMs={}",
                    request.provider(), request.model(), latency);
            return new ModelConnectionTestResult(true, latency, "连接成功");
        } catch (Exception ex) {
            long latency = System.currentTimeMillis() - start;
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            log.warn("模型连通性测试失败，provider={}, model={}, latencyMs={}，原因：{}",
                    request.provider(), request.model(), latency, message);
            return new ModelConnectionTestResult(false, latency, abbreviate(message));
        }
    }

    /** baseUrl 归一化：去尾部斜杠、缺版本段补 /v1（OpenAI 兼容约定，缺段会 404）。 */
    private static String ensureVersionSegment(String baseUrl) {
        String normalized = removeSuffix(baseUrl.trim(), "/");
        return VERSION_SEGMENT.matcher(normalized).matches()
                ? normalized
                : normalized + "/v1";
    }

    private static String abbreviate(String message) {
        return message.length() <= FAILURE_MESSAGE_MAX_LENGTH
                ? message
                : message.substring(0, FAILURE_MESSAGE_MAX_LENGTH) + "…";
    }

    /** 解析厂商目录响应：OpenAI 兼容取 data[].id，Ollama 取 models[].name；垃圾输入返回空。 */
    static List<String> parseModelIds(String provider, String body) {
        if (isBlank(body)) {
            return List.of();
        }
        try {
            JsonNode root = MAPPER.readTree(body);
            boolean ollama = "OLLAMA".equalsIgnoreCase(trimToEmpty(provider));
            JsonNode items = ollama ? root.path("models") : root.path("data");
            if (!items.isArray()) {
                return List.of();
            }
            List<String> ids = new ArrayList<>();
            for (JsonNode item : items) {
                String id = item.path(ollama ? "name" : "id").asText("");
                if (!id.isBlank()) {
                    ids.add(id);
                }
            }
            return ids;
        } catch (Exception ex) {
            return List.of();
        }
    }
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private static String removeSuffix(String value, String suffix) {
        return value.endsWith(suffix) ? value.substring(0, value.length() - suffix.length()) : value;
    }
}
