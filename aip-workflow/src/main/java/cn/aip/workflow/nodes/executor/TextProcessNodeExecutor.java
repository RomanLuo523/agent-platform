package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;

import java.util.List;
import java.util.Map;

/**
 * 文本处理执行器 — 拼接（数组以逗号连接）/ 分隔（支持多字符分隔符），对齐 Coze。
 */
@org.springframework.stereotype.Component
public class TextProcessNodeExecutor implements NodeExecutor {

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String operation = String.valueOf(inputs.getOrDefault("operation", "join"));
        // content 支持 {{}} 引用（循环变量 item、上游输出等）
        Object rawContent = inputs.get("content");
        Object content = rawContent instanceof String s
                ? cn.aip.workflow.runtime.TemplateRenderer.render(
                    s, ctx == null ? Map.of() : ctx.getTemplateContext())
                : rawContent;
        String separator = String.valueOf(inputs.getOrDefault("separator", ","));

        if ("split".equalsIgnoreCase(operation)) {
            String text = content == null ? "" : String.valueOf(content);
            String[] parts = text.split(java.util.regex.Pattern.quote(separator));
            return Map.of("text", List.of(parts));
        }
        // join
        String text;
        if (content instanceof List<?> list) {
            text = String.join(",", list.stream().map(String::valueOf).toList());
        } else {
            text = content == null ? "" : String.valueOf(content);
        }
        return Map.of("text", text);
    }

    @Override
    public NodeType type() {
        return NodeType.TEXT_PROCESS;
    }
}
