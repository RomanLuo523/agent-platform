package cn.aip.aigc.biz.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工作流运行记录实体。
 *
 * @author agent-platform Team
 * @since 2026/11/27
 */
@Data
@TableName("aigc_workflow_run")
@EqualsAndHashCode(callSuper = true)
public class AigcWorkflowRun extends BaseDO {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 工作流 ID。 */
    private String workflowId;

    /** 触发来源：TEST/AGENT（预留 ASYNC_TASK/BATCH）。 */
    private String triggerType;

    /** 入参 JSON。 */
    private String inputsJson;

    /** 状态：RUNNING/SUCCESS/FAILED（预留 QUEUED/CANCELED）。 */
    private String status;

    /** 最终输出 JSON。 */
    private String outputsJson;

    /** 逐节点轨迹数组 JSON。 */
    private String nodeTracesJson;

    /** 总耗时（毫秒）。 */
    private Long duration;

    /** 总 Token。 */
    private Integer totalTokens;

    /** 错误信息。 */
    private String errorMessage;
}
