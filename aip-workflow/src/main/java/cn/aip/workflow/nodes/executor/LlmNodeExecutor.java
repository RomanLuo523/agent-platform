package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import cn.aip.monitor.model.ModelCallScene;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.base.LLMNodeDefinition;
import cn.aip.workflow.runtime.NodeRunner;
import cn.aip.workflow.runtime.TemplateRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;

/**
 * 大模型执行器 — 流式调用（token 增量经 NodeRunner 推送试运行 SSE），聚合完整输出。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LlmNodeExecutor implements NodeExecutor {

    private final SpringAiModelFactory modelFactory;
    private final AigcModelService modelService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        LLMNodeDefinition llm = (LLMNodeDefinition) node;
        // modelId 兼容存 ID 或模型名（Coze 画布 JSON 的 modelName）
        AigcModel model = modelService.getById(llm.getModelId());
        if (model == null && llm.getModelId() != null) {
            model = modelService.lambdaQuery()
                    .and(q -> q.eq(AigcModel::getModel, llm.getModelId())
                            .or().eq(AigcModel::getName, llm.getModelId()))
                    .one();
        }
        if (model == null) {
            throw new IllegalArgumentException("大模型节点配置的模型不存在: " + llm.getModelId());
        }
        ChatModel chatModel = (ChatModel) modelFactory.getStreamingChatModel(model, null,
                ModelCallScene.WORKFLOW_LLM);

        String systemPrompt = TemplateRenderer.render(llm.getSystemPrompt(), ctx.getTemplateContext());
        String userPrompt = TemplateRenderer.render(
                inputs.getOrDefault("userPrompt", llm.getUserPrompt()) == null ? ""
                        : String.valueOf(inputs.getOrDefault("userPrompt", llm.getUserPrompt())),
                ctx.getTemplateContext());

        org.springframework.ai.chat.messages.Message[] messages =
                new org.springframework.ai.chat.messages.Message[systemPrompt == null || systemPrompt.isBlank() ? 1 : 2];
        int i = 0;
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            messages[i++] = new org.springframework.ai.chat.messages.SystemMessage(systemPrompt);
        }
        messages[i] = new org.springframework.ai.chat.messages.UserMessage(
                userPrompt == null || userPrompt.isBlank() ? String.valueOf(inputs.getOrDefault("query", "")) : userPrompt);

        // 流式调用：token 增量经 NodeRunner 推送（试运行 SSE 实时显示打字机效果）
        NodeRunner runner = ctx.getExtensions().get("runner") instanceof NodeRunner r ? r : null;
        StringBuilder output = new StringBuilder();
        chatModel.stream(new Prompt(java.util.List.of(messages)))
                .doOnNext(response -> {
                    if (response.getResult() != null && response.getResult().getOutput() != null) {
                        String delta = response.getResult().getOutput().getText();
                        if (delta != null && !delta.isEmpty()) {
                            output.append(delta);
                            if (runner != null) {
                                runner.emitNodeEvent(node.getId(), "llm_delta", Map.of("delta", delta));
                            }
                        }
                    }
                })
                .blockLast(Duration.ofMinutes(3));

        return Map.of("output", output.toString());
    }

    @Override
    public NodeType type() {
        return NodeType.LLM;
    }
}
