package cn.aip.core.runtime.chatflow;

import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

import java.util.Map;

/**
 * 对话流执行器接口（解耦 aip-core 与工作流引擎实现）。
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
public interface ChatflowExecutor {

    /**
     * 执行对话流工作流，返回 SSE 事件流（OpenAI chunk 信封，content 增量）。
     *
     * <p>契约：{@code inputs} 里的 {@code "message"} 键为用户本轮输入，执行器负责把它映射到
     * 对话流开始节点声明的输入变量（变量名由画布决定，调用方无需关心）。</p>
     *
     * @param workflowId 对话流工作流 ID
     * @param inputs     至少含 {@code message}（用户输入）
     * @param userId     当前用户 ID（预留：会话变量/自定义用户变量）
     */
    Flux<ServerSentEvent<String>> execute(String workflowId, Map<String, Object> inputs, String userId);
}
