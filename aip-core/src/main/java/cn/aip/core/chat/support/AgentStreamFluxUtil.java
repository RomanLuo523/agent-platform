package cn.aip.core.chat.support;

import cn.aip.core.chat.model.protocol.OpenAiChatCompletionChunk;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;
import reactor.core.publisher.Mono;

/**
 * Agent 流式事件工具类。
 *
 * @author agent-platform Team
 * @since 2026/3/25
 */
@Slf4j
public final class AgentStreamFluxUtil {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(3);

    private AgentStreamFluxUtil() {
    }

    /**
     * 创建标准化的 SSE 事件流。
     */
    public static Flux<ServerSentEvent<String>> createEventStream(
            Consumer<FluxSink<OpenAiChatCompletionChunk>> producer,
            AgentChatEventAssembler assembler,
            ObjectMapper objectMapper
    ) {
        return createEventStream(
                Flux.create(producer, FluxSink.OverflowStrategy.BUFFER),
                assembler,
                objectMapper
        );
    }

    /**
     * 创建标准化的 SSE 事件流（响应式版本，避免在 producer 中阻塞）。
     */
    public static Flux<ServerSentEvent<String>> createEventStream(
            Flux<OpenAiChatCompletionChunk> chunks,
            AgentChatEventAssembler assembler,
            ObjectMapper objectMapper
    ) {
        return chunks
                .timeout(DEFAULT_TIMEOUT)
                .onErrorResume(TimeoutException.class, ex -> Flux.just(assembler.timeout()))
                .onErrorResume(ex -> {
                    // 错误已转为 SSE 事件下发，但堆栈必须留痕，否则流内异常无法排障
                    log.error("Agent 流式对话异常，conversationId={}", assembler.conversationId(), ex);
                    return Flux.just(assembler.error(ex));
                })
                .map(chunk -> toServerSentEvent(chunk, objectMapper))
                .concatWith(Mono.just(ServerSentEvent.<String>builder()
                        .data(AgentChatEventAssembler.DONE_MARKER)
                        .build()));
    }

    private static ServerSentEvent<String> toServerSentEvent(OpenAiChatCompletionChunk chunk, ObjectMapper objectMapper) {
        return ServerSentEvent.<String>builder()
                .data(writeJson(chunk, objectMapper))
                .build();
    }

    private static String writeJson(OpenAiChatCompletionChunk chunk, ObjectMapper objectMapper) {
        try {
            return objectMapper.writeValueAsString(chunk);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("serialize stream chunk failed", ex);
        }
    }
}
