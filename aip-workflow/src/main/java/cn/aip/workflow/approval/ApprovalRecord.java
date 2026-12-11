package cn.aip.workflow.approval;

import cn.aip.workflow.task.WorkflowTask;
import java.util.Date;
import java.util.List;

/**
 * 审批记录 — 参考 RuoYi-Vue-Pro BpmCommentEntity / BpmTaskApproval。
 */
public class ApprovalRecord {

    private String id;
    private String taskId;
    private String userId;
    private String userName;
    private ApprovalAction action;    // PASS / REJECT / BACK / DELEGATE / ADD_SIGN
    private String comment;
    private String delegateToUser;     // 委托目标（action=DELEGATE 时）
    private Date createTime;

    public enum ApprovalAction { PASS, REJECT, BACK, DELEGATE, ADD_SIGN }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getUserName() { return userName; }
    public void setUserName(String userName) { this.userName = userName; }
    public ApprovalAction getAction() { return action; }
    public void setAction(ApprovalAction action) { this.action = action; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public String getDelegateToUser() { return delegateToUser; }
    public void setDelegateToUser(String delegateToUser) { this.delegateToUser = delegateToUser; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
}