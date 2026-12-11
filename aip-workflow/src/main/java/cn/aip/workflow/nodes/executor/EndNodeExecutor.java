package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.runtime.TemplateRenderer;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 结束节点执行器 — 汇总工作流的最终输出。两种形态与 Coze 对齐：
 *
 * <ul>
 *   <li>返回变量（terminatePlan=returnVariables，画布上无 content 入参）：
 *       声明的每个输出变量按变量名输出，其值已由入参求值阶段按「引用变量 / 固定值」算好；</li>
 *   <li>返回文本（画布上有 content 入参）：回答内容是模板，渲染后作为 {@code output}；
 *       模板里的 {@code {{变量名}}} 引用本节点已求值的输出变量（如引用的上游字段）。</li>
 * </ul>
 * 平台旧画布（仅 content 入参 + output 输出）走「返回文本」分支，行为不变。
 */
@org.springframework.stereotype.Component
public class EndNodeExecutor implements NodeExecutor {

    private static final String CONTENT_PARAM = "content";
    private static final String OUTPUT_KEY = "output";

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        Map<String, Object> outputs = new LinkedHashMap<>();
        boolean hasContent = false;
        for (ParamDef param : node.getInputParams()) {
            if (CONTENT_PARAM.equals(param.getName())) {
                hasContent = true;
                continue;
            }
            outputs.put(param.getName(), inputs.get(param.getName()));
        }
        if (hasContent) {
            // 模板变量：全局上下文 + 本节点已求值的输出变量（后者优先）
            Map<String, Object> vars = new LinkedHashMap<>(ctx.getTemplateContext());
            inputs.forEach((key, value) -> {
                if (!CONTENT_PARAM.equals(key)) {
                    vars.put(key, value);
                }
            });
            Object content = inputs.get(CONTENT_PARAM);
            String rendered = TemplateRenderer.render(
                    content == null ? null : String.valueOf(content), vars);
            outputs.put(OUTPUT_KEY, rendered == null ? "" : rendered);
        } else if (outputs.isEmpty()) {
            outputs.put(OUTPUT_KEY, "");
        }
        return outputs;
    }

    @Override
    public NodeType type() {
        return NodeType.END;
    }
}
