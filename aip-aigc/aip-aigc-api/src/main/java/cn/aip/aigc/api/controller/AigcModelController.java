package cn.aip.aigc.api.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import cn.aip.aigc.biz.entity.AigcModel;
import cn.aip.aigc.biz.service.AigcModelService;
import cn.aip.aigc.biz.service.catalog.ModelCatalogService;
import cn.aip.aigc.biz.support.ModelConfigSupport;
import cn.aip.common.core.ApiResponse;
import cn.aip.common.core.CommonErrorCode;
import cn.aip.common.exception.BizException;
import java.util.List;
import java.util.Locale;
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

/**
 * 模型管理控制器。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@SaCheckPermission("aigc:model:list")
@RestController
@RequestMapping("/api/v1/aigc/models")
@RequiredArgsConstructor
@Slf4j
public class AigcModelController {

    private final AigcModelService aigcModelService;
    private final ModelCatalogService modelCatalogService;

    @GetMapping
    public ApiResponse<List<AigcModel>> list() {
        List<AigcModel> models = aigcModelService.lambdaQuery().orderByDesc(AigcModel::getCreateTime).list();
        models.forEach(m -> m.setApiKey(cn.aip.common.core.crypto.SecretMasker.mask(m.getApiKey())));
        return ApiResponse.success(models);
    }

    /**
     * 拉取厂商官方模型列表（按该模型配置的 baseUrl/apiKey 调用厂商 /models 接口）。
     * 失败返回空列表，前端降级为本地清单与手动输入。
     */
    @GetMapping("/{id}/remote-catalog")
    public ApiResponse<List<String>> remoteCatalog(@PathVariable("id") String id) {
        return ApiResponse.success(modelCatalogService.listRemoteModels(id));
    }

    /**
     * 连通性测试（§9 S5）：临时模型配置不落库，直连厂商 OpenAI 兼容端点发一次最小请求。
     * apiKey 为明文临时凭证，不回显、不打日志。
     */
    @PostMapping("/test-connection")
    public ApiResponse<ModelCatalogService.ModelConnectionTestResult> testConnection(
            @RequestBody ModelCatalogService.ModelConnectionTestRequest request) {
        if (request == null
                || request.baseUrl() == null || request.baseUrl().isBlank()
                || request.model() == null || request.model().isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "baseUrl 与 model 必填");
        }
        log.info("模型连通性测试，provider={}, model={}", request.provider(), request.model());
        return ApiResponse.success(modelCatalogService.testConnection(request));
    }

    @GetMapping("/{id}")
    public ApiResponse<AigcModel> detail(@PathVariable("id") String id) {
        AigcModel model = aigcModelService.getById(id);
        if (model != null) {
            model.setApiKey(cn.aip.common.core.crypto.SecretMasker.mask(model.getApiKey()));
        }
        return ApiResponse.success(model);
    }

    @PostMapping
    public ApiResponse<Boolean> create(@RequestBody AigcModel model) {
        log.info("新增模型，provider={}, model={}", model.getProvider(), model.getModel());
        validateModelConfig(model);
        return ApiResponse.success(aigcModelService.save(model));
    }

    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id, @RequestBody AigcModel model) {
        model.setId(id);
        // 掩码/空白表示未修改，保留库中已有密钥（密文列由 TypeHandler 透明处理）
        AigcModel existing = aigcModelService.getById(id);
        model.setApiKey(cn.aip.common.core.crypto.SecretMasker.resolveIncoming(
                model.getApiKey(), existing == null ? null : existing.getApiKey()));
        log.info("更新模型，id={}", id);
        validateModelConfig(model);
        return ApiResponse.success(aigcModelService.updateById(model));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> remove(@PathVariable("id") String id) {
        log.info("删除模型，id={}", id);
        return ApiResponse.success(aigcModelService.removeById(id));
    }

    private void validateModelConfig(AigcModel model) {
        String type = model.getType() == null
                ? ""
                : model.getType().trim().toUpperCase(Locale.ROOT);
        if (("EMBEDDINGS".equals(type) || "EMBEDDING".equals(type))
                && ModelConfigSupport.resolveDimension(model) == null) {
            throw new BizException(
                    CommonErrorCode.BAD_REQUEST.code(),
                    "向量模型 configJson.dimension 必须配置为大于 0 的整数"
            );
        }
    }
}
