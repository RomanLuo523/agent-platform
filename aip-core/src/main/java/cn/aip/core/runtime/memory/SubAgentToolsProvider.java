package cn.aip.core.runtime.memory;

import cn.aip.aigc.biz.entity.AigcAgent;
import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcAgentService;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 多 Agent 协作工具（对齐 Coze 多 Agent 模式的最小实现）：
 * 主 Agent 对话中把协作 Agent 作为可调用工具（深度 1，防环），
 * 协作 Agent 以自身人设直答问题（不含工具/知识检索）。
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class SubAgentToolsProvider {

    private final AigcAgentService aigcAgentService;
    private final AigcModelService aigcModelService;
    private final SpringAiModelFactory springAiModelFactory;

    public AigcAgent findById(String agentId) {
        return aigcAgentService.getById(agentId);
    }

    /** 解析 metaJson.collaboratorAgentIds（JSON 数组字符串）。 */
    public List<String> resolveCollaborators(AigcAgent agent) {
        List<String> ids = new ArrayList<>();
        String raw = agent.getMetaJson() == null ? "" : agent.getMetaJson();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\"collaboratorAgentIds\"\\s*:\\s*\\[(.*?)\\]").matcher(raw);
        if (matcher.find()) {
            java.util.regex.Matcher idMatcher = java.util.regex.Pattern
                    .compile("\"([a-f0-9-]{16,})\"").matcher(matcher.group(1));
            while (idMatcher.find()) {
                ids.add(idMatcher.group(1));
            }
        }
        return ids;
    }

    /** 协作 Agent 直答（同步，无工具/知识检索，深度 1）。 */
    public String answerAs(String subAgentId, String question) {
        AigcAgent subAgent = aigcAgentService.getById(subAgentId);
        if (subAgent == null) {
            return "子 Agent 不存在: " + subAgentId;
        }
        AigcModel model = aigcModelService.getById(subAgent.getReasoningModelId());
        if (model == null) {
            return "子 Agent 未配置模型: " + subAgent.getAgentName();
        }
        StreamingChatModel chatModel = springAiModelFactory.getStreamingChatModel(
                model, subAgent, "SUB_AGENT");
        String systemPrompt = subAgent.getSystemPrompt() == null
                ? "你是专业助手" : subAgent.getSystemPrompt();
        StringBuilder answer = new StringBuilder();
        chatModel.stream(new Prompt(List.of(
                new org.springframework.ai.chat.messages.SystemMessage(systemPrompt),
                new org.springframework.ai.chat.messages.UserMessage(question))))
                .doOnNext(response -> {
                    if (response.getResult() != null && response.getResult().getOutput() != null) {
                        String text = response.getResult().getOutput().getText();
                        if (text != null) {
                            answer.append(text);
                        }
                    }
                })
                .blockLast(java.time.Duration.ofMinutes(3));
        return answer.toString();
    }

    /** 工具实现（注册用）。 */
    public static class AskSubAgentTool {

        private final SubAgentToolsProvider provider;
        private final String subAgentId;
        private final String subAgentName;
        private final String roleDesc;

        public AskSubAgentTool(SubAgentToolsProvider provider, String subAgentId,
                               String subAgentName, String roleDesc) {
            this.provider = provider;
            this.subAgentId = subAgentId;
            this.subAgentName = subAgentName;
            this.roleDesc = roleDesc == null ? "" : roleDesc;
        }

        @Tool(description = "把问题转交给专业子助手「" + "subAgentName" + "」回答并返回其结果")
        public String askSubAgent(
                @org.springframework.ai.tool.annotation.ToolParam(description = "要转交的问题") String question) {
            log.info("转交子 Agent，subAgentId={}, question={}", subAgentId, question);
                return provider.answerAs(subAgentId, question);
        }
    }
}
