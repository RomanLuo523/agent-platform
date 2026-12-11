package cn.aip.aigc.api.controller;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.entity.AigcPrompt;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.aigc.biz.service.AigcPromptService;
import cn.aip.common.core.ApiResponse;
import cn.aip.core.runtime.factory.SpringAiModelFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 提示词管理控制器（提示词库 CRUD + LLM 优化）。
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@RestController
@RequestMapping("/api/v1/aigc/prompts")
@RequiredArgsConstructor
@Slf4j
public class AigcPromptController {

    private static final String OPTIMIZE_SYSTEM = """
            你是资深提示词工程师。请优化用户提供的提示词，要求：
            1. 明确角色定位、任务目标、约束条件与输出格式；
            2. 结构清晰（可使用分节），消除歧义与冗余；
            3. 保留原提示词中的全部业务语义，不添加原意之外的新要求；
            4. 只输出优化后的提示词文本，不要任何解释。""";

    private final AigcPromptService aigcPromptService;
    private final AigcModelService aigcModelService;
    private final SpringAiModelFactory springAiModelFactory;

    @GetMapping
    public ApiResponse<List<AigcPrompt>> list() {
        return ApiResponse.success(aigcPromptService.lambdaQuery()
                .orderByDesc(AigcPrompt::getCreateTime)
                .list());
    }

    @GetMapping("/{id}")
    public ApiResponse<AigcPrompt> detail(@PathVariable("id") String id) {
        return ApiResponse.success(aigcPromptService.getById(id));
    }

    @PostMapping
    public ApiResponse<Boolean> create(@RequestBody AigcPrompt prompt) {
        validate(prompt);
        return ApiResponse.success(aigcPromptService.save(prompt));
    }

    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id, @RequestBody AigcPrompt prompt) {
        validate(prompt);
        prompt.setId(id);
        return ApiResponse.success(aigcPromptService.updateById(prompt));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> remove(@PathVariable("id") String id) {
        return ApiResponse.success(aigcPromptService.removeById(id));
    }

    /**
     * LLM 提示词优化：按调用方传入的模型优化（编排页传当前 Agent 模型），
     * 未传时取平台首个 TEXT2TEXT 模型兜底。
     */
    @PostMapping("/optimize")
    public ApiResponse<Map<String, String>> optimize(@RequestBody Map<String, String> body) {
        String prompt = body.getOrDefault("prompt", "");
        if (prompt.isBlank()) {
            return ApiResponse.failure("PARAM_INVALID", "提示词内容不能为空");
        }
        AigcModel model = loadModel(body.get("modelId"));
        ChatModel chatModel = springAiModelFactory.getChatModel(model, "PROMPT_OPTIMIZE");
        String optimized = chatModel.call(new Prompt(OPTIMIZE_SYSTEM + "\n\n原始提示词：\n" + prompt))
                .getResult().getOutput().getText();
        log.info("提示词优化完成，modelId={}, promptLen={}, optimizedLen={}",
                model.getId(), prompt.length(), optimized == null ? 0 : optimized.length());
        return ApiResponse.success(Map.of(
                "optimized", optimized == null ? "" : optimized.trim(),
                "modelName", model.getName() == null ? model.getModel() : model.getName()));
    }

    private AigcModel loadModel(String modelId) {
        if (modelId != null && !modelId.isBlank()) {
            AigcModel model = aigcModelService.getById(modelId);
            if (model != null) {
                return model;
            }
        }
        AigcModel fallback = aigcModelService.lambdaQuery()
                .eq(AigcModel::getType, "TEXT2TEXT")
                .orderByDesc(AigcModel::getCreateTime)
                .last("LIMIT 1")
                .one();
        if (fallback == null) {
            throw new IllegalStateException("平台未配置可用聊天模型，无法优化提示词");
        }
        return fallback;
    }

    private void validate(AigcPrompt prompt) {
        if (prompt.getName() == null || prompt.getName().isBlank()) {
            throw new cn.aip.common.exception.BizException("PARAM_INVALID", "提示词名称必填");
        }
        if (prompt.getContent() == null || prompt.getContent().isBlank()) {
            throw new cn.aip.common.exception.BizException("PARAM_INVALID", "提示词内容必填");
        }
    }
}
