package cn.aip.core.chat.controller;

import cn.aip.common.core.ApiResponse;
import cn.aip.core.chat.model.response.ExploreOverview;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Explore 概览控制器。
 */
@RestController
@RequestMapping("/api/v1/explore")
public class ExploreController {

    @GetMapping("/overview")
    public ApiResponse<ExploreOverview> overview() {
        ExploreOverview overview = new ExploreOverview();
        overview.setCoreMetrics(List.of(
                card("智能体", "0", "已创建的 AI 智能体数量", null, "primary"),
                card("知识库", "0", "已创建的知识库数量", null, "success"),
                card("模型", "0", "已接入的 AI 模型数量", null, "warning"),
                card("API 调用", "0", "近 7 天 API 调用次数", null, "info")
        ));
        overview.setProviderMetrics(List.of());
        overview.setRecentActivities(List.of());
        return ApiResponse.success(overview);
    }

    private ExploreOverview.ExploreMetricCard card(String label, String value, String desc, String hint, String tone) {
        ExploreOverview.ExploreMetricCard c = new ExploreOverview.ExploreMetricCard();
        c.setLabel(label);
        c.setValue(value);
        c.setDescription(desc);
        c.setHint(hint);
        c.setTone(tone);
        return c;
    }
}