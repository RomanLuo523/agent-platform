package cn.aip.core.runtime.skill;

import cn.aip.aigc.biz.entity.AigcSkill;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

/**
 * Agent Skill 注册中心。
 *
 * <p>按 Agent 绑定的 Skill 列表匹配提供器，产出可直接交给模型调用的 {@link ToolCallback}。</p>
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AgentToolRegistry {

    private final List<AgentToolProvider> providers;

    /**
     * 按 Skill 配置构建可用工具列表。
     */
    public List<ToolCallback> buildTools(List<AigcSkill> skills, AgentToolContext baseContext) {
        List<ToolCallback> tools = new ArrayList<>();
        if (skills == null || skills.isEmpty()) {
            return tools;
        }
        for (AigcSkill skill : skills) {
            providers.stream()
                    .filter(provider -> provider.supports(skill))
                    .findFirst()
                    .map(provider -> provider.buildDefinition(new AgentToolContext(
                            baseContext.agent(),
                            baseContext.conversationId(),
                            baseContext.userId(),
                            skill,
                            baseContext.knowledges()
                    )))
                    .ifPresentOrElse(
                            definition -> tools.add(definition.callback()),
                            () -> log.warn("未找到 Skill 提供器，skillName={}", skill.getName())
                    );
        }
        log.info("构建 Skill 工具完成，skillSize={}, toolSize={}", skills.size(), tools.size());
        return tools;
    }
}
