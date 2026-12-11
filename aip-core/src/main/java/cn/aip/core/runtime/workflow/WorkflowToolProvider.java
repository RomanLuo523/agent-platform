package cn.aip.core.runtime.workflow;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;

/**
 * 工作流工具化接口 — 把已发布工作流包装为 Agent 可调用的 ToolCallback。
 *
 * <p>接口在 aip-core（AgentChatRuntimeServiceImpl 消费），实现在 aip-workflow
 * （依赖运行时/编译器），避免 aip-core 反向依赖 aip-workflow。
 */
public interface WorkflowToolProvider {

    /** 把工作流列表逐个包装为工具（未发布/解析失败的跳过并告警）。 */
    List<ToolCallback> buildToolCallbacks(List<AigcWorkflow> workflows);
}
