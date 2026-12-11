package cn.aip.media.controller;

import cn.aip.common.core.CommonErrorCode;
import cn.aip.common.core.crypto.SecretCipherService;
import cn.aip.common.exception.BizException;
import cn.aip.common.oss.model.OssObject;
import cn.aip.common.oss.model.OssUploadRequest;
import cn.aip.common.oss.service.OssService;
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
import java.net.URI;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 图像编辑端点（大模型 API：指令编辑/风格迁移/换背景/加元素）。
 *
 * <p>模型从模型管理 type=IMAGE_EDIT 的记录读取，provider 决定调用实现，
 * 用户可选择使用哪家模型（body.model_id 指定，未传取首个 IMAGE_EDIT 模型）：
 * GEMINI → generateContent 多模态编辑；其余厂商（火山 SeedEdit/智谱 CogView/
 * qwen 兼容网关）→ OpenAI 兼容 POST {baseUrl}/images/generations（image 参数）。
 * 输出统一写 OSS 返回 URL。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@RestController
@RequestMapping("/v1/image")
@Slf4j
public class ImageEditController {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Duration MAX_WAIT = Duration.ofMinutes(5);

    private final OssService ossService;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    private final cn.aip.common.core.crypto.SecretCipherService cipherService;

    private final RestClient restClient;

    public ImageEditController(OssService ossService,
                               org.springframework.jdbc.core.JdbcTemplate jdbcTemplate,
                               cn.aip.common.core.crypto.SecretCipherService cipherService) {
        this.ossService = ossService;
        this.jdbcTemplate = jdbcTemplate;
        this.cipherService = cipherService;
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                        .proxy(java.net.ProxySelector.of(null)).build());
        factory.setReadTimeout(MAX_WAIT);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @PostMapping("/edit")
    public Map<String, Object> edit(@RequestBody Map<String, Object> body) {
        String image = String.valueOf(body.getOrDefault("image", ""));
        String prompt = String.valueOf(body.getOrDefault("prompt", ""));
        String modelId = String.valueOf(body.getOrDefault("model_id", ""));
        if (image.isBlank() || prompt.isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "image 与 prompt 不能为空");
        }
        Map<String, Object> model = loadModel(modelId);
        String provider = String.valueOf(model.get("provider")).toUpperCase();
        String apiKey = model.get("api_key") == null
                ? "" : cipherService.decrypt(String.valueOf(model.get("api_key")));
        String baseUrl = trimSlash(String.valueOf(model.getOrDefault("base_url", "")));
        String modelName = String.valueOf(model.get("model"));

        byte[] imageBytes;
        try {
            imageBytes = resolveImageBytes(image);
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "图片读取失败: " + ex.getMessage());
        }
        String imageB64 = Base64.getEncoder().encodeToString(imageBytes);
        String mimeType = image.startsWith("data:") && image.contains(";base64,")
                ? image.substring(5, image.indexOf(";base64,"))
                : "image/png";

        byte[] edited;
        String editedUrl = null;
        if ("GEMINI".equals(provider)) {
            edited = geminiEdit(baseUrl, apiKey, modelName, prompt, imageB64, mimeType);
        } else {
            OpenAiEditResult result = openAiEdit(baseUrl, apiKey, modelName, prompt, image, provider);
            if (result.url() != null && !result.url().isBlank()) {
                editedUrl = result.url();
            }
            edited = result.b64();
        }
        if (editedUrl == null || editedUrl.isBlank()) {
            editedUrl = upload(edited, "edit");
        }
        log.info("图像编辑完成，modelId={}, provider={}", model.get("id"), provider);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("url", editedUrl);
        return resp;
    }

    /** OpenAI 兼容形态：POST {baseUrl}/images/generations {model, prompt, image}。 */
    private OpenAiEditResult openAiEdit(String baseUrl, String apiKey, String modelName,
                                        String prompt, String image, String provider) {
        String url = baseUrl + "/images/generations";
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", modelName);
        request.put("prompt", prompt);
        request.put("image", image);
        String body;
        try {
            body = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> headers.setBearerAuth(apiKey))
                    .body(request)
                    .retrieve()
                    .body(String.class);
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                    provider + " 图像编辑调用失败: " + tail(ex.getMessage(), 200));
        }
        return parseOpenAiResponse(body, provider);
    }

    /** 解析 OpenAI 兼容响应：优先 data[0].url，其次 data[0].b64_json。 */
    static OpenAiEditResult parseOpenAiResponse(String body, String provider) {
        try {
            JsonNode item = MAPPER.readTree(body == null ? "" : body).path("data").path(0);
            String url = item.path("url").asText("");
            if (!url.isBlank()) {
                return new OpenAiEditResult(url, null);
            }
            String b64 = item.path("b64_json").asText("");
            if (!b64.isBlank()) {
                return new OpenAiEditResult(null, Base64.getDecoder().decode(b64));
            }
        } catch (Exception ignored) {
            // 落到下方统一报错
        }
        throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                provider + " 图像编辑响应解析失败");
    }

    /** Gemini generateContent 多模态编辑（文本指令 + 原图 → 输出图像）。 */
    private byte[] geminiEdit(String baseUrl, String apiKey, String modelName,
                              String prompt, String imageB64, String mimeType) {
        String url = baseUrl + "/models/" + modelName + ":generateContent";
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(
                        Map.of("text", prompt),
                        Map.of("inline_data", Map.of("mime_type", mimeType, "data", imageB64))))));
        String bodyText;
        try {
            bodyText = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("x-goog-api-key", apiKey)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                    "GEMINI 图像编辑调用失败: " + tail(ex.getMessage(), 200));
        }
        return parseGeminiResponse(bodyText);
    }

    /** 解析 Gemini 响应：candidates[0].content.parts[] 中首个 inline_data.data。 */
    static byte[] parseGeminiResponse(String body) {
        try {
            JsonNode parts = MAPPER.readTree(body == null ? "" : body)
                    .path("candidates").path(0).path("content").path("parts");
            for (JsonNode part : parts) {
                String data = part.path("inline_data").path("data").asText("");
                if (!data.isBlank()) {
                    return Base64.getDecoder().decode(data);
                }
            }
        } catch (Exception ignored) {
            // 落到下方统一报错
        }
        throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "GEMINI 图像编辑响应解析失败");
    }

    /** 直查 aigc_model：model_id 指定时用该模型，否则取首个 IMAGE_EDIT 模型。 */
    private Map<String, Object> loadModel(String modelId) {
        List<Map<String, Object>> rows;
        if (modelId != null && !modelId.isBlank()) {
            rows = jdbcTemplate.queryForList(
                    "SELECT id, provider, model, base_url, api_key FROM aigc_model WHERE id = ?", modelId);
        } else {
            rows = jdbcTemplate.queryForList(
                    "SELECT id, provider, model, base_url, api_key FROM aigc_model "
                            + "WHERE type = 'IMAGE_EDIT' ORDER BY create_time DESC LIMIT 1");
        }
        if (rows.isEmpty()) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                    "未配置图像编辑模型（模型管理中新建类型为 IMAGE_EDIT 的模型：火山 SeedEdit/智谱 CogView/"
                            + "qwen-image-edit/Gemini 任一）");
        }
        return rows.get(0);
    }

    private byte[] resolveImageBytes(String image) throws Exception {
        if (image.startsWith("data:")) {
            String base64 = image.substring(image.indexOf(";base64,") + ";base64,".length());
            return Base64.getDecoder().decode(base64);
        }
        try (java.io.InputStream in = URI.create(image).toURL().openStream()) {
            return in.readAllBytes();
        }
    }

    private String upload(byte[] bytes, String tag) {
        try {
            OssObject ossObject = ossService.upload(new OssUploadRequest(
                    "image-edit-" + tag + "-" + System.currentTimeMillis() + ".png",
                    "image/png",
                    bytes,
                    new LinkedHashMap<>(Map.of("source", "image-edit"))));
            return ossObject.url();
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "图像编辑结果上传失败");
        }
    }

    private String trimSlash(String baseUrl) {
        String value = baseUrl == null ? "" : baseUrl.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String tail(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(text.length() - max);
    }

    /** 编辑结果：远端 URL 或本地字节（二选一）。 */
    record OpenAiEditResult(String url, byte[] b64) {
    }
}
