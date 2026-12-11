package cn.aip.agent;

import java.util.List;

/**
 * Agent 定义实体 — 参考 agent-platform AigcAgent + Spring AI Alibaba ReactAgent。
 */
public class AgentDefinition {

    private String id;
    private String name;
    private String systemPrompt;
    private String modelProvider;   // dashscope / openai / deepseek
    private String modelName;       // qwen-max / gpt-4o
    private AgentMode mode;         // REACT / PLAN / FLOW
    private List<String> toolIds;   // 绑定的工具/MCP 服务 ID
    private List<String> knowledgeIds; // 绑定的知识库 ID
    private int version;
    private AgentStatus status;

    public enum AgentMode { REACT, PLAN, FLOW }
    public enum AgentStatus { DRAFT, PUBLISHED, ARCHIVED }

    // ---- getters / setters ----

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getSystemPrompt() { return systemPrompt; }
    public void setSystemPrompt(String systemPrompt) { this.systemPrompt = systemPrompt; }

    public String getModelProvider() { return modelProvider; }
    public void setModelProvider(String modelProvider) { this.modelProvider = modelProvider; }

    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }

    public AgentMode getMode() { return mode; }
    public void setMode(AgentMode mode) { this.mode = mode; }

    public List<String> getToolIds() { return toolIds; }
    public void setToolIds(List<String> toolIds) { this.toolIds = toolIds; }

    public List<String> getKnowledgeIds() { return knowledgeIds; }
    public void setKnowledgeIds(List<String> knowledgeIds) { this.knowledgeIds = knowledgeIds; }

    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }

    public AgentStatus getStatus() { return status; }
    public void setStatus(AgentStatus status) { this.status = status; }
}