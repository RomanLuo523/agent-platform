package cn.aip.core.runtime.memory;

import cn.aip.aigc.biz.entity.AigcMemory;
import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.entity.AigcVectorStore;
import cn.aip.aigc.biz.service.AigcMemoryService;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.aigc.biz.service.AigcVectorStoreService;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import cn.aip.core.runtime.factory.VectorStoreFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 长期记忆服务（参照 OpenViking Memory 上下文类型，存储走中间件）。
 *
 * <p>正文存 MySQL（审计与降级检索）；配置了记忆向量库时同步向量化，
 * 召回走语义相似度（metadata 按 userId 过滤实现多租户隔离）；
 * 未配置时降级为 MySQL 关键词召回。服务无本地状态，支持多节点部署。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LongTermMemoryService {

    private static final List<String> MEMORY_TYPES = List.of("profile", "preferences", "entities", "events");

    private final AigcMemoryService aigcMemoryService;
    private final AigcVectorStoreService aigcVectorStoreService;
    private final AigcModelService aigcModelService;
    private final SpringAiModelFactory springAiModelFactory;
    private final VectorStoreFactory vectorStoreFactory;
    private final MemoryProperties memoryProperties;

    /** 记忆条目草稿（LLM 提取结果）。 */
    public record MemoryDraft(String type, String content) {
    }

    /** 保存记忆条目：MySQL 落库（同用户同类型同内容去重）+ 可选向量化。 */
    public void saveAll(String userId, String agentId, String conversationId, List<MemoryDraft> drafts) {
        if (drafts == null || drafts.isEmpty() || userId == null || userId.isBlank()) {
            return;
        }
        for (MemoryDraft draft : drafts) {
            String type = draft.type() == null ? "events" : draft.type().toLowerCase();
            if (!MEMORY_TYPES.contains(type) || draft.content() == null || draft.content().isBlank()) {
                continue;
            }
            boolean exists = aigcMemoryService.lambdaQuery()
                    .eq(AigcMemory::getUserId, userId)
                    .eq(AigcMemory::getMemoryType, type)
                    .eq(AigcMemory::getContent, draft.content().trim())
                    .exists();
            if (exists) {
                continue;
            }
            AigcMemory memory = new AigcMemory();
            memory.setUserId(userId);
            memory.setAgentId(agentId);
            memory.setConversationId(conversationId);
            memory.setMemoryType(type);
            memory.setContent(draft.content().trim());
            memory.setAbstractText(abstractOf(draft.content()));
            aigcMemoryService.save(memory);
            embedToVectorStore(memory, userId);
        }
    }

    /** 召回与当前问题相关的长期记忆（语义优先，MySQL 关键词降级）。 */
    public List<String> recall(String userId, String query, int topK) {
        if (userId == null || userId.isBlank() || query == null || query.isBlank()) {
            return List.of();
        }
        List<String> semantic = recallSemantic(userId, query, topK);
        if (!semantic.isEmpty()) {
            return semantic;
        }
        return recallFallback(userId, query, topK);
    }

    private List<String> recallSemantic(String userId, String query, int topK) {
        String vectorStoreId = memoryProperties.getVectorStoreId();
        String embeddingModelId = memoryProperties.getEmbeddingModelId();
        if (vectorStoreId == null || vectorStoreId.isBlank()
                || embeddingModelId == null || embeddingModelId.isBlank()) {
            return List.of();
        }
        try {
            AigcVectorStore vectorStoreConfig = aigcVectorStoreService.getById(vectorStoreId);
            AigcModel embeddingModelConfig = aigcModelService.getById(embeddingModelId);
            if (vectorStoreConfig == null || embeddingModelConfig == null) {
                return List.of();
            }
            EmbeddingModel embeddingModel = springAiModelFactory.getEmbeddingModel(embeddingModelConfig);
            VectorStore store = vectorStoreFactory.getStore(vectorStoreConfig, embeddingModel);
            List<Document> documents = store.similaritySearch(SearchRequest.builder()
                    .query(query)
                    .topK(topK)
                    .filterExpression("userId == '" + userId + "'")
                    .build());
            return documents.stream()
                    .map(doc -> doc.getText() == null ? "" : doc.getText())
                    .filter(text -> !text.isBlank())
                    .toList();
        } catch (Exception ex) {
            log.warn("长期记忆语义召回失败，降级关键词召回：{}", ex.getMessage());
            return List.of();
        }
    }

    /**
     * 降级召回：中文无分词器，用 bigram 双向匹配——记忆正文的任意二元片段
     * 出现在查询中即视为相关（"暗号"等词可命中整句提问）。
     */
    private List<String> recallFallback(String userId, String query, int topK) {
        List<AigcMemory> memories = aigcMemoryService.lambdaQuery()
                .eq(AigcMemory::getUserId, userId)
                .orderByDesc(AigcMemory::getUpdateTime)
                .last("LIMIT " + Math.max(topK * 3, 10))
                .list();
        String normalizedQuery = query.toLowerCase();
        return memories.stream()
                .filter(m -> matchesByBigram(m.getContent(), normalizedQuery)
                        || matchesByBigram(m.getAbstractText(), normalizedQuery))
                .limit(topK)
                .map(AigcMemory::getContent)
                .filter(text -> text != null && !text.isBlank())
                .toList();
    }

    /** content 的任一连续二元片段出现在 query 中即命中（长度不足 2 的短文本按整串匹配）。 */
    private boolean matchesByBigram(String content, String query) {
        if (content == null || content.isBlank()) {
            return false;
        }
        String normalized = content.toLowerCase();
        if (normalized.length() <= 2) {
            return query.contains(normalized);
        }
        for (int i = 0; i + 2 <= normalized.length(); i++) {
            if (query.contains(normalized.substring(i, i + 2))) {
                return true;
            }
        }
        return false;
    }

    private void embedToVectorStore(AigcMemory memory, String userId) {
        String vectorStoreId = memoryProperties.getVectorStoreId();
        String embeddingModelId = memoryProperties.getEmbeddingModelId();
        if (vectorStoreId == null || vectorStoreId.isBlank()
                || embeddingModelId == null || embeddingModelId.isBlank()) {
            return;
        }
        try {
            AigcVectorStore vectorStoreConfig = aigcVectorStoreService.getById(vectorStoreId);
            AigcModel embeddingModelConfig = aigcModelService.getById(embeddingModelId);
            if (vectorStoreConfig == null || embeddingModelConfig == null) {
                return;
            }
            EmbeddingModel embeddingModel = springAiModelFactory.getEmbeddingModel(embeddingModelConfig);
            VectorStore store = vectorStoreFactory.getStore(vectorStoreConfig, embeddingModel);
            store.add(List.of(new Document(memory.getContent(), Map.of(
                    "memoryId", memory.getId(),
                    "userId", userId,
                    "agentId", memory.getAgentId() == null ? "" : memory.getAgentId(),
                    "memoryType", memory.getMemoryType(),
                    "abstractText", memory.getAbstractText() == null ? "" : memory.getAbstractText()))));
        } catch (Exception ex) {
            log.warn("长期记忆向量化失败（MySQL 正文不受影响），memoryId={}：{}", memory.getId(), ex.getMessage());
        }
    }

    private String abstractOf(String content) {
        String trimmed = content.trim();
        return trimmed.length() <= 200 ? trimmed : trimmed.substring(0, 200);
    }
}
