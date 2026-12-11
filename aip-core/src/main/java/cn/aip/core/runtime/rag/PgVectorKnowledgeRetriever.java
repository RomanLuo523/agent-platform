package cn.aip.core.runtime.rag;

import cn.aip.aigc.biz.entity.AigcKnowledge;
import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.entity.AigcVectorStore;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.aigc.biz.service.AigcVectorStoreService;
import cn.aip.core.chat.model.knowledge.KnowledgeSearchHit;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import cn.aip.core.runtime.factory.VectorStoreFactory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;

/**
 * 向量路检索实现：按知识库各自配置的向量库与嵌入模型做 similaritySearch。
 *
 * <p>与索引侧（{@code KnowledgeDocumentIndexProcessorImpl}）共用同一装配链，
 * 保证查询向量与写入向量来自同一模型与维度。检索失败不抛出（返回空列表），
 * 不阻断关键词路与主对话流程。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PgVectorKnowledgeRetriever implements KnowledgeSearchService.VectorSearchFunction {

    private final AigcVectorStoreService aigcVectorStoreService;
    private final AigcModelService aigcModelService;
    private final SpringAiModelFactory springAiModelFactory;
    private final VectorStoreFactory vectorStoreFactory;

    @Override
    public List<KnowledgeSearchHit> search(AigcKnowledge knowledge, String query, Integer topK) {
        if (knowledge == null
                || isBlank(knowledge.getVectorStoreId())
                || isBlank(knowledge.getVectorModelId())) {
            return List.of();
        }
        try {
            AigcVectorStore vectorStoreConfig = aigcVectorStoreService.getById(knowledge.getVectorStoreId());
            AigcModel embeddingModelConfig = aigcModelService.getById(knowledge.getVectorModelId());
            if (vectorStoreConfig == null || embeddingModelConfig == null) {
                return List.of();
            }
            EmbeddingModel embeddingModel = springAiModelFactory.getEmbeddingModel(embeddingModelConfig);
            VectorStore store = vectorStoreFactory.getStore(vectorStoreConfig, embeddingModel);
            List<Document> documents = store.similaritySearch(
                    SearchRequest.builder().query(query).topK(normalizeTopK(topK)).build());
            List<KnowledgeSearchHit> hits = new ArrayList<>();
            for (Document document : documents) {
                Double score = document.getScore();
                hits.add(toHit(knowledge, document, score == null ? 0.0D : score));
            }
            return hits;
        } catch (Exception ex) {
            log.warn("知识库向量检索失败，knowledgeId={}：{}", knowledge.getId(), ex.getMessage());
            return List.of();
        }
    }

    private KnowledgeSearchHit toHit(AigcKnowledge knowledge, Document document, double score) {
        Map<String, Object> metadata = document.getMetadata() == null ? Map.of() : document.getMetadata();
        KnowledgeSearchHit hit = new KnowledgeSearchHit();
        hit.setKnowledgeId(text(metadata.get("knowledgeId"), knowledge.getId()));
        hit.setKnowledgeName(text(metadata.get("knowledgeName"), knowledge.getName()));
        hit.setDocsId(text(metadata.get("docsId"), null));
        hit.setDocsName(text(metadata.get("docsName"), null));
        hit.setSegmentId(text(metadata.get("segmentId"), null));
        hit.setScore(score);
        hit.setContent(document.getText() == null ? "" : document.getText());
        Map<String, Object> merged = new LinkedHashMap<>(metadata);
        merged.put("score", score);
        hit.setMetadata(merged);
        return hit;
    }

    private String text(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private int normalizeTopK(Integer topK) {
        return topK == null || topK <= 0 ? 5 : topK;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
