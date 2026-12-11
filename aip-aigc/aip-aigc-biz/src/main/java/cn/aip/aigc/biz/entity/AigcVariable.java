package cn.aip.aigc.biz.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Agent 变量实体（用户维度持久 KV，对话中可读写）。
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@Data
@TableName("aigc_variable")
@EqualsAndHashCode(callSuper = true)
public class AigcVariable extends BaseDO {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 所属用户。 */
    private String userId;

    /** Agent ID。 */
    private String agentId;

    /** 变量名。 */
    private String variableKey;

    /** 当前值。 */
    private String variableValue;
}
