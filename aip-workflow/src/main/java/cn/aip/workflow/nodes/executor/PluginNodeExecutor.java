package cn.aip.workflow.nodes.executor;

import cn.aip.aigc.biz.entity.AigcPlugin;
import cn.aip.aigc.biz.service.AigcPluginService;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 插件节点执行器 — 按插件工具定义发起 HTTP 调用。
 *
 * <p>节点入参：pluginId/toolName 定位插件工具；其余入参为工具参数
 * （已由编译器按「引用/固定值」求值）。GET 把参数拼 query，其余方法参数
 * 组 JSON 请求体；headers 支持工具定义中的固定头。</p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PluginNodeExecutor implements NodeExecutor {

    private static final String PLUGIN_ID_PARAM = "pluginId";
    private static final String TOOL_NAME_PARAM = "toolName";
    private static final String OUTPUT_KEY = "output";

    private final AigcPluginService pluginService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String pluginId = str(inputs.get(PLUGIN_ID_PARAM));
        String toolName = str(inputs.get(TOOL_NAME_PARAM));
        if (pluginId == null || toolName == null) {
            throw new IllegalArgumentException("插件节点缺少 pluginId/toolName 配置");
        }

        AigcPlugin plugin = pluginService.getById(pluginId);
        if (plugin == null) {
            throw new IllegalArgumentException("插件不存在: " + pluginId);
        }
        Map<String, Object> tool = findTool(plugin, toolName);
        if (tool == null) {
            throw new IllegalArgumentException("插件工具不存在: " + pluginId + " / " + toolName);
        }

        String method = str(tool.get("method"));
        String url = str(tool.get("url"));
        HttpMethod httpMethod = HttpMethod.valueOf(method == null ? "GET" : method.toUpperCase());

        // 工具参数求值：入参里除标识外的全部键值
        Map<String, Object> paramValues = new LinkedHashMap<>();
        for (ParamDef param : node.getInputParams()) {
            if (PLUGIN_ID_PARAM.equals(param.getName()) || TOOL_NAME_PARAM.equals(param.getName())) {
                continue;
            }
            paramValues.put(param.getName(), inputs.get(param.getName()));
        }

        RestClient client = RestClient.create();
        var spec = client.method(httpMethod)
                .uri(appendQuery(url, paramValues, httpMethod))
                .headers(headers -> headers(tool, headers))
                .contentType(MediaType.APPLICATION_JSON);
        if (httpMethod != HttpMethod.GET) {
            spec = spec.body(paramValues.isEmpty() ? Map.of() : paramValues);
        }

        String body = spec.retrieve().body(String.class);
        Object output = parseJson(body);
        return Map.of(OUTPUT_KEY, output == null ? Map.of() : output);
    }

    /** GET：参数拼 query；其余方法参数走请求体，不拼 query。 */
    private String appendQuery(String url, Map<String, Object> params, HttpMethod method) {
        if (method != HttpMethod.GET || params.isEmpty()) {
            return url;
        }
        StringBuilder sb = new StringBuilder(url);
        sb.append(url.contains("?") ? '&' : '?');
        boolean first = true;
        for (Map.Entry<String, Object> e : params.entrySet()) {
            if (e.getValue() == null) {
                continue;
            }
            if (!first) {
                sb.append('&');
            }
            sb.append(e.getKey()).append('=').append(e.getValue());
            first = false;
        }
        return sb.toString();
    }

    private void headers(Map<String, Object> tool, org.springframework.http.HttpHeaders headers) {
        if (tool.get("headers") instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> e : map.entrySet()) {
                headers.set(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> findTool(AigcPlugin plugin, String toolName) {
        if (plugin.getToolsJson() == null || plugin.getToolsJson().isBlank()) {
            return null;
        }
        try {
            JsonNode tools = objectMapper.readTree(plugin.getToolsJson());
            if (!tools.isArray()) {
                return null;
            }
            for (JsonNode tool : tools) {
                if (toolName.equals(tool.path("toolName").asText())) {
                    return objectMapper.convertValue(tool, Map.class);
                }
            }
            return null;
        } catch (Exception ex) {
            log.warn("插件工具 JSON 解析失败 pluginId={}", plugin.getId(), ex);
            return null;
        }
    }

    private Object parseJson(String body) {
        if (body == null || body.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readTree(body);
        } catch (Exception ex) {
            return body;
        }
    }

    private String str(Object value) {
        return value == null || String.valueOf(value).isBlank()
                ? null : String.valueOf(value);
    }

    @Override
    public NodeType type() {
        return NodeType.PLUGIN;
    }
}
