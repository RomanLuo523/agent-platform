package cn.aip.aigc.api.controller;

import cn.aip.aigc.biz.entity.AigcPlugin;
import cn.aip.aigc.biz.service.AigcPluginService;
import cn.aip.common.core.ApiResponse;
import cn.aip.common.exception.BizException;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 插件管理 — 一组 HTTP API 工具的集合（对齐 Coze 插件语义）。
 *
 * <p>支持手工创建工具与 OpenAPI(Swagger) JSON 导入；插件工具供画布
 * 「插件」节点执行，以及后续 LLM 节点 function-call 挂载。</p>
 */
@RestController
@RequestMapping("/api/v1/plugin")
@RequiredArgsConstructor
@Slf4j
public class PluginController {

    private final AigcPluginService pluginService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @GetMapping
    public ApiResponse<List<AigcPlugin>> list() {
        return ApiResponse.success(pluginService.lambdaQuery()
                .orderByDesc(AigcPlugin::getCreateTime).list());
    }

    @GetMapping("/{id}")
    public ApiResponse<AigcPlugin> detail(@PathVariable("id") String id) {
        return ApiResponse.success(pluginService.getById(id));
    }

    /** 创建/更新插件（name + toolsJson 必填）。 */
    @PostMapping
    public ApiResponse<AigcPlugin> create(@RequestBody AigcPlugin payload) {
        validate(payload);
        pluginService.save(payload);
        return ApiResponse.success(payload);
    }

    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id, @RequestBody AigcPlugin payload) {
        AigcPlugin existing = pluginService.getById(id);
        if (existing == null) {
            throw new BizException("PLUGIN_NOT_FOUND", "插件不存在");
        }
        validate(payload);
        payload.setId(id);
        payload.setCreator(existing.getCreator());
        return ApiResponse.success(pluginService.updateById(payload));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> delete(@PathVariable("id") String id) {
        return ApiResponse.success(pluginService.removeById(id));
    }

    /**
     * OpenAPI 3.0 JSON 导入 — 解析 paths 生成插件工具列表。
     *
     * <p>每个 path+method 组合生成一个工具：toolName 取 operationId（缺失时按
     * path 段推导），参数从 parameters 与 requestBody(form/json) 提取
     * name/type/required/description。</p>
     */
    @PostMapping("/import")
    public ApiResponse<AigcPlugin> importOpenApi(@RequestBody Map<String, Object> body) {
        String name = String.valueOf(body.getOrDefault("name", ""));
        if (name.isBlank()) {
            throw new BizException("PARAM_INVALID", "插件名称必填");
        }
        Object spec = body.get("openApiJson");
        JsonNode root = objectMapper.valueToTree(spec);

        List<Map<String, Object>> tools = new ArrayList<>();
        String defaultHost = root.path("servers").path(0).path("url").asText("");

        JsonNode paths = root.path("paths");
        if (!paths.isObject() || paths.isEmpty()) {
            throw new BizException("PARAM_INVALID", "OpenAPI 内容缺少 paths");
        }
        for (Iterator<Map.Entry<String, JsonNode>> it = paths.fields(); it.hasNext(); ) {
            var pathEntry = it.next();
            String path = pathEntry.getKey();
            JsonNode methods = pathEntry.getValue();
            for (Iterator<Map.Entry<String, JsonNode>> mt = methods.fields(); mt.hasNext(); ) {
                var mEntry = mt.next();
                String method = mEntry.getKey().toUpperCase();
                if (!List.of("GET", "POST", "PUT", "DELETE", "PATCH").contains(method)) {
                    continue;
                }
                JsonNode op = mEntry.getValue();
                Map<String, Object> tool = new LinkedHashMap<>();
                String toolName = op.path("operationId").asText(
                        path.replaceAll("[^a-zA-Z0-9]+", "_") + "_" + method.toLowerCase());
                tool.put("toolName", toolName);
                tool.put("apiName", toolName);
                tool.put("desc", op.path("summary").asText(op.path("description").asText("")));
                tool.put("method", method);
                tool.put("url", joinUrl(defaultHost, path));

                // 参数：parameters + requestBody(application/json schema properties)
                List<Map<String, Object>> params = new ArrayList<>();
                for (JsonNode p : op.path("parameters")) {
                    Map<String, Object> param = new LinkedHashMap<>();
                    param.put("name", p.path("name").asText());
                    param.put("in", p.path("in").asText("query"));
                    param.put("type", p.path("schema").path("type").asText("string"));
                    param.put("required", p.path("required").asBoolean(false));
                    param.put("description", p.path("description").asText(""));
                    params.add(param);
                }
                JsonNode bodySchema = op.path("requestBody").path("content")
                        .path("application/json").path("schema");
                if (bodySchema.isObject()) {
                    JsonNode props = bodySchema.path("properties");
                    for (Iterator<Map.Entry<String, JsonNode>> pt = props.fields(); pt.hasNext(); ) {
                        var pEntry = pt.next();
                        Map<String, Object> param = new LinkedHashMap<>();
                        param.put("name", pEntry.getKey());
                        param.put("in", "body");
                        param.put("type", pEntry.getValue().path("type").asText("string"));
                        param.put("required", bodySchema.path("required").toString().contains("\"" + pEntry.getKey() + "\""));
                        param.put("description", pEntry.getValue().path("description").asText(""));
                        params.add(param);
                    }
                }
                tool.put("params", params);
                tools.add(tool);
            }
        }

        AigcPlugin plugin = new AigcPlugin();
        plugin.setName(name);
        plugin.setDescription(String.valueOf(body.getOrDefault("description", "")));
        try {
            plugin.setToolsJson(objectMapper.writeValueAsString(tools));
        } catch (Exception ex) {
            throw new BizException("PARAM_INVALID", "工具序列化失败");
        }
        pluginService.save(plugin);
        return ApiResponse.success(plugin);
    }

    private void validate(AigcPlugin payload) {
        if (payload.getName() == null || payload.getName().isBlank()) {
            throw new BizException("PARAM_INVALID", "插件名称必填");
        }
        if (payload.getToolsJson() != null && !payload.getToolsJson().isBlank()) {
            try {
                JsonNode node = objectMapper.readTree(payload.getToolsJson());
                if (!node.isArray()) {
                    throw new BizException("PARAM_INVALID", "toolsJson 必须是工具数组");
                }
            } catch (BizException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new BizException("PARAM_INVALID", "toolsJson 不是合法 JSON");
            }
        }
    }

    private String joinUrl(String host, String path) {
        if (host == null || host.isBlank()) {
            return path;
        }
        return host.replaceAll("/$", "") + (path.startsWith("/") ? path : "/" + path);
    }
}
