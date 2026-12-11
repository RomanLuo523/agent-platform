package cn.aip.workflow.nodes.executor;

import cn.aip.datasource.model.DataQueryResult;
import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import lombok.RequiredArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 数据库节点基类 — 按数据源配置执行 SQL（对齐 Coze 数据库节点组）。
 *
 * <p>入参：datasourceId（数据源 ID）、sql（模板已由编译器按引用求值）。
 * 查询输出 {@code {columns, rows}}，写操作输出 {@code {affected}}。</p>
 */
@RequiredArgsConstructor
abstract class AbstractDatabaseNodeExecutor implements NodeExecutor {

    protected final AigcDatasourceService datasourceService;

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        String datasourceId = str(inputs.get("datasourceId"));
        String sql = str(inputs.get("sql"));
        if (datasourceId == null || sql == null) {
            throw new IllegalArgumentException("数据库节点缺少 datasourceId/sql 配置");
        }
        Object output;
        if (isQuery()) {
            DataQueryResult result = datasourceService.executeQueryForWorkflow(datasourceId, sql);
            Map<String, Object> table = new LinkedHashMap<>();
            table.put("columns", result.columns());
            table.put("rows", result.rows());
            output = table;
        } else {
            output = Map.of("affected", datasourceService.executeUpdateForWorkflow(datasourceId, sql));
        }
        return Map.of("output", output);
    }

    /** 是否查询（SELECT）；false 为写操作。 */
    protected boolean isQuery() {
        return false;
    }

    private static String str(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }
}
