package cn.aip.aigc.biz.entity;

import cn.aip.common.core.crypto.AesSecretTypeHandler;
import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * Agent 发布渠道配置实体（批次④）。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Data
@TableName(value = "aigc_agent_channel", autoResultMap = true)
@EqualsAndHashCode(callSuper = true)
public class AigcAgentChannel extends BaseDO {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 关联 Agent ID。 */
    private String agentId;

    /** 渠道类型：FEISHU/WECOM/WECHAT_MP/WECHAT_MINI/WECHAT_KF。 */
    private String channelType;

    /** 是否启用：1/0。 */
    private Integer enabled;

    /** 渠道凭证配置 JSON（appId/secret 等，AES 加密存储）。 */
    @TableField(typeHandler = AesSecretTypeHandler.class)
    private String configJson;

    /** 绑定状态：PENDING/BOUND/ERROR。 */
    private String bindStatus;

    /** 绑定失败原因。 */
    private String bindError;
}
