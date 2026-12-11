package cn.aip.auth.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户角色关联实体。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Data
@TableName("aigc_user_role")
@EqualsAndHashCode(callSuper = true)
public class AigcUserRole extends BaseDO {

    /** 用户 ID。 shortcut: 复合主键(user_id, role_id)无单一 @TableId，此处仅为消除 MP 启动告警，勿调用 xxById */
    @TableId(value = "user_id", type = IdType.INPUT)
    private String userId;
    /** 角色 ID。 */
    private String roleId;
}
