package cn.aip.core.runtime;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.StreamingChatModel;
import reactor.core.publisher.Flux;

/**
 * Agent 对话 AI Service 定义（Spring AI）。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
public interface AgentChatAiService {

    /**
     * 发起流式对话。
     */
    Flux<ChatResponse> chat(String conversationId, String systemPrompt, java.util.List<org.springframework.ai.chat.messages.Message> messages);
}