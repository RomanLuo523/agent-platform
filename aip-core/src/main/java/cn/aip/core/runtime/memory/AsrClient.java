package cn.aip.core.runtime.memory;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/**
 * ASR 语音转文字客户端（OpenAI 兼容 audio/transcriptions 协议）。
 *
 * <p>配置 agent-platform.asr.url（如 Xinference 部署的 whisper，或厂商兼容网关）；
 * 未配置时抛出明确提示，音频/视频知识库解析降级为失败并指引配置。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@Slf4j
@Component
public class AsrClient {

    private final RestClient restClient;
    private final String asrUrl;
    private final String asrModel;
    private final String asrKey;

    public AsrClient(
            @Value("${agent-platform.asr.url:}") String asrUrl,
            @Value("${agent-platform.asr.model:whisper-large-v3}") String asrModel,
            @Value("${agent-platform.asr.key:}") String asrKey) {
        this.asrUrl = asrUrl;
        this.asrModel = asrModel;
        this.asrKey = asrKey;
        java.net.http.HttpClient httpClient = java.net.http.HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .proxy(java.net.ProxySelector.of(null))
                .build();
        org.springframework.http.client.JdkClientHttpRequestFactory factory =
                new org.springframework.http.client.JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMinutes(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /** 转写音频文件（bytes/filename）为文本。 */
    public String transcribe(byte[] audioBytes, String filename) {
        if (asrUrl == null || asrUrl.isBlank()) {
            throw new IllegalStateException(
                    "未配置 ASR 服务（application.yml agent-platform.asr.url，"
                            + "如 Xinference whisper 的 OpenAI 兼容地址），无法解析音频");
        }
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(audioBytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        form.add("model", asrModel);
        String body = restClient.post()
                .uri(trimSlash(asrUrl) + "/audio/transcriptions")
                .headers(headers -> {
                    if (asrKey != null && !asrKey.isBlank()) {
                        headers.setBearerAuth(asrKey);
                    }
                })
                .contentType(org.springframework.http.MediaType.MULTIPART_FORM_DATA)
                .body(form)
                .retrieve()
                .body(String.class);
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(body == null ? "" : body).path("text").asText("");
        } catch (Exception ex) {
            return body == null ? "" : body;
        }
    }

    private String trimSlash(String url) {
        String value = url == null ? "" : url.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

}
