package cn.aip.core.runtime.memory;

import cn.aip.aigc.biz.entity.AigcVariable;
import cn.aip.aigc.biz.service.AigcVariableService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Agent 变量持久化工具（对齐 Coze 变量：用户维度 KV，跨会话记住偏好）。
 *
 * <p>读：prompt 注入当前值（AgentChatRuntimeServiceImpl 组装）；
 * 写：set_variable 工具由 LLM 在对话中调用。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@Component
@RequiredArgsConstructor
public class AgentVariableToolsProvider {

    private final AigcVariableService aigcVariableService;

    /** 读：某用户在某 Agent 下的全部变量值（供 prompt 注入）。 */
    public Map<String, String> loadValues(String userId, String agentId) {
        Map<String, String> values = new LinkedHashMap<>();
        if (userId == null || userId.isBlank() || agentId == null || agentId.isBlank()) {
            return values;
        }
        for (AigcVariable variable : aigcVariableService.lambdaQuery()
                .eq(AigcVariable::getUserId, userId)
                .eq(AigcVariable::getAgentId, agentId)
                .list()) {
            values.put(variable.getVariableKey(), variable.getVariableValue() == null ? "" : variable.getVariableValue());
        }
        return values;
    }

    /** 写：更新或创建变量（upsert）。 */
    public void setVariable(String userId, String agentId, String key, String value) {
        AigcVariable existing = aigcVariableService.lambdaQuery()
                .eq(AigcVariable::getUserId, userId)
                .eq(AigcVariable::getAgentId, agentId)
                .eq(AigcVariable::getVariableKey, key)
                .one();
        AigcVariable variable = existing == null ? new AigcVariable() : existing;
        variable.setUserId(userId);
        variable.setAgentId(agentId);
        variable.setVariableKey(key);
        variable.setVariableValue(value == null ? "" : value);
        aigcVariableService.saveOrUpdate(variable);
    }

    /** 函数调用工具（Spring AI @Tool 注解式，LLM 写回用）。 */
    public static class SetVariableTool {

        private final AgentVariableToolsProvider provider;
        private final String userId;
        private final String agentId;

        public SetVariableTool(AgentVariableToolsProvider provider, String userId, String agentId) {
            this.provider = provider;
            this.userId = userId;
            this.agentId = agentId;
        }

        @Tool(description = "记住用户信息或偏好（如：喜欢的颜色=深色模式；姓名=小明）")
        public String setVariable(
                @ToolParam(description = "变量名，如 favorite_color / user_name") String key,
                @ToolParam(description = "要记住的值") String value) {
            provider.setVariable(userId, agentId, key.trim(), value == null ? "" : value.trim());
            return "已记住：" + key.trim() + "=" + value;
        }
    }
}
