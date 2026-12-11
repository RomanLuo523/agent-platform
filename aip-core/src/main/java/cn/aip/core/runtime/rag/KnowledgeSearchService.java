package cn.aip.core.runtime.rag;

import cn.aip.aigc.biz.entity.AigcDocs;
import cn.aip.aigc.biz.service.AigcDocsService;
import cn.aip.aigc.biz.service.AigcSegmentService;
import cn.aip.aigc.biz.entity.AigcKnowledge;
import cn.aip.aigc.biz.entity.AigcSegment;
import cn.aip.core.chat.model.knowledge.KnowledgeSearchHit;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 知识检索服务（混合检索）。
 *
 * <p>向量路（{@link PgVectorKnowledgeRetriever}，按知识库各自的向量库与嵌入模型）
 * 与关键词路（切片表 LIKE，对编号/代码/精确术语友好）并行召回，
 * 以 Reciprocal Rank Fusion 融合排序；配置了 Rerank 模型时（{@link RerankService}）
 * 再对融合候选重排，失败降级 RRF 原序。</p>
 *
 * @author agent-platform Team
 * @since 2026/3/25
 */
@Component
@Slf4j
public class KnowledgeSearchService {

    private static final int DEFAULT_TOP_K = 5;
    private static final int DEFAULT_FETCH_MULTIPLIER = 6;
    /** RRF 常数（标准值 60）。 */
    private static final int RRF_K = 60;
    /** 两路融合权重：语义向量召回为主场景，按离线评测可调（参照 Weighted RRF 方案）。 */
    private static final double VECTOR_WEIGHT = 0.7D;
    private static final double KEYWORD_WEIGHT = 0.3D;
    /** 送入 Rerank 精排前的候选截断数（控制精排耗时与费用，参照 Top30 方案）。 */
    private static final int RERANK_CANDIDATE_LIMIT = 30;
    /** 上下文回填：命中切片的相邻切片范围（父子块检索的轻量近似：小块召回、大块返回）。 */
    private static final int CONTEXT_EXPAND_RANGE = 1;
    /** 命中内容注入 Prompt 的最大长度（切片默认 800 字符，留余量防异常大切片）。 */
    private static final int MAX_CONTENT_LENGTH = 1200;

    /** 向量路召回函数（生产实现为 {@link PgVectorKnowledgeRetriever}，测试注入替身）。 */
    public interface VectorSearchFunction {
        List<KnowledgeSearchHit> search(AigcKnowledge knowledge, String query, Integer topK);
    }

    /** Rerank 函数：返回按相关性排序的候选下标；不可用时返回 null（降级原序）。 */
    public interface RerankFunction {
        List<Integer> rerank(String query, List<String> documents);
    }

    private final AigcSegmentServiceAdapter segmentAdapter;
    private final VectorSearchFunction vectorSearchFunction;
    private final RerankFunction rerankFunction;

    /** MyBatis-Plus 服务适配：测试中可为 null（关键词路自动降级）。 */
    record AigcSegmentServiceAdapter(AigcSegmentService segmentService, AigcDocsService docsService) {
    }

    @Autowired
    public KnowledgeSearchService(
            cn.aip.aigc.biz.service.AigcSegmentService segmentService,
            cn.aip.aigc.biz.service.AigcDocsService docsService,
            VectorSearchFunction vectorSearchFunction,
            @Autowired(required = false) RerankFunction rerankFunction) {
        this.segmentAdapter = segmentService == null
                ? null
                : new AigcSegmentServiceAdapter(segmentService, docsService);
        this.vectorSearchFunction = vectorSearchFunction;
        this.rerankFunction = rerankFunction;
    }

    /**
     * 混合检索：向量 + 关键词两路召回，RRF 融合，可选 rerank 重排。
     */
    public List<KnowledgeSearchHit> search(List<AigcKnowledge> knowledges, String query, Integer topK) {
        if (knowledges == null || knowledges.isEmpty() || query == null || query.isBlank()) {
            return List.of();
        }
        List<String> knowledgeIds = knowledges.stream()
                .map(AigcKnowledge::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (knowledgeIds.isEmpty()) {
            return List.of();
        }

        int limitedTopK = normalizeTopK(topK);

        List<KnowledgeSearchHit> keywordHits = keywordSearch(knowledges, knowledgeIds, query, limitedTopK);
        List<KnowledgeSearchHit> vectorHits = vectorSearch(knowledges, query, limitedTopK);

        List<KnowledgeSearchHit> fused = fuse(keywordHits, vectorHits);
        // 精排只处理融合后的头部候选（控制 rerank 耗时与费用）
        List<KnowledgeSearchHit> candidates = fused.stream().limit(RERANK_CANDIDATE_LIMIT).toList();
        candidates = rerank(query, candidates);
        List<KnowledgeSearchHit> hits = expandContext(candidates.stream().limit(limitedTopK).toList());
        log.info("完成混合知识检索，knowledgeSize={}, keywordHits={}, vectorHits={}, hitSize={}",
                knowledges.size(), keywordHits.size(), vectorHits.size(), hits.size());
        return hits;
    }

    private List<KnowledgeSearchHit> keywordSearch(
            List<AigcKnowledge> knowledges, List<String> knowledgeIds, String query, int limitedTopK) {
        if (segmentAdapter == null) {
            return List.of();
        }
        Page<AigcSegment> page = new Page<>(1, (long) limitedTopK * DEFAULT_FETCH_MULTIPLIER);
        List<AigcSegment> segments = segmentAdapter.segmentService().lambdaQuery()
                .in(AigcSegment::getKnowledgeId, knowledgeIds)
                .eq(AigcSegment::getEnabled, Boolean.TRUE)
                .like(AigcSegment::getContent, query)
                .page(page)
                .getRecords();
        if (segments.isEmpty()) {
            return List.of();
        }
        Map<String, AigcKnowledge> knowledgeMap = knowledges.stream()
                .collect(Collectors.toMap(AigcKnowledge::getId, Function.identity(), (left, right) -> left));
        Map<String, AigcDocs> docsMap = loadDocsMap(segments);
        return segments.stream()
                .map(segment -> toHit(segment, query, knowledgeMap, docsMap))
                .sorted(Comparator.comparingDouble(KnowledgeSearchHit::getScore).reversed())
                .toList();
    }

    private List<KnowledgeSearchHit> vectorSearch(List<AigcKnowledge> knowledges, String query, int limitedTopK) {
        if (vectorSearchFunction == null) {
            return List.of();
        }
        List<KnowledgeSearchHit> hits = new ArrayList<>();
        for (AigcKnowledge knowledge : knowledges) {
            try {
                List<KnowledgeSearchHit> knowledgeHits = vectorSearchFunction.search(
                        knowledge, query, normalizeKnowledgeTopK(knowledge, limitedTopK));
                // minScore 是向量相似度阈值，只约束向量路候选（关键词分是词频启发式，不可比）
                double minScore = knowledge.getMinScore() != null ? knowledge.getMinScore() : 0.0D;
                knowledgeHits.stream()
                        .filter(hit -> hit.getScore() == null || hit.getScore() >= minScore)
                        .forEach(hits::add);
            } catch (Exception ex) {
                log.warn("知识库向量检索失败，已跳过该库，knowledgeId={}", knowledge.getId(), ex);
            }
        }
        return hits;
    }

    /**
     * Reciprocal Rank Fusion：两路命中按 segmentId 去重合并，
     * 融合分 = Σ 1/(RRF_K + rank)，两路同时命中天然获得加权。
     */
    private List<KnowledgeSearchHit> fuse(List<KnowledgeSearchHit> keywordHits, List<KnowledgeSearchHit> vectorHits) {
        Map<String, Double> fusedScore = new LinkedHashMap<>();
        Map<String, KnowledgeSearchHit> merged = new LinkedHashMap<>();
        accumulate(keywordHits, fusedScore, merged, KEYWORD_WEIGHT);
        accumulate(vectorHits, fusedScore, merged, VECTOR_WEIGHT);
        return fusedScore.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(entry -> {
                    KnowledgeSearchHit hit = merged.get(entry.getKey());
                    hit.setScore(entry.getValue());
                    return hit;
                })
                .toList();
    }

    private void accumulate(
            List<KnowledgeSearchHit> hits, Map<String, Double> fusedScore, Map<String, KnowledgeSearchHit> merged,
            double weight) {
        int rank = 1;
        for (KnowledgeSearchHit hit : hits) {
            String key = hit.getSegmentId() != null ? hit.getSegmentId() : hit.getKnowledgeId() + ":" + rank;
            fusedScore.merge(key, weight / (RRF_K + rank), Double::sum);
            merged.putIfAbsent(key, hit);
            rank++;
        }
    }

    /** Rerank 重排：按 rerank 返回的下标序重建列表；失败/不可用降级 RRF 原序。 */
    /**
     * 父子块检索的轻量近似：小块精准召回后，按 position 回填相邻切片，
     * 为大模型补充完整上下文（前一片 + 当前 + 后一片，去重）。
     */
    private List<KnowledgeSearchHit> expandContext(List<KnowledgeSearchHit> hits) {
        if (segmentAdapter == null || hits.isEmpty()) {
            return hits;
        }
        Map<String, KnowledgeSearchHit> byKey = new LinkedHashMap<>();
        for (KnowledgeSearchHit hit : hits) {
            Map<String, Object> metadata = hit.getMetadata() == null ? Map.of() : hit.getMetadata();
            String docsId = hit.getDocsId() != null ? hit.getDocsId() : text(metadata.get("docsId"), null);
            Object positionObj = metadata.get("position");
            if (docsId == null || !(positionObj instanceof Number position)) {
                byKey.put(hitKey(hit), hit);
                continue;
            }
            List<Integer> positions = List.of(position.intValue() - CONTEXT_EXPAND_RANGE,
                    position.intValue(), position.intValue() + CONTEXT_EXPAND_RANGE);
            List<AigcSegment> neighbors = segmentAdapter.segmentService().lambdaQuery()
                    .eq(AigcSegment::getDocsId, docsId)
                    .in(AigcSegment::getPosition, positions)
                    .eq(AigcSegment::getEnabled, Boolean.TRUE)
                    .orderByAsc(AigcSegment::getPosition)
                    .list();
            if (neighbors.size() <= 1) {
                byKey.put(hitKey(hit), hit);
                continue;
            }
            StringBuilder content = new StringBuilder();
            for (AigcSegment neighbor : neighbors) {
                if (content.length() > 0) {
                    content.append("\n\n……\n\n");
                }
                content.append(neighbor.getContent() == null ? "" : neighbor.getContent());
            }
            KnowledgeSearchHit expanded = new KnowledgeSearchHit();
            expanded.setKnowledgeId(hit.getKnowledgeId());
            expanded.setKnowledgeName(hit.getKnowledgeName());
            expanded.setDocsId(hit.getDocsId());
            expanded.setDocsName(hit.getDocsName());
            expanded.setSegmentId(hit.getSegmentId());
            expanded.setScore(hit.getScore());
            expanded.setContent(trimContent(content.toString()));
            expanded.setMetadata(hit.getMetadata());
            byKey.put(hitKey(hit), expanded);
        }
        return new ArrayList<>(byKey.values());
    }

    private String hitKey(KnowledgeSearchHit hit) {
        return hit.getSegmentId() != null ? hit.getSegmentId() : String.valueOf(hit.getScore());
    }

    private List<KnowledgeSearchHit> rerank(String query, List<KnowledgeSearchHit> fused) {
        if (rerankFunction == null || fused.size() <= 1) {
            return fused;
        }
        try {
            List<String> documents = fused.stream()
                    .map(hit -> hit.getContent() == null ? "" : hit.getContent())
                    .toList();
            List<Integer> order = rerankFunction.rerank(query, documents);
            if (order == null
                    || order.size() != documents.size()
                    || !order.stream().allMatch(index -> index >= 0 && index < fused.size())) {
                return fused;
            }
            List<KnowledgeSearchHit> reranked = new ArrayList<>();
            for (int index : order) {
                KnowledgeSearchHit hit = fused.get(index);
                // rerank 相关性排名覆盖融合分，便于后续按 score 展示
                hit.setScore((double) (documents.size() - reranked.size()));
                reranked.add(hit);
            }
            return reranked;
        } catch (Exception ex) {
            log.warn("Rerank 失败，降级 RRF 原序：{}", ex.getMessage());
            return fused;
        }
    }

    private Map<String, AigcDocs> loadDocsMap(List<AigcSegment> segments) {
        List<String> docsIds = segments.stream()
                .map(AigcSegment::getDocsId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (docsIds.isEmpty() || segmentAdapter.docsService() == null) {
            return Collections.emptyMap();
        }
        return segmentAdapter.docsService().lambdaQuery()
                .in(AigcDocs::getId, docsIds)
                .list()
                .stream()
                .collect(Collectors.toMap(AigcDocs::getId, Function.identity(), (left, right) -> left));
    }

    private KnowledgeSearchHit toHit(
            AigcSegment segment,
            String query,
            Map<String, AigcKnowledge> knowledgeMap,
            Map<String, AigcDocs> docsMap
    ) {
        AigcKnowledge knowledge = knowledgeMap.get(segment.getKnowledgeId());
        AigcDocs docs = docsMap.get(segment.getDocsId());
        double score = calculateScore(segment.getContent(), query, segment.getPosition());

        KnowledgeSearchHit hit = new KnowledgeSearchHit();
        hit.setKnowledgeId(segment.getKnowledgeId());
        hit.setKnowledgeName(knowledge == null ? null : knowledge.getName());
        hit.setDocsId(segment.getDocsId());
        hit.setDocsName(docs == null ? null : docs.getName());
        hit.setSegmentId(segment.getId());
        hit.setScore(score);
        hit.setContent(trimContent(segment.getContent()));
        hit.setMetadata(buildMetadata(segment, knowledge, docs, score));
        return hit;
    }

    private Map<String, Object> buildMetadata(AigcSegment segment, AigcKnowledge knowledge, AigcDocs docs, double score) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        putIfPresent(metadata, "knowledgeId", segment.getKnowledgeId());
        putIfPresent(metadata, "knowledgeName", knowledge == null ? null : knowledge.getName());
        putIfPresent(metadata, "docsId", segment.getDocsId());
        putIfPresent(metadata, "docsName", docs == null ? null : docs.getName());
        putIfPresent(metadata, "segmentId", segment.getId());
        metadata.put("position", segment.getPosition());
        metadata.put("score", score);
        putIfPresent(metadata, "segmentName", segment.getName());
        return metadata;
    }

    private double calculateScore(String content, String query, Integer position) {
        String safeContent = content == null ? "" : content.toLowerCase();
        String safeQuery = query.toLowerCase();
        int frequency = countOccurrences(safeContent, safeQuery);
        int firstIndex = safeContent.indexOf(safeQuery);
        double exactMatchBonus = firstIndex >= 0 ? 1.0D : 0.0D;
        double positionBonus = position == null ? 0.0D : Math.max(0.0D, 1.0D - (position * 0.01D));
        return frequency * 2.0D + exactMatchBonus + positionBonus;
    }

    private int countOccurrences(String content, String query) {
        if (query.isBlank()) {
            return 0;
        }
        int count = 0;
        int fromIndex = 0;
        while (fromIndex >= 0) {
            fromIndex = content.indexOf(query, fromIndex);
            if (fromIndex >= 0) {
                count++;
                fromIndex += query.length();
            }
        }
        return count;
    }

    private String trimContent(String content) {
        if (content == null) {
            return "";
        }
        return content.length() <= MAX_CONTENT_LENGTH ? content : content.substring(0, MAX_CONTENT_LENGTH);
    }

    private int normalizeTopK(Integer topK) {
        return topK == null || topK <= 0 ? DEFAULT_TOP_K : topK;
    }

    /** 知识库级召回数：未配置时用全局默认。 */
    private int normalizeKnowledgeTopK(AigcKnowledge knowledge, int defaultTopK) {
        return knowledge.getMaxResults() != null && knowledge.getMaxResults() > 0
                ? knowledge.getMaxResults()
                : defaultTopK;
    }

    private String text(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private void putIfPresent(Map<String, Object> metadata, String key, Object value) {
        if (value != null) {
            metadata.put(key, value);
        }
    }
}
