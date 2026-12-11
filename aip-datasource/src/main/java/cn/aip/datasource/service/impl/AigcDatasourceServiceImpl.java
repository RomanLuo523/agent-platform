package cn.aip.datasource.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.aip.common.exception.BizException;
import cn.aip.datasource.entity.AigcDatasource;
import cn.aip.datasource.mapper.AigcDatasourceMapper;
import cn.aip.datasource.model.DataQueryResult;
import cn.aip.datasource.model.DatabaseStructure;
import cn.aip.datasource.model.PreviewQueryResult;
import cn.aip.datasource.model.TestConnectionRequest;
import cn.aip.datasource.service.AigcDatasourceService;
import cn.aip.datasource.support.DatabaseIntrospector;
import cn.aip.datasource.support.DatasourceErrorCode;
import cn.aip.datasource.support.DatasourceType;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * 数据源 Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/8/27
 */
@Primary
@Service
@RequiredArgsConstructor
@Slf4j
public class AigcDatasourceServiceImpl extends ServiceImpl<AigcDatasourceMapper, AigcDatasource>
        implements AigcDatasourceService {

    /** 块注释（跨行 C 风格）。 */
    private static final java.util.regex.Pattern BLOCK_COMMENT =
            java.util.regex.Pattern.compile("/\\*.*?\\*/", java.util.regex.Pattern.DOTALL);
    /** 行注释：-- 后须跟空白（MySQL 语义，避免误伤 'a--b' 字面量）与 # 行注释。 */
    private static final java.util.regex.Pattern LINE_COMMENT =
            java.util.regex.Pattern.compile("--\\s[^\\n]*|--\\s*$|#[^\\n]*");
    /** 预览查询只读白名单：语句开头关键字（DESC 为 DESCRIBE 的 MySQL 别名）。 */
    private static final Set<String> PREVIEW_ALLOWED_PREFIXES =
            Set.of("SELECT", "WITH", "SHOW", "DESCRIBE", "DESC", "EXPLAIN");
    private static final int PREVIEW_MAX_ROWS = 200;
    private static final int PREVIEW_TIMEOUT_SECONDS = 10;

    private final DatabaseIntrospector databaseIntrospector;

    @Override
    public boolean save(AigcDatasource datasource) {
        datasource.setUrl(buildJdbcUrl(
                datasource.getDbType(),
                datasource.getHost(),
                datasource.getPort(),
                datasource.getDatabaseName()
        ));
        return super.save(datasource);
    }

    @Override
    public boolean updateById(AigcDatasource datasource) {
        datasource.setUrl(buildJdbcUrl(
                datasource.getDbType(),
                datasource.getHost(),
                datasource.getPort(),
                datasource.getDatabaseName()
        ));
        return super.updateById(datasource);
    }

    @Override
    public boolean testConnection(TestConnectionRequest request) {
        if (request == null) {
            throw new BizException(DatasourceErrorCode.CONNECTION_FAILED.code(), "连接参数不能为空");
        }
        DatasourceType type = DatasourceType.fromCode(request.dbType());
        String url = buildJdbcUrl(request.dbType(), request.host(), request.port(), request.databaseName());
        try {
            connect(type, url, request.username(), request.password());
            return true;
        } catch (Exception ex) {
            log.warn("测试连接失败，url={}, error={}", url, ex.getMessage());
            throw new BizException(DatasourceErrorCode.CONNECTION_FAILED.code(),
                    "数据库连接失败: " + ex.getMessage());
        }
    }

    @Override
    public DatabaseStructure introspect(String id) throws Exception {
        AigcDatasource datasource = load(id);
        DatasourceType type = DatasourceType.fromCode(datasource.getDbType());
        if (type == null) {
            throw new BizException(DatasourceErrorCode.INTROSPECT_FAILED.code(), "不支持的数据库类型");
        }
        String url = buildJdbcUrl(
                datasource.getDbType(),
                datasource.getHost(),
                datasource.getPort(),
                datasource.getDatabaseName()
        );
        if (!url.equals(datasource.getUrl())) {
            datasource.setUrl(url);
            super.updateById(datasource);
        }
        try {
            return databaseIntrospector.introspect(
                    datasource.getDbType(),
                    url,
                    datasource.getUsername(),
                    datasource.getPassword(),
                    datasource.getSchemaName()
            );
        } catch (Exception ex) {
            log.warn("内省失败，datasourceId={}, error={}", id, ex.getMessage());
            throw new BizException(DatasourceErrorCode.INTROSPECT_FAILED.code(),
                    "表结构内省失败: " + ex.getMessage());
        }
    }

    @Override
    public String getStructure(String id) {
        return load(id).getStructureJson();
    }

    @Override
    public boolean saveStructure(String id, String structureJson) {
        AigcDatasource datasource = load(id);
        datasource.setStructureJson(structureJson);
        return updateById(datasource);
    }

    @Override
    public DataQueryResult executeReadOnlyQuery(String id, String sql, Set<String> allowedTables) {
        AigcDatasource datasource = load(id);
        validateReadOnlySql(sql, allowedTables);
        DatasourceType type = DatasourceType.fromCode(datasource.getDbType());
        String url = buildJdbcUrl(
                datasource.getDbType(),
                datasource.getHost(),
                datasource.getPort(),
                datasource.getDatabaseName()
        );
        try {
            Class.forName(type.driverClass());
            try (Connection connection = DriverManager.getConnection(url, datasource.getUsername(), datasource.getPassword())) {
                connection.setReadOnly(true);
                try (java.sql.Statement statement = connection.createStatement()) {
                    statement.setMaxRows(200);
                    statement.setQueryTimeout(30);
                    try (ResultSet resultSet = statement.executeQuery(sql)) {
                        return readQueryResult(resultSet);
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("智能问数查询失败，datasourceId={}, error={}", id, ex.getMessage());
            log.warn("数据查询执行失败，datasourceId={}", id, ex);
            throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "数据查询失败，请检查查询语句或联系管理员");
        }
    }

    @Override
    public DataQueryResult executeQueryForWorkflow(String id, String sql) {
        // 工作流画布上显式编写的 SQL：只做 SELECT 语法校验，不做表级授权（作者即授权人）
        try {
            Statement parsed = CCJSqlParserUtil.parse(sql);
            if (!(parsed instanceof Select)) {
                throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "查询节点仅允许 SELECT 语句");
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "SQL 语法错误");
        }
        AigcDatasource datasource = load(id);
        DatasourceType type = DatasourceType.fromCode(datasource.getDbType());
        String url = buildJdbcUrl(
                datasource.getDbType(), datasource.getHost(), datasource.getPort(), datasource.getDatabaseName());
        try {
            Class.forName(type.driverClass());
            try (Connection connection = DriverManager.getConnection(url, datasource.getUsername(), datasource.getPassword())) {
                connection.setReadOnly(true);
                try (java.sql.Statement statement = connection.createStatement()) {
                    statement.setMaxRows(200);
                    statement.setQueryTimeout(30);
                    try (ResultSet resultSet = statement.executeQuery(sql)) {
                        return readQueryResult(resultSet);
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("工作流数据库查询失败，datasourceId={}", id, ex);
            throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "数据查询失败：" + ex.getMessage());
        }
    }

    @Override
    public int executeUpdateForWorkflow(String id, String sql) {
        AigcDatasource datasource = load(id);
        DatasourceType type = DatasourceType.fromCode(datasource.getDbType());
        String url = buildJdbcUrl(
                datasource.getDbType(), datasource.getHost(), datasource.getPort(), datasource.getDatabaseName());
        try {
            Class.forName(type.driverClass());
            try (Connection connection = DriverManager.getConnection(url, datasource.getUsername(), datasource.getPassword());
                 java.sql.Statement statement = connection.createStatement()) {
                statement.setQueryTimeout(30);
                return statement.executeUpdate(sql);
            }
        } catch (Exception ex) {
            log.warn("工作流数据库写操作失败，datasourceId={}", id, ex);
            throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "数据库写操作失败：" + ex.getMessage());
        }
    }

    @Override
    public PreviewQueryResult executePreviewQuery(String id, String sql) {
        // 去注释后逐段校验只读（原语句照常执行，注释对 JDBC 无害）
        requirePreviewReadOnly(sql);
        AigcDatasource datasource = load(id);
        DatasourceType type = DatasourceType.fromCode(datasource.getDbType());
        String url = buildJdbcUrl(
                datasource.getDbType(), datasource.getHost(), datasource.getPort(), datasource.getDatabaseName());
        long start = System.currentTimeMillis();
        try {
            Class.forName(type.driverClass());
            try (Connection connection = DriverManager.getConnection(url, datasource.getUsername(), datasource.getPassword())) {
                connection.setReadOnly(true);
                try (java.sql.Statement statement = connection.createStatement()) {
                    statement.setMaxRows(PREVIEW_MAX_ROWS);
                    statement.setQueryTimeout(PREVIEW_TIMEOUT_SECONDS);
                    try (ResultSet resultSet = statement.executeQuery(sql.trim())) {
                        DataQueryResult result = readQueryResult(resultSet);
                        return new PreviewQueryResult(result.columns(), result.rows(),
                                System.currentTimeMillis() - start);
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("数据源预览查询失败，datasourceId={}", id, ex);
            throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "查询失败：" + ex.getMessage());
        }
    }

    /** 只读校验：去注释后按分号拆段，每段首关键字都必须在白名单内（防多语句夹带写操作）。 */
    private void requirePreviewReadOnly(String sql) {
        if (StrUtil.isBlank(sql)) {
            throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "查询语句不能为空");
        }
        String stripped = LINE_COMMENT.matcher(
                BLOCK_COMMENT.matcher(sql).replaceAll(" ")).replaceAll(" ");
        for (String segment : stripped.split(";")) {
            String trimmed = segment.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String firstWord = trimmed.split("\\s+")[0].toUpperCase(Locale.ROOT);
            if (!PREVIEW_ALLOWED_PREFIXES.contains(firstWord)) {
                throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(),
                        "仅允许 SELECT/WITH/SHOW/DESCRIBE/EXPLAIN 只读语句");
            }
        }
    }

    private void validateReadOnlySql(String sql, Set<String> allowedTables) {
        if (StrUtil.isBlank(sql) || allowedTables == null || allowedTables.isEmpty()) {
            throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "查询语句或授权表不能为空");
        }
        try {
            Statement parsed = CCJSqlParserUtil.parse(sql);
            if (!(parsed instanceof Select)) {
                throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "仅允许执行 SELECT 查询");
            }
            Set<String> normalizedAllowed = allowedTables.stream()
                    .map(this::normalizeTableName)
                    .collect(Collectors.toSet());
            List<String> referencedTables = new TablesNamesFinder().getTableList(parsed);
            if (referencedTables.isEmpty()) {
                throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "查询未引用任何授权表");
            }
            for (String referencedTable : referencedTables) {
                if (!normalizedAllowed.contains(normalizeTableName(referencedTable))) {
                    throw new BizException(
                            DatasourceErrorCode.QUERY_FAILED.code(),
                            "查询包含未授权表: " + referencedTable
                    );
                }
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("SQL 解析失败，sql={}", sql, ex);
            throw new BizException(DatasourceErrorCode.QUERY_FAILED.code(), "SQL 解析失败，请检查查询语句");
        }
    }

    private DataQueryResult readQueryResult(ResultSet resultSet) throws SQLException {
        ResultSetMetaData metaData = resultSet.getMetaData();
        List<String> columns = new ArrayList<>();
        for (int index = 1; index <= metaData.getColumnCount(); index++) {
            columns.add(metaData.getColumnLabel(index));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        while (resultSet.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int index = 1; index <= columns.size(); index++) {
                row.put(columns.get(index - 1), resultSet.getObject(index));
            }
            rows.add(row);
        }
        return new DataQueryResult(columns, rows);
    }

    private String normalizeTableName(String tableName) {
        String normalized = StrUtil.blankToDefault(tableName, "").trim();
        int dotIndex = normalized.lastIndexOf('.');
        if (dotIndex >= 0) {
            normalized = normalized.substring(dotIndex + 1);
        }
        return normalized.replace("`", "").replace("\"", "")
                .toLowerCase(Locale.ROOT);
    }

    private void connect(DatasourceType type, String url, String username, String password) throws Exception {
        if (type == null) {
            throw new IllegalArgumentException("不支持的数据库类型");
        }
        Class.forName(type.driverClass());
        try (java.sql.Connection connection = java.sql.DriverManager.getConnection(url, username, password)) {
            if (connection == null || connection.isClosed()) {
                throw new IllegalStateException("连接为空或已关闭");
            }
        }
    }

    private String buildJdbcUrl(String dbType, String host, Integer port, String databaseName) {
        DatasourceType type = DatasourceType.fromCode(dbType);
        if (type == null) {
            throw new BizException(DatasourceErrorCode.CONNECTION_FAILED.code(), "不支持的数据库类型");
        }
        if (StrUtil.isBlank(host)) {
            throw new BizException(DatasourceErrorCode.CONNECTION_FAILED.code(), "主机地址不能为空");
        }
        int resolvedPort = port == null || port <= 0 ? type.defaultPort() : port;
        return type.buildUrl(host.trim(), resolvedPort, StrUtil.blankToDefault(databaseName, ""), null);
    }

    private AigcDatasource load(String id) {
        if (StrUtil.isBlank(id)) {
            throw new BizException(DatasourceErrorCode.DATASOURCE_NOT_FOUND);
        }
        AigcDatasource datasource = getById(id);
        if (datasource == null) {
            throw new BizException(DatasourceErrorCode.DATASOURCE_NOT_FOUND);
        }
        return datasource;
    }
}
