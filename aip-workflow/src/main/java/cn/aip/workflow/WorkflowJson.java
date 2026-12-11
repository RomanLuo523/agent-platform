package cn.aip.workflow;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 工作流 JSON 序列化统一入口。
 *
 * <p>所有读写 definition_json 的代码一律使用 {@link #WORKFLOW_MAPPER}：
 * 节点多态（LLM 子类）依赖 NodeDefinition 上的 @JsonTypeInfo 注解生效。
 */
public final class WorkflowJson {

    public static final ObjectMapper WORKFLOW_MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    /** 序列化失败返回 null（缓存键等非关键路径用）。 */
    public static String writeValueAsStringQuietly(Object value) {
        try {
            return WORKFLOW_MAPPER.writeValueAsString(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private WorkflowJson() {
    }
}
