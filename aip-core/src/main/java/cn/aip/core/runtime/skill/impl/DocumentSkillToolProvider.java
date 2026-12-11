package cn.aip.core.runtime.skill.impl;

import cn.aip.aigc.biz.entity.AigcSkill;
import cn.aip.aigc.biz.service.SkillPackageService;
import cn.aip.core.runtime.skill.AgentToolContext;
import cn.aip.core.runtime.skill.AgentToolDefinition;
import cn.aip.core.runtime.skill.AgentToolProvider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 标准技能包工具提供器。
 *
 * <p>技能包以 SKILL.md 为入口，运行时把每个启用的技能暴露为一个工具：
 * 模型调用工具后返回该技能的指令文档（可携带 path 读取包内 references 等附加文档），
 * 由模型按照文档指令继续执行。</p>
 *
 * @author agent-platform Team
 * @since 2026/9/26
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DocumentSkillToolProvider implements AgentToolProvider {

    private static final Pattern INVALID_TOOL_NAME = Pattern.compile("[^a-zA-Z0-9_-]+");
    private static final int MAX_TOOL_NAME_LENGTH = 64;
    private static final int MAX_DESCRIPTION_LENGTH = 1024;

    private final SkillPackageService skillPackageService;
    private final ObjectMapper objectMapper;

    @Override
    public boolean supports(AigcSkill skill) {
        return true;
    }

    @Override
    public AgentToolDefinition buildDefinition(AgentToolContext context) {
        AigcSkill skill = context.skill();
        String toolName = resolveToolName(skill);
        ToolDefinition definition = ToolDefinition.builder()
                .name(toolName)
                .description(resolveDescription(skill))
                .inputSchema(buildParametersSchema())
                .build();
        return new AgentToolDefinition(new SkillToolCallback(definition, this, skill));
    }

    /**
     * 读取技能文档，供工具回调使用。
     */
    String execute(AigcSkill skill, String toolInput) {
        String path = extractPath(toolInput);
        log.info("执行技能文档工具，toolName={}, skillName={}, path={}", resolveToolName(skill), skill.getName(), path);
        try {
            return skillPackageService.readSkillDocument(skill, path);
        } catch (Exception exception) {
            log.warn("技能文档读取失败，skillName={}, path={}", skill.getName(), path, exception);
            return "技能文档读取失败：" + exception.getMessage();
        }
    }

    private String extractPath(String toolInput) {
        if (!StringUtils.hasText(toolInput)) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(toolInput.trim());
            String path = node.path("path").asText(null);
            return StringUtils.hasText(path) ? path : null;
        } catch (Exception exception) {
            log.warn("解析技能工具入参失败，arguments={}", toolInput);
            return null;
        }
    }

    private String resolveToolName(AigcSkill skill) {
        String name = StringUtils.hasText(skill.getName()) ? skill.getName() : skill.getId();
        String sanitized = INVALID_TOOL_NAME.matcher(name == null ? "" : name.toLowerCase()).replaceAll("-");
        while (sanitized.startsWith("-")) {
            sanitized = sanitized.substring(1);
        }
        while (sanitized.endsWith("-")) {
            sanitized = sanitized.substring(0, sanitized.length() - 1);
        }
        if (!StringUtils.hasText(sanitized)) {
            sanitized = "skill-" + (skill.getId() == null ? "unknown" : skill.getId());
        }
        return sanitized.length() > MAX_TOOL_NAME_LENGTH
                ? sanitized.substring(0, MAX_TOOL_NAME_LENGTH)
                : sanitized;
    }

    private String resolveDescription(AigcSkill skill) {
        String title = StringUtils.hasText(skill.getTitle()) ? skill.getTitle() : skill.getName();
        String description = StringUtils.hasText(skill.getDescription()) ? skill.getDescription() : "";
        String text = "技能文档：" + title + (description.isBlank() ? "" : " —— " + description)
                + "。调用后将返回该技能的标准指令文档，请按文档内容执行。";
        return text.length() > MAX_DESCRIPTION_LENGTH
                ? text.substring(0, MAX_DESCRIPTION_LENGTH - 3) + "..."
                : text;
    }

    private String buildParametersSchema() {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("description", "技能文档读取参数");
        Map<String, Object> pathProp = new LinkedHashMap<>();
        pathProp.put("type", "string");
        pathProp.put("description",
                "可选：技能包内相对路径（如 references/api.md）。留空返回 SKILL.md 主文档，传目录路径返回文件清单");
        schema.put("properties", Map.of("path", pathProp));
        schema.put("required", List.of());
        schema.put("additionalProperties", Boolean.TRUE);
        try {
            return objectMapper.writeValueAsString(schema);
        } catch (Exception exception) {
            return "{\"type\":\"object\",\"properties\":{}}";
        }
    }

    /**
     * 技能工具回调：把模型传入的 JSON 参数转成技能文档读取动作。
     */
    private record SkillToolCallback(
            ToolDefinition definition,
            DocumentSkillToolProvider provider,
            AigcSkill skill
    ) implements ToolCallback {

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public String call(String toolInput) {
            return provider.execute(skill, toolInput);
        }
    }
}
