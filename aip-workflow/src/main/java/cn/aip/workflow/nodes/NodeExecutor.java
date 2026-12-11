package cn.aip.workflow.nodes;

import java.util.Map;

/**
 * 节点执行器 — 每种 {@link NodeType} 一个实现。
 *
 * <p>inputs 为已求值的入参（字面量 defaultValue 或 upstreamRef 解析结果），
 * 返回值按 {@link NodeDefinition#getOutputParams()} 的命名写出，供下游引用。
 *
 * <p>{@link #type()} 声明本执行器支持的节点类型，供注册表按类型索引。
 */
public interface NodeExecutor {

    Map<String, Object> execute(NodeDefinition node, Map<String, Object> inputs, ExecutionContext ctx);

    /** 本执行器支持的节点类型。 */
    NodeType type();
}