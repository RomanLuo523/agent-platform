package cn.aip.core.chat.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import cn.aip.aigc.biz.entity.AigcKnowledge;
import cn.aip.aigc.biz.service.AigcKnowledgeService;
import cn.aip.common.core.ApiResponse;
import cn.aip.common.core.CommonErrorCode;
import cn.aip.common.exception.BizException;
import cn.aip.core.chat.model.knowledge.KnowledgeSearchHit;
import cn.aip.core.chat.model.request.KnowledgeRecallTestRequest;
import cn.aip.core.runtime.rag.KnowledgeSearchService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 知识库召回测试控制器（§9 S5）。
 *
 * <p>端点放在 aip-core：混合检索（向量 + 关键词 + Rerank）实现在
 * {@link KnowledgeSearchService}（aip-core），依赖方向为 aip-core → aigc-biz，
 * aigc-api 无法反向引用，故由 aip-core 直接提供 REST 端点（权限对齐
 * {@code AigcKnowledgeController}）。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/11
 */
@SaCheckPermission("aigc:knowledge:list")
@RestController
@RequestMapping("/api/v1/aigc/knowledges")
@RequiredArgsConstructor
@Slf4j
public class KnowledgeRecallTestController {

    private static final int DEFAULT_TOP_K = 5;
    private static final int MAX_TOP_K = 20;

    private final AigcKnowledgeService aigcKnowledgeService;
    private final KnowledgeSearchService knowledgeSearchService;

    /**
     * 召回测试：走与对话链路完全相同的检索装配（向量 + 关键词混合召回）验证命中效果。
     */
    @PostMapping("/{id}/recall-test")
    public ApiResponse<List<KnowledgeSearchHit>> recallTest(
            @PathVariable("id") String id,
            @RequestBody KnowledgeRecallTestRequest request) {
        AigcKnowledge knowledge = aigcKnowledgeService.getById(id);
        if (knowledge == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "知识库不存在");
        }
        if (request.query() == null || request.query().isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "检索问题不能为空");
        }
        Integer topK = request.topK();
        int limitedTopK = topK == null || topK < 1 ? DEFAULT_TOP_K : Math.min(topK, MAX_TOP_K);
        List<KnowledgeSearchHit> hits =
                knowledgeSearchService.search(List.of(knowledge), request.query(), limitedTopK);
        log.info("召回测试完成，knowledgeId={}, topK={}, hitSize={}", id, limitedTopK, hits.size());
        return ApiResponse.success(hits);
    }
}
