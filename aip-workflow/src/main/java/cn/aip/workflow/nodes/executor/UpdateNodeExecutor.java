package cn.aip.workflow.nodes.executor;

import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.workflow.nodes.NodeType;
import org.springframework.stereotype.Component;

/** 更新数据节点（UPDATE）。 */
@Component
public class UpdateNodeExecutor extends AbstractDatabaseNodeExecutor {

    public UpdateNodeExecutor(AigcDatasourceService datasourceService) {
        super(datasourceService);
    }

    @Override
    public NodeType type() {
        return NodeType.UPDATE;
    }
}
