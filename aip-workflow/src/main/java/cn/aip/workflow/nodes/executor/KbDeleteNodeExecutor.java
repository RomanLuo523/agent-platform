package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcDocs;
import cn.aip.aigc.biz.entity.AigcSegment;
import cn.aip.aigc.biz.service.AigcDocsService;
import cn.aip.aigc.biz.service.AigcSegmentService;
import cn.aip.core.chat.model.request.SegmentDeleteRequest;
import cn.aip.core.chat.service.KnowledgeSegmentService;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 知识库删除执行器 — 按 documentId 级联删除（向量分段 + 分段行 + 文档行），不可撤回。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class KbDeleteNodeExecutor implements NodeExecutor {

    private final AigcSegmentService segmentService;
    private final AigcDocsService docsService;
    private final KnowledgeSegmentService knowledgeSegmentService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String knowledgeId = String.valueOf(inputs.getOrDefault("knowledgeId", ""));
        String documentId = String.valueOf(inputs.getOrDefault("documentId", ""));

        AigcDocs docs = docsService.getById(documentId);
        if (docs == null) {
            return Map.of("isSuccess", false, "errorBody", "文档不存在: " + documentId);
        }
        List<String> segmentIds = segmentService.lambdaQuery()
                .eq(AigcSegment::getDocsId, documentId)
                .list().stream().map(AigcSegment::getId).toList();
        if (!segmentIds.isEmpty() && knowledgeId != null && !knowledgeId.isBlank()) {
            // deleteSegments 内部做 vectorStore.delete + 分段行删除
            SegmentDeleteRequest request = new SegmentDeleteRequest();
            request.setSegmentIds(segmentIds);
            knowledgeSegmentService.deleteSegments(knowledgeId, request);
        }
        docsService.removeById(documentId);
        return Map.of("isSuccess", true);
    }

    @Override
    public NodeType type() {
        return NodeType.KB_DELETE;
    }
}
