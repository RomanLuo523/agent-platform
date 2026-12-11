package cn.aip.aigc.biz.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 对话窗口实体。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Data
@TableName("aigc_conversation")
@EqualsAndHashCode(callSuper = true)
public class AigcConversation extends BaseDO {

    /** 会话主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 关联 Agent ID。 */
    private String agentId;

    /** 分享窗口ID。 */
    private String shareId;

    /** 会话标题。 */
    private String title;

    /** 会话滚动摘要（L0，轻量模型异步生成）。 */
    private String summary;

    /** 会话概览（L1，含意图/要点/未完成任务）。 */
    private String summaryOverview;

    /** 摘要版本号（幂等）。 */
    private Integer summaryVersion;

    /** 已摘要的消息序号（按会话消息计数）。 */
    private Long summarizedPosition;
}
