package cn.aip.workflow.task;

import java.util.Date;
import java.util.Map;

/**
 * 任务实体 — 参考 RuoYi-Vue-Pro BpmTaskEntity。
 */
public class WorkflowTask {

    private String id;
    private String processInstanceId;
    private String nodeId;
    private String nodeName;
    private String assignee;       // 当前处理人
    private String candidateUsers; // 候选人（逗号分隔）
    private TaskStatus status;
    private String result;         // 任务结果：PASS / REJECT / BACK
    private String comment;        // 审批意见
    private Map<String, Object> variables; // 流程变量
    private Date createTime;
    private Date completeTime;

    public enum TaskStatus { TODO, DOING, DONE, CANCELED }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getProcessInstanceId() { return processInstanceId; }
    public void setProcessInstanceId(String processInstanceId) { this.processInstanceId = processInstanceId; }
    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }
    public String getNodeName() { return nodeName; }
    public void setNodeName(String nodeName) { this.nodeName = nodeName; }
    public String getAssignee() { return assignee; }
    public void setAssignee(String assignee) { this.assignee = assignee; }
    public String getCandidateUsers() { return candidateUsers; }
    public void setCandidateUsers(String candidateUsers) { this.candidateUsers = candidateUsers; }
    public TaskStatus getStatus() { return status; }
    public void setStatus(TaskStatus status) { this.status = status; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public Map<String, Object> getVariables() { return variables; }
    public void setVariables(Map<String, Object> variables) { this.variables = variables; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
    public Date getCompleteTime() { return completeTime; }
    public void setCompleteTime(Date completeTime) { this.completeTime = completeTime; }
}