package cn.aip.aigc.biz.service.catalog;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 厂商模型目录解析自检：OpenAI 兼容格式 / Ollama 格式 / 容错。
 */
class ModelCatalogServiceParseTest {

    @Test
    void parsesOpenAiCompatibleDataIds() {
        List<String> ids = ModelCatalogService.parseModelIds(
                "ZHIPU", "{\"object\":\"list\",\"data\":[{\"id\":\"glm-5.2\"},{\"id\":\"glm-5.3\"}]}");
        assertThat(ids).containsExactly("glm-5.2", "glm-5.3");
    }

    @Test
    void parsesOllamaTagNames() {
        List<String> names = ModelCatalogService.parseModelIds(
                "OLLAMA", "{\"models\":[{\"name\":\"qwen3:8b\"},{\"name\":\"llama3:latest\"}]}");
        assertThat(names).containsExactly("qwen3:8b", "llama3:latest");
    }

    @Test
    void blankOrGarbageBodyYieldsEmptyList() {
        assertThat(ModelCatalogService.parseModelIds("ZHIPU", null)).isEmpty();
        assertThat(ModelCatalogService.parseModelIds("ZHIPU", "")).isEmpty();
        assertThat(ModelCatalogService.parseModelIds("ZHIPU", "not-json")).isEmpty();
        assertThat(ModelCatalogService.parseModelIds("ZHIPU", "{\"data\":\"oops\"}")).isEmpty();
    }
}
