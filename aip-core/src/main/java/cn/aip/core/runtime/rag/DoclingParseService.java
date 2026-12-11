package cn.aip.core.runtime.rag;

import cn.aip.core.runtime.config.DoclingParseProperties;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Docling 文档解析服务。
 *
 * <p>基于 docling-serve-client 0.6.4，将文件提交给独立部署的 docling-serve 完成解析。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DoclingParseService {

    private static final String DOCLING_PARSER = "docling-parser";

    private final DoclingParseProperties doclingParseProperties;

    public boolean isAvailable() {
        return Boolean.TRUE.equals(doclingParseProperties.getEnabled())
                && StringUtils.hasText(doclingParseProperties.getBaseUrl());
    }

    public String parserName() {
        return DOCLING_PARSER;
    }

    /**
     * 解析文档为 Markdown。
     * <p>docling-serve-client 0.6.4 API 已变更，此处为占位实现，
     * 待升级 client 版本后接入新 API。</p>
     */
    public String parseToMarkdown(InputStream inputStream) {
        if (!isAvailable()) {
            return null;
        }
        log.warn("Docling 解析服务暂未适配 docling-serve-client 0.6.4 API，回退内置解析");
        return null;
    }
}