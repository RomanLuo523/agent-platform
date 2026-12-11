package cn.aip.core.chat.model.request;

/**
 * 知识库召回测试请求。
 *
 * @param query 检索问题
 * @param topK 召回条数（缺省 5，上限 20，由控制器归一化）
 * @author agent-platform Team
 * @since 2026/12/11
 */
public record KnowledgeRecallTestRequest(String query, Integer topK) {
}
