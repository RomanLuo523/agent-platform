package cn.aip.core.runtime.memory;

import cn.aip.aigc.biz.entity.AigcAgent;
import cn.aip.aigc.biz.entity.AigcConversation;
import cn.aip.aigc.biz.entity.AigcMessage;
import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcAgentService;
import cn.aip.aigc.biz.service.AigcConversationService;
import cn.aip.aigc.biz.service.AigcMessageService;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 会话摘要与记忆提取（参照 OpenViking Session commit 两阶段：
 * Phase 1 请求内落库并划归档范围，Phase 2 异步生成结构化摘要 + 提取长期记忆）。
 *
 * <p>摘要格式对齐 OpenViking：一句话概述（L0）+ 概览（L1，意图/要点/未完成任务）；
 * 记忆类型精简为 profile/preferences/entities/events。幂等：CAS 按 summaryVersion
 * 更新，多节点并发触发只有一个节点生效。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Slf4j
@Service
public class ConversationSummarizationService {

    /** 归档触发间隔：新增消息数超过该值才触发摘要（保留最近窗口不归档）。 */
    private static final int SUMMARY_TRIGGER_GAP = 40;
    private static final int MAX_SUMMARY_LENGTH = 600;
    private static final String EXTRACTION_PROMPT = """
            请将以下会话历史合并为结构化结果，只输出 JSON（不要其他文本）：
            {"summary":"一句话概述：主题 | 意图 | 结果 | 当前状态（不超过200字）",
             "overview":"概览文本，包含：核心意图、关键要点（列表）、未完成任务（列表）",
             "memories":[{"type":"profile|preferences|entities|events","content":"对后续交互有价值的长期记忆，每条一句话"}]}
            旧摘要需要与新内容合并；memories 只提取对后续交互有长期价值的信息，无可提取时为空数组。""";

    private final AigcConversationService aigcConversationService;
    private final AigcMessageService aigcMessageService;
    private final AigcAgentService aigcAgentService;
    private final AigcModelService aigcModelService;
    private final SpringAiModelFactory springAiModelFactory;
    private final LongTermMemoryService longTermMemoryService;
    private final ObjectMapper objectMapper;

    public ConversationSummarizationService(
            AigcConversationService aigcConversationService,
            AigcMessageService aigcMessageService,
            AigcAgentService aigcAgentService,
            AigcModelService aigcModelService,
            SpringAiModelFactory springAiModelFactory,
            LongTermMemoryService longTermMemoryService,
            ObjectMapper objectMapper) {
        this.aigcConversationService = aigcConversationService;
        this.aigcMessageService = aigcMessageService;
        this.aigcAgentService = aigcAgentService;
        this.aigcModelService = aigcModelService;
        this.springAiModelFactory = springAiModelFactory;
        this.longTermMemoryService = longTermMemoryService;
        this.objectMapper = objectMapper;
    }

    /** 消息落库后异步调用：达到归档阈值时生成摘要并提取记忆。 */
    @Async
    public void maybeSummarize(String agentId, String conversationId) {
        try {
            doSummarize(agentId, conversationId);
        } catch (Exception ex) {
            log.warn("会话摘要任务失败（不影响主流程），conversationId={}：{}", conversationId, ex.getMessage());
        }
    }

    private void doSummarize(String agentId, String conversationId) {
        AigcConversation conversation = aigcConversationService.getById(conversationId);
        if (conversation == null) {
            return;
        }
        long count = aigcMessageService.lambdaQuery()
                .eq(AigcMessage::getConversationId, conversationId)
                .count();
        long summarized = conversation.getSummarizedPosition() == null ? 0L : conversation.getSummarizedPosition();
        long archiveEnd = count - ConversationMemoryService.WINDOW;
        if (archiveEnd - summarized < SUMMARY_TRIGGER_GAP) {
            return;
        }
        // 归档范围：[summarized, archiveEnd)，保留最近 WINDOW 条不归档
        long fetchCount = archiveEnd - summarized;
        List<AigcMessage> archived = aigcMessageService.lambdaQuery()
                .eq(AigcMessage::getConversationId, conversationId)
                .orderByAsc(AigcMessage::getCreateTime)
                .last("LIMIT " + fetchCount + " OFFSET " + summarized)
                .list();
        if (archived.isEmpty()) {
            return;
        }
        StringBuilder transcript = new StringBuilder();
        for (AigcMessage message : archived) {
            transcript.append(message.getRole()).append(": ")
                    .append(message.getMessage() == null ? "" : message.getMessage()).append('\n');
        }
        String previousSummary = conversation.getSummaryOverview() == null
                ? "（无）" : conversation.getSummaryOverview();

        AigcModel modelConfig = loadModel(agentId);
        ChatModel chatModel = springAiModelFactory.getChatModel(modelConfig, "CONVERSATION_SUMMARY");
        org.springframework.ai.chat.model.ChatResponse response = chatModel.call(new Prompt(EXTRACTION_PROMPT
                + "\n\n旧概览：\n" + previousSummary
                + "\n\n新归档会话历史：\n" + transcript));
        ParsedSummary parsed = parseSummary(
                response.getResult() == null || response.getResult().getOutput() == null
                        ? null : response.getResult().getOutput().getText());

        // CAS 更新：summaryVersion 未变才写入（多节点并发幂等）
        Integer expectedVersion = conversation.getSummaryVersion() == null ? 0 : conversation.getSummaryVersion();
        boolean updated = aigcConversationService.lambdaUpdate()
                .eq(AigcConversation::getId, conversationId)
                .eq(AigcConversation::getSummaryVersion, expectedVersion)
                .set(AigcConversation::getSummary, truncate(parsed.summary(), MAX_SUMMARY_LENGTH))
                .set(AigcConversation::getSummaryOverview, parsed.overview())
                .set(AigcConversation::getSummaryVersion, expectedVersion + 1)
                .set(AigcConversation::getSummarizedPosition, archiveEnd)
                .update();
        if (!updated) {
            log.info("会话摘要版本已变化，跳过本次写入（另一节点已完成），conversationId={}", conversationId);
            return;
        }
        longTermMemoryService.saveAll(conversation.getCreator(), agentId, conversationId, parsed.memories());
        log.info("会话摘要完成，conversationId={}, archived={}~{}, memories={}",
                conversationId, summarized, archiveEnd, parsed.memories().size());
    }

    private AigcModel loadModel(String agentId) {
        AigcAgent agent = aigcAgentService.getById(agentId);
        String modelId = agent == null || agent.getReasoningModelId() == null
                ? null : agent.getReasoningModelId();
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalStateException("Agent 缺少模型配置，无法生成会话摘要");
        }
        AigcModel model = aigcModelService.getById(modelId);
        if (model == null) {
            throw new IllegalStateException("Agent 模型不存在，无法生成会话摘要");
        }
        return model;
    }

    /** 解析 LLM 输出 JSON（容错提取首个 {...}；解析失败返回空摘要，不阻断）。 */
    private ParsedSummary parseSummary(String text) {
        if (text == null || text.isBlank()) {
            return new ParsedSummary("", "", List.of());
        }
        try {
            int start = text.indexOf('{');
            int end = text.lastIndexOf('}');
            String json = start >= 0 && end > start ? text.substring(start, end + 1) : text;
            JsonNode root = objectMapper.readTree(json);
            List<LongTermMemoryService.MemoryDraft> memories = new ArrayList<>();
            JsonNode memoryNodes = root.path("memories");
            if (memoryNodes.isArray()) {
                for (JsonNode node : memoryNodes) {
                    memories.add(new LongTermMemoryService.MemoryDraft(
                            node.path("type").asText(""), node.path("content").asText("")));
                }
            }
            return new ParsedSummary(
                    root.path("summary").asText(""), root.path("overview").asText(""), memories);
        } catch (Exception ex) {
            log.warn("摘要 JSON 解析失败，跳过本次摘要写入：{}", ex.getMessage());
            return new ParsedSummary("", "", List.of());
        }
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    private record ParsedSummary(
            String summary,
            String overview,
            List<LongTermMemoryService.MemoryDraft> memories) {
    }
}
