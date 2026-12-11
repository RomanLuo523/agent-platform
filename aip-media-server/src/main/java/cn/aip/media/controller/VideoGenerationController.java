package cn.aip.media.controller;

import cn.aip.common.core.CommonErrorCode;
import cn.aip.common.exception.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 视频生成（大模型 API，异步提交 + 阻塞轮询封装）。
 *
 * <p>协议对齐智谱 CogVideoX（/videos/generations 提交 → /async-result/{id} 轮询），
 * 模型从模型管理 type=VIDEOS 的记录读取（baseUrl/apiKey/model）。
 * 同步阻塞至生成完成（上限 10 分钟），供画布插件节点直接调用。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@RestController
@RequestMapping("/v1/video")
@Slf4j
public class VideoGenerationController {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Duration POLL_INTERVAL = Duration.ofSeconds(5);
    private static final Duration MAX_WAIT = Duration.ofMinutes(10);

    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    private final cn.aip.common.core.crypto.SecretCipherService cipherService;

    private final RestClient restClient;

    public VideoGenerationController(
            org.springframework.jdbc.core.JdbcTemplate jdbcTemplate,
            cn.aip.common.core.crypto.SecretCipherService cipherService) {
        this.jdbcTemplate = jdbcTemplate;
        this.cipherService = cipherService;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .proxy(java.net.ProxySelector.of(null)).build());
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @PostMapping("/generations")
    public Map<String, Object> generate(@RequestBody Map<String, Object> body) {
        VideoModel model = loadModel();
        String baseUrl = trimSlash(model.baseUrl());
        String apiKey = model.apiKey();
        if (apiKey.isBlank()) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                    "视频生成模型未配置 API Key，请在模型管理中补全");
        }

        // 1. 提交异步任务
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model.model());
        request.put("prompt", String.valueOf(body.getOrDefault("prompt", "")));
        if (body.get("image_url") != null) {
            request.put("image_url", body.get("image_url"));
        }
        if (body.get("with_audio") != null) {
            request.put("with_audio", body.get("with_audio"));
        }
        if (body.get("size") != null) {
            request.put("size", body.get("size"));
        }
        String submitBody;
        try {
            submitBody = restClient.post()
                    .uri(baseUrl + "/videos/generations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(apiKey))
                    .body(request)
                    .retrieve()
                    .body(String.class);
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                    "视频生成任务提交失败: " + ex.getMessage());
        }
        String taskId = extractTaskId(submitBody);
        if (taskId == null || taskId.isBlank()) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "视频生成任务提交未返回任务 ID");
        }
        log.info("视频生成任务已提交，model={}, taskId={}", model.model(), taskId);

        // 2. 阻塞轮询至完成（上限 10 分钟）
        long deadline = System.currentTimeMillis() + MAX_WAIT.toMillis();
        while (System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(POLL_INTERVAL.toMillis());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "视频生成等待被中断");
            }
            String statusBody;
            try {
                statusBody = restClient.get()
                        .uri(UriFor(baseUrl, taskId))
                        .headers(headers -> headers.setBearerAuth(apiKey))
                        .retrieve()
                        .body(String.class);
            } catch (Exception ex) {
                log.warn("视频生成状态查询失败，将继续轮询：{}", ex.getMessage());
                continue;
            }
            String status = text(statusBody, "task_status");
            if ("SUCCESS".equalsIgnoreCase(status)) {
                String videoUrl = extractVideoUrl(statusBody);
                log.info("视频生成完成，taskId={}, url={}", taskId, videoUrl);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("video_url", videoUrl);
                result.put("cover_url", coverOf(statusBody));
                return result;
            }
            if ("FAIL".equalsIgnoreCase(status)) {
                throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                        "视频生成失败: " + text(statusBody, "msg"));
            }
        }
        throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                "视频生成超时（超过 10 分钟），可稍后在任务结果中重试");
    }

    private String UriFor(String baseUrl, String taskId) {
        return baseUrl + "/async-result/" + taskId + "?id=" + taskId;
    }

    private String extractTaskId(String body) {
        try {
            return MAPPER.readTree(body == null ? "" : body).path("id").asText(null);
        } catch (Exception ex) {
            return null;
        }
    }

    private String extractVideoUrl(String body) {
        try {
            JsonNode node = MAPPER.readTree(body == null ? "" : body);
            JsonNode url = node.path("video_result").path(0).path("url");
            return url.isMissingNode() ? "" : url.asText();
        } catch (Exception ex) {
            return "";
        }
    }

    private String coverOf(String body) {
        try {
            JsonNode node = MAPPER.readTree(body == null ? "" : body);
            JsonNode cover = node.path("video_result").path(0).path("cover_image_url");
            return cover.isMissingNode() ? "" : cover.asText();
        } catch (Exception ex) {
            return "";
        }
    }

    private String text(String body, String field) {
        try {
            return MAPPER.readTree(body == null ? "" : body).path(field).asText("");
        } catch (Exception ex) {
            return "";
        }
    }

    /** 直查 aigc_model（媒体服务最小依赖，不引入 biz 全量 Bean）。 */
    private record VideoModel(String model, String baseUrl, String apiKey) {
    }

    private VideoModel loadModel() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT model, base_url, api_key FROM aigc_model WHERE type = 'VIDEOS' "
                        + "ORDER BY create_time DESC LIMIT 1");
        if (rows.isEmpty()) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                    "未配置视频生成模型（模型管理中新建类型为 VIDEOS 的模型，如 cogvideox-3）");
        }
        Map<String, Object> row = rows.get(0);
        String baseUrl = row.get("base_url") == null
                ? "https://open.bigmodel.cn/api/paas/v4" : String.valueOf(row.get("base_url"));
        String apiKey = row.get("api_key") == null ? "" : cipherService.decrypt(String.valueOf(row.get("api_key")));
        return new VideoModel(String.valueOf(row.get("model")), baseUrl, apiKey);
    }

    private String trimSlash(String baseUrl) {
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
