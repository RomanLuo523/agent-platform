package cn.aip.core.chat.service.impl;

import cn.aip.aigc.biz.entity.AigcDocs;
import cn.aip.aigc.biz.entity.AigcKnowledge;
import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.entity.AigcSegment;
import cn.aip.aigc.biz.entity.AigcVectorStore;
import cn.aip.aigc.biz.service.AigcDocsService;
import cn.aip.aigc.biz.service.AigcKnowledgeService;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.aigc.biz.service.AigcSegmentService;
import cn.aip.aigc.biz.service.AigcVectorStoreService;
import cn.aip.common.exception.BizException;
import cn.aip.core.chat.model.request.SegmentContentUpdateRequest;
import cn.aip.core.chat.model.request.SegmentDeleteRequest;
import cn.aip.core.chat.model.request.SegmentEnabledRequest;
import cn.aip.core.chat.service.KnowledgeSegmentService;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import cn.aip.core.runtime.factory.VectorStoreFactory;
import cn.aip.core.runtime.rag.SegmentMetadataFactory;
import cn.aip.core.support.CoreErrorCode;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 知识库分段运行时服务实现。
 *
 * <p>分段检索直接命中向量库，因此分段的启停、编辑与删除都必须同步维护向量数据，
 * 否则数据库与向量库会出现不一致。</p>
 *
 * @author agent-platform Team
 * @since 2026/9/27
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class KnowledgeSegmentServiceImpl implements KnowledgeSegmentService {

    private final AigcKnowledgeService aigcKnowledgeService;
    private final AigcDocsService aigcDocsService;
    private final AigcSegmentService aigcSegmentService;
    private final AigcModelService aigcModelService;
    private final AigcVectorStoreService aigcVectorStoreService;
    private final SpringAiModelFactory springAiModelFactory;
    private final VectorStoreFactory vectorStoreFactory;
    private final SegmentMetadataFactory segmentMetadataFactory;

    @Override
    public List<AigcSegment> listSegments(String knowledgeId, String docsId) {
        AigcDocs docs = requireDocs(knowledgeId, docsId);
        log.info("查询文档分段列表，knowledgeId={}, docsId={}", knowledgeId, docs.getId());
        return aigcSegmentService.lambdaQuery()
                .eq(AigcSegment::getDocsId, docs.getId())
                .orderByAsc(AigcSegment::getPosition)
                .list();
    }

    @Override
    public void updateSegmentContent(String knowledgeId, String segmentId, SegmentContentUpdateRequest request) {
        AigcSegment segment = requireSegment(knowledgeId, segmentId);
        String content = request == null ? null : request.getContent();
        if (content == null || content.isBlank()) {
            throw new BizException(CoreErrorCode.INVALID_SEGMENT_REQUEST.code(), "分段内容不能为空");
        }
        aigcSegmentService.lambdaUpdate()
                .eq(AigcSegment::getId, segment.getId())
                .set(AigcSegment::getContent, content)
                .update();
        log.info("更新分段内容，docsId={}, segmentId={}, contentLength={}", segment.getDocsId(), segmentId, content.length());
    }

    @Override
    public void updateSegmentEnabled(String knowledgeId, String segmentId, SegmentEnabledRequest request) {
        AigcSegment segment = requireSegment(knowledgeId, segmentId);
        boolean enabled = request == null || request.getEnabled() == null ? Boolean.TRUE : request.getEnabled();
        SegmentEmbeddingContext context = loadEmbeddingContext(knowledgeId, segment.getDocsId());
        aigcSegmentService.lambdaUpdate()
                .eq(AigcSegment::getId, segment.getId())
                .set(AigcSegment::getEnabled, enabled)
                .update();
        if (enabled) {
            embedSegments(context, List.of(segment));
            log.info("启用分段并写入向量，knowledgeId={}, segmentId={}", knowledgeId, segmentId);
            return;
        }
        context.vectorStore().delete(List.of(segmentId));
        log.info("停用分段并移除向量，knowledgeId={}, segmentId={}", knowledgeId, segmentId);
    }

    @Override
    public void reindexSegment(String knowledgeId, String segmentId) {
        AigcSegment segment = requireSegment(knowledgeId, segmentId);
        if (!Objects.equals(Boolean.TRUE, segment.getEnabled())) {
            throw new BizException(CoreErrorCode.INVALID_SEGMENT_REQUEST.code(), "分段已停用，请先启用后再重新向量化");
        }
        SegmentEmbeddingContext context = loadEmbeddingContext(knowledgeId, segment.getDocsId());
        embedSegments(context, List.of(segment));
        log.info("完成单个分段重新向量化，knowledgeId={}, docsId={}, segmentId={}", knowledgeId, segment.getDocsId(), segmentId);
    }

    @Override
    public void deleteSegment(String knowledgeId, String segmentId) {
        requireSegment(knowledgeId, segmentId);
        SegmentDeleteRequest request = new SegmentDeleteRequest();
        request.setSegmentIds(List.of(segmentId));
        deleteSegments(knowledgeId, request);
    }

    @Override
    public void deleteSegments(String knowledgeId, SegmentDeleteRequest request) {
        List<String> segmentIds = request == null || request.getSegmentIds() == null
                ? List.of()
                : request.getSegmentIds();
        Set<String> uniqueIds = new LinkedHashSet<>(segmentIds);
        uniqueIds.removeIf(id -> id == null || id.isBlank());
        if (uniqueIds.isEmpty()) {
            throw new BizException(CoreErrorCode.INVALID_SEGMENT_REQUEST.code(), "请先选择要删除的分段");
        }
        List<AigcSegment> segments = aigcSegmentService.lambdaQuery()
                .eq(AigcSegment::getKnowledgeId, knowledgeId)
                .in(AigcSegment::getId, uniqueIds)
                .list();
        if (segments.isEmpty()) {
            throw new BizException(CoreErrorCode.SEGMENT_NOT_FOUND.code(), "分段不存在或不属于当前知识库");
        }
        List<String> removedIds = segments.stream().map(AigcSegment::getId).toList();
        // 先清理向量再删除记录：向量库不可用时保留数据库记录，用户可以重试，不会出现库里有数据但检索不到
        SegmentEmbeddingContext context = loadEmbeddingContext(knowledgeId, segments.get(0).getDocsId());
        context.vectorStore().delete(removedIds);
        aigcSegmentService.removeByIds(removedIds);
        log.info("删除分段并清理向量，knowledgeId={}, segmentCount={}", knowledgeId, removedIds.size());
    }

    private AigcDocs requireDocs(String knowledgeId, String docsId) {
        AigcKnowledge knowledge = aigcKnowledgeService.getById(knowledgeId);
        if (knowledge == null) {
            throw new BizException(CoreErrorCode.KNOWLEDGE_NOT_FOUND);
        }
        AigcDocs docs = aigcDocsService.getById(docsId);
        if (docs == null || !Objects.equals(knowledgeId, docs.getKnowledgeId())) {
            throw new BizException(CoreErrorCode.KNOWLEDGE_NOT_FOUND.code(), "文档不存在或不属于当前知识库");
        }
        return docs;
    }

    private AigcSegment requireSegment(String knowledgeId, String segmentId) {
        AigcSegment segment = aigcSegmentService.getById(segmentId);
        if (segment == null || !Objects.equals(knowledgeId, segment.getKnowledgeId())) {
            throw new BizException(CoreErrorCode.SEGMENT_NOT_FOUND.code(), "分段不存在或不属于当前知识库");
        }
        return segment;
    }

    private SegmentEmbeddingContext loadEmbeddingContext(String knowledgeId, String docsId) {
        AigcKnowledge knowledge = aigcKnowledgeService.getById(knowledgeId);
        if (knowledge == null) {
            throw new BizException(CoreErrorCode.KNOWLEDGE_NOT_FOUND);
        }
        AigcDocs docs = aigcDocsService.getById(docsId);
        if (docs == null) {
            throw new BizException(CoreErrorCode.KNOWLEDGE_NOT_FOUND.code(), "文档不存在或已被删除");
        }
        if (knowledge.getVectorStoreId() == null || knowledge.getVectorStoreId().isBlank()) {
            throw new BizException(CoreErrorCode.VECTOR_STORE_NOT_FOUND);
        }
        AigcVectorStore vectorStore = aigcVectorStoreService.getById(knowledge.getVectorStoreId());
        if (vectorStore == null) {
            throw new BizException(CoreErrorCode.VECTOR_STORE_NOT_FOUND);
        }
        if (knowledge.getVectorModelId() == null || knowledge.getVectorModelId().isBlank()) {
            throw new BizException(CoreErrorCode.MODEL_NOT_FOUND.code(), "知识库缺少向量模型配置");
        }
        AigcModel embeddingModelConfig = aigcModelService.getById(knowledge.getVectorModelId());
        if (embeddingModelConfig == null) {
            throw new BizException(CoreErrorCode.MODEL_NOT_FOUND);
        }
        if (!Objects.equals("EMBEDDING", embeddingModelConfig.getType())) {
            throw new BizException(
                    CoreErrorCode.MODEL_NOT_FOUND.code(),
                    "知识库绑定的「" + embeddingModelConfig.getName() + "」不是向量模型，请先在模型管理中创建向量模型并重新绑定"
            );
        }
        EmbeddingModel embeddingModel = springAiModelFactory.getEmbeddingModel(embeddingModelConfig);
        return new SegmentEmbeddingContext(
                knowledge,
                docs,
                vectorStoreFactory.getStore(vectorStore, embeddingModel),
                embeddingModel
        );
    }

    private void embedSegments(SegmentEmbeddingContext context, List<AigcSegment> segments) {
        if (segments.isEmpty()) {
            return;
        }
        List<Document> documents = new ArrayList<>(segments.size());
        for (AigcSegment segment : segments) {
            documents.add(new Document(segment.getContent(), segmentMetadataFactory.build(context.knowledge(), context.docs(), segment)));
        }
        List<String> ids = segments.stream().map(AigcSegment::getId).toList();
        context.vectorStore().delete(ids);
        context.vectorStore().add(documents);
    }

    /**
     * 分段向量化上下文。
     *
     * @param knowledge 知识库
     * @param docs 文档
     * @param embeddingStore 向量库实例
     * @param embeddingModel 向量模型实例
     * @author agent-platform Team
     * @since 2026/9/27
     */
    private record SegmentEmbeddingContext(
            AigcKnowledge knowledge,
            AigcDocs docs,
            VectorStore vectorStore,
            EmbeddingModel embeddingModel
    ) {
    }
}
