package cn.aip.core.runtime.rag;

import cn.aip.aigc.biz.entity.AigcKnowledge;
import cn.aip.core.chat.model.knowledge.KnowledgeSearchHit;
import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;

/**
 * 基于切片表的关键词检索器。
 *
 * @author agent-platform Team
 * @since 2026/3/25
 */
public class KeywordSegmentContentRetriever {

    private final KnowledgeSearchService knowledgeSearchService;
    private final List<AigcKnowledge> knowledges;
    private final int topK;

    public KeywordSegmentContentRetriever(
            KnowledgeSearchService knowledgeSearchService,
            List<AigcKnowledge> knowledges,
            int topK
    ) {
        this.knowledgeSearchService = knowledgeSearchService;
        this.knowledges = knowledges;
        this.topK = topK;
    }

    public List<Document> retrieve(String query) {
        return knowledgeSearchService.search(knowledges, query, topK).stream()
                .map(this::toDocument)
                .toList();
    }

    private Document toDocument(KnowledgeSearchHit hit) {
        Map<String, Object> metadata = hit.getMetadata() == null ? Map.of() : hit.getMetadata();
        return new Document(hit.getContent(), metadata);
    }
}
