package cn.aip.workflow.chatflow;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.aigc.biz.service.AigcWorkflowService;
import cn.aip.core.runtime.chatflow.ChatflowExecutor;
import cn.aip.workflow.runtime.WorkflowRuntimeService;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 对话流执行器实现：同步执行对话流工作流，提取 END 节点输出，
 * 包装为 OpenAI chunk 信封文本事件（与 Agent 对话前端解析契约一致）。
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ChatflowExecutorImpl implements ChatflowExecutor {

    private final AigcWorkflowService aigcWorkflowService;
    private final WorkflowRuntimeService workflowRuntimeService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Flux<ServerSentEvent<String>> execute(String workflowId, Map<String, Object> inputs, String userId) {
        AigcWorkflow workflow = aigcWorkflowService.getById(workflowId);
        if (workflow == null) {
            return Flux.just(errorEvent("对话流工作流不存在: " + workflowId));
        }
        try {
            // 对话流模式运行「已发布」版本（无快照时回退草稿）；读开始节点变量名必须用
            // 同一份定义，否则草稿与已发布的变量名不一致时用户输入会错位
            boolean useSnapshot = workflow.getPublishedDefinitionJson() != null
                    && !workflow.getPublishedDefinitionJson().isBlank();
            String definitionJson = useSnapshot
                    ? workflow.getPublishedDefinitionJson() : workflow.getDefinitionJson();

            String userMessage = inputs == null ? null : String.valueOf(inputs.get("message"));
            Map<String, Object> canvas = parseCanvas(definitionJson);
            Map<String, Object> chatflowInputs = ChatflowInputMapper.buildInputs(
                    ChatflowInputMapper.findStartNode(canvas), userMessage, Map.of());

            com.alibaba.cloud.ai.graph.OverAllState state = workflowRuntimeService.invoke(
                    workflow, chatflowInputs, UUID.randomUUID().toString(), useSnapshot);
            String output = ChatflowInputMapper.extractReply(state.data(),
                    ChatflowInputMapper.findEndNodeId(canvas));
            return Flux.just(textChunk(output), doneEvent());
        } catch (Exception ex) {
            log.warn("对话流执行失败，workflowId={}：{}", workflowId, ex.getMessage());
            return Flux.just(errorEvent("对话流执行失败: " + ex.getMessage()), doneEvent());
        }
    }

    /** 解析画布 JSON（Coze 画布 {nodes, edges} 结构）；非法时返回 null，由调用方降级。 */
    @SuppressWarnings("unchecked")
    private Map<String, Object> parseCanvas(String definitionJson) {
        if (definitionJson == null || definitionJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(definitionJson, Map.class);
        } catch (Exception ex) {
            log.warn("对话流画布解析失败，按无开始节点处理：{}", ex.getMessage());
            return null;
        }
    }


    private ServerSentEvent<String> textChunk(String content) {
        return chunk(Map.of("content", content), null);
    }

    private ServerSentEvent<String> errorEvent(String message) {
        return chunk(Map.of(
                "event", Map.of("name", "error", "message", message)), null);
    }

    private ServerSentEvent<String> doneEvent() {
        return ServerSentEvent.<String>builder().data("[DONE]").build();
    }

    private ServerSentEvent<String> chunk(Map<String, Object> delta, String finishReason) {
        try {
            Map<String, Object> choice = new LinkedHashMap<>();
            choice.put("index", 0);
            choice.put("delta", delta);
            choice.put("finish_reason", finishReason);
            Map<String, Object> chunk = new LinkedHashMap<>();
            chunk.put("id", "chatflow-" + UUID.randomUUID());
            chunk.put("object", "chat.completion.chunk");
            chunk.put("created", System.currentTimeMillis() / 1000);
            chunk.put("model", "chatflow");
            chunk.put("choices", List.of(choice));
            return ServerSentEvent.<String>builder().data(objectMapper.writeValueAsString(chunk)).build();
        } catch (Exception ex) {
            return ServerSentEvent.<String>builder().data("{}").build();
        }
    }
}
