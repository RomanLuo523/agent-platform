package cn.aip.core.runtime.skill;

import cn.aip.aigc.biz.entity.AigcSkill;

/**
 * Agent Skill 工具提供器。
 *
 * @author agent-platform Team
 * @since 2026/3/25
 */
public interface AgentToolProvider {

    /**
     * 判断当前提供器是否支持指定 Skill。
     */
    boolean supports(AigcSkill skill);

    /**
     * 构建运行时工具定义。
     */
    AgentToolDefinition buildDefinition(AgentToolContext context);
}
