package cn.aip.monitor.listener;

import cn.aip.monitor.model.ModelCallMetadata;
import cn.aip.monitor.model.ModelCallRecord;
import cn.aip.monitor.model.ModelCallType;
import cn.aip.monitor.service.ModelCallRecorder;
import java.util.Map;

/**
 * 向量模型调用监听器（Spring AI）。
 *
 * <p>spring-ai 没有内置 EmbeddingModelListener，改为独立记录类，
 * 由调用方在请求前后手动埋点。</p>
 *
 * @author agent-platform Team
 * @since 2026/9/26
 */
public class ModelCallEmbeddingListener {

    private static final String START_TIME_KEY = "agent-platform.monitor.startTime";

    private final ModelCallRecorder modelCallRecorder;
    private final ModelCallMetadata metadata;

    public ModelCallEmbeddingListener(ModelCallRecorder modelCallRecorder, ModelCallMetadata metadata) {
        this.modelCallRecorder = modelCallRecorder;
        this.metadata = metadata;
    }

    public void onRequest(Map<Object, Object> attributes) {
        attributes.put(START_TIME_KEY, System.currentTimeMillis());
    }

    public void onResponse(Map<Object, Object> attributes, Integer inputToken, Integer itemCount) {
        modelCallRecorder.record(ModelCallRecord.builder()
                .metadata(metadata)
                .callType(ModelCallType.EMBEDDING)
                .success(true)
                .inputToken(inputToken)
                .totalToken(inputToken)
                .duration(resolveDuration(attributes))
                .itemCount(itemCount)
                .build());
    }

    public void onError(Map<Object, Object> attributes, String errorMessage) {
        modelCallRecorder.record(ModelCallRecord.builder()
                .metadata(metadata)
                .callType(ModelCallType.EMBEDDING)
                .success(false)
                .duration(resolveDuration(attributes))
                .errorMessage(errorMessage)
                .build());
    }

    private Long resolveDuration(Map<Object, Object> attributes) {
        Object start = attributes.remove(START_TIME_KEY);
        if (start instanceof Long startTime) {
            return Math.max(0L, System.currentTimeMillis() - startTime);
        }
        return null;
    }
}