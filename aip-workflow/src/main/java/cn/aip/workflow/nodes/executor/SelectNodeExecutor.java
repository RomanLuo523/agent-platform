package cn.aip.workflow.nodes.executor;

import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.workflow.nodes.NodeType;
import org.springframework.stereotype.Component;

/** 查询数据节点（SELECT）。 */
@Component
public class SelectNodeExecutor extends AbstractDatabaseNodeExecutor {

    public SelectNodeExecutor(AigcDatasourceService datasourceService) {
        super(datasourceService);
    }

    @Override
    protected boolean isQuery() {
        return true;
    }

    @Override
    public NodeType type() {
        return NodeType.SELECT;
    }
}
