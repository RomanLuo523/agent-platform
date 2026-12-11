package cn.aip.workflow.flow;

import cn.aip.workflow.nodes.FlowType;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;
import cn.aip.workflow.nodes.base.BaseNodes;
import cn.aip.workflow.nodes.base.LLMNodeDefinition;

import java.util.ArrayList;

/**
 * 工作流 ↔ 对话流互转。
 *
 * <p>转换规则：
 * <ul>
 *   <li>开始节点：转对话流时补上内置输出 USER_INPUT / CONVERSATION_NAME，转工作流时移除</li>
 *   <li>仅对话流可用的节点（输入输出/会话/历史/消息）：转工作流时置 {@code disabled}，
 *       节点与连线保留，便于再转回对话流时恢复</li>
 *   <li>其余节点标记为 {@link FlowType#BOTH}；LLM 的对话历史开关在工作流形态下强制关闭</li>
 * </ul>
 *
 * <p>源流程不被修改：节点经 {@link NodeDefinition#copy()} 复制，
 * 参数与连线对象本身不被转换改写，故可共享。
 */
public final class FlowConverter {

    private FlowConverter() {
    }

    public static ConversationFlowDefinition workflowToChatflow(WorkflowDefinition wf) {
        ConversationFlowDefinition cf = new ConversationFlowDefinition();
        copyHeader(wf, cf);
        for (NodeDefinition source : wf.getNodes()) {
            NodeDefinition node = source.copy();
            node.setDisabled(false);
            if (!node.getType().isChatflowOnly()) {
                node.setFlowCompatibility(FlowType.BOTH);
            }
            if (node.getType() == NodeType.START) {
                addStartParam(node, BaseNodes.START_USER_INPUT, "用户本轮输入");
                addStartParam(node, BaseNodes.START_CONVERSATION_NAME, "会话名称");
            }
            cf.getNodes().add(node);
        }
        return cf;
    }

    public static WorkflowDefinition chatflowToWorkflow(ConversationFlowDefinition cf) {
        WorkflowDefinition wf = new WorkflowDefinition();
        copyHeader(cf, wf);
        for (NodeDefinition source : cf.getNodes()) {
            NodeDefinition node = source.copy();
            if (node.getType().isChatflowOnly()) {
                node.setDisabled(true);
            } else {
                node.setDisabled(false);
                node.setFlowCompatibility(FlowType.BOTH);
                // 工作流没有会话上下文，携带对话历史无意义
                if (node instanceof LLMNodeDefinition llm) {
                    llm.setConversationHistory(false);
                }
            }
            if (node.getType() == NodeType.START) {
                node.getOutputParams().removeIf(p -> BaseNodes.START_USER_INPUT.equals(p.getName())
                        || BaseNodes.START_CONVERSATION_NAME.equals(p.getName()));
            }
            wf.getNodes().add(node);
        }
        return wf;
    }

    private static void copyHeader(WorkflowDefinition from, WorkflowDefinition to) {
        to.setId(from.getId()).setName(from.getName()).setDescription(from.getDescription());
        to.setEdges(new ArrayList<>(from.getEdges()));
    }

    /** 幂等：已存在同名输出时不再追加。 */
    private static void addStartParam(NodeDefinition start, String name, String description) {
        boolean exists = start.getOutputParams().stream().anyMatch(p -> name.equals(p.getName()));
        if (!exists) {
            start.addOutput(ParamDef.of(name, ParamType.STRING, true, description));
        }
    }
}