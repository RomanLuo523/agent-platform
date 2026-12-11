package cn.aip.media.controller;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 图像编辑响应解析自检（OpenAI 兼容族 / Gemini 族）。 */
class ImageEditParseTest {

    @Test
    void parsesOpenAiUrl() {
        var result = ImageEditController.parseOpenAiResponse(
                "{\"data\":[{\"url\":\"https://x/y.png\"}]}", "VOLCENGINE");
        assertThat(result.url()).isEqualTo("https://x/y.png");
    }

    @Test
    void parsesOpenAiBase64() {
        byte[] expected = "img-bytes".getBytes();
        var result = ImageEditController.parseOpenAiResponse(
                "{\"data\":[{\"b64_json\":\"" + Base64.getEncoder().encodeToString(expected) + "\"}]}",
                "ZHIPU");
        assertThat(result.b64()).isEqualTo(expected);
    }

    @Test
    void parsesGeminiInlineData() {
        byte[] expected = "gemini-img".getBytes();
        String body = "{\"candidates\":[{\"content\":{\"parts\":["
                + "{\"text\":\"ok\"},{\"inline_data\":{\"mime_type\":\"image/png\",\"data\":\""
                + Base64.getEncoder().encodeToString(expected) + "\"}}]}}]}";
        assertThat(ImageEditController.parseGeminiResponse(body)).isEqualTo(expected);
    }

    @Test
    void garbageResponsesThrow() {
        assertThatThrownBy(() -> ImageEditController.parseOpenAiResponse("not-json", "X"))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> ImageEditController.parseGeminiResponse("{}"))
                .isInstanceOf(RuntimeException.class);
    }
}
