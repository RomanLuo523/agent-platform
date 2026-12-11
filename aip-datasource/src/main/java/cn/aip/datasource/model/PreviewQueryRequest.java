package cn.aip.datasource.model;

/**
 * 数据源只读预览查询请求。
 *
 * @param sql 查询语句（仅允许 SELECT/WITH/SHOW/DESCRIBE/EXPLAIN）
 * @author agent-platform Team
 * @since 2026/12/11
 */
public record PreviewQueryRequest(String sql) {
}
