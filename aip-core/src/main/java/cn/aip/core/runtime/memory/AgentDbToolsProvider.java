package cn.aip.core.runtime.memory;

import cn.aip.aigc.biz.entity.AigcAgent;
import cn.aip.datasource.entity.AigcDatasource;
import cn.aip.datasource.model.DataQueryResult;
import cn.aip.datasource.model.DatabaseStructure;
import cn.aip.datasource.service.AigcDatasourceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.Map;

/**
 * 挂载数据源的对话查询工具（对齐 Coze 数据库记忆：对话中可读表）。
 *
 * <p>Agent 编排页挂载的数据源（metaJson.datasourceIds）注入为
 * {@code query_database} 工具，LLM 自主生成只读 SQL 查询业务库；
 * 结果截断防止上下文爆炸。写操作不开放（安全边界）。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AgentDbToolsProvider {

    private final AigcDatasourceService aigcDatasourceService;
    private final JdbcTemplate jdbcTemplate;

    /** 解析挂载数据源（每库一条：id/名称/引擎）。 */
    public List<DbRef> resolveMounted(AigcAgent agent) {
        List<DbRef> refs = new java.util.ArrayList<>();
        String raw = agent.getMetaJson() == null ? "" : agent.getMetaJson();
        // metaJson.datasourceIds 为 JSON 数组字符串，轻量解析避免拖入完整 mapper
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\"datasourceIds\"\\s*:\\s*\\[(.*?)\\]").matcher(raw);
        if (matcher.find()) {
            java.util.regex.Matcher idMatcher = java.util.regex.Pattern
                    .compile("\"([a-f0-9-]{16,})\"").matcher(matcher.group(1));
            while (idMatcher.find()) {
                try {
                    AigcDatasource ds = aigcDatasourceService.getById(idMatcher.group(1));
                    if (ds != null) {
                        refs.add(new DbRef(ds.getId(), ds.getName() == null ? ds.getId() : ds.getName()));
                    }
                } catch (Exception ignored) {
                    // 单库失败不影响其余
                }
            }
        }
        return refs;
    }

    /** 供工具注册：只读查询挂载数据源（授权表为该库全部表）。 */
    public String queryDatabase(String datasourceId, String sql) {
        Set<String> allowed = null;
        try {
            DatabaseStructure structure = aigcDatasourceService.introspect(datasourceId);
            allowed = new java.util.HashSet<>();
            for (var table : structure.tables()) {
                allowed.add(table.tableName());
            }
        } catch (Exception ex) {
            log.warn("内省挂载数据源失败，降级为不限制表：{}", ex.getMessage());
        }
        DataQueryResult result = aigcDatasourceService.executeReadOnlyQuery(datasourceId, sql, allowed);
        StringBuilder out = new StringBuilder();
        out.append("列：").append(String.join(", ", result.columns())).append('\n');
        int shown = Math.min(result.rows().size(), 20);
        for (int i = 0; i < shown; i++) {
            out.append(result.rows().get(i)).append('\n');
        }
        out.append("共 ").append(result.rows().size()).append(" 行")
                .append(result.rows().size() > shown ? "（仅展示前 20 行）" : "");
        return out.toString();
    }

    /** 工具定义构建（由 AgentToolRegistry 在对话装配时调用）。 */
    public Object buildTool(AigcAgent agent, DbRef ref) {
        return new QueryDatabaseTool(this, ref);
    }

    public record DbRef(String id, String name) {
    }

    /** 函数调用工具实现（Spring AI @Tool 注解式）。 */
    public static class QueryDatabaseTool {

        private final AgentDbToolsProvider provider;
        private final DbRef ref;

        public QueryDatabaseTool(AgentDbToolsProvider provider, DbRef ref) {
            this.provider = provider;
            this.ref = ref;
        }

        @Tool(description = "查询挂载业务数据库的只读数据（仅支持 SELECT，结果自动截断）。"
                + "拿到结果后，请在回答中用 markdown 表格展示数据（消息会渲染为卡片样式）")
        public String queryDatabase(
                @ToolParam(description = "只读 SQL 查询语句（仅 SELECT）") String sql) {
            log.info("Agent 对话查询挂载数据库，db={}，sql={}", ref.name(), sql);
            return provider.queryDatabase(ref.id(), sql);
        }

        public String description() {
            return "查询业务库「" + ref.name() + "」";
        }
    }
}
