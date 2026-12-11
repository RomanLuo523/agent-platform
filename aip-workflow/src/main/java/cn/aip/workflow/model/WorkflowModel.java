package cn.aip.workflow.model;

import java.util.Date;

/**
 * 流程模型 — 参考 RuoYi-Vue-Pro BpmModelEntity。
 *
 * <p>工作流模型定义。
 */
public class WorkflowModel {

    private String id;
    private String name;
    private String key;
    private String category;         // 分类：AGENT（Agent流程）/ CONVERSATION（对话流）/ APPROVAL（审批流）
    private String description;
    private String bpmnXml;          // BPMN 2.0 XML
    private String simpleJson;       // 简单模式 JSON（仿钉钉审批）
    private int version;
    private WorkflowStatus status;
    private Date createTime;
    private Date updateTime;

    public enum WorkflowStatus { DRAFT, PUBLISHED, DISABLED }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getBpmnXml() { return bpmnXml; }
    public void setBpmnXml(String bpmnXml) { this.bpmnXml = bpmnXml; }
    public String getSimpleJson() { return simpleJson; }
    public void setSimpleJson(String simpleJson) { this.simpleJson = simpleJson; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public WorkflowStatus getStatus() { return status; }
    public void setStatus(WorkflowStatus status) { this.status = status; }
    public Date getCreateTime() { return createTime; }
    public void setCreateTime(Date createTime) { this.createTime = createTime; }
    public Date getUpdateTime() { return updateTime; }
    public void setUpdateTime(Date updateTime) { this.updateTime = updateTime; }
}