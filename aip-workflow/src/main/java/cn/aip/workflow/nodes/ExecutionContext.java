package cn.aip.workflow.nodes;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 执行上下文 — 一次流程运行中所有节点共享的身份、变量与服务引用。
 *
 * <p>职责收敛为「流程变量容器 + 运行元数据」（design.md 8.2）：
 * 服务引用由各执行器自行注入 Spring Bean，不再经此传递。
 */
public class ExecutionContext {

    private String sessionId;
    private String userId;
    private String conversationId;
    private String runId;
    private String workflowId;

    /** 流程变量（var.*），运行内可变。 */
    private final Map<String, Object> vars = new LinkedHashMap<>();

    /**
     * 模板上下文 — 变量引用解析的命名空间：
     * input.*（开始节点输入别名）、node.*（节点输出）、var.*（流程变量）、sys.*（系统变量）。
     */
    private final Map<String, Object> templateContext = new LinkedHashMap<>();

    /** 节点级扩展（供运行时附加 trace/计数等，子图运行不共享）。 */
    private final Map<String, Object> extensions = new ConcurrentHashMap<>();

    public Map<String, Object> getVars() {
        return vars;
    }

    /** 写流程变量。 */
    public ExecutionContext setVar(String name, Object value) {
        vars.put(name, value);
        templateContext.put("var." + name, value);
        return this;
    }

    /** 读流程变量。 */
    public Object getVar(String name) {
        return vars.get(name);
    }

    public Map<String, Object> getTemplateContext() {
        return templateContext;
    }

    /** 写节点输出（node.&lt;nodeId&gt;.&lt;outputName&gt;）进模板上下文。 */
    public ExecutionContext putNodeOutput(String nodeId, String outputName, Object value) {
        templateContext.put("node." + nodeId + "." + outputName, value);
        return this;
    }

    public Map<String, Object> getExtensions() {
        return extensions;
    }

    public String getSessionId() { return sessionId; }
    public ExecutionContext setSessionId(String sessionId) { this.sessionId = sessionId; return this; }
    public String getUserId() { return userId; }
    public ExecutionContext setUserId(String userId) { this.userId = userId; return this; }
    public String getConversationId() { return conversationId; }
    public ExecutionContext setConversationId(String conversationId) { this.conversationId = conversationId; return this; }
    public String getRunId() { return runId; }
    public ExecutionContext setRunId(String runId) { this.runId = runId; return this; }
    public String getWorkflowId() { return workflowId; }
    public ExecutionContext setWorkflowId(String workflowId) { this.workflowId = workflowId; return this; }
}