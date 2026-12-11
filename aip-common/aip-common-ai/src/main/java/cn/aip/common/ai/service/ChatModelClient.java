package cn.aip.common.ai.service;

import cn.aip.common.ai.model.AiChatRequest;
import cn.aip.common.ai.model.AiChatResponse;

/**
 * 聊天模型客户端接口。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
public interface ChatModelClient {

    /**
     * 发起聊天请求。
     */
    AiChatResponse chat(AiChatRequest request);
}
