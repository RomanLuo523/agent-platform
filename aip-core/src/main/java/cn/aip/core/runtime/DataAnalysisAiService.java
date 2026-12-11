package cn.aip.core.runtime;

import org.springframework.ai.chat.model.ChatResponse;
import reactor.core.publisher.Flux;

/**
 * 智能问数 AI Service（Spring AI）。
 */
public interface DataAnalysisAiService {

    /**
     * 分析查询。
     */
    Flux<ChatResponse> analyze(String systemPrompt, String question);
}