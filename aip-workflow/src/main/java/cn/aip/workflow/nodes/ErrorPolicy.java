package cn.aip.workflow.nodes;

import java.util.Map;

/**
 * 异常策略 — 超时、重试、备用模型与失败处理。
 */
public class ErrorPolicy {

    private int overallTimeoutSec = 60;
    private int firstTokenTimeoutSec;   // 流式首包超时，0 表示不限制
    private int retryCount;
    private String backupModelId;       // 重试仍失败时切换的备用模型
    private FailureMode failureMode = FailureMode.ABORT;
    private Map<String, Object> presetOutput; // failureMode=RETURN_PRESET 时返回

    public enum FailureMode {
        /** 中断整个流程 */
        ABORT,
        /** 返回预设输出，流程继续 */
        RETURN_PRESET,
        /** 走异常分支 */
        EXCEPTION_BRANCH
    }

    public static ErrorPolicy defaults() {
        return new ErrorPolicy();
    }

    public int getOverallTimeoutSec() { return overallTimeoutSec; }
    public ErrorPolicy setOverallTimeoutSec(int overallTimeoutSec) { this.overallTimeoutSec = overallTimeoutSec; return this; }
    public int getFirstTokenTimeoutSec() { return firstTokenTimeoutSec; }
    public ErrorPolicy setFirstTokenTimeoutSec(int firstTokenTimeoutSec) { this.firstTokenTimeoutSec = firstTokenTimeoutSec; return this; }
    public int getRetryCount() { return retryCount; }
    public ErrorPolicy setRetryCount(int retryCount) { this.retryCount = retryCount; return this; }
    public String getBackupModelId() { return backupModelId; }
    public ErrorPolicy setBackupModelId(String backupModelId) { this.backupModelId = backupModelId; return this; }
    public FailureMode getFailureMode() { return failureMode; }
    public ErrorPolicy setFailureMode(FailureMode failureMode) { this.failureMode = failureMode; return this; }
    public Map<String, Object> getPresetOutput() { return presetOutput; }
    public ErrorPolicy setPresetOutput(Map<String, Object> presetOutput) { this.presetOutput = presetOutput; return this; }
}