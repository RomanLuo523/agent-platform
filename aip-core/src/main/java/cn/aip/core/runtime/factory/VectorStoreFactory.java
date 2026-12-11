package cn.aip.core.runtime.factory;

import cn.aip.aigc.biz.entity.AigcVectorStore;
import cn.aip.aigc.biz.support.VectorStoreSupport;
import cn.aip.core.chat.enums.VectorStoreProviderEnum;
import cn.aip.common.exception.BizException;
import cn.aip.core.support.CoreErrorCode;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 向量库工厂（Spring AI VectorStore）。
 */
@Component
@Slf4j
public class VectorStoreFactory {

    private final ConcurrentMap<String, VectorStore> vectorStoreCache = new ConcurrentHashMap<>();

    public VectorStore getStore(AigcVectorStore vectorStore, EmbeddingModel embeddingModel) {
        String cacheKey = vectorStore.getId() + ":" + vectorStore.getUpdateTime()
                + ":" + embeddingModel.hashCode();
        return vectorStoreCache.computeIfAbsent(cacheKey, key -> createStore(vectorStore, embeddingModel));
    }

    private VectorStore createStore(AigcVectorStore vs, EmbeddingModel embeddingModel) {
        VectorStoreProviderEnum provider = VectorStoreProviderEnum.fromCode(vs.getProvider());
        log.info("构建向量库实例，vectorStoreId={}, provider={}", vs.getId(), provider);
        requireStoreConfig(vs);
        if (provider != VectorStoreProviderEnum.PGVECTOR) {
            throw new BizException(CoreErrorCode.UNSUPPORTED_VECTOR_STORE);
        }
        return buildPgVector(vs, embeddingModel);
    }

    private VectorStore buildPgVector(AigcVectorStore vs, EmbeddingModel embeddingModel) {
        PGSimpleDataSource ds = new PGSimpleDataSource();
        ds.setServerNames(new String[]{vs.getHost()});
        ds.setPortNumbers(new int[]{vs.getPort()});
        ds.setUser(vs.getUsername());
        ds.setPassword(vs.getPassword());
        ds.setDatabaseName(vs.getDatabaseName());
        JdbcTemplate jdbcTemplate = new JdbcTemplate(ds);
        PgVectorStore store = PgVectorStore.builder(jdbcTemplate, embeddingModel)
                .vectorTableName(VectorStoreSupport.resolveTableName(vs))
                .dimensions(vs.getDimension())
                .initializeSchema(true)
                .build();
        // 手工构造（非 Spring Bean）时容器不会调用 afterPropertiesSet，
        // 必须显式触发，否则不会创建 vector 扩展与向量表
        store.afterPropertiesSet();
        log.info("向量库初始化完成，table={}, dimension={}",
                VectorStoreSupport.resolveTableName(vs), vs.getDimension());
        return store;
    }

    private void requireStoreConfig(AigcVectorStore vs) {
        String name = vs.getName() == null || vs.getName().isBlank() ? vs.getId() : vs.getName();
        if (VectorStoreSupport.requiresTableName(vs)) {
            throw new BizException(CoreErrorCode.VECTOR_STORE_NOT_FOUND.code(),
                    "向量库「" + name + "」未配置表名/集合名，请在向量库配置中补充");
        }
        if (vs.getDimension() == null || vs.getDimension() <= 0) {
            throw new BizException(CoreErrorCode.VECTOR_STORE_NOT_FOUND.code(),
                    "向量库「" + name + "」未配置向量维度，请在向量库配置中补充");
        }
    }
}