package cn.aip.datasource.model;

/**
 * 保存自定义表结构请求。
 *
 * @param structureJson 自定义表结构 JSON 文本
 * @author agent-platform Team
 * @since 2026/8/27
 */
public record SaveStructureRequest(
        String structureJson
) {
}
