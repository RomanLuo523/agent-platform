package cn.aip.core.runtime.memory;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 长期记忆配置：语义召回可选，未配置时记忆仅存 MySQL 并以关键词方式降级检索。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Data
@ConfigurationProperties(prefix = "agent-platform.memory")
public class MemoryProperties {

    /** 记忆向量库 ID（aigc_vector_store 记录），空 = 语义召回禁用。 */
    private String vectorStoreId;

    /** 记忆向量化使用的嵌入模型 ID（维度需与向量库一致）。 */
    private String embeddingModelId;
}
