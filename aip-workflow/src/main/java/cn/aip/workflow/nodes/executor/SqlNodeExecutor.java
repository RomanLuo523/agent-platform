package cn.aip.workflow.nodes.executor;

import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.workflow.nodes.NodeType;
import org.springframework.stereotype.Component;

/** SQL 自定义节点 — 用户编写任意 SQL（SELECT 走查询，其余走更新）。 */
@Component
public class SqlNodeExecutor extends AbstractDatabaseNodeExecutor {

    public SqlNodeExecutor(AigcDatasourceService datasourceService) {
        super(datasourceService);
    }

    @Override
    protected boolean isQuery() {
        return true;
    }

    @Override
    public NodeType type() {
        return NodeType.SQL;
    }
}
