package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcKnowledge;
import cn.aip.aigc.biz.service.AigcKnowledgeService;
import cn.aip.core.chat.model.knowledge.KnowledgeSearchHit;
import cn.aip.core.runtime.rag.KnowledgeSearchService;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.runtime.TemplateRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 知识库检索执行器 — outputList[{output, documentId}]（对齐 Coze knowledge 节点）。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class KbSearchNodeExecutor implements NodeExecutor {

    private final KnowledgeSearchService knowledgeSearchService;
    private final AigcKnowledgeService knowledgeService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String query = TemplateRenderer.render(
                String.valueOf(inputs.getOrDefault("query", "")), ctx.getTemplateContext());
        String knowledgeId = String.valueOf(inputs.getOrDefault("knowledgeId", ""));
        int topK = inputs.get("topK") instanceof Number n ? n.intValue() : 5;

        AigcKnowledge knowledge = knowledgeService.getById(knowledgeId);
        List<Map<String, Object>> outputList = new ArrayList<>();
        if (knowledge != null && query != null && !query.isBlank()) {
            List<KnowledgeSearchHit> hits = knowledgeSearchService.search(List.of(knowledge), query, topK);
            for (KnowledgeSearchHit hit : hits) {
                Map<String, Object> item = new HashMap<>();
                item.put("output", hit.getContent());
                item.put("documentId", hit.getDocsId());
                outputList.add(item);
            }
        }
        return Map.of("outputList", outputList);
    }

    @Override
    public NodeType type() {
        return NodeType.KB_SEARCH;
    }
}
