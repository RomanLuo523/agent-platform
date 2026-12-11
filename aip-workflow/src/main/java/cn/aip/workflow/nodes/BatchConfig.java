package cn.aip.workflow.nodes;

/**
 * 批处理配置 — 循环/批处理节点的运行上限与并发度。
 */
public class BatchConfig {

    private int maxRuns = 100;
    private int parallelism = 1;

    public BatchConfig() {
    }

    public BatchConfig(int maxRuns, int parallelism) {
        this.maxRuns = maxRuns;
        this.parallelism = parallelism;
    }

    public int getMaxRuns() { return maxRuns; }
    public BatchConfig setMaxRuns(int maxRuns) { this.maxRuns = maxRuns; return this; }
    public int getParallelism() { return parallelism; }
    public BatchConfig setParallelism(int parallelism) { this.parallelism = parallelism; return this; }
}