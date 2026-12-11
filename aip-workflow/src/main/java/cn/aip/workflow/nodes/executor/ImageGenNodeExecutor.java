package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.common.ai.model.ImageGenerationRequest;
import cn.aip.common.ai.model.ImageGenerationResult;
import cn.aip.common.ai.service.ImageAiService;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 图像生成节点 — 按提示词生成图片（对齐 Coze ImageGenerate，复用平台图像服务）。
 *
 * <p>入参：modelId（图像模型，可选 — 缺省取库中第一个 TEXT2IMAGE 模型）、prompt、
 * size（如 1024x1024）、n（张数）。输出：{@code {url, b64}}（多张取第一张）。</p>
 */
@Component
@RequiredArgsConstructor
public class ImageGenNodeExecutor implements NodeExecutor {

    private final ImageAiService imageAiService;
    private final AigcModelService modelService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String prompt = str(inputs.get("prompt"));
        if (prompt == null) {
            throw new IllegalArgumentException("图像生成节点缺少 prompt 配置");
        }
        String modelId = str(inputs.get("modelId"));
        if (modelId == null) {
            // 缺省取库中第一个图像模型（平台兜底）
            AigcModel model = modelService.lambdaQuery()
                    .eq(AigcModel::getType, "TEXT2IMAGE")
                    .last("LIMIT 1").one();
            if (model == null) {
                throw new IllegalArgumentException("未配置图像模型（TEXT2IMAGE）");
            }
            modelId = model.getId();
        }
        ImageGenerationRequest request = new ImageGenerationRequest(
                modelId, prompt,
                str(inputs.get("size")),
                str(inputs.get("quality")),
                inputs.get("n") instanceof Number n ? n.intValue() : null);
        ImageGenerationResult result = imageAiService.generateImage(modelId, request);
        Map<String, Object> output = new HashMap<>();
        output.put("url", result.url());
        output.put("b64Json", result.base64Data());
        return Map.of("output", output);
    }

    private static String str(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    @Override
    public NodeType type() {
        return NodeType.IMAGE_GEN;
    }
}
