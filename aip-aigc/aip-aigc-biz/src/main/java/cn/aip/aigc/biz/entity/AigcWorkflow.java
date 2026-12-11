package cn.aip.aigc.biz.entity;

import cn.aip.common.persistence.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 工作流定义实体。
 *
 * @author agent-platform Team
 * @since 2026/11/27
 */
@Data
@TableName("aigc_workflow")
@EqualsAndHashCode(callSuper = true)
public class AigcWorkflow extends BaseDO {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 流程名。 */
    private String name;

    /** 描述。 */
    private String description;

    /** WorkflowDefinition 序列化（nodes+edges，草稿）。 */
    private String definitionJson;

    /** 发布快照（Agent 工具执行此列）。 */
    private String publishedDefinitionJson;

    /** 状态：DRAFT/PUBLISHED/DISABLED。 */
    private String status;

    /** 版本号（发布时 +1）。 */
    private Integer version;

    /** 最近一次发布的版本描述。 */
    private String versionNote;

    /** 画布类型：0=工作流 1=对话流。 */
    private Integer flowMode;
}
