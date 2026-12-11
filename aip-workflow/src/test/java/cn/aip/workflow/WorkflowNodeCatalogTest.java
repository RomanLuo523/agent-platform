package cn.aip.workflow;

import cn.aip.workflow.catalog.WorkflowNodeCatalog;
import cn.aip.workflow.catalog.WorkflowNodeCatalog.NodeCatalogItem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 节点目录自检：类型覆盖、启停标志、参数声明齐全。
 */
class WorkflowNodeCatalogTest {

    private final WorkflowNodeCatalog catalog = new WorkflowNodeCatalog();

    @Test
    void catalogCoversEnabledAndDisabledTypes() {
        List<NodeCatalogItem> items = catalog.list();

        List<String> enabled = items.stream()
                .filter(NodeCatalogItem::enabled)
                .map(NodeCatalogItem::type)
                .collect(Collectors.toList());
        assertThat(enabled).containsExactlyInAnyOrder(
                "START", "END", "LLM", "SUB_WORKFLOW", "PLUGIN",
                "CODE", "SWITCH", "INTENT", "LOOP", "BATCH", "AGGREGATE",
                "VAR_ASSIGN", "KB_SEARCH", "KB_DELETE",
                "HTTP", "TEXT_PROCESS", "JSON_SERIALIZE", "JSON_DESERIALIZE",
                // Coze 节点全量补齐
                "COMMENT", "BREAK", "CONTINUE", "KB_WRITE",
                "SQL", "INSERT", "SELECT", "UPDATE", "DELETE", "IMAGE_GEN",
                // 对话流节点组
                "SESSION_CREATE", "SESSION_LIST", "SESSION_DELETE",
                "HISTORY_QUERY", "MESSAGE_CREATE");

        List<String> disabled = items.stream()
                .filter(i -> !i.enabled())
                .map(NodeCatalogItem::type)
                .collect(Collectors.toList());
        // PLUGIN 已随插件体系点亮
        assertThat(disabled).containsExactlyInAnyOrder("QUESTION");
    }

    @Test
    void enabledNodesDeclareParams() {
        for (NodeCatalogItem item : catalog.list()) {
            if (!item.enabled() || "START".equals(item.type())
                    // 注释/循环控制节点无参数（纯控制流）
                    || List.of("COMMENT", "BREAK", "CONTINUE", "SESSION_DELETE").contains(item.type())) {
                continue;
            }
            // LLM 的配置是结构化字段（modelId/systemPrompt…），不占用 inputParams
            if (!"LLM".equals(item.type())) {
                assertThat(item.inputParams()).as("%s 应声明输入参数", item.type()).isNotEmpty();
            }
            assertThat(item.outputParams()).as("%s 应声明输出参数", item.type()).isNotEmpty();
        }
    }

    @Test
    void textProcessFollowsCozeSemantics() {
        NodeCatalogItem text = catalog.list().stream()
                .filter(i -> "TEXT_PROCESS".equals(i.type()))
                .findFirst().orElseThrow();
        List<String> inputs = text.inputParams().stream()
                .map(p -> p.getName()).collect(Collectors.toList());
        assertThat(inputs).contains("operation", "content", "separator");
    }
}
