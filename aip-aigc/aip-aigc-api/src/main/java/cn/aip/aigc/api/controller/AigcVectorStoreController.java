package cn.aip.aigc.api.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import cn.aip.aigc.biz.entity.AigcVectorStore;
import cn.aip.aigc.biz.service.AigcVectorStoreService;
import cn.aip.aigc.biz.support.VectorStoreSupport;
import cn.aip.common.core.ApiResponse;
import cn.aip.common.core.CommonErrorCode;
import cn.aip.common.exception.BizException;
import java.util.List;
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
 * 向量库管理控制器。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@SaCheckPermission("aigc:vector-store:list")
@RestController
@RequestMapping("/api/v1/aigc/vector-stores")
@RequiredArgsConstructor
@Slf4j
public class AigcVectorStoreController {

    private final AigcVectorStoreService aigcVectorStoreService;

    @GetMapping
    public ApiResponse<List<AigcVectorStore>> list() {
        List<AigcVectorStore> stores = aigcVectorStoreService.lambdaQuery().orderByDesc(AigcVectorStore::getCreateTime).list();
        stores.forEach(s -> s.setPassword(cn.aip.common.core.crypto.SecretMasker.mask(s.getPassword())));
        return ApiResponse.success(stores);
    }

    @GetMapping("/{id}")
    public ApiResponse<AigcVectorStore> detail(@PathVariable("id") String id) {
        AigcVectorStore store = aigcVectorStoreService.getById(id);
        if (store != null) {
            store.setPassword(cn.aip.common.core.crypto.SecretMasker.mask(store.getPassword()));
        }
        return ApiResponse.success(store);
    }

    @PostMapping
    public ApiResponse<Boolean> create(@RequestBody AigcVectorStore vectorStore) {
        log.info("新增向量库，name={}, provider={}", vectorStore.getName(), vectorStore.getProvider());
        validateVectorStore(vectorStore);
        return ApiResponse.success(aigcVectorStoreService.save(vectorStore));
    }

    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id, @RequestBody AigcVectorStore vectorStore) {
        vectorStore.setId(id);
        // 掩码/空白表示未修改，保留库中已有密码（密文列由 TypeHandler 透明处理）
        AigcVectorStore existing = aigcVectorStoreService.getById(id);
        vectorStore.setPassword(cn.aip.common.core.crypto.SecretMasker.resolveIncoming(
                vectorStore.getPassword(), existing == null ? null : existing.getPassword()));
        log.info("更新向量库，id={}", id);
        validateVectorStore(vectorStore);
        return ApiResponse.success(aigcVectorStoreService.updateById(vectorStore));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> remove(@PathVariable("id") String id) {
        log.info("删除向量库，id={}", id);
        return ApiResponse.success(aigcVectorStoreService.removeById(id));
    }

    /**
     * 校验向量库配置必填项，避免保存后向量化时才因缺少表名/维度等配置失败。
     */
    private void validateVectorStore(AigcVectorStore vectorStore) {
        if (vectorStore.getName() == null || vectorStore.getName().isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "向量库名称不能为空");
        }
        if (vectorStore.getProvider() == null || vectorStore.getProvider().isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "向量库供应商不能为空");
        }
        if (vectorStore.getHost() == null || vectorStore.getHost().isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "向量库主机地址不能为空");
        }
        if (VectorStoreSupport.requiresTableName(vectorStore)
                && (vectorStore.getTableName() == null || vectorStore.getTableName().isBlank())) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "向量库表名/集合名不能为空");
        }
        if (vectorStore.getDimension() == null || vectorStore.getDimension() <= 0) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "向量库维度必须大于 0");
        }
    }
}
