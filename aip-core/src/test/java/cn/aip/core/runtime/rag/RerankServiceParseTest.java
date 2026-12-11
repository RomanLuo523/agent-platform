package cn.aip.core.runtime.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Rerank 响应解析自检（Cohere/Jina 兼容格式）。 */
class RerankServiceParseTest {

    @Test
    void parsesResultsSortedByRelevanceScore() {
        List<Integer> order = RerankService.parseResults(
                "{\"results\":[{\"index\":0,\"relevance_score\":0.2},"
                        + "{\"index\":2,\"relevance_score\":0.9},"
                        + "{\"index\":1,\"relevance_score\":0.5}]}");
        assertThat(order).containsExactly(2, 1, 0);
    }

    @Test
    void blankOrGarbageReturnsNull() {
        assertThat(RerankService.parseResults(null)).isNull();
        assertThat(RerankService.parseResults("")).isNull();
        assertThat(RerankService.parseResults("not-json")).isNull();
        assertThat(RerankService.parseResults("{\"results\":[]}")).isNull();
        assertThat(RerankService.parseResults("{\"error\":\"x\"}")).isNull();
    }
}
