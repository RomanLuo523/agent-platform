package cn.aip.core.chat.service.impl;

import cn.aip.aigc.biz.entity.AigcConversation;
import cn.aip.aigc.biz.entity.AigcMessage;
import cn.aip.aigc.biz.service.AigcConversationService;
import cn.aip.aigc.biz.service.AigcMessageService;
import cn.aip.common.auth.AuthUtil;
import cn.aip.common.exception.BizException;
import cn.aip.common.tenant.TenantContext;
import cn.aip.core.chat.model.knowledge.KnowledgeSearchHit;
import cn.aip.core.chat.model.protocol.OpenAiChatCompletionChunk;
import cn.aip.core.chat.model.request.AgentChatStreamRequest;
import cn.aip.core.chat.service.AgentChatRuntimeService;
import cn.aip.core.chat.support.AgentChatEventAssembler;
import cn.aip.core.chat.support.AgentStreamFluxUtil;
import cn.aip.core.chat.support.UsageSupport;
import cn.aip.core.runtime.AgentMetaSupport;
import cn.aip.core.runtime.AgentRuntimeLoader;
import cn.aip.core.runtime.chatflow.ChatflowExecutor;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import cn.aip.core.runtime.memory.ConversationMemoryService;
import cn.aip.core.runtime.memory.ConversationSummarizationService;
import cn.aip.core.runtime.memory.LongTermMemoryService;
import cn.aip.core.runtime.mcp.McpClientManager;
import cn.aip.core.runtime.model.AgentRuntimeDefinition;
import cn.aip.core.runtime.rag.KnowledgeSearchService;
import cn.aip.core.runtime.skill.AgentToolContext;
import cn.aip.core.runtime.skill.AgentToolRegistry;
import cn.aip.core.support.CoreErrorCode;
import cn.aip.monitor.model.ModelCallScene;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.StreamingChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

/**
 * Agent 对话运行时实现。
 *
 * <p>链路：加载 Agent 运行时配置 → 关键词知识检索（RAG）→ 组装系统提示词与会话历史
 * → 调用 Spring AI {@link StreamingChatModel} 流式生成 → 逐片推送 SSE → 落库会话与消息。</p>
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AgentChatRuntimeServiceImpl implements AgentChatRuntimeService {

    /** 带入上下文的历史消息条数上限。 */
    private static final int HISTORY_LIMIT = 20;
    /** 会话标题最大长度。 */
    private static final int TITLE_MAX_LENGTH = 50;
    private static final String ROLE_USER = "user";
    private static final String ROLE_ASSISTANT = "assistant";
    private static final String FINISH_STOP = "stop";

    private final AgentRuntimeLoader agentRuntimeLoader;
    private final SpringAiModelFactory springAiModelFactory;
    private final KnowledgeSearchService knowledgeSearchService;
    private final AgentToolRegistry agentToolRegistry;
    private final McpClientManager mcpClientManager;
    private final cn.aip.core.runtime.workflow.WorkflowToolProvider workflowToolProvider;
    private final ChatflowExecutor chatflowExecutor;
    private final AigcConversationService aigcConversationService;
    private final AigcMessageService aigcMessageService;
    private final ObjectMapper objectMapper;
    private final ConversationMemoryService conversationMemoryService;
    private final ConversationSummarizationService conversationSummarizationService;
    private final LongTermMemoryService longTermMemoryService;
    @org.springframework.beans.factory.annotation.Value("${agent-platform.tenant-quota.daily-call-limit:0}")
    private int tenantDailyCallLimit;
    @org.springframework.beans.factory.annotation.Value("${agent-platform.tenant-quota.daily-token-limit:0}")
    private long tenantDailyTokenLimit;
    private final org.springframework.jdbc.core.JdbcTemplate tenantQuotaJdbcTemplate;

    private void checkTenantDailyQuota() {
        long todayStart = java.time.LocalDate.now().atStartOfDay()
                .toEpochSecond(java.time.ZoneOffset.UTC) * 1000;
        String tenant = TenantContext.get();
        try {
            if (tenantDailyCallLimit > 0) {
                Long count = tenantQuotaJdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM aigc_model_call_log WHERE tenant_id = ? AND create_time >= ?",
                        Long.class, tenant, todayStart);
                if (count != null && count >= tenantDailyCallLimit) {
                    throw new BizException("TENANT_QUOTA_EXCEEDED",
                            "本租户今日模型调用已达上限（" + tenantDailyCallLimit + " 次），请明日再试或联系管理员");
                }
            }
            if (tenantDailyTokenLimit > 0) {
                Long tokens = tenantQuotaJdbcTemplate.queryForObject(
                        "SELECT COALESCE(SUM(input_token + output_token), 0) FROM aigc_model_call_log "
                                + "WHERE tenant_id = ? AND create_time >= ?",
                        Long.class, tenant, todayStart);
                if (tokens != null && tokens >= tenantDailyTokenLimit) {
                    throw new BizException("TENANT_QUOTA_EXCEEDED",
                            "本租户今日 Token 用量已达上限（" + tenantDailyTokenLimit + "），请明日再试或联系管理员");
                }
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("租户配额检查失败，已放行：{}", ex.getMessage());
        }
    }
    private final cn.aip.core.runtime.memory.AgentDbToolsProvider agentDbToolsProvider;
    private final cn.aip.core.runtime.memory.AgentVariableToolsProvider agentVariableToolsProvider;
    private final cn.aip.core.runtime.memory.SubAgentToolsProvider subAgentToolsProvider;

    @Override
    public Flux<ServerSentEvent<String>> streamChat(String agentId, AgentChatStreamRequest request) {
        if (!StringUtils.hasText(agentId)
                || request == null
                || !StringUtils.hasText(request.getMessage())) {
            throw new BizException(CoreErrorCode.INVALID_CHAT_REQUEST);
        }
        AgentRuntimeDefinition runtime = agentRuntimeLoader.load(agentId);
        String conversationId = resolveConversation(
                runtime.agent().getId(),
                request.getConversationId(),
                request.getMessage()
        );
        AgentChatEventAssembler assembler = new AgentChatEventAssembler(
                conversationId,
                UUID.randomUUID().toString(),
                System.currentTimeMillis(),
                runtime.chatModelConfig().getModel()
        );
        checkTenantDailyQuota();
        // 对话流模式：严格按绑定的对话流工作流执行（不自主规划）
        String agentMode = cn.aip.core.runtime.AgentMetaSupport.agentMode(runtime.agent().getMetaJson());
        var chatflowWorkflow = runtime.workflows().stream()
                .filter(wf -> wf.getFlowMode() != null && wf.getFlowMode() == 1)
                .findFirst().orElse(null);
        if ("chatflow".equals(agentMode) && chatflowWorkflow != null) {
            log.info("对话流模式执行，agentId={}, workflowId={}", agentId, chatflowWorkflow.getId());
            return chatflowExecutor.execute(chatflowWorkflow.getId(),
                    Map.of("message", request.getMessage()), currentUserId());
        }
        if ("chatflow".equals(agentMode)) {
            log.info("对话流模式未绑定对话流工作流，降级自主规划，agentId={}", agentId);
        }
        log.info("开始 Agent 对话，agentId={}, conversationId={}", agentId, conversationId);
        // 异步线程中 Sa-Token 无法读取 Web 上下文，这里在请求线程先取好用户 ID 与租户
        String userId = currentUserId();
        String tenantId = cn.aip.common.tenant.TenantContext.get();
        return AgentStreamFluxUtil.createEventStream(
                buildChunks(runtime, assembler, conversationId, request, userId, tenantId),
                assembler,
                objectMapper
        );
    }

    /**
     * 安全获取当前用户 ID，非 Web 上下文返回 null。
     */
    private String currentUserId() {
        try {
            return AuthUtil.getUserId();
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 组装整个流式事件序列：检索 → 开始 → 增量 → 完成 → 停止。
     *
     * <p>用 {@code Flux.defer} 包裹，查询与落库等同步操作在下游订阅时才执行，
     * 并整体切到弹性线程池，避免阻塞 Web 容器线程。</p>
     */
    private Flux<OpenAiChatCompletionChunk> buildChunks(
            AgentRuntimeDefinition runtime,
            AgentChatEventAssembler assembler,
            String conversationId,
            AgentChatStreamRequest request,
            String userId,
            String tenantId
    ) {
        return Flux.defer(() -> {
            // 行级隔离租户在异步线程恢复（record 落库统计用）
            cn.aip.common.tenant.TenantContext.set(tenantId);
            long startTime = System.currentTimeMillis();
            try {
                conversationCache.set(aigcConversationService.getById(conversationId));

            List<KnowledgeSearchHit> hits = retrieve(runtime, request.getMessage());
            // 上下文携带轮数可配（metaJson.chatHistoryRound，默认 20）
            int historyRound = AgentMetaSupport.historyRound(runtime.agent().getMetaJson(), 20);
            List<Message> history = conversationMemoryService.recent(conversationId, historyRound)
                    .stream()
                    .map(window -> ROLE_USER.equals(window.role())
                            ? (Message) new UserMessage(window.message())
                            : (Message) new AssistantMessage(window.message()))
                    .toList();
            saveMessage(runtime.agent().getId(), conversationId, ROLE_USER, request.getMessage(), null, null);
            conversationMemoryService.append(conversationId, ROLE_USER, request.getMessage());

            StreamingChatModel chatModel = springAiModelFactory.getStreamingChatModel(
                    runtime.chatModelConfig(),
                    runtime.agent(),
                    ModelCallScene.AGENT_CHAT
            );
            List<ToolCallback> tools = buildTools(runtime, conversationId, userId);
            Prompt prompt = buildPrompt(runtime, history, request.getMessage(), hits, tools, request.getVariables());
            log.info("Agent 对话工具就绪，agentId={}, toolSize={}", runtime.agent().getId(), tools.size());

            StringBuilder answer = new StringBuilder();
            AtomicReference<ChatResponse> lastResponse = new AtomicReference<>();

            List<OpenAiChatCompletionChunk> headEvents = new ArrayList<>();
            if (!hits.isEmpty()) {
                headEvents.add(assembler.retrieved(hits));
            }
            headEvents.add(assembler.messageStart());

            Flux<OpenAiChatCompletionChunk> body = chatModel.stream(prompt)
                    .doOnNext(lastResponse::set)
                    .concatMap(response -> {
                        List<OpenAiChatCompletionChunk> events = new ArrayList<>(2);
                        if (response.hasToolCalls()) {
                            for (AssistantMessage.ToolCall toolCall
                                    : response.getResult().getOutput().getToolCalls()) {
                                log.info("模型调用工具，name={}", toolCall.name());
                                events.add(assembler.beforeTool(toolCall.name(), toolCall.arguments()));
                            }
                        }
                        String delta = textOf(response);
                        if (StringUtils.hasText(delta)) {
                            answer.append(delta);
                            events.add(assembler.messageDelta(delta));
                        }
                        return Flux.fromIterable(events);
                    });

            Flux<OpenAiChatCompletionChunk> tail = Flux.defer(() -> {
                ChatResponse last = lastResponse.get();
                String assistantId = saveMessage(
                        runtime.agent().getId(),
                        conversationId,
                        ROLE_ASSISTANT,
                        answer.toString(),
                        last,
                        (int) (System.currentTimeMillis() - startTime)
                );
                List<OpenAiChatCompletionChunk> doneEvents = new ArrayList<>(2);
                if (last != null) {
                    doneEvents.add(assembler.messageCompleted(assistantId, last));
                }
                doneEvents.add(assembler.messageStop(FINISH_STOP));
                log.info("Agent 对话完成，conversationId={}, answerLength={}", conversationId, answer.length());
                if (answer.length() > 0) {
                    conversationMemoryService.append(conversationId, ROLE_ASSISTANT, answer.toString());
                    conversationSummarizationService.maybeSummarize(runtime.agent().getId(), conversationId);
                }
                return Flux.fromIterable(doneEvents);
            });

            return Flux.concat(Flux.fromIterable(headEvents), body, tail);
            } finally {
                conversationCache.remove();
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 关键词知识检索，失败不影响主流程。
     */
    private List<KnowledgeSearchHit> retrieve(AgentRuntimeDefinition runtime, String message) {
        if (runtime.knowledges() == null || runtime.knowledges().isEmpty()) {
            return List.of();
        }
        // 编排页召回开关（metaJson.enableRecall，默认开）
        if (!AgentMetaSupport.recallEnabled(runtime.agent().getMetaJson())) {
            log.info("Agent 已关闭知识召回，跳过检索，agentId={}", runtime.agent().getId());
            return List.of();
        }
        try {
            return knowledgeSearchService.search(runtime.knowledges(), message, null);
        } catch (Exception ex) {
            log.warn("知识检索失败，已跳过 RAG 上下文，agentId={}", runtime.agent().getId(), ex);
            return List.of();
        }
    }

    /**
     * 收集本次对话可用的工具：Agent 绑定的 Skill + MCP 服务暴露的工具。
     */
    private List<ToolCallback> buildTools(AgentRuntimeDefinition runtime, String conversationId, String userId) {
        List<ToolCallback> tools = new ArrayList<>();
        try {
            AgentToolContext toolContext = new AgentToolContext(
                    runtime.agent(),
                    conversationId,
                    userId,
                    null,
                    runtime.knowledges()
            );
            tools.addAll(agentToolRegistry.buildTools(runtime.skills(), toolContext));
        } catch (Exception ex) {
            log.warn("Skill 工具构建失败，已跳过，agentId={}", runtime.agent().getId(), ex);
        }
        try {
            tools.addAll(mcpClientManager.buildToolCallbacks(runtime.mcps()));
        } catch (Exception ex) {
            log.warn("MCP 工具构建失败，已跳过，agentId={}", runtime.agent().getId(), ex);
        }
        try {
            tools.addAll(workflowToolProvider.buildToolCallbacks(runtime.workflows()));
        } catch (Exception ex) {
            log.warn("工作流工具构建失败，已跳过，agentId={}", runtime.agent().getId(), ex);
        }
            // 工具调用开关（metaJson.toolCallEnabled，默认开；关闭后纯对话不挂工具）
        if (!AgentMetaSupport.toolCallEnabled(runtime.agent().getMetaJson())) {
            return tools;
        }
        // 挂载数据源 → query_database 只读查询工具（对齐 Coze 数据库记忆）
        try {
            for (cn.aip.core.runtime.memory.AgentDbToolsProvider.DbRef ref
                    : agentDbToolsProvider.resolveMounted(runtime.agent())) {
                tools.addAll(java.util.List.of(org.springframework.ai.support.ToolCallbacks.from(
                        new cn.aip.core.runtime.memory.AgentDbToolsProvider.QueryDatabaseTool(
                                agentDbToolsProvider, ref))));
            }
        } catch (Exception ex) {
            log.warn("数据库工具构建失败，已跳过，agentId={}", runtime.agent().getId(), ex);
        }
        // 多 Agent 协作：metaJson.collaboratorAgentIds → 子 Agent 工具（深度 1 防环）
        try {
            var collaborators = subAgentToolsProvider.resolveCollaborators(runtime.agent());
            for (String subAgentId : collaborators) {
                var subAgent = subAgentToolsProvider.findById(subAgentId);
                if (subAgent == null) {
                    continue;
                }
                var askTool = new cn.aip.core.runtime.memory.SubAgentToolsProvider.AskSubAgentTool(
                        subAgentToolsProvider, subAgentId,
                        subAgent.getAgentName() == null ? subAgentId : subAgent.getAgentName(),
                        subAgent.getDescription());
                tools.addAll(java.util.List.of(org.springframework.ai.support.ToolCallbacks.from(askTool)));
            }
        } catch (Exception ex) {
            log.warn("子 Agent 工具构建失败，已跳过，agentId={}", runtime.agent().getId(), ex);
        }
        // 变量持久化：LLM 写回用户维度 KV（对齐 Coze 变量）
        try {
            if (StringUtils.hasText(userId)) {
                tools.addAll(java.util.List.of(org.springframework.ai.support.ToolCallbacks.from(
                        new cn.aip.core.runtime.memory.AgentVariableToolsProvider.SetVariableTool(
                                agentVariableToolsProvider, userId, runtime.agent().getId()))));
            }
        } catch (Exception ex) {
            log.warn("变量工具构建失败，已跳过，agentId={}", runtime.agent().getId(), ex);
        }
        return tools;
    }

    /**
     * 组装最终 Prompt：系统提示词（含 RAG 上下文）+ 历史 + 本轮用户输入。
     */
    private Prompt buildPrompt(
            AgentRuntimeDefinition runtime,
            List<Message> history,
            String userMessage,
            List<KnowledgeSearchHit> hits,
            List<ToolCallback> tools,
            Map<String, Object> variableValues
    ) {
        List<Message> messages = new ArrayList<>();
        String systemPrompt = buildSystemPrompt(runtime, hits, variableValues, userMessage);
        if (StringUtils.hasText(systemPrompt)) {
            messages.add(new SystemMessage(systemPrompt));
        }
        messages.addAll(history);
        messages.add(new UserMessage(userMessage));
        if (tools == null || tools.isEmpty()) {
            return new Prompt(messages);
        }
        // Spring AI 2.x：工具自动执行是默认行为，开关已随 ToolCallingChatOptions 重构移除
        // 请求级 options 必须显式带 model：否则厂商收到默认模型名（gpt-5-mini）而非 Agent 配置的模型
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(runtime.chatModelConfig().getModel())
                .toolCallbacks(tools)
                .build();
        return new Prompt(messages, options);
    }

    private String buildSystemPrompt(
            AgentRuntimeDefinition runtime,
            List<KnowledgeSearchHit> hits,
            Map<String, Object> variableValues,
            String userMessage) {
        StringBuilder builder = new StringBuilder();
        // S4 §5.2 模型默认指令：当前时间注入 + SP 泄漏防护（metaJson.modelAdvanced，默认均开启）
        String guardInstructions = AgentMetaSupport.systemGuardInstructions(runtime.agent().getMetaJson());
        if (!guardInstructions.isEmpty()) {
            builder.append(guardInstructions).append("\n\n");
        }
        String basePrompt = runtime.agent().getSystemPrompt();
        if (StringUtils.hasText(basePrompt)) {
            builder.append(basePrompt.trim());
        }
        // 编排页上下文变量（metaJson.contextVariables），运行时可传入变量值覆盖默认值
        String variablesBlock = AgentMetaSupport.renderContextVariables(
                AgentMetaSupport.contextVariables(runtime.agent().getMetaJson()), variableValues);
        if (!variablesBlock.isEmpty()) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append(variablesBlock);
        }
        // 变量当前值（用户维度持久 KV）：有值才注入
        try {
            AigcConversation conversation = conversationCache.get();
            String varUserId = conversation == null ? null : conversation.getCreator();
            if (StringUtils.hasText(varUserId)) {
                var values = agentVariableToolsProvider.loadValues(varUserId, runtime.agent().getId());
                if (!values.isEmpty()) {
                    if (builder.length() > 0) {
                        builder.append("\n\n");
                    }
                    builder.append("已记住的用户变量：\n");
                    values.forEach((key, value) -> builder.append("- ").append(key).append("：").append(value).append('\n'));
                }
            }
        } catch (Exception ex) {
            log.warn("变量注入失败，已跳过：{}", ex.getMessage());
        }
        // 会话滚动摘要（L1）+ 长期记忆：有内容才注入
        AigcConversation conversation = conversationCache.get();
        if (conversation != null && StringUtils.hasText(conversation.getSummaryOverview())) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append("本会话早期内容摘要（更早的对话已压缩）：\n").append(conversation.getSummaryOverview());
        }
        String memoryContext = recallLongTermMemory(runtime, userMessage);
        if (StringUtils.hasText(memoryContext)) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append("与当前问题相关的用户长期记忆：\n").append(memoryContext);
        }
        // 绑定了知识库但本轮未召回任何内容：明确告知模型，避免凭空编造引用
        if ((hits == null || hits.isEmpty()) && runtime.knowledges() != null && !runtime.knowledges().isEmpty()) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append("（知识库中未检索到与该问题直接相关的内容，请如实说明未找到依据，不要虚构知识库引用。）");
        }
        if (hits != null && !hits.isEmpty()) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append("以下是与用户问题相关的知识库片段，回答时优先依据这些内容，并说明引用来源：\n");
            int index = 1;
            for (KnowledgeSearchHit hit : hits) {
                builder.append('[').append(index++).append("] ");
                if (StringUtils.hasText(hit.getDocsName())) {
                    builder.append('《').append(hit.getDocsName()).append('》');
                }
                if (StringUtils.hasText(hit.getKnowledgeName())) {
                    builder.append("（").append(hit.getKnowledgeName()).append('）');
                }
                builder.append('\n').append(hit.getContent()).append('\n');
            }
        }
        return builder.toString();
    }

    /**
     * 解析或创建会话。conversationId 不存在（如前端直接用 agentId 当会话 ID）时新建并返回新 ID。
     */
    private String resolveConversation(String agentId, String conversationId, String message) {
        String userId = currentUserId();
        if (StringUtils.hasText(conversationId)) {
            AigcConversation existing = aigcConversationService.getById(conversationId);
            if (existing != null) {
                // 越权防护：会话必须属于当前用户（归属为空的历史数据按新会话处理，不冒用）
                if (StringUtils.hasText(existing.getCreator())
                        && existing.getCreator().equals(userId)) {
                    return existing.getId();
                }
                log.warn("会话归属校验未通过，按新会话处理，conversationId={}", conversationId);
            } else {
                log.info("会话不存在，按新会话创建，传入 conversationId={}", conversationId);
            }
        }
        AigcConversation conversation = new AigcConversation();
        conversation.setAgentId(agentId);
        conversation.setTitle(truncate(message));
        conversation.setCreator(userId);
        aigcConversationService.save(conversation);
        return conversation.getId();
    }

    /**
     * 落库一条消息，返回消息 ID。
     */
    private String saveMessage(
            String agentId,
            String conversationId,
            String role,
            String content,
            ChatResponse lastResponse,
            Integer duration
    ) {
        AigcMessage message = new AigcMessage();
        message.setAgentId(agentId);
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setMessage(content == null ? "" : content);
        if (lastResponse != null) {
            var metadata = lastResponse.getMetadata();
            Usage usage = metadata == null ? null : metadata.getUsage();
            if (usage != null) {
                message.setInputToken(UsageSupport.promptTokens(usage));
                message.setOutputToken(UsageSupport.completionTokens(usage));
            }
        }
        if (duration != null) {
            message.setDuration(duration);
        }
        try {
            aigcMessageService.save(message);
        } catch (Exception ex) {
            log.error("消息落库失败，conversationId={}, role={}", conversationId, role, ex);
        }
        return message.getId();
    }

    /**
     * 取一个增量片的文本内容，工具调用等无文本片元返回 null。
     */
    /** 当前请求会话（buildChunks 设置，供 buildSystemPrompt 读取摘要），请求结束清理。 */
    private final ThreadLocal<AigcConversation> conversationCache = new ThreadLocal<>();

    private String recallLongTermMemory(AgentRuntimeDefinition runtime, String userMessage) {
        try {
            String userId = conversationCache.get() == null ? null : conversationCache.get().getCreator();
            if (!StringUtils.hasText(userId) || !StringUtils.hasText(userMessage)) {
                return null;
            }
            String query = userMessage;
            List<String> memories = longTermMemoryService.recall(userId, query, 3);
            log.info("长期记忆召回完成：userId={}, results={}", userId, memories.size());
            return memories.isEmpty() ? null : memories.stream()
                    .map(memory -> "- " + memory)
                    .collect(java.util.stream.Collectors.joining("\n"));
        } catch (Exception ex) {
            log.warn("长期记忆召回失败，已跳过：{}", ex.getMessage());
            return null;
        }
    }

    private String textOf(ChatResponse response) {
        if (response == null || response.getResult() == null) {
            return null;
        }
        AssistantMessage output = response.getResult().getOutput();
        return output == null ? null : output.getText();
    }

    private String truncate(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String normalized = text.trim();
        return normalized.length() <= TITLE_MAX_LENGTH
                ? normalized
                : normalized.substring(0, TITLE_MAX_LENGTH);
    }
}
