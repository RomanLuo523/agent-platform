package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcDocs;
import cn.aip.aigc.biz.service.AigcDocsService;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 知识库写入节点 — 把节点文本写入指定知识库并触发索引（对齐 Coze KnowledgeIndexer）。
 *
 * <p>入参：knowledgeId、title（文档标题，可选）、content（写入文本，支持引用）。
 * 输出：{@code {docsId, success}}。索引为异步，状态经文档管理页可查。</p>
 */
@Component
@RequiredArgsConstructor
public class KbWriteNodeExecutor implements NodeExecutor {

    private final AigcDocsService docsService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String knowledgeId = str(inputs.get("knowledgeId"));
        String content = str(inputs.get("content"));
        if (knowledgeId == null || content == null) {
            throw new IllegalArgumentException("知识库写入节点缺少 knowledgeId/content 配置");
        }
        String title = str(inputs.get("title"));
        AigcDocs docs = new AigcDocs();
        docs.setKnowledgeId(knowledgeId);
        docs.setName(title == null ? "workflow-" + node.getId() : title);
        docs.setContent(content);
        docs.setType("TEXT");
        docs.setEnabled(true);
        docsService.save(docs);
        return Map.of(
                "docsId", docs.getId(),
                "success", true);
    }

    private static String str(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    @Override
    public NodeType type() {
        return NodeType.KB_WRITE;
    }
}
