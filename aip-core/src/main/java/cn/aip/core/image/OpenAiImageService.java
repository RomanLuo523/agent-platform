package cn.aip.core.image;

import cn.hutool.core.util.StrUtil;
import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.common.ai.enums.AiProviderType;
import cn.aip.common.ai.model.ImageGenerationRequest;
import cn.aip.common.ai.model.ImageGenerationResult;
import cn.aip.common.ai.service.ImageAiService;
import cn.aip.common.exception.BizException;
import cn.aip.core.support.CoreErrorCode;
import cn.aip.monitor.model.ModelCallMetadata;
import cn.aip.monitor.model.ModelCallRecord;
import cn.aip.monitor.model.ModelCallScene;
import cn.aip.monitor.model.ModelCallType;
import cn.aip.monitor.service.ModelCallRecorder;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.content.Media;
import org.springframework.ai.image.Image;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import org.springframework.ai.openai.OpenAiImageModel;
import org.springframework.ai.openai.OpenAiImageOptions;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.client.RestClient;

/**
 * OpenAI 兼容协议的图片 AI 实现。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OpenAiImageService implements ImageAiService {

    private static final String EMPTY_API_KEY = "EMPTY_API_KEY";
    private static final String DEFAULT_IMAGE_SIZE = "1024x1024";
    private static final String DEFAULT_IMAGE_QUALITY = "standard";
    private static final int DEFAULT_IMAGE_COUNT = 1;
    private static final String DEFAULT_OCR_PROMPT = "请识别图片中的文字内容并原样输出。";
    /** 判定 baseUrl 是否已自带版本段（/v1、/v3、/v4 等）。 */
    private static final java.util.regex.Pattern VERSION_SEGMENT =
            java.util.regex.Pattern.compile(".*/v\\d+$");

    private final AigcModelService aigcModelService;
    private final ModelCallRecorder modelCallRecorder;

    @Override
    public ImageGenerationResult generateImage(String modelId, ImageGenerationRequest request) {
        AigcModel model = loadModel(modelId);
        AiProviderType provider = AiProviderType.fromCode(model.getProvider());
        log.info("生成图片，modelId={}, provider={}, model={}, size={}, n={}",
                modelId, provider, model.getModel(), request.size(), request.n());
        long startTime = System.currentTimeMillis();
        try {
            ImageGenerationResult result = switch (provider) {
                case GEMINI -> geminiGenerateImage(model, request);
                default -> openAiGenerateImage(model, request);
            };
            modelCallRecorder.record(ModelCallRecord.builder()
                    .metadata(metadataOf(model, ModelCallScene.IMAGE_GENERATE))
                    .callType(ModelCallType.IMAGE)
                    .success(true)
                    .itemCount(resolveImageCount(request))
                    .duration(System.currentTimeMillis() - startTime)
                    .build());
            return result;
        } catch (RuntimeException ex) {
            modelCallRecorder.record(ModelCallRecord.builder()
                    .metadata(metadataOf(model, ModelCallScene.IMAGE_GENERATE))
                    .callType(ModelCallType.IMAGE)
                    .success(false)
                    .duration(System.currentTimeMillis() - startTime)
                    .errorMessage(ex.getMessage())
                    .build());
            // 厂商错误（如 429 限流）透传，避免用户只见"系统异常"
            throw new BizException("MODEL_CALL_FAILED",
                    (ex.getMessage() == null ? "模型调用失败" : ex.getMessage()));
        }
    }

    private ModelCallMetadata metadataOf(AigcModel model, String scene) {
        return ModelCallMetadata.of(model.getId(), model.getModel(), model.getProvider(), scene);
    }

    private Integer resolveImageCount(ImageGenerationRequest request) {
        return request.n() == null || request.n() <= 0 ? DEFAULT_IMAGE_COUNT : request.n();
    }

    private ImageGenerationResult openAiGenerateImage(AigcModel model, ImageGenerationRequest request) {
        OpenAIClient client = OpenAIOkHttpClient.builder()
                .apiKey(defaultApiKey(model))
                .baseUrl(ensureVersionSegment(model.getBaseUrl()))
                .build();
        OpenAiImageModel imageModel = OpenAiImageModel.builder()
                .openAiClient(client)
                .build();
        int[] size = parseSize(request.size());
        OpenAiImageOptions options = OpenAiImageOptions.builder()
                .model(model.getModel())
                .n(resolveImageCount(request))
                .quality(StrUtil.blankToDefault(request.quality(), DEFAULT_IMAGE_QUALITY))
                .width(size[0])
                .height(size[1])
                .build();
        ImageResponse response = imageModel.call(new ImagePrompt(request.prompt(), options));
        if (response == null || response.getResults() == null || response.getResults().isEmpty()) {
            throw new BizException(CoreErrorCode.CHAT_RUNTIME_ERROR);
        }
        Image image = response.getResult().getOutput();
        String url = image.getUrl() == null ? null : image.getUrl();
        return new ImageGenerationResult(url, image.getB64Json(), null);
    }

    /**
     * 解析 "1024x1024" 形式的尺寸，非法时回退默认值。
     */
    private int[] parseSize(String size) {
        String value = StrUtil.blankToDefault(size, DEFAULT_IMAGE_SIZE).trim().toLowerCase();
        String[] parts = value.split("x");
        if (parts.length == 2) {
            try {
                return new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())};
            } catch (NumberFormatException ignored) {
                // 落到默认值
            }
        }
        String[] defaults = DEFAULT_IMAGE_SIZE.split("x");
        return new int[]{Integer.parseInt(defaults[0]), Integer.parseInt(defaults[1])};
    }

    /**
     * 保证端点根地址自带版本段（/v1、/v3、/v4…）：官方 SDK 在 baseUrl 后直接拼资源路径。
     */
    private String ensureVersionSegment(String baseUrl) {
        if (StrUtil.isBlank(baseUrl)) {
            return null;
        }
        String normalized = StrUtil.removeSuffix(baseUrl.trim(), "/");
        return VERSION_SEGMENT.matcher(normalized).matches()
                ? normalized
                : normalized + "/v1";
    }

    private ImageGenerationResult geminiGenerateImage(AigcModel model, ImageGenerationRequest request) {
        int count = request.n() == null || request.n() <= 0 ? DEFAULT_IMAGE_COUNT : request.n();
        String baseUrl = StrUtil.blankToDefault(
                model.getBaseUrl(), "https://generativelanguage.googleapis.com/v1beta");
        String endpoint = StrUtil.removeSuffix(baseUrl, "/")
                + "/models/" + model.getModel() + ":predict";
        Map<String, Object> body = Map.of(
                "instances", List.of(Map.of("prompt", request.prompt())),
                "parameters", Map.of("sampleCount", count)
        );
        JsonNode response = RestClient.create()
                .post()
                .uri(endpoint)
                .header("x-goog-api-key", defaultApiKey(model))
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (response == null || !response.has("predictions")) {
            throw new BizException(CoreErrorCode.CHAT_RUNTIME_ERROR);
        }
        JsonNode prediction = response.path("predictions").get(0);
        String base64 = prediction.path("bytesBase64Encoded").asText();
        String revisedPrompt = prediction.path("prompt").asText(null);
        return new ImageGenerationResult(null, base64, revisedPrompt);
    }

    @Override
    public String recognizeText(String modelId, String prompt, String imageDataUrl) {
        AigcModel model = loadModel(modelId);
        log.info("识别图片文字，modelId={}, model={}", modelId, model.getModel());
        long startTime = System.currentTimeMillis();
        try {
            String result = doRecognizeText(model, prompt, imageDataUrl);
            modelCallRecorder.record(ModelCallRecord.builder()
                    .metadata(metadataOf(model, ModelCallScene.IMAGE_OCR))
                    .callType(ModelCallType.OCR)
                    .success(true)
                    .itemCount(1)
                    .duration(System.currentTimeMillis() - startTime)
                    .build());
            return result;
        } catch (RuntimeException ex) {
            modelCallRecorder.record(ModelCallRecord.builder()
                    .metadata(metadataOf(model, ModelCallScene.IMAGE_OCR))
                    .callType(ModelCallType.OCR)
                    .success(false)
                    .duration(System.currentTimeMillis() - startTime)
                    .errorMessage(ex.getMessage())
                    .build());
            // 厂商错误（如 429 余额不足/限流）透传给调用方
            throw new BizException("MODEL_CALL_FAILED",
                    (ex.getMessage() == null ? "模型调用失败" : ex.getMessage()));
        }
    }

    private String doRecognizeText(AigcModel model, String prompt, String imageDataUrl) {
        OpenAIClient client = OpenAIOkHttpClient.builder()
                .apiKey(defaultApiKey(model))
                .baseUrl(ensureVersionSegment(model.getBaseUrl()))
                .build();
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .openAiClient(client)
                .options(buildChatOptions(model))
                .build();
        String userPrompt = StrUtil.blankToDefault(prompt, DEFAULT_OCR_PROMPT);

        UserMessage.Builder messageBuilder = UserMessage.builder().text(userPrompt);
        Media media = parseImageMedia(imageDataUrl);
        if (media != null) {
            messageBuilder.media(media);
        }
        ChatResponse response = chatModel.call(new Prompt(List.of(messageBuilder.build())));
        if (response == null || response.getResult() == null) {
            throw new BizException(CoreErrorCode.CHAT_RUNTIME_ERROR);
        }
        return ((AssistantMessage) response.getResult().getOutput()).getText();
    }

    /**
     * OCR 走聊天补全接口，必须显式带上模型名，否则 Spring AI 会退回其内置默认模型。
     */
    private OpenAiChatOptions buildChatOptions(AigcModel model) {
        // Spring AI 2.1 的 OpenAiChatModel.builder().build() 用 options 里的
        // apiKey/baseUrl 自建异步 client，缺 credential 会抛 "credential source" 错
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder()
                .model(model.getModel())
                .apiKey(defaultApiKey(model))
                .baseUrl(ensureVersionSegment(model.getBaseUrl()));
        if (model.getMaxToken() != null && model.getMaxToken() > 0) {
            builder.maxTokens(model.getMaxToken());
        }
        if (model.getTemperature() != null) {
            builder.temperature(model.getTemperature());
        }
        if (model.getTopP() != null) {
            builder.topP(model.getTopP());
        }
        return builder.build();
    }

    /**
     * 把前端传来的 data URL 转成 Spring AI 的多模态内容；无法解析时返回 null（降级为纯文本识别）。
     */
    private Media parseImageMedia(String imageDataUrl) {
        if (StrUtil.isBlank(imageDataUrl) || !imageDataUrl.startsWith("data:")) {
            return null;
        }
        int commaIndex = imageDataUrl.indexOf(',');
        if (commaIndex < 0) {
            return null;
        }
        String meta = imageDataUrl.substring("data:".length(), commaIndex);
        String payload = imageDataUrl.substring(commaIndex + 1);
        String mime = meta.split(";")[0];
        try {
            byte[] bytes = meta.contains("base64")
                    ? Base64.getDecoder().decode(payload)
                    : URLDecoder.decode(payload, StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_8);
            return new Media(MimeTypeUtils.parseMimeType(StrUtil.blankToDefault(mime, "image/png")),
                    new ByteArrayResource(bytes));
        } catch (Exception ex) {
            log.warn("图片内容解析失败，降级为纯文本识别", ex);
            return null;
        }
    }

    private AigcModel loadModel(String modelId) {
        if (StrUtil.isBlank(modelId)) {
            throw new BizException(CoreErrorCode.MODEL_NOT_FOUND);
        }
        AigcModel model = aigcModelService.getById(modelId);
        if (model == null) {
            throw new BizException(CoreErrorCode.MODEL_NOT_FOUND);
        }
        return model;
    }

    private String defaultApiKey(AigcModel model) {
        return StrUtil.isBlank(model.getApiKey()) ? EMPTY_API_KEY : model.getApiKey();
    }
}