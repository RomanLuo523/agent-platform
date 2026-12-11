package cn.aip.monitor.listener;

import cn.aip.monitor.model.ModelCallMetadata;
import cn.aip.monitor.service.ModelCallRecorder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 模型调用监听器工厂（Spring AI）。
 *
 * <p>spring-ai 无内置 ChatModelListener/EmbeddingModelListener，改为创建独立的
 * ModelCallChatListener / ModelCallEmbeddingListener 实例，由调用方手动埋点。</p>
 *
 * @author agent-platform Team
 * @since 2026/9/26
 */
@Component
@RequiredArgsConstructor
public class ModelCallListenerFactory {

    private final ModelCallRecorder modelCallRecorder;

    public ModelCallChatListener createChatListener(ModelCallMetadata metadata) {
        return new ModelCallChatListener(modelCallRecorder, metadata);
    }

    public ModelCallEmbeddingListener createEmbeddingListener(ModelCallMetadata metadata) {
        return new ModelCallEmbeddingListener(modelCallRecorder, metadata);
    }
}