package cn.aip.agent.plan;

import cn.aip.agent.AgentDefinition;
import cn.aip.agent.ReactAgentService;
import cn.aip.agent.tool.SandboxTool;
import cn.aip.sandbox.SandboxManager;
import cn.aip.sandbox.impl.docker.DockerSandboxClient;
import cn.aip.sandbox.impl.docker.DockerSandboxClientOptions;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * Plan Agent 服务 — 基于 Spring AI Alibaba Graph Runtime。
 *
 * <h3>执行流程</h3>
 * <pre>
 * 1. Plan Phase:  LLM 分析任务，生成结构化执行计划（JSON 步骤列表）
 * 2. Execute Phase: 按计划逐步执行，每步调用 ReactAgent 完成子任务
 * 3. Verify Phase: 每步完成后校验结果，失败则重规划
 * </pre>
 *
 * <h3>参考</h3>
 * Lynxe (JManus) — Spring AI Alibaba 生态的 Plan-Act Agent 实现。
 */
public class PlanAgentService {

    private static final Logger log = LoggerFactory.getLogger(PlanAgentService.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private final ReactAgentService reactAgentService;
    private final DockerSandboxClient sandboxClient;
    private final SandboxManager sandboxManager;

    public PlanAgentService(ReactAgentService reactAgentService,
                            DockerSandboxClient sandboxClient,
                            SandboxManager sandboxManager) {
        this.reactAgentService = reactAgentService;
        this.sandboxClient = sandboxClient;
        this.sandboxManager = sandboxManager;
    }

    /**
     * 执行 Plan-Act 模式。
     *
     * @param definition Agent 定义（用于执行子步骤）
     * @param userTask 用户任务描述
     * @param sandboxOptions 沙箱配置
     * @return 最终结果
     */
    public String execute(AgentDefinition definition, String userTask,
                          DockerSandboxClientOptions sandboxOptions) throws Exception {

        // Phase 1: Plan — LLM 生成执行计划
        log.info("[plan] Phase 1: generating plan for task: {}", userTask.substring(0, Math.min(100, userTask.length())));
        String planJson = reactAgentService.execute(definition,
                "请为以下任务生成执行计划，输出 JSON 数组。每个步骤包含 step(序号)、action(做什么)、expected(预期结果)。\n\n任务：" + userTask,
                "plan-" + System.currentTimeMillis(), null);

        List<Map<String, Object>> steps;
        try {
            // 从 LLM 返回值中提取 JSON
            String json = extractJson(planJson);
            steps = objectMapper.readValue(json,
                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
            log.info("[plan] Generated {} steps", steps.size());
        } catch (Exception e) {
            log.warn("[plan] Failed to parse plan, falling back to single-step", e);
            steps = List.of(Map.of("step", 1, "action", userTask, "expected", "完成"));
        }

        // Phase 2 & 3: Execute + Verify
        StringBuilder finalResult = new StringBuilder();
        for (Map<String, Object> step : steps) {
            int num = step.get("step") instanceof Number n ? n.intValue() : 0;
            String action = String.valueOf(step.getOrDefault("action", ""));
            String expected = String.valueOf(step.getOrDefault("expected", ""));

            log.info("[plan] Phase 2: executing step {}: {}", num, action);
            String result = reactAgentService.execute(definition, action,
                    "plan-step-" + num, sandboxOptions);

            log.info("[plan] Phase 3: verifying step {}", num);
            String verifyPrompt = String.format(
                    "请验证以下执行结果是否符合预期。预期: %s\n实际结果: %s\n如果符合回复 OK，不符合回复 FAIL 并说明原因。",
                    expected, result);
            String verification = reactAgentService.execute(definition, verifyPrompt,
                    "verify-" + num, null);

            if (verification.contains("FAIL")) {
                log.warn("[plan] Step {} failed verification: {}", num, verification);
                // 重规划：让 LLM 生成新的替代步骤
                String replan = reactAgentService.execute(definition,
                        "步骤 " + num + " (" + action + ") 验证失败: " + verification
                                + "。请生成一个替代步骤来完成原任务。只输出替代步骤的描述。",
                        "replan-" + num, null);
                result = reactAgentService.execute(definition, replan,
                        "plan-step-" + num + "-retry", sandboxOptions);
            }

            finalResult.append("Step ").append(num).append(" (").append(action).append("):\n")
                    .append(result).append("\n\n");
        }

        return finalResult.toString();
    }

    /** 从 LLM 返回的文本中提取 JSON 数组。 */
    private String extractJson(String text) {
        int start = text.indexOf('[');
        int end = text.lastIndexOf(']');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text;
    }
}