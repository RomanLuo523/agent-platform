package cn.aip.common.core.crypto;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.util.List;

/**
 * 存量明文敏感字段启动迁移：非 enc: 前缀的值逐行加密回写（幂等）。
 *
 * <p>覆盖：模型 apiKey、向量库 password、数据源 password、Agent API Key、MCP headers/mcpJson。
 * 用户密码不在列（由 BCrypt 迁移路径单独处理）。数据源未装配时静默跳过。
 */
@Component
@Slf4j
public class SecretDataMigrator implements ApplicationRunner {

    private final ObjectProvider<DataSource> dataSourceProvider;
    private final SecretCipherService cipherService;

    public SecretDataMigrator(ObjectProvider<DataSource> dataSourceProvider,
            SecretCipherService cipherService) {
        this.dataSourceProvider = dataSourceProvider;
        this.cipherService = cipherService;
    }

    /** 表名 → 加密列；全部单列主键 id。 */
    private static final List<String[]> TARGETS = List.of(
            new String[]{"aigc_model", "api_key"},
            new String[]{"aigc_vector_store", "password"},
            new String[]{"aigc_datasource", "password"},
            new String[]{"aigc_agent_api_key", "api_key"},
            new String[]{"aigc_mcp", "headers"},
            new String[]{"aigc_mcp", "mcp_json"}
    );

    @Override
    public void run(ApplicationArguments args) {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            log.info("未装配数据源，跳过存量敏感字段迁移");
            return;
        }
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        int migrated = 0;
        for (String[] target : TARGETS) {
            String table = target[0];
            String column = target[1];
            try {
                List<String> ids = jdbcTemplate.queryForList(
                        "select id from `" + table + "` where `" + column + "` is not null "
                                + "and `" + column + "` != '' and `" + column + "` not like 'enc:%'",
                        String.class);
                for (String id : ids) {
                    String plain = jdbcTemplate.queryForObject(
                            "select `" + column + "` from `" + table + "` where id = ?",
                            String.class, id);
                    String encrypted = cipherService.encrypt(plain);
                    jdbcTemplate.update("update `" + table + "` set `" + column + "` = ? where id = ?",
                            encrypted, id);
                    migrated++;
                }
                if (!ids.isEmpty()) {
                    log.info("存量敏感字段已迁移加密，table={}, column={}, rows={}", table, column, ids.size());
                }
            } catch (Exception ex) {
                // 单表失败不阻断启动（TypeHandler 读路径对明文仍兼容）
                log.warn("存量敏感字段迁移失败，table={}, column={}", table, column, ex);
            }
        }
        if (migrated > 0) {
            log.info("存量敏感字段迁移完成，共加密 {} 行", migrated);
        }
    }
}
