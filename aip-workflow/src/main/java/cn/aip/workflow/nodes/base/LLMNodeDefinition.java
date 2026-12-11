package cn.aip.workflow.nodes.base;

import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;

import java.util.ArrayList;
import java.util.List;

/**
 * LLM 节点定义 — 结构化配置无法用普通入参表达，故独立成类型。
 */
public class LLMNodeDefinition extends NodeDefinition {

    private String modelId;
    private List<Skill> skills = new ArrayList<>();
    private List<ParamDef> visionInput = new ArrayList<>(); // 视觉输入，参数类型应为 IMAGE
    private String systemPrompt;
    private String userPrompt;
    private OutputFormat outputFormat = OutputFormat.TEXT;
    private String jsonSchema;              // outputFormat=JSON 时的结构约束
    private boolean continuation;           // 是否续写（接着上一轮输出继续生成）
    private boolean conversationHistory;    // 是否携带对话历史，仅对话流有效

    public enum OutputFormat { TEXT, MARKDOWN, JSON }

    public enum SkillType { PLUGIN, WORKFLOW, KNOWLEDGE }

    /**
     * 技能 — 挂载给模型的工具。
     *
     * <p>{@code modelVisible=false} 时模型看不到该技能，只能由流程显式调用。
     */
    public static class Skill {

        private String id;
        private SkillType skillType;
        private boolean modelVisible = true;

        public Skill() {
        }

        public Skill(String id, SkillType skillType, boolean modelVisible) {
            this.id = id;
            this.skillType = skillType;
            this.modelVisible = modelVisible;
        }

        public String getId() { return id; }
        public Skill setId(String id) { this.id = id; return this; }
        public SkillType getSkillType() { return skillType; }
        public Skill setSkillType(SkillType skillType) { this.skillType = skillType; return this; }
        public boolean isModelVisible() { return modelVisible; }
        public Skill setModelVisible(boolean modelVisible) { this.modelVisible = modelVisible; return this; }
    }

    public LLMNodeDefinition() {
        super(NodeType.LLM);
    }

    public LLMNodeDefinition addSkill(Skill skill) {
        this.skills.add(skill);
        return this;
    }

    public LLMNodeDefinition addVisionInput(ParamDef param) {
        this.visionInput.add(param);
        return this;
    }

    @Override
    public LLMNodeDefinition copy() {
        LLMNodeDefinition target = new LLMNodeDefinition();
        copyTo(target);
        target.modelId = this.modelId;
        target.skills = new ArrayList<>(this.skills);
        target.visionInput = new ArrayList<>(this.visionInput);
        target.systemPrompt = this.systemPrompt;
        target.userPrompt = this.userPrompt;
        target.outputFormat = this.outputFormat;
        target.jsonSchema = this.jsonSchema;
        target.continuation = this.continuation;
        target.conversationHistory = this.conversationHistory;
        return target;
    }

    public String getModelId() { return modelId; }
    public LLMNodeDefinition setModelId(String modelId) { this.modelId = modelId; return this; }
    public List<Skill> getSkills() { return skills; }
    public LLMNodeDefinition setSkills(List<Skill> skills) { this.skills = skills; return this; }
    public List<ParamDef> getVisionInput() { return visionInput; }
    public LLMNodeDefinition setVisionInput(List<ParamDef> visionInput) { this.visionInput = visionInput; return this; }
    public String getSystemPrompt() { return systemPrompt; }
    public LLMNodeDefinition setSystemPrompt(String systemPrompt) { this.systemPrompt = systemPrompt; return this; }
    public String getUserPrompt() { return userPrompt; }
    public LLMNodeDefinition setUserPrompt(String userPrompt) { this.userPrompt = userPrompt; return this; }
    public OutputFormat getOutputFormat() { return outputFormat; }
    public LLMNodeDefinition setOutputFormat(OutputFormat outputFormat) { this.outputFormat = outputFormat; return this; }
    public String getJsonSchema() { return jsonSchema; }
    public LLMNodeDefinition setJsonSchema(String jsonSchema) { this.jsonSchema = jsonSchema; return this; }
    public boolean isContinuation() { return continuation; }
    public LLMNodeDefinition setContinuation(boolean continuation) { this.continuation = continuation; return this; }
    public boolean isConversationHistory() { return conversationHistory; }
    public LLMNodeDefinition setConversationHistory(boolean conversationHistory) { this.conversationHistory = conversationHistory; return this; }
}