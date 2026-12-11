package cn.aip.workflow.runtime;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 模板渲染器 — {@code {{变量名}}} / {@code {{变量名.子变量名}}} / {@code {{变量名[索引]}}}。
 *
 * <p>未解析的占位符保留原文，便于排查引用错误。
 */
public final class TemplateRenderer {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([^}]+?)\\s*}}");

    private TemplateRenderer() {
    }

    /** 渲染模板；非字符串值转字符串拼接。 */
    public static String render(String template, Map<String, Object> context) {
        if (template == null || template.isBlank()) {
            return template;
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder sb = new StringBuilder();
        int last = 0;
        while (matcher.find()) {
            sb.append(template, last, matcher.start());
            Object value = resolve(matcher.group(1).trim(), context);
            if (value != null) {
                sb.append(stringify(value));
            } else {
                sb.append(matcher.group(0)); // 未解析保留原文
            }
            last = matcher.end();
        }
        sb.append(template.substring(last));
        return sb.toString();
    }

    /** 解析 a / a.b / a[0] / a.b[1] 形式的引用路径；平铺键（如 var.greeting）先整路径直查。 */
    @SuppressWarnings("unchecked")
    public static Object resolve(String path, Map<String, Object> context) {
        if (path == null || path.isBlank()) {
            return null;
        }
        // 平铺键直查（var.x / node.id.out / input.x / sys.x 均为完整键）
        Object direct = context.get(path);
        if (direct != null || context.containsKey(path)) {
            return direct;
        }
        String[] segments = path.split("\\.");
        Object current = context.get(segments[0]);
        for (int i = 1; i < segments.length && current != null; i++) {
            current = resolveSegment(segments[i], current);
        }
        return current;
    }

    private static Object resolveSegment(String segment, Object current) {
        int bracket = segment.indexOf('[');
        if (bracket < 0) {
            if (current instanceof Map<?, ?> map) {
                return map.get(segment);
            }
            return null;
        }
        String key = segment.substring(0, bracket);
        Object value = current instanceof Map<?, ?> map ? map.get(key) : null;
        // 可能有多级 [i][j]
        Matcher matcher = Pattern.compile("\\[(\\d+)]").matcher(segment);
        while (matcher.find() && value != null) {
            int index = Integer.parseInt(matcher.group(1));
            if (value instanceof List<?> list && index < list.size()) {
                value = list.get(index);
            } else {
                return null;
            }
        }
        return value;
    }

    private static String stringify(Object value) {
        if (value instanceof String s) {
            return s;
        }
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (Exception ex) {
            return String.valueOf(value);
        }
    }
}
