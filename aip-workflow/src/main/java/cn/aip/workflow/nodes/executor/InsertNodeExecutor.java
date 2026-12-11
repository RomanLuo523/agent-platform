package cn.aip.workflow.nodes.executor;

import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.workflow.nodes.NodeType;
import org.springframework.stereotype.Component;

/** 新增数据节点（INSERT）。 */
@Component
public class InsertNodeExecutor extends AbstractDatabaseNodeExecutor {

    public InsertNodeExecutor(AigcDatasourceService datasourceService) {
        super(datasourceService);
    }

    @Override
    public NodeType type() {
        return NodeType.INSERT;
    }
}
