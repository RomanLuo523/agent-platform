package cn.aip.auth.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色菜单关联实体。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Data
@TableName("aigc_role_menu")
@EqualsAndHashCode(callSuper = true)
public class AigcRoleMenu extends BaseDO {

    /** 角色 ID。 shortcut: 复合主键(role_id, menu_id)无单一 @TableId，此处仅为消除 MP 启动告警，勿调用 xxById */
    @TableId(value = "role_id", type = IdType.INPUT)
    private String roleId;
    /** 菜单 ID。 */
    private String menuId;
}
