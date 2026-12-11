package cn.aip.core.chat.enums;

import java.util.Locale;

/**
 * 知识文档类型枚举。
 *
 * @author agent-platform Team
 * @since 2026/3/25
 */
public enum KnowledgeDocumentTypeEnum {

    /** QA 对。 */
    QA("QA"),

    /** 纯文本。 */
    TEXT("TEXT"),

    /** Markdown。 */
    MARKDOWN("MARKDOWN"),

    /** 富文档。 */
    FILE("FILE"),

    /** 表格（xlsx/csv，行级切片）。 */
    TABLE("TABLE"),

    /** 图片（OCR/描述向量化）。 */
    IMAGE("IMAGE"),

    /** 音频（ASR 转文字）。 */
    AUDIO("AUDIO"),

    /** 视频（音轨转文字+抽帧）。 */
    VIDEO("VIDEO"),

    /** 未知。 */
    UNKNOWN("UNKNOWN");

    private final String code;

    KnowledgeDocumentTypeEnum(String code) {
        this.code = code;
    }

    /**
     * 获取类型编码。
     */
    public String code() {
        return code;
    }

    /**
     * 按数据库值解析类型。
     */
    public static KnowledgeDocumentTypeEnum fromCode(String code) {
        if (code == null || code.isBlank()) {
            return UNKNOWN;
        }
        String normalized = code.trim().replace('-', '_').toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "QA", "FAQ", "QUESTION_ANSWER" -> QA;
            case "TEXT", "PLAIN_TEXT" -> TEXT;
            case "MARKDOWN", "MD" -> MARKDOWN;
            case "FILE", "DOC", "PDF", "OFFICE" -> FILE;
            case "TABLE", "XLSX", "CSV", "EXCEL" -> TABLE;
            case "IMAGE", "IMG", "PICTURE" -> IMAGE;
            case "AUDIO", "MP3", "WAV", "M4A" -> AUDIO;
            case "VIDEO", "MP4", "MOV" -> VIDEO;
            default -> UNKNOWN;
        };
    }
}
