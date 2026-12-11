package cn.aip.aigc.biz.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Agent 长期记忆实体（参照 OpenViking 记忆类型精简为四类）。
 *
 * <p>正文存 MySQL（审计与降级检索）；语义召回可选向量化到向量库。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Data
@TableName("aigc_memory")
@EqualsAndHashCode(callSuper = true)
public class AigcMemory extends BaseDO {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 所属用户（多租户隔离维度）。 */
    private String userId;

    /** 来源 Agent。 */
    private String agentId;

    /** 来源会话。 */
    private String conversationId;

    /** 记忆类型：profile/preferences/entities/events。 */
    private String memoryType;

    /** 记忆正文。 */
    private String content;

    /** 记忆摘要（L0，用于快速过滤）。 */
    private String abstractText;
}
