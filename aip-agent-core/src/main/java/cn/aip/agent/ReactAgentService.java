package cn.aip.agent;

import cn.aip.agent.tool.SandboxTool;
import cn.aip.sandbox.SandboxManager;
import cn.aip.sandbox.impl.docker.DockerSandboxClient;
import cn.aip.sandbox.impl.docker.DockerSandboxClientOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ReAct Agent 服务 — 基于 Spring AI Alibaba ReactAgent。
 *
 * <p>通过 AiModelFactory 屏蔽不同模型提供商的差异。
 * Agent 执行链路：ChatModel → ReactAgent → call(userMessage)
 */
public class ReactAgentService {

    private static final Logger log = LoggerFactory.getLogger(ReactAgentService.class);

    private final AiModelFactory modelFactory;
    private final DockerSandboxClient sandboxClient;

    public ReactAgentService(AiModelFactory modelFactory, DockerSandboxClient sandboxClient) {
        this.modelFactory = modelFactory;
        this.sandboxClient = sandboxClient;
    }

    /**
     * 基于 Agent 定义执行 ReAct 推理。
     */
    public String execute(
            AgentDefinition definition,
            String userMessage,
            String conversationId,
            DockerSandboxClientOptions sandboxOptions) throws Exception {

        log.info("[react-agent] Executing {} with {}/{}",
                definition.getName(), definition.getModelProvider(), definition.getModelName());

        // 1. 通过工厂创建 ChatModel
        var chatModel = modelFactory.createChatModel(
                definition.getModelProvider(), definition.getModelName());

        // 2. 构建沙箱工具（可选）
        SandboxManager sandboxManager = new SandboxManager(sandboxClient);
        SandboxTool sandboxTool = sandboxOptions != null
                ? new SandboxTool(sandboxClient, sandboxManager, sandboxOptions)
                : null;

        // 3. 通过反射构建并执行 Spring AI Alibaba ReactAgent
        //    shortcut: 直接用反射调用 ReactAgent.builder()...call()
        //    后续升级到正式 API 后替换
        try {
            Class<?> agentClass = Class.forName(
                    "com.alibaba.cloud.ai.graph.agent.ReactAgent");
            Object agent = agentClass.getMethod("builder").invoke(null);
            agent = agent.getClass().getMethod("name", String.class)
                    .invoke(agent, definition.getName());
            agent = agent.getClass().getMethod("model",
                    org.springframework.ai.chat.model.ChatModel.class)
                    .invoke(agent, chatModel);
            agent = agent.getClass().getMethod("instruction", String.class)
                    .invoke(agent, definition.getSystemPrompt());
            Object built = agent.getClass().getMethod("build").invoke(agent);

            Object response = built.getClass().getMethod("call", String.class)
                    .invoke(built, userMessage);
            return response != null ? response.toString() : "";

        } catch (ClassNotFoundException e) {
            // Spring AI Alibaba 不在 classpath 上，回退到直接调 ChatModel
            log.warn("[react-agent] Spring AI Alibaba not available, falling back to direct chat");
            var response = chatModel.call(userMessage);
            return response != null ? response.toString() : "";
        }
    }
}