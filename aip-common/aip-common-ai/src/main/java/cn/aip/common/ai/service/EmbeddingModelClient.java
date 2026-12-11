package cn.aip.common.ai.service;

import cn.aip.common.ai.model.AiEmbeddingRequest;
import cn.aip.common.ai.model.AiEmbeddingResponse;

/**
 * 向量模型客户端接口。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
public interface EmbeddingModelClient {

    /**
     * 执行向量化。
     */
    AiEmbeddingResponse embed(AiEmbeddingRequest request);
}
