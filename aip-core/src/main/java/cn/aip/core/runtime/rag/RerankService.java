package cn.aip.core.runtime.rag;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcModelService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Rerank 服务：调用厂商 rerank 接口对候选重排。
 *
 * <p>协议为 Cohere/Jina/SiliconFlow 通用 {@code POST {baseUrl}/rerank}：
 * 请求 {@code {model, query, documents}}，响应 {@code {results:[{index, relevance_score}]}}。
 * 模型管理中 type=RERANK 的模型即为 rerank 配置（当前取首个可用项）；
 * 未配置或调用失败返回 null，检索管线降级 RRF 原序。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Slf4j
@Component
public class RerankService implements KnowledgeSearchService.RerankFunction {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final RestClient restClient;
    private final AigcModelService aigcModelService;

    public RerankService(AigcModelService aigcModelService) {
        this.aigcModelService = aigcModelService;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public List<Integer> rerank(String query, List<String> documents) {
        AigcModel model = loadRerankModel();
        if (model == null || documents == null || documents.isEmpty()) {
            return null;
        }
        try {
            String baseUrl = model.getBaseUrl() == null ? "" : model.getBaseUrl().trim();
            if (baseUrl.endsWith("/")) {
                baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
            }
            String body = restClient.post()
                    .uri(baseUrl + "/rerank")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (model.getApiKey() != null && !model.getApiKey().isBlank()) {
                            headers.setBearerAuth(model.getApiKey());
                        }
                    })
                    .body(Map.of(
                            "model", model.getModel(),
                            "query", query,
                            "documents", documents,
                            "top_n", documents.size()))
                    .retrieve()
                    .body(String.class);
            List<Integer> order = parseResults(body);
            log.info("Rerank 完成，modelId={}, candidates={}, ordered={}", model.getId(), documents.size(), order.size());
            return order;
        } catch (Exception ex) {
            log.warn("Rerank 调用失败，降级原序，modelId={}：{}", model.getId(), ex.getMessage());
            return null;
        }
    }

    /** 解析 results[].index，按 relevance_score 降序；响应不可解析返回 null。 */
    static List<Integer> parseResults(String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode results = MAPPER.readTree(body).path("results");
            if (!results.isArray() || results.isEmpty()) {
                return null;
            }
            record Item(int index, double score) {
            }
            List<Item> items = new ArrayList<>();
            for (JsonNode item : results) {
                if (item.hasNonNull("index")) {
                    items.add(new Item(item.path("index").asInt(), item.path("relevance_score").asDouble(0.0D)));
                }
            }
            if (items.isEmpty()) {
                return null;
            }
            return items.stream()
                    .sorted(Comparator.comparingDouble(Item::score).reversed())
                    .map(Item::index)
                    .toList();
        } catch (Exception ex) {
            return null;
        }
    }

    /** 取首个 RERANK 类型模型；无配置返回 null（检索管线降级）。 */
    private AigcModel loadRerankModel() {
        try {
            return aigcModelService.lambdaQuery()
                    .eq(AigcModel::getType, "RERANK")
                    .last("LIMIT 1")
                    .one();
        } catch (Exception ex) {
            log.warn("查询 Rerank 模型配置失败：{}", ex.getMessage());
            return null;
        }
    }
}
