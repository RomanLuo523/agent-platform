package cn.aip.core.runtime.rag;
import cn.aip.core.runtime.memory.AsrClient;

import cn.aip.aigc.biz.entity.AigcDocs;
import cn.aip.aigc.biz.entity.AigcOss;
import cn.aip.aigc.biz.service.AigcOssService;
import cn.aip.common.exception.BizException;
import cn.aip.common.oss.service.OssService;
import cn.aip.core.chat.enums.KnowledgeDocumentTypeEnum;
import cn.aip.core.chat.enums.KnowledgeFileTypeEnum;
import cn.aip.core.chat.model.parse.ParsedDocumentContent;
import cn.aip.core.support.CoreErrorCode;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Path;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.tika.Tika;
import org.springframework.stereotype.Component;

/**
 * 文档内容解析服务。
 *
 * @author agent-platform Team
 * @since 2026/3/25
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DocumentContentParseService {

    private static final TypeReference<List<Map<String, Object>>> QA_LIST_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };
    private static final String QA_QUESTION_KEY = "question";
    private static final String QA_ANSWER_KEY = "answer";
    private static final String DATA_URI_PREFIX = "data:";
    private static final String DATA_BASE64_FLAG = ";base64";
    private static final String FILE_URI_SCHEME = "file:";
    private static final String HTTP_URI_SCHEME = "http://";
    private static final String HTTPS_URI_SCHEME = "https://";
    private static final String PARSER_QA = "qa-parser";
    private static final String PARSER_MARKDOWN = "markdown-parser";
    private static final String PARSER_TEXT = "text-parser";
    private static final String PARSER_CONTENT = "content-parser";
    private static final String PARSER_TIKA = "tika-parser";
    private static final String PARSER_PDFBOX = "pdfbox-parser";

    /** 解析模式：内置 Tika/PDFBox。 */
    private static final String PARSE_MODE_BUILTIN = "BUILTIN";
    /** 解析模式：Docling 服务。 */
    private static final String PARSE_MODE_DOCLING = "DOCLING";
    /** 解析模式：优先 Docling，不可用或失败时回退内置解析。 */
    private static final String PARSE_MODE_AUTO = "AUTO";
    /** ingestionConfig 中解析模式字段名。 */
    private static final String CONFIG_PARSE_MODE = "parseMode";
    private static final String CONFIG_PARSE_MODE_ALT = "parse_mode";

    private final AigcOssService aigcOssService;
    private final OssService ossService;
    private final ObjectMapper objectMapper;
    private final AsrClient asrClient;
    private final cn.aip.core.image.OpenAiImageService openAiImageService;
    private final org.springframework.core.env.Environment environment;
    private final Tika tika = new Tika();

    /**
     * 解析知识文档内容。
     */
    public ParsedDocumentContent parse(AigcDocs docs) {
        KnowledgeDocumentTypeEnum documentType = resolveDocumentType(docs);
        ParsedDocumentContent result = switch (documentType) {
            case QA -> parseQaDocument(docs);
            case TEXT, MARKDOWN -> parsePlainTextDocument(docs, documentType);
            case TABLE -> parseTableDocument(docs);
            case IMAGE -> parseImageDocument(docs);
            case AUDIO -> parseAudioDocument(docs);
            case VIDEO -> parseVideoDocument(docs);
            case FILE, UNKNOWN -> parseFileDocument(docs);
        };
        log.info("完成文档解析，docsId={}, parserName={}, sectionSize={}", docs.getId(), result.getParserName(), result.getSections().size());
        return result;
    }

    /**
     * 使用系统内置 Tika 解析聊天附件正文。
     */
    public String parseAttachment(byte[] bytes, String filename) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalStateException("附件内容为空");
        }
        try (InputStream inputStream = new ByteArrayInputStream(bytes)) {
            String content = tika.parseToString(inputStream);
            String normalized = normalizeText(content);
            if (normalized.isBlank()) {
                throw new IllegalStateException("Tika 未提取到可引用的文本内容");
            }
            return normalized;
        } catch (Exception ex) {
            throw new IllegalStateException("Tika 解析附件失败: " + filename, ex);
        }
    }

    /**
     * 使用 Tika 根据文件内容和文件名识别 MIME 类型。
     */
    public String detectContentType(byte[] bytes, String filename) {
        try {
            return tika.detect(bytes, filename);
        } catch (Exception ex) {
            log.warn("Tika 识别附件类型失败，filename={}", filename, ex);
            return "application/octet-stream";
        }
    }

    private ParsedDocumentContent parseQaDocument(AigcDocs docs) {
        String rawContent = resolveRawContent(docs);
        List<String> sections = QaSectionParser.parse(rawContent);
        return buildResult(docs, sections, PARSER_QA);
    }

    /** 表格：xlsx/csv 行级切片（POI/CSV 解析，行即记录）。 */
    private ParsedDocumentContent parseTableDocument(AigcDocs docs) {
        String ext = docs.getExt() == null ? "" : docs.getExt().toLowerCase();
        List<String> sections;
        if (ext.equals("csv")) {
            sections = TableSectionParser.parseCsv(resolveRawContent(docs));
        } else {
            sections = TableSectionParser.parseXlsx(loadBinary(docs));
        }
        if (sections.isEmpty()) {
            throw new IllegalStateException("表格解析结果为空（需含表头与数据行）");
        }
        // 每行携带表名上下文，脱离表格也能被语义检索理解
        sections = sections.stream()
                .map(section -> "表格《" + docs.getName() + "》：\n" + section)
                .toList();
        return buildResult(docs, sections, "table-parser");
    }

    /** 图片：多模态模型描述（含 OCR）→ 文本切片（描述中携带原图 URL）。 */
    private ParsedDocumentContent parseImageDocument(AigcDocs docs) {
        String ocrModelId = environment.getProperty("agent-platform.knowledge.ocr-model-id");
        if (ocrModelId == null || ocrModelId.isBlank()) {
            throw new IllegalStateException(
                    "未配置图片描述模型（application.yml agent-platform.knowledge.ocr-model-id，"
                            + "需为多模态模型），无法解析图片知识");
        }
        String imageUrl = docs.getUrl() == null ? "" : docs.getUrl();
        String imageDataUrl = toDataUri(docs, imageUrl);
        String description = openAiImageService.recognizeText(
                ocrModelId,
                "请详细描述这张图片的内容（含图中所有文字，供知识库检索使用）",
                imageDataUrl);
        String section = "图片：" + imageUrl + "\n描述：" + normalizeText(description);
        return buildResult(docs, List.of(section), "image-parser");
    }

    /** 音频：ASR 转文字 → 文本切片。 */
    private ParsedDocumentContent parseAudioDocument(AigcDocs docs) {
        byte[] audio = loadBinary(docs);
        String transcript = asrClient.transcribe(audio, audioFileName(docs));
        if (transcript.isBlank()) {
            throw new IllegalStateException("ASR 转写结果为空");
        }
        return buildResult(docs, List.of(normalizeText(transcript)), "asr-parser");
    }

    /** 视频：抽音轨 → ASR 转文字（关键帧 OCR 留待后续）。 */
    private ParsedDocumentContent parseVideoDocument(AigcDocs docs) {
        byte[] video = loadBinary(docs);
        Path work = null;
        try {
            work = java.nio.file.Files.createTempDirectory("kb-video-");
            Path input = work.resolve("input.mp4");
            java.nio.file.Files.write(input, video);
            Path audio = work.resolve("audio.mp3");
            Process process = new ProcessBuilder("ffmpeg", "-y", "-i", input.toString(),
                    "-vn", "-acodec", "libmp3lame", audio.toString())
                    .redirectErrorStream(true)
                    .start();
            if (!process.waitFor(5, java.util.concurrent.TimeUnit.MINUTES)) {
                process.destroyForcibly();
                throw new IllegalStateException("ffmpeg 音轨提取超时");
            }
            if (process.exitValue() != 0) {
                throw new IllegalStateException("ffmpeg 音轨提取失败（部署机需安装 ffmpeg）");
            }
            String transcript = asrClient.transcribe(
                    java.nio.file.Files.readAllBytes(audio), "audio.mp3");
            if (transcript.isBlank()) {
                throw new IllegalStateException("ASR 转写结果为空");
            }
            return buildResult(docs, List.of(normalizeText(transcript)), "video-asr-parser");
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("ffmpeg 不可用，请确认部署环境已安装 ffmpeg");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("视频解析被中断");
        } finally {
            if (work != null) {
                try (var stream = java.nio.file.Files.walk(work)) {
                    stream.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                        try {
                            java.nio.file.Files.deleteIfExists(p);
                        } catch (java.io.IOException ignored) {
                            // 清理失败不阻断
                        }
                    });
                } catch (java.io.IOException ignored) {
                    // 同上
                }
            }
        }
    }

    private String audioFileName(AigcDocs docs) {
        String ext = docs.getExt() == null ? "mp3" : docs.getExt().toLowerCase();
        return "audio." + (ext.isBlank() ? "mp3" : ext);
    }

    /** 图片转 dataURI（供多模态模型读取）。 */
    private String toDataUri(AigcDocs docs, String url) {
        if (url.startsWith("data:")) {
            return url;
        }
        try (java.io.InputStream in = java.net.URI.create(url).toURL().openStream()) {
            byte[] bytes = in.readAllBytes();
            String mime = tika.detect(bytes, docs.getName());
            return "data:" + mime + ";base64,"
                    + java.util.Base64.getEncoder().encodeToString(bytes);
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("图片读取失败: " + url);
        }
    }

    /** 从 OSS URL 读取二进制。 */
    private byte[] loadBinary(AigcDocs docs) {
        String url = docs.getUrl() == null ? "" : docs.getUrl();
        if (url.isBlank()) {
            throw new IllegalStateException("文档无存储地址");
        }
        try (java.io.InputStream in = java.net.URI.create(url).toURL().openStream()) {
            return in.readAllBytes();
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("文件读取失败: " + url);
        }
    }

    private ParsedDocumentContent parsePlainTextDocument(AigcDocs docs, KnowledgeDocumentTypeEnum documentType) {
        String rawContent = resolveRawContent(docs);
        List<String> sections = List.of(normalizeText(rawContent));
        return buildResult(docs, sections, documentType == KnowledgeDocumentTypeEnum.MARKDOWN ? PARSER_MARKDOWN : PARSER_TEXT);
    }

    private ParsedDocumentContent parseFileDocument(AigcDocs docs) {
        String rawContent = resolveRawContent(docs);
        if (rawContent != null && !rawContent.isBlank()) {
            return buildResult(docs, List.of(normalizeText(rawContent)), PARSER_CONTENT);
        }
        AigcOss oss = loadOss(docs);
        ParsedFileContent parsedFileContent = parseFileText(docs, oss);
        return buildResult(docs, List.of(normalizeText(parsedFileContent.content())), parsedFileContent.parserName());
    }

    private ParsedDocumentContent buildResult(AigcDocs docs, List<String> sections, String parserName) {
        List<String> normalizedSections = sections.stream()
                .map(this::normalizeText)
                .filter(section -> !section.isBlank())
                .toList();
        ParsedDocumentContent result = new ParsedDocumentContent();
        result.setDocsId(docs.getId());
        result.setTitle(docs.getName());
        result.setSections(normalizedSections);
        result.setPlainText(String.join("\n\n", normalizedSections));
        result.setParserName(parserName);
        return result;
    }

    private String resolveRawContent(AigcDocs docs) {
        if (docs.getContent() != null && !docs.getContent().isBlank()) {
            return decodeDataUriIfNecessary(docs.getContent());
        }
        if (docs.getUrl() != null && docs.getUrl().startsWith(DATA_URI_PREFIX)) {
            return decodeDataUriIfNecessary(docs.getUrl());
        }
        if (docs.getPdfUrl() != null && docs.getPdfUrl().startsWith(DATA_URI_PREFIX)) {
            return decodeDataUriIfNecessary(docs.getPdfUrl());
        }
        return "";
    }

    private KnowledgeDocumentTypeEnum resolveDocumentType(AigcDocs docs) {
        KnowledgeDocumentTypeEnum type = KnowledgeDocumentTypeEnum.fromCode(docs.getType());
        if (type != KnowledgeDocumentTypeEnum.UNKNOWN) {
            return type;
        }
        KnowledgeFileTypeEnum fileType = KnowledgeFileTypeEnum.fromExtension(docs.getExt());
        return switch (fileType) {
            case MARKDOWN -> KnowledgeDocumentTypeEnum.MARKDOWN;
            case TEXT -> KnowledgeDocumentTypeEnum.TEXT;
            case PDF, WORD, EXCEL, PPT -> KnowledgeDocumentTypeEnum.FILE;
            case UNKNOWN -> KnowledgeDocumentTypeEnum.UNKNOWN;
        };
    }



    

    private ParsedFileContent parseFileText(AigcDocs docs, AigcOss oss) {
        String source = resolveFileSource(docs, oss);
        KnowledgeFileTypeEnum fileType = KnowledgeFileTypeEnum.fromExtension(firstNonBlank(docs.getExt(), oss == null ? null : oss.getExt()));
        try {
            log.info("开始解析文件文档，docsId={}, fileType={}, parseMode={}, source={}",
                    docs.getId(), fileType, resolveParseMode(docs), source);
            ParsedFileContent doclingResult = parseWithDocling(source, docs, fileType);
            if (doclingResult != null) {
                return doclingResult;
            }
            return switch (fileType) {
                case PDF -> parsePdf(source);
                case MARKDOWN -> new ParsedFileContent(parsePlainTextFile(source), PARSER_MARKDOWN);
                case TEXT -> new ParsedFileContent(parsePlainTextFile(source), PARSER_TEXT);
                case WORD, EXCEL, PPT, UNKNOWN -> new ParsedFileContent(parseWithTika(source), PARSER_TIKA);
            };
        } catch (Exception ex) {
            log.warn("Tika/PDF 解析失败，docsId={}, source={}", docs.getId(), source, ex);
            throw new IllegalStateException("文档解析失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * 按文档的解析模式尝试 Docling 解析。
     *
     * <p>{@code DOCLING} 为显式指定，未启用时直接报错；
     * {@code AUTO} 为优先尝试，不可用或失败时返回 {@code null} 由调用方回退；
     * 其余情况（默认）走内置解析，不调用外部服务。</p>
     */
    private ParsedFileContent parseWithDocling(String source, AigcDocs docs, KnowledgeFileTypeEnum fileType) {
        return null; // Docling parse service not yet migrated
    }
    private String resolveParseMode(AigcDocs docs) {
        String raw = docs.getIngestionConfig();
        if (raw == null || raw.isBlank()) {
            return PARSE_MODE_BUILTIN;
        }
        try {
            Map<String, Object> config = objectMapper.readValue(raw, MAP_TYPE);
            Object value = config.getOrDefault(CONFIG_PARSE_MODE, config.get(CONFIG_PARSE_MODE_ALT));
            if (value == null) {
                return PARSE_MODE_BUILTIN;
            }
            String mode = String.valueOf(value).trim().toUpperCase(Locale.ROOT);
            return switch (mode) {
                case PARSE_MODE_DOCLING, PARSE_MODE_AUTO -> mode;
                default -> PARSE_MODE_BUILTIN;
            };
        } catch (Exception ex) {
            log.warn("解析 ingestionConfig 失败，按内置解析处理，docsId={}, ingestionConfig={}", docs.getId(), raw);
            return PARSE_MODE_BUILTIN;
        }
    }

    private String parseWithTika(String source) throws Exception {
        try (InputStream inputStream = openSourceStream(source)) {
            return tika.parseToString(inputStream);
        }
    }

    private ParsedFileContent parsePdf(String source) throws Exception {
        try {
            return new ParsedFileContent(parseWithTika(source), PARSER_TIKA);
        } catch (Exception ex) {
            try (PDDocument document = loadPdfDocument(source)) {
                return new ParsedFileContent(new PDFTextStripper().getText(document), PARSER_PDFBOX);
            }
        }
    }

    private String parsePlainTextFile(String source) throws Exception {
        try (InputStream inputStream = openSourceStream(source)) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private AigcOss loadOss(AigcDocs docs) {
        if (docs.getOssId() == null || docs.getOssId().isBlank()) {
            return null;
        }
        return aigcOssService.getById(docs.getOssId());
    }

    private String resolveFileSource(AigcDocs docs, AigcOss oss) {
        String source = firstNonBlank(
                oss == null ? null : oss.getPath(),
                oss == null ? null : oss.getUrl(),
                docs.getUrl(),
                docs.getPdfUrl()
        );
        if (source == null || source.isBlank()) {
            throw new BizException(CoreErrorCode.KNOWLEDGE_NOT_FOUND.code(), "文档缺少可解析的文件路径");
        }
        return source;
    }


    
    
    
    
    private String decodeDataUriIfNecessary(String value) {
        if (value == null || !value.startsWith(DATA_URI_PREFIX)) {
            return value;
        }
        int commaIndex = value.indexOf(',');
        if (commaIndex < 0) {
            return value;
        }
        String metadata = value.substring(0, commaIndex);
        String payload = value.substring(commaIndex + 1);
        if (metadata.contains(DATA_BASE64_FLAG)) {
            return new String(Base64.getDecoder().decode(payload), StandardCharsets.UTF_8);
        }
        return URLDecoder.decode(payload, StandardCharsets.UTF_8);
    }

    private InputStream openSourceStream(String source) throws Exception {
        if (source.startsWith("s3://")) {
            URI uri = URI.create(source);
            String objectKey = uri.getPath();
            if (objectKey != null && objectKey.startsWith("/")) {
                objectKey = objectKey.substring(1);
            }
            return new ByteArrayInputStream(ossService.download(objectKey));
        }
        if (source.startsWith(FILE_URI_SCHEME)) {
            return Files.newInputStream(Path.of(URI.create(source)));
        }
        if (source.startsWith(HTTP_URI_SCHEME) || source.startsWith(HTTPS_URI_SCHEME)) {
            return URI.create(source).toURL().openStream();
        }
        return Files.newInputStream(Path.of(source));
    }

    private PDDocument loadPdfDocument(String source) throws Exception {
        if (source.startsWith(FILE_URI_SCHEME)) {
            return Loader.loadPDF(Path.of(URI.create(source)).toFile());
        }
        if (source.startsWith(HTTP_URI_SCHEME) || source.startsWith(HTTPS_URI_SCHEME)) {
            try (InputStream inputStream = openSourceStream(source)) {
                return Loader.loadPDF(inputStream.readAllBytes());
            }
        }
        Path path = Path.of(source);
        if (Files.exists(path)) {
            return Loader.loadPDF(path.toFile());
        }
        try (InputStream inputStream = openSourceStream(source)) {
            return Loader.loadPDF(inputStream.readAllBytes());
        }
    }

    private String normalizeText(String content) {
        if (content == null) {
            return "";
        }
        return content.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    /**
     * 文件解析结果。
     */
    private record ParsedFileContent(String content, String parserName) {
    }
}
