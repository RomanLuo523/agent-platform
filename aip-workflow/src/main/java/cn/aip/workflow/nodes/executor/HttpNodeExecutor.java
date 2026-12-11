package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.runtime.TemplateRenderer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * HTTP 执行器 — 方法/URL/Headers/Body/鉴权（Bearer 或自定义 Key-Value），输出 statusCode/body/headers。
 */
@Component
@Slf4j
public class HttpNodeExecutor implements NodeExecutor {

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String method = String.valueOf(inputs.getOrDefault("method", "GET")).toUpperCase();
        String url = TemplateRenderer.render(
                String.valueOf(inputs.getOrDefault("url", "")), ctx.getTemplateContext());
        int timeoutSec = inputs.get("timeoutSec") instanceof Number n ? n.intValue() : 120;

        RestClient.Builder builder = RestClient.builder();
        Map<String, Object> headers = inputs.get("headers") instanceof Map<?, ?> h
                ? (Map<String, Object>) h : Map.of();
        headers.forEach((k, v) -> builder.defaultHeader(String.valueOf(k), String.valueOf(v)));

        // 鉴权（authType: NONE/BEARER/CUSTOM，authConfig 平铺）
        String authType = String.valueOf(inputs.getOrDefault("authType", "NONE"));
        if ("BEARER".equals(authType)) {
            builder.defaultHeader("Authorization", "Bearer " + inputs.getOrDefault("authToken", ""));
        } else if ("CUSTOM".equals(authType)) {
            String key = String.valueOf(inputs.getOrDefault("authKey", ""));
            String value = String.valueOf(inputs.getOrDefault("authValue", ""));
            if ("QUERY".equals(inputs.getOrDefault("authIn", "HEADER"))) {
                url += (url.contains("?") ? "&" : "?") + key + "=" + value;
            } else {
                builder.defaultHeader(key, value);
            }
        }

        RestClient client = builder.build();
        HttpMethod httpMethod = HttpMethod.valueOf(method);
        Object body = inputs.get("body");
        String bodyType = String.valueOf(inputs.getOrDefault("bodyType", "NONE"));

        org.springframework.http.ResponseEntity<String> response = client
                .method(httpMethod)
                .uri(url)
                .headers(h -> {
                    if (!"NONE".equals(bodyType)) {
                        h.setContentType(switch (bodyType) {
                            case "JSON" -> MediaType.APPLICATION_JSON;
                            case "FORM_DATA" -> MediaType.MULTIPART_FORM_DATA;
                            case "FORM_URLENCODED" -> MediaType.APPLICATION_FORM_URLENCODED;
                            default -> MediaType.TEXT_PLAIN;
                        });
                    }
                })
                .body(body == null || "NONE".equals(bodyType) ? null : body)
                .retrieve()
                .onStatus(status -> true, (req, res) -> {
                    // 非 2xx 也算执行成功（statusCode 交由下游分支），不抛异常
                })
                .toEntity(String.class);

        Map<String, Object> outputs = new HashMap<>();
        outputs.put("statusCode", response.getStatusCode().value());
        outputs.put("body", response.getBody() == null ? "" : response.getBody());
        Map<String, String> respHeaders = new HashMap<>();
        response.getHeaders().forEach((k, v) -> respHeaders.put(k, String.join(",", v)));
        outputs.put("headers", respHeaders);
        return outputs;
    }

    @Override
    public NodeType type() {
        return NodeType.HTTP;
    }
}
