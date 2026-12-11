package cn.aip.aigc.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import cn.aip.common.persistence.BaseDO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 插件实体 — 一组 HTTP API 工具的集合（对齐 Coze 插件语义）。
 *
 * <p>{@code toolsJson} 存工具列表数组：
 * {@code [{toolName, apiName, desc, method, url, headers, params, outputs}]}，
 * 每个工具可被画布「插件」节点引用执行。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Data
@TableName("aigc_plugin")
@EqualsAndHashCode(callSuper = true)
public class AigcPlugin extends BaseDO {

    /** 主键。 */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 插件名称。 */
    private String name;

    /** 插件描述。 */
    private String description;

    /** 插件图标 URL。 */
    private String iconUrl;

    /** 工具列表 JSON 数组。 */
    private String toolsJson;

    /** 创建人。 */
    private String creator;

    /** 更新人。 */
    private String updater;
}
