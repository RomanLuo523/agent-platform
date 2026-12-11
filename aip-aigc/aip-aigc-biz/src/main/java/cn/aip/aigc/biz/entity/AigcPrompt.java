package cn.aip.aigc.biz.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 提示词模板实体（提示词库，供各提示词输入点选择复用）。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Data
@TableName("aigc_prompt")
@EqualsAndHashCode(callSuper = true)
public class AigcPrompt extends BaseDO {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 提示词名称。 */
    private String name;

    /** 说明（用途/适用场景）。 */
    private String description;

    /** 提示词内容。 */
    private String content;
}
