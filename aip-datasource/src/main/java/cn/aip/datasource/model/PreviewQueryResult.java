package cn.aip.datasource.model;

import java.util.List;
import java.util.Map;

/**
 * 数据源只读预览查询结果（限 200 行）。
 *
 * @param columns 结果列
 * @param rows 结果行
 * @param elapsedMs 服务端执行耗时（毫秒）
 * @author agent-platform Team
 * @since 2026/12/11
 */
public record PreviewQueryResult(
        List<String> columns,
        List<Map<String, Object>> rows,
        long elapsedMs
) {
}
