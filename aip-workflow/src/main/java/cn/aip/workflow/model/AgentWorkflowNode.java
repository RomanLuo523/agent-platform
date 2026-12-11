package cn.aip.workflow.model;

import cn.aip.agent.AgentDefinition;
import java.util.Date;

/**
 * Agent 工作流节点定义。
 *
 * <p>将 Agent 嵌入工作流的关键抽象：
 * 一个节点 = 一个 AgentDefinition + 条件路由 + Human-in-the-Loop 审批。
 */
public class AgentWorkflowNode {

    private String id;
    private String modelId;
    private String nodeName;
    private AgentDefinition agentDef;  // 此节点使用的 Agent
    private NodeType type;             // AGENT / APPROVAL / CONDITION / END
    private String conditionExpr;      // 条件表达式（type=CONDITION 时）
    private String approvalUsers;      // 审批人列表（type=APPROVAL 时，逗号分隔）
    private int sortOrder;
    private Date createTime;

    public enum NodeType { AGENT, APPROVAL, CONDITION, END }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getModelId() { return modelId; }
    public void setModelId(String modelId) { this.modelId = modelId; }
    public String getNodeName() { return nodeName; }
    public void setNodeName(String nodeName) { this.nodeName = nodeName; }
    public AgentDefinition getAgentDef() { return agentDef; }
    public void setAgentDef(AgentDefinition agentDef) { this.agentDef = agentDef; }
    public NodeType getType() { return type; }
    public void setType(NodeType type) { this.type = type; }
    public String getConditionExpr() { return conditionExpr; }
    public void setConditionExpr(String conditionExpr) { this.conditionExpr = conditionExpr; }
    public String getApprovalUsers() { return approvalUsers; }
    public void setApprovalUsers(String approvalUsers) { this.approvalUsers = approvalUsers; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
}