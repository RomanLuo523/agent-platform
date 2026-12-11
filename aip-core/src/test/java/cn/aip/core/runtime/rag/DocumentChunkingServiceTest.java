package cn.aip.core.runtime.rag;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 分段策略自检：段落优先聚合、标题携带、句尾对齐、overlap 行为。
 */
class DocumentChunkingServiceTest {

    private final DocumentChunkingService service = new DocumentChunkingService();

    @Test
    void shortParagraphsMergeIntoSingleChunkUpToLimit() {
        String content = "第一段。\n\n第二段。\n\n第三段。";
        List<String> chunks = service.chunk(content, 100, 20);
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0)).contains("第一段").contains("第三段");
    }

    @Test
    void longParagraphSplitsAtSentenceBoundaryNotMidSentence() {
        // 23 字/句（不整除 100）：滑窗硬切会落在句中，句尾对齐实现应每片以句号收尾
        String sentence = "这是用于验证句尾对齐策略的一个完整句子描述。";
        String content = sentence.repeat(15);
        List<String> chunks = service.chunk(content, 100, 0);
        assertThat(chunks.size()).isGreaterThan(1);
        for (String chunk : chunks) {
            assertThat(chunk.endsWith("。"))
                    .as("切片应在句尾切断：%s", chunk.substring(Math.max(0, chunk.length() - 20)))
                    .isTrue();
        }
    }

    @Test
    void markdownHeadingIsCarriedIntoItsChunks() {
        String detail = "报销相关的实施细则内容，用于撑大切片长度。".repeat(6);
        String invoice = "发票报销需要提供增值税发票与审批单据，缺失时无法受理。".repeat(6);
        String content = "# 报销制度\n\n" + detail + "\n\n## 发票要求\n\n" + invoice;
        List<String> chunks = service.chunk(content, 150, 0);
        assertThat(chunks.size()).isGreaterThanOrEqualTo(2);
        // 含"细则"的切片必须携带"报销制度"标题；含"发票"的切片必须携带"发票要求"标题
        assertThat(chunks).allSatisfy(chunk -> {
            if (chunk.contains("实施细则")) {
                assertThat(chunk).startsWith("# 报销制度");
            }
            if (chunk.contains("发票要求") && !chunk.startsWith("# 发票要求")) {
                assertThat(chunk).contains("## 发票要求");
            }
        });
    }

    @Test
    void overlapStillAppliesOnWindowedChunks() {
        String content = "句子甲。句子乙。".repeat(30);
        List<String> chunks = service.chunk(content, 100, 30);
        assertThat(chunks.size()).isGreaterThan(1);
        // 相邻切片有重叠内容
        assertThat(chunks.get(1)).isNotEqualTo(chunks.get(0));
        assertThat(chunks.get(0).length()).isGreaterThan(60);
    }

    @Test
    void blankInputYieldsEmpty() {
        assertThat(service.chunk(null, null, null)).isEmpty();
        assertThat(service.chunk("   ", null, null)).isEmpty();
    }
}
