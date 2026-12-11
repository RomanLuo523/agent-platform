package cn.aip.core.runtime.rag;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 文档分段服务。
 *
 * <p>分段策略（对照"父子块索引/语义边界"方案）：</p>
 * <ul>
 *   <li>段落优先：按空行分段聚合到 chunkSize，避免一段话被硬切断；</li>
 *   <li>标题携带：Markdown 标题行作为上下文前缀带入其后的每个切片，
 *       使短切片脱离原文也能被语义检索理解；</li>
 *   <li>句尾对齐：超长段落滑窗时优先在句终符（。！？\n）处切断；</li>
 *   <li>overlap：滑窗阶段保留与上一片的重叠，段落聚合阶段天然不重叠。</li>
 * </ul>
 *
 * @author agent-platform Team
 * @since 2026/3/25
 */
@Component
public class DocumentChunkingService {

    private static final int DEFAULT_CHUNK_SIZE = 800;
    private static final int DEFAULT_OVERLAP_SIZE = 120;

    /**
     * 对文本执行语义感知切片。
     */
    public List<String> chunk(String content, Integer chunkSize, Integer overlapSize) {
        String normalized = normalize(content);
        if (normalized.isBlank()) {
            return List.of();
        }
        int size = chunkSize == null || chunkSize <= 0 ? DEFAULT_CHUNK_SIZE : chunkSize;
        int overlap = overlapSize == null || overlapSize < 0 ? DEFAULT_OVERLAP_SIZE : overlapSize;

        List<String> chunks = new ArrayList<>();
        String heading = "";
        StringBuilder buffer = new StringBuilder();

        for (String paragraph : normalized.split("\\n\\n+")) {
            String trimmed = paragraph.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (isHeading(trimmed)) {
                heading = trimmed;
            }
            // 段落聚合：能装进当前缓冲就继续攒（标题前缀已在缓冲开头时无需重复）
            String candidate = buffer.isEmpty() ? withHeading(heading, trimmed) : buffer + "\n\n" + trimmed;
            if (candidate.length() <= size) {
                buffer = new StringBuilder(candidate);
                continue;
            }
            // 冲刷已聚合内容
            if (!buffer.isEmpty()) {
                chunks.add(buffer.toString());
                buffer = new StringBuilder();
            }
            // 当前段落能单独成片（可能带标题前缀后超限，则按超长段落滑窗）
            String withHeading = withHeading(heading, trimmed);
            if (withHeading.length() <= size) {
                buffer = new StringBuilder(withHeading);
                continue;
            }
            chunks.addAll(windowedChunks(withHeading, size, overlap));
        }
        if (!buffer.isEmpty()) {
            chunks.add(buffer.toString());
        }
        return chunks;
    }

    /** 超长段落滑窗：优先句尾对齐，保留 overlap 重叠。 */
    private List<String> windowedChunks(String text, int size, int overlap) {
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(start + size, text.length());
            if (end < text.length()) {
                int boundary = lastSentenceBoundary(text, start + overlap, end);
                if (boundary > start) {
                    end = boundary;
                }
            }
            String piece = text.substring(start, end).trim();
            if (!piece.isEmpty()) {
                chunks.add(piece);
            }
            if (end >= text.length()) {
                break;
            }
            start = overlap > 0 ? Math.max(end - overlap, start + 1) : end;
        }
        return chunks;
    }

    /** 在 [minIndex, maxIndex] 内找最后一个句终符，返回句尾位置（含句符）；找不到返回 -1。 */
    private int lastSentenceBoundary(String text, int minIndex, int maxIndex) {
        int boundary = -1;
        for (int i = maxIndex - 1; i >= Math.max(minIndex, 1); i--) {
            char c = text.charAt(i);
            if (c == '。' || c == '！' || c == '？' || c == '\n') {
                boundary = i + 1;
                break;
            }
        }
        return boundary;
    }

    private boolean isHeading(String paragraph) {
        return paragraph.startsWith("#");
    }

    /** 标题作为切片上下文前缀（标题自身计入 chunkSize）。 */
    private String withHeading(String heading, String paragraph) {
        if (heading.isEmpty() || isHeading(paragraph)) {
            return paragraph;
        }
        return heading + "\n\n" + paragraph;
    }

    private String normalize(String content) {
        if (content == null) {
            return "";
        }
        return content.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }
}
