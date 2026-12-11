package cn.aip.core.runtime.mcp;

import cn.aip.aigc.biz.entity.AigcMcp;
import cn.aip.aigc.biz.event.McpConfigChangedEvent;
import cn.aip.common.exception.BizException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpClientTransport;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * MCP 客户端管理器。
 *
 * <p>按数据库中的 MCP 配置动态创建连接，并把 MCP 服务暴露的工具转换成 Spring AI 的
 * {@link ToolCallback} 交给模型调用。客户端按 {@code mcpId} 缓存并设置 TTL：
 * 缓存窗口内复用同一连接，配置指纹变化（地址/镜像/请求头等）或收到配置变更事件时立即失效。</p>
 *
 * @author agent-platform Team
 * @since 2026/9/26
 */
@Slf4j
@Component
@EnableScheduling
public class McpClientManager implements DisposableBean {

    private static final TypeReference<Map<String, String>> HEADERS_TYPE = new TypeReference<>() {
    };
    private static final String TRANSPORT_STDIO = "STDIO";
    private static final String TRANSPORT_HTTP_PREFIX = "HTTP";
    private static final String TRANSPORT_SSE_PREFIX = "SSE";

    private final McpProperties mcpProperties;
    private final JsonMapper jsonMapper;
    private final McpJsonMapper mcpJsonMapper;

    /** mcpId -> 会话。 */
    private final ConcurrentHashMap<String, McpSession> sessions = new ConcurrentHashMap<>();

    public McpClientManager(McpProperties mcpProperties, JsonMapper jsonMapper) {
        this.mcpProperties = mcpProperties;
        this.jsonMapper = jsonMapper;
        this.mcpJsonMapper = new JacksonMcpJsonMapper(jsonMapper);
    }

    /**
     * 为 Agent 运行时构建 MCP 工具回调。
     * 单个 MCP 创建失败只跳过该服务，不影响其他 MCP 与本次对话。
     */
    public List<ToolCallback> buildToolCallbacks(List<AigcMcp> mcps) {
        if (mcps == null || mcps.isEmpty()) {
            return List.of();
        }
        List<McpSyncClient> clients = new ArrayList<>();
        for (AigcMcp mcp : mcps) {
            try {
                clients.add(getOrCreateClient(mcp));
            } catch (Exception exception) {
                log.error("MCP 客户端创建失败，已跳过，mcpId={}, name={}", mcp.getId(), mcp.getName(), exception);
            }
        }
        if (clients.isEmpty()) {
            return List.of();
        }
        List<ToolCallback> callbacks = SyncMcpToolCallbackProvider.syncToolCallbacks(clients);
        log.info("构建 MCP 工具完成，mcpSize={}, clientSize={}, toolSize={}",
                mcps.size(), clients.size(), callbacks.size());
        return callbacks;
    }

    /**
     * 获取或创建客户端：命中缓存且未过期、配置未变化时直接复用。
     */
    public McpSyncClient getOrCreateClient(AigcMcp mcp) {
        String key = requireMcpId(mcp);
        String fingerprint = fingerprint(mcp);
        McpSession session = sessions.get(key);
        if (session != null && session.fingerprint().equals(fingerprint) && !isExpired(session)) {
            session.touch();
            return session.client();
        }
        if (session != null) {
            closeQuietly(session);
            sessions.remove(key, session);
        }
        McpSyncClient client = createClient(mcp);
        sessions.put(key, new McpSession(client, fingerprint));
        log.info("MCP 客户端已创建，mcpId={}, name={}, transport={}", key, mcp.getName(), mcp.getTransport());
        return client;
    }

    /**
     * 主动停止指定 MCP 的客户端连接（配置变更 / 主动暂停）。
     */
    public void stopClient(String mcpId) {
        if (!StringUtils.hasText(mcpId)) {
            return;
        }
        McpSession session = sessions.remove(mcpId);
        if (session != null) {
            closeQuietly(session);
            log.info("MCP 客户端已停止，mcpId={}", mcpId);
        }
    }

    @EventListener
    public void onMcpConfigChanged(McpConfigChangedEvent event) {
        stopClient(event.mcpId());
    }

    /**
     * 定期回收超过 TTL 的会话，释放本地 MCP 服务进程与网络连接。
     */
    @Scheduled(fixedDelayString = "#{@mcpProperties.sweepInterval.toMillis()}")
    public void evictExpiredSessions() {
        sessions.forEach((key, session) -> {
            if (isExpired(session)) {
                log.info("MCP 会话超过 TTL，自动回收，mcpId={}", key);
                stopClient(key);
            }
        });
    }

    @Override
    public void destroy() {
        sessions.forEach((key, session) -> closeQuietly(session));
        sessions.clear();
    }

    private McpSyncClient createClient(AigcMcp mcp) {
        McpClientTransport transport = buildTransport(mcp);
        Duration requestTimeout = mcp.getTimeout() == null
                ? mcpProperties.getToolExecutionTimeout()
                : Duration.ofSeconds(mcp.getTimeout());
        McpSyncClient client = McpClient.sync(transport)
                .requestTimeout(requestTimeout)
                .clientInfo(new io.modelcontextprotocol.spec.McpSchema.Implementation(
                        "agent-platform", "1.0.0"))
                .build();
        try {
            // 主动握手并拉取工具清单，尽早暴露连接问题
            int toolCount = client.listTools().tools().size();
            log.info("MCP 服务握手成功，mcpId={}, name={}, tools={}", mcp.getId(), mcp.getName(), toolCount);
        } catch (RuntimeException exception) {
            client.close();
            throw exception;
        }
        return client;
    }

    private McpClientTransport buildTransport(AigcMcp mcp) {
        String transport = StringUtils.hasText(mcp.getTransport())
                ? mcp.getTransport().trim().toUpperCase()
                : "SSE";
        Duration timeout = Duration.ofSeconds(mcp.getTimeout() == null ? 30 : mcp.getTimeout());
        Map<String, String> headers = parseHeaders(mcp.getHeaders());

        if (TRANSPORT_STDIO.equals(transport)) {
            if (!StringUtils.hasText(mcp.getDockerImage())) {
                throw new BizException("MCP_CONFIG_INVALID", "STDIO 模式必须配置 Docker 镜像");
            }
            ServerParameters parameters = ServerParameters.builder("docker")
                    .args(buildDockerCommand(mcp))
                    .build();
            return new StdioClientTransport(parameters, mcpJsonMapper);
        }

        if (transport.startsWith(TRANSPORT_SSE_PREFIX) || transport.startsWith(TRANSPORT_HTTP_PREFIX)) {
            if (!StringUtils.hasText(mcp.getSseUrl())) {
                throw new BizException("MCP_CONFIG_INVALID", "网络模式必须配置服务端点地址");
            }
            // MCP 规范已统一到 Streamable HTTP：单端点 POST，按需在响应体内返回 SSE 流
            HttpClientStreamableHttpTransport.Builder builder =
                    HttpClientStreamableHttpTransport.builder(mcp.getSseUrl().trim())
                            .connectTimeout(timeout);
            if (!headers.isEmpty()) {
                builder.httpRequestCustomizer((request, method, uri, body, context) ->
                        headers.forEach(request::header));
            }
            return builder.build();
        }
        throw new BizException("MCP_CONFIG_INVALID", "不支持的 MCP 传输类型：" + transport);
    }

    private List<String> buildDockerCommand(AigcMcp mcp) {
        List<String> command = new ArrayList<>();
        if (StringUtils.hasText(mcp.getDockerHost())) {
            command.add("-H");
            command.add(mcp.getDockerHost().trim());
        }
        command.add("run");
        command.add("--rm");
        command.add("-i");
        command.add(mcp.getDockerImage().trim());
        return command;
    }

    private Map<String, String> parseHeaders(String headersJson) {
        if (!StringUtils.hasText(headersJson)) {
            return Map.of();
        }
        try {
            Map<String, String> headers = jsonMapper.readValue(headersJson, HEADERS_TYPE);
            return headers == null ? Map.of() : headers;
        } catch (Exception exception) {
            log.warn("MCP 请求头解析失败，忽略自定义请求头，headers={}", headersJson);
            return Map.of();
        }
    }

    private String requireMcpId(AigcMcp mcp) {
        if (!StringUtils.hasText(mcp.getId())) {
            throw new BizException("MCP_CONFIG_INVALID", "MCP 配置缺少 id");
        }
        return mcp.getId();
    }

    /**
     * 配置指纹：任一连接参数变化即视为新配置，重建客户端。
     */
    private String fingerprint(AigcMcp mcp) {
        return String.join("|",
                nvl(mcp.getTransport()),
                nvl(mcp.getSseUrl()),
                nvl(mcp.getHeaders()),
                nvl(mcp.getDockerImage()),
                nvl(mcp.getDockerHost()),
                String.valueOf(mcp.getTimeout() == null ? -1 : mcp.getTimeout()));
    }

    private boolean isExpired(McpSession session) {
        return session.isExpired(mcpProperties.getSessionTtl().toMillis());
    }

    private void closeQuietly(McpSession session) {
        try {
            session.client().closeGracefully();
        } catch (Exception exception) {
            log.warn("MCP 客户端关闭失败", exception);
        }
    }

    private String nvl(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * 会话：客户端 + 配置指纹 + 最近访问时间。
     */
    private static final class McpSession {

        private final McpSyncClient client;
        private final String fingerprint;
        private volatile long lastAccess;

        private McpSession(McpSyncClient client, String fingerprint) {
            this.client = client;
            this.fingerprint = fingerprint;
            this.lastAccess = System.currentTimeMillis();
        }

        private McpSyncClient client() {
            return client;
        }

        private String fingerprint() {
            return fingerprint;
        }

        private void touch() {
            this.lastAccess = System.currentTimeMillis();
        }

        private boolean isExpired(long ttlMillis) {
            return System.currentTimeMillis() - lastAccess >= ttlMillis;
        }
    }
}
