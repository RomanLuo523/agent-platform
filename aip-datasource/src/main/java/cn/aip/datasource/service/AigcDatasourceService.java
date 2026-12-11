package cn.aip.datasource.service;

import cn.aip.datasource.entity.AigcDatasource;
import cn.aip.datasource.model.DatabaseStructure;
import cn.aip.datasource.model.DataQueryResult;
import cn.aip.datasource.model.PreviewQueryResult;
import cn.aip.datasource.model.TestConnectionRequest;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.Set;

/**
 * 数据源 Service 接口。
 *
 * @author agent-platform Team
 * @since 2026/8/27
 */
public interface AigcDatasourceService extends IService<AigcDatasource> {

    /**
     * 测试数据库连接。
     */
    boolean testConnection(TestConnectionRequest request);

    /**
     * 内省数据库表结构。
     */
    DatabaseStructure introspect(String id) throws Exception;

    /**
     * 获取自定义表结构 JSON。
     */
    String getStructure(String id);

    /**
     * 保存自定义表结构 JSON。
     */
    boolean saveStructure(String id, String structureJson);

    /**
     * 在指定表白名单内执行只读查询。
     */
    DataQueryResult executeReadOnlyQuery(String id, String sql, Set<String> allowedTables);

    /**
     * 工作流数据库节点执行 SELECT — 仅校验 SELECT 语法（画布上显式编写 SQL 视为已授权）。
     */
    DataQueryResult executeQueryForWorkflow(String id, String sql);

    /**
     * 工作流数据库节点执行写操作（INSERT/UPDATE/DELETE），返回影响行数。
     */
    int executeUpdateForWorkflow(String id, String sql);

    /**
     * 数据源只读预览查询（§9 S5）：仅允许 SELECT/WITH/SHOW/DESCRIBE/EXPLAIN 开头，
     * 限 200 行、10 秒超时，结果含服务端耗时。
     */
    PreviewQueryResult executePreviewQuery(String id, String sql);
}
