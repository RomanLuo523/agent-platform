package cn.aip.workflow.nodes.executor;

import cn.aip.workflow.nodes.BatchConfig;
import cn.aip.workflow.nodes.ExecutionContext;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeExecutor;
import cn.aip.workflow.nodes.NodeType;
import lombok.Setter;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 批处理节点执行器（对齐 Coze 批处理节点）：对数组并发执行批处理体。
 *
 * <p>批处理体优先取节点内嵌块（画布 blocks + blockEdges）；未配置时回退为引用子工作流。
 * 并发钳制 ≤10、总量钳制 ≤200；失败项记 errorBody，不中断整体。</p>
 */
@Component
public class BatchNodeExecutor implements NodeExecutor {

    public static final int MAX_PARALLELISM = 10;
    public static final int MAX_TOTAL_RUNS = 200;

    @Setter
    private SubflowRunner subflowRunner;

    /** Spring 装配经 @Lazy 代理注入，打破 装配环。 */
    @org.springframework.beans.factory.annotation.Autowired
    public void setSubflowRunner(@org.springframework.context.annotation.Lazy
            @org.springframework.beans.factory.annotation.Qualifier("subflowInvoker") SubflowRunner subflowRunner) {
        this.subflowRunner = subflowRunner;
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(Math.max(2, MAX_PARALLELISM));

    @Override
    public Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx) {
        if (subflowRunner == null) {
            throw new IllegalStateException("批处理执行器未绑定子流程运行器");
        }
        List<?> items = inputs.get("items") instanceof List<?> list ? list : List.of();
        boolean inline = node.getBlocks() != null && !node.getBlocks().isEmpty();
        String workflowId = inputs.get("workflowId") == null ? null : String.valueOf(inputs.get("workflowId"));
        if (!inline && (workflowId == null || workflowId.isBlank())) {
            throw new IllegalStateException("批处理节点未配置批处理体（画布内未添加节点，也未选择批处理体工作流）");
        }
        cn.aip.workflow.flow.WorkflowDefinition body = inline ? LoopBatchSupport.toDefinition(node) : null;

        BatchConfig config = node.getBatchConfig();
        int parallelism = config != null && config.getParallelism() > 0
                ? Math.min(config.getParallelism(), MAX_PARALLELISM) : MAX_PARALLELISM;
        int maxRuns = config != null && config.getMaxRuns() > 0
                ? Math.min(config.getMaxRuns(), MAX_TOTAL_RUNS) : MAX_TOTAL_RUNS;

        List<?> bounded = items.size() > maxRuns ? items.subList(0, maxRuns) : items;
        java.util.concurrent.Semaphore semaphore = new java.util.concurrent.Semaphore(parallelism);
        List<CompletableFuture<Map<String, Object>>> futures = new ArrayList<>();
        int index = 0;
        for (Object item : bounded) {
            Map<String, Object> args = new HashMap<>();
            args.put("item", item);
            args.put("index", index);
            int currentIndex = index;
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    semaphore.acquire();
                    Map<String, Object> outputs = inline
                            ? subflowRunner.runInline(body, args, ctx)
                            : subflowRunner.runSubflow(workflowId, false, args, ctx);
                    Map<String, Object> row = new HashMap<>(outputs);
                    row.put("index", currentIndex);
                    return row;
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return LoopBatchSupport.failedRow(currentIndex, "批处理被中断");
                } catch (Exception ex) {
                    return LoopBatchSupport.failedRow(currentIndex, ex.getMessage());
                } finally {
                    semaphore.release();
                }
            }, POOL));
            index++;
        }
        List<Map<String, Object>> results = futures.stream()
                .map(CompletableFuture::join)
                .toList();
        return Map.of("results", results);
    }

    @Override
    public NodeType type() {
        return NodeType.BATCH;
    }
}
