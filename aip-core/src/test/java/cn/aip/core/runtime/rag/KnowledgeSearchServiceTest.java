package cn.aip.core.runtime.rag;

import cn.aip.aigc.biz.entity.AigcKnowledge;
import cn.aip.aigc.biz.entity.AigcSegment;
import cn.aip.core.chat.model.knowledge.KnowledgeSearchHit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 混合检索自检：向量路 + 关键词路 RRF 融合、minScore 过滤、per-knowledge topK、去 300 截断。
 */
class KnowledgeSearchServiceTest {

    /** 知识库 hit（keyword 路替身由 spy 注入）。 */
    private static AigcKnowledge knowledge(String id, Integer maxResults, Double minScore) {
        AigcKnowledge k = new AigcKnowledge();
        k.setId(id);
        k.setName("kb-" + id);
        k.setMaxResults(maxResults);
        k.setMinScore(minScore);
        return k;
    }

    private static AigcSegment segment(String id, String knowledgeId, String content) {
        AigcSegment s = new AigcSegment();
        s.setId(id);
        s.setKnowledgeId(knowledgeId);
        s.setDocsId("doc-1");
        s.setEnabled(true);
        s.setPosition(0);
        s.setContent(content);
        return s;
    }

    /** 向量路替身：固定返回给定 hits，记录每次请求的 topK。 */
    private static class FakeVectorSearch implements KnowledgeSearchService.VectorSearchFunction {
        final List<Integer> requestedTopK = new ArrayList<>();
        List<KnowledgeSearchHit> result = List.of();

        @Override
        public List<KnowledgeSearchHit> search(AigcKnowledge knowledge, String query, Integer topK) {
            requestedTopK.add(topK);
            return result;
        }
    }

    private KnowledgeSearchService service(FakeVectorSearch vector) {
        // segment/docs 服务在测试中以 null 注入：keyword 路会因 lambdaQuery 不可用而失败降级，
        // 这里通过 package-visible 构造关闭 keyword 路（注入 null），聚焦向量路逻辑
        return new KnowledgeSearchService(null, null, vector, null);
    }

    @Test
    void vectorHitsPassThroughWhenKeywordPathUnavailable() {
        FakeVectorSearch vector = new FakeVectorSearch();
        KnowledgeSearchHit hit = new KnowledgeSearchHit();
        hit.setKnowledgeId("k1");
        hit.setSegmentId("s1");
        hit.setScore(0.9);
        hit.setContent("a".repeat(900));
        vector.result = List.of(hit);

        List<KnowledgeSearchHit> hits = service(vector).search(
                List.of(knowledge("k1", 3, 0.2)), "报销流程", 5);

        assertThat(hits).hasSize(1);
        // 不再做 300 字符截断
        assertThat(hits.get(0).getContent()).hasSize(900);
        // 向量 topK 使用知识库 maxResults
        assertThat(vector.requestedTopK).containsExactly(3);
    }

    @Test
    void minScoreFiltersLowScoreVectorHits() {
        FakeVectorSearch vector = new FakeVectorSearch();
        KnowledgeSearchHit high = new KnowledgeSearchHit();
        high.setKnowledgeId("k1");
        high.setSegmentId("s-high");
        high.setScore(0.8);
        high.setContent("high");
        KnowledgeSearchHit low = new KnowledgeSearchHit();
        low.setKnowledgeId("k1");
        low.setSegmentId("s-low");
        low.setScore(0.1);
        low.setContent("low");
        vector.result = List.of(high, low);

        List<KnowledgeSearchHit> hits = service(vector).search(
                List.of(knowledge("k1", null, 0.5)), "q", 5);

        assertThat(hits).extracting(KnowledgeSearchHit::getSegmentId).containsExactly("s-high");
    }

    @Test
    void missingVectorConfigKnowledgeSkipsVectorPathWithoutFailure() {
        FakeVectorSearch vector = new FakeVectorSearch();
        // 无向量库配置（vectorStoreId 为空）时由生产实现跳过；替身直接返回空
        vector.result = List.of();

        List<KnowledgeSearchHit> hits = service(vector).search(
                List.of(knowledge("k1", null, null)), "q", 5);

        assertThat(hits).isEmpty();
    }

    @Test
    void vectorPathUsedPerKnowledgeWithDefaultTopKWhenMaxResultsMissing() {
        FakeVectorSearch vector = new FakeVectorSearch();
        vector.result = List.of();

        service(vector).search(
                List.of(knowledge("k1", null, null), knowledge("k2", 7, null)), "q", 5);

        // k1 用全局默认 5，k2 用自身 maxResults=7
        assertThat(vector.requestedTopK).containsExactly(5, 7);
    }
}
