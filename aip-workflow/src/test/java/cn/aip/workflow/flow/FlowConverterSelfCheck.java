package cn.aip.workflow.flow;

import cn.aip.workflow.nodes.FlowType;
import cn.aip.workflow.nodes.NodeCategory;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.av.AVNodes;
import cn.aip.workflow.nodes.base.BaseNodes;
import cn.aip.workflow.nodes.base.LLMNodeDefinition;
import cn.aip.workflow.nodes.component.ComponentNodes;
import cn.aip.workflow.nodes.database.DatabaseNodes;
import cn.aip.workflow.nodes.history.HistoryNodes;
import cn.aip.workflow.nodes.image.ImageNodes;
import cn.aip.workflow.nodes.io.IONodes;
import cn.aip.workflow.nodes.knowledge.KnowledgeNodes;
import cn.aip.workflow.nodes.logic.LogicNodes;
import cn.aip.workflow.nodes.message.MessageNodes;
import cn.aip.workflow.nodes.session.SessionNodes;
import cn.aip.workflow.nodes.trigger.TriggerNodes;
import cn.aip.workflow.flow.WorkflowDefinition.Edge;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 自检 — 无测试框架依赖，直接运行：
 * <pre>java -cp &lt;classes&gt; cn.aip.workflow.flow.FlowConverterSelfCheck</pre>
 *
 * <p>覆盖两件事：全部节点类型都有工厂且分类/流程兼容性正确；流程互转保留配置且不修改源流程。
 */
public class FlowConverterSelfCheck {

    public static void main(String[] args) throws Exception {
        checkFactories();
        checkRoundTrip();
        System.out.println("FlowConverterSelfCheck OK");
    }

    /** 反射调用所有工厂方法，确认 49 种类型全覆盖。 */
    private static void checkFactories() throws Exception {
        Map<Class<?>, NodeCategory> factories = new LinkedHashMap<>();
        factories.put(BaseNodes.class, NodeCategory.BASE);
        factories.put(LogicNodes.class, NodeCategory.LOGIC);
        factories.put(IONodes.class, NodeCategory.IO);
        factories.put(KnowledgeNodes.class, NodeCategory.KNOWLEDGE);
        factories.put(DatabaseNodes.class, NodeCategory.DATABASE);
        factories.put(ComponentNodes.class, NodeCategory.COMPONENT);
        factories.put(ImageNodes.class, NodeCategory.IMAGE);
        factories.put(AVNodes.class, NodeCategory.AV);
        factories.put(SessionNodes.class, NodeCategory.SESSION);
        factories.put(HistoryNodes.class, NodeCategory.HISTORY);
        factories.put(MessageNodes.class, NodeCategory.MESSAGE);
        factories.put(TriggerNodes.class, NodeCategory.TRIGGER);

        Set<NodeType> produced = EnumSet.noneOf(NodeType.class);
        for (Map.Entry<Class<?>, NodeCategory> entry : factories.entrySet()) {
            for (Method m : entry.getKey().getDeclaredMethods()) {
                if (!Modifier.isStatic(m.getModifiers()) || !Modifier.isPublic(m.getModifiers())
                        || !NodeDefinition.class.isAssignableFrom(m.getReturnType())) {
                    continue;
                }
                Class<?>[] types = m.getParameterTypes();
                Object[] argv = new Object[types.length];
                for (int i = 0; i < types.length; i++) {
                    argv[i] = sampleArg(types[i]);
                }
                NodeDefinition node = (NodeDefinition) m.invoke(null, argv);
                String where = entry.getKey().getSimpleName() + "." + m.getName();
                require(node.getType() != null, where + ": type 为空");
                require(node.getType().getCategory() == entry.getValue(),
                        where + ": 分类不符 " + node.getType().getCategory());
                require(node.getName() != null && !node.getName().isBlank(), where + ": name 为空");
                require(node.getType().isChatflowOnly() == (node.getFlowCompatibility() == FlowType.CHATFLOW),
                        where + ": 流程兼容性与 isChatflowOnly 不一致");
                produced.add(node.getType());
            }
        }
        Set<NodeType> missing = EnumSet.allOf(NodeType.class);
        missing.removeAll(produced);
        require(missing.isEmpty(), "以下节点类型没有工厂: " + missing);
    }

    private static Object sampleArg(Class<?> type) {
        if (type == String.class) return "x";
        if (type == int.class) return 1;
        if (type == double.class) return 1.0;
        if (List.class.isAssignableFrom(type)) return new ArrayList<>(List.of("a"));
        throw new IllegalStateException("未预期的工厂参数类型: " + type);
    }

    private static void checkRoundTrip() {
        WorkflowDefinition wf = new WorkflowDefinition().setId("wf-1").setName("自检流程");
        NodeDefinition start = BaseNodes.createStartNode();
        LLMNodeDefinition llm = BaseNodes.createLLMNode("model-a", "sys", "hi")
                .setConversationHistory(true)
                .setOutputFormat(LLMNodeDefinition.OutputFormat.JSON)
                .setJsonSchema("{\"type\":\"object\"}");
        llm.addSkill(new LLMNodeDefinition.Skill("p1", LLMNodeDefinition.SkillType.PLUGIN, false));
        NodeDefinition input = IONodes.createInputNode("请补充信息");
        wf.getNodes().addAll(List.of(start, llm, input,
                IONodes.createOutputNode("{{output}}"),
                SessionNodes.createSessionCreateNode("会话"),
                BaseNodes.createEndNode("完成")));
        wf.getEdges().add(new Edge(start.getId(), llm.getId()));

        // 工作流 → 对话流
        ConversationFlowDefinition cf = FlowConverter.workflowToChatflow(wf);
        require(cf.getFlowType() == FlowType.CHATFLOW, "对话流 flowType 错误");
        require(cf.getEdges().size() == 1, "连线丢失");
        NodeDefinition cfStart = find(cf, NodeType.START);
        require(countOutput(cfStart, BaseNodes.START_USER_INPUT) == 1, "缺少 USER_INPUT");
        require(countOutput(cfStart, BaseNodes.START_CONVERSATION_NAME) == 1, "缺少 CONVERSATION_NAME");
        require(!find(cf, NodeType.INPUT).isDisabled(), "对话流中输入节点被禁用");
        LLMNodeDefinition cfLlm = (LLMNodeDefinition) find(cf, NodeType.LLM);
        require("model-a".equals(cfLlm.getModelId()) && cfLlm.getSkills().size() == 1
                && cfLlm.isConversationHistory(), "转对话流后 LLM 配置丢失");
        require(start.getOutputParams().isEmpty(), "源工作流开始节点被修改");

        // 对话流 → 工作流
        WorkflowDefinition back = FlowConverter.chatflowToWorkflow(cf);
        require(back.getFlowType() == FlowType.WORKFLOW, "工作流 flowType 错误");
        require(find(back, NodeType.START).getOutputParams().isEmpty(), "工作流开始节点仍含对话流内置参数");
        require(find(back, NodeType.INPUT).isDisabled()
                && find(back, NodeType.OUTPUT).isDisabled()
                && find(back, NodeType.SESSION_CREATE).isDisabled(), "仅对话流节点未被禁用");
        require(!find(back, NodeType.LLM).isDisabled(), "LLM 节点被误禁用");
        LLMNodeDefinition backLlm = (LLMNodeDefinition) find(back, NodeType.LLM);
        require(!backLlm.isConversationHistory(), "工作流下未关闭对话历史");
        require("model-a".equals(backLlm.getModelId()) && backLlm.getSkills().size() == 1
                && backLlm.getOutputFormat() == LLMNodeDefinition.OutputFormat.JSON
                && "{\"type\":\"object\"}".equals(backLlm.getJsonSchema()), "转工作流后 LLM 配置丢失");
        require(backLlm.getId().equals(llm.getId()), "节点 ID 未保留");
        require(!find(cf, NodeType.INPUT).isDisabled(), "源对话流节点被修改");

        // 幂等 + 禁用可恢复
        ConversationFlowDefinition again = FlowConverter.workflowToChatflow(back);
        require(countOutput(find(again, NodeType.START), BaseNodes.START_USER_INPUT) == 1, "USER_INPUT 重复追加");
        require(!find(again, NodeType.INPUT).isDisabled(), "转回对话流后未恢复启用");
        require(again.getNodes().size() == wf.getNodes().size(), "往返后节点数变化");
    }

    private static NodeDefinition find(WorkflowDefinition flow, NodeType type) {
        return flow.getNodes().stream().filter(n -> n.getType() == type).findFirst()
                .orElseThrow(() -> new AssertionError("缺少节点: " + type));
    }

    private static long countOutput(NodeDefinition node, String name) {
        return node.getOutputParams().stream().filter(p -> name.equals(p.getName())).count();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}