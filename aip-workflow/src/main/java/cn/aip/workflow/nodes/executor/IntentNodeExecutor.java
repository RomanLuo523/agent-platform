package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.runtime.TemplateRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 意图识别执行器 — LLM 判定输入属于第几个意图，输出 classificationId（1 起编号，未命中 0）+ reason。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class IntentNodeExecutor implements NodeExecutor {

    private final SpringAiModelFactory modelFactory;
    private final AigcModelService modelService;

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String query = TemplateRenderer.render(
                String.valueOf(inputs.getOrDefault("query", "")), ctx.getTemplateContext());
        Object intentsObj = inputs.get("intents");
        List<String> intents = intentsObj instanceof List<?> list
                ? list.stream().map(String::valueOf).toList() : List.of();
        if (intents.isEmpty()) {
            return Map.of("classificationId", 0, "reason", "未配置意图列表");
        }
        String modelId = String.valueOf(inputs.get("modelId"));
        AigcModel model = modelService.getById(modelId);
        ChatModel chatModel = (ChatModel) modelFactory.getStreamingChatModel(model, null, "WORKFLOW_LLM");

        StringBuilder ask = new StringBuilder("从以下意图中选出最匹配的一个，只输出编号（1 起）与理由，格式：编号|理由。\n");
        for (int i = 0; i < intents.size(); i++) {
            ask.append(i + 1).append(". ").append(intents.get(i)).append("\n");
        }
        ask.append("\n用户输入：").append(query);
        ChatResponse response = chatModel.call(new Prompt(List.of(new UserMessage(ask.toString()))));
        String answer = response == null || response.getResult() == null
                ? "" : String.valueOf(response.getResult().getOutput().getText());

        Map<String, Object> outputs = new HashMap<>();
        int matched = 0;
        String reason = answer;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)\\s*[|｜:,：]")
                .matcher(answer == null ? "" : answer.trim());
        if (m.find()) {
            int idx = Integer.parseInt(m.group(1));
            if (idx >= 1 && idx <= intents.size()) {
                matched = idx;
            }
        }
        outputs.put("classificationId", matched);
        outputs.put("reason", reason == null ? "" : reason);
        return outputs;
    }

    @Override
    public NodeType type() {
        return NodeType.INTENT;
    }
}
