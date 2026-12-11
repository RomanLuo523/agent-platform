package cn.aip.auth.tenant;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 租户实体（多租户 M2）。 */
@Data
@TableName("aigc_tenant")
@EqualsAndHashCode(callSuper = true)
public class AigcTenant extends BaseDO {

    /** 租户标识（登录名 @ 后段）。 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 租户名称。 */
    private String name;

    /** 1 启用 0 停用。 */
    private Integer status;

    /** 备注。 */
    private String remark;
}
