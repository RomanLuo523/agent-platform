package cn.aip.auth.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户实体。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Data
@TableName(value = "aigc_user", autoResultMap = true)
@EqualsAndHashCode(callSuper = true)
public class AigcUser extends BaseDO {

    /** 用户主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;
    /** 用户名。 */
    private String username;
    /** 登录密码（BCrypt 哈希，不再叠加 AES——哈希不可逆，无需可逆加密）。 */
    private String password;
    /** RSA 加密密码（仅请求体使用，非数据库列；登录页同一公钥 OAEP-SHA256）。 */
    @TableField(exist = false)
    private String encryptedPassword;
    /** 真实姓名。 */
    private String realName;
    /** 性别。 */
    private String sex;
    /** 手机号。 */
    private String phone;
    /** 邮箱。 */
    private String email;
    /** 头像。 */
    private String avatar;
    /** 状态。 */
    private Integer status;
    /** 部门 ID。 */
    private String deptId;

    /** 租户标识（多租户）。 */
    private String tenantId;
}
