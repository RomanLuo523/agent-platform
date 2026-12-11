package cn.aip.workflow.runtime;

import cn.aip.workflow.nodes.ErrorPolicy;
import cn.aip.workflow.nodes.NodeDefinition;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * 节点运行包装器 — 计数/事件/轨迹/异常策略/子流程深度。
 * 由 WorkflowGraphCompiler.executeNode 在每次节点执行时经 ctx.extensions 取用；
 * 子流程（含 LOOP/BATCH 内嵌块）共享同一实例，事件与计数全程贯通。
 */
public class NodeRunner {

    private final AtomicInteger counter;
    private final int maxNodeExecutions;
    private final AtomicInteger subflowDepth = new AtomicInteger();
    private final int maxSubflowDepth = 8;
    /** 试运行 SSE 事件出口（可为 null，同步调用路径不发事件）。 */
    private final Consumer<Map<String, Object>> events;
    /** 逐节点轨迹（线程安全，供运行记录落库）。 */
    private final List<Map<String, Object>> traces;
    private String stopAfterNodeId;

    public NodeRunner(AtomicInteger counter, int maxNodeExecutions) {
        this(counter, maxNodeExecutions, null, new CopyOnWriteArrayList<>());
    }

    public NodeRunner(AtomicInteger counter, int maxNodeExecutions,
            Consumer<Map<String, Object>> events, List<Map<String, Object>> traces) {
        this.counter = counter;
        this.maxNodeExecutions = maxNodeExecutions;
        this.events = events;
        this.traces = traces == null ? new CopyOnWriteArrayList<>() : traces;
    }

    public List<Map<String, Object>> getTraces() {
        return traces;
    }

    /** 「试运行到本节点」的目标节点（null = 完整运行）。 */
    public NodeRunner setStopAfterNodeId(String nodeId) {
        this.stopAfterNodeId = nodeId;
        return this;
    }

    public boolean isStopAfter(NodeDefinition node) {
        return stopAfterNodeId != null && node != null && stopAfterNodeId.equals(node.getId());
    }

    /** 计数并检查配额。 */
    public void countNode(NodeDefinition node) {
        int current = counter.incrementAndGet();
        if (current > maxNodeExecutions) {
            throw new IllegalStateException(
                    "单次运行节点执行数超出配额上限 " + maxNodeExecutions
                            + "（含循环展开与子流程运行节点）");
        }
    }

    /** 子流程深度 +1，超限抛异常。 */
    public int enterSubflow() {
        int depth = subflowDepth.incrementAndGet();
        if (depth > maxSubflowDepth) {
            throw new IllegalStateException("子流程嵌套深度超出上限 " + maxSubflowDepth
                    + "（可能存在跨流程循环引用）");
        }
        return depth;
    }

    /** 子流程深度回退。 */
    public void exitSubflow() {
        subflowDepth.decrementAndGet();
    }

    /** 发射节点内自定义事件（如 LLM 流式增量），试运行 SSE 直推前端。 */
    public void emitNodeEvent(String nodeId, String event, Map<String, Object> data) {
        if (events == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("nodeId", nodeId);
        payload.put("event", event);
        payload.putAll(data);
        events.accept(payload);
    }

    /** 节点开始：推 node_started。 */
    public void onStart(NodeDefinition node) {
        if (node == null) {
            return;
        }
        Map<String, Object> data = base(node);
        data.put("event", "node_started");
        emit(data);
    }

    /** 节点结束：记录轨迹并推 node_finished（含输入/输出/耗时）。 */
    public void onFinish(NodeDefinition node, Map<String, Object> inputs,
            Map<String, Object> outputs, long duration) {
        if (node == null) {
            return;
        }
        Map<String, Object> data = base(node);
        data.put("event", "node_finished");
        data.put("inputs", inputs == null ? Map.of() : inputs);
        data.put("outputs", outputs == null ? Map.of() : outputs);
        data.put("duration", duration);
        record(node, "SUCCESS", inputs, outputs, duration, null);
        emit(data);
    }

    /**
     * 节点失败：记录轨迹并推 node_failed；按异常策略处理。
     * RETURN_PRESET 时返回预设输出并标记 isSuccess=false，否则向上抛出。
     */
    public Map<String, Object> onNodeError(NodeDefinition node, Map<String, Object> inputs,
            RuntimeException ex, long duration) {
        String message = ex == null ? null : ex.getMessage();
        record(node, "FAILED", inputs, null, duration, message);
        Map<String, Object> data = node == null ? new LinkedHashMap<>() : base(node);
        data.put("event", "node_failed");
        data.put("errorMessage", message);
        ErrorPolicy policy = node == null ? null : node.getErrorPolicy();
        boolean returnPreset = policy != null
                && policy.getFailureMode() == ErrorPolicy.FailureMode.RETURN_PRESET;
        data.put("handled", returnPreset);
        emit(data);
        if (returnPreset) {
            Map<String, Object> preset = policy.getPresetOutput() == null
                    ? new HashMap<>() : new HashMap<>(policy.getPresetOutput());
            preset.put("isSuccess", false);
            preset.put("errorBody", message);
            return preset;
        }
        throw ex;
    }

    private Map<String, Object> base(NodeDefinition node) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("nodeId", node.getId());
        data.put("nodeName", node.getName() == null ? node.getType().name() : node.getName());
        data.put("nodeType", node.getType() == null ? "" : node.getType().name());
        return data;
    }

    private void record(NodeDefinition node, String status, Map<String, Object> inputs,
            Map<String, Object> outputs, long duration, String errorMessage) {
        Map<String, Object> trace = base(node);
        trace.put("status", status);
        trace.put("inputs", inputs == null ? Map.of() : inputs);
        trace.put("outputs", outputs == null ? Map.of() : outputs);
        trace.put("duration", duration);
        trace.put("errorMessage", errorMessage);
        traces.add(trace);
    }

    private void emit(Map<String, Object> data) {
        if (events != null) {
            events.accept(data);
        }
    }
}
