package cn.aip.workflow.nodes.executor;

import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.workflow.nodes.NodeType;
import org.springframework.stereotype.Component;

/** 删除数据节点（DELETE）。 */
@Component
public class DeleteNodeExecutor extends AbstractDatabaseNodeExecutor {

    public DeleteNodeExecutor(AigcDatasourceService datasourceService) {
        super(datasourceService);
    }

    @Override
    public NodeType type() {
        return NodeType.DELETE;
    }
}
