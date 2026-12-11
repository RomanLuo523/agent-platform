package cn.aip.workflow.flow;

import cn.aip.workflow.nodes.FlowType;
import cn.aip.workflow.nodes.NodeDefinition;

import java.util.ArrayList;
import java.util.List;

/**
 * 工作流定义 — 节点 + 连线的有向图。
 */
public class WorkflowDefinition {

    private String id;
    private String name;
    private String description;
    private List<NodeDefinition> nodes = new ArrayList<>();
    private List<Edge> edges = new ArrayList<>();

    public FlowType getFlowType() {
        return FlowType.WORKFLOW;
    }

    /**
     * 连线 — {@code sourcePort} 用于选择器/意图节点的多分支出口，普通节点为 null。
     */
    public static class Edge {

        private String from;
        private String to;
        private String sourcePort;

        public Edge() {
        }

        public Edge(String from, String to) {
            this.from = from;
            this.to = to;
        }

        public String getFrom() { return from; }
        public Edge setFrom(String from) { this.from = from; return this; }
        public String getTo() { return to; }
        public Edge setTo(String to) { this.to = to; return this; }
        public String getSourcePort() { return sourcePort; }
        public Edge setSourcePort(String sourcePort) { this.sourcePort = sourcePort; return this; }
    }

    public String getId() { return id; }
    public WorkflowDefinition setId(String id) { this.id = id; return this; }
    public String getName() { return name; }
    public WorkflowDefinition setName(String name) { this.name = name; return this; }
    public String getDescription() { return description; }
    public WorkflowDefinition setDescription(String description) { this.description = description; return this; }
    public List<NodeDefinition> getNodes() { return nodes; }
    public WorkflowDefinition setNodes(List<NodeDefinition> nodes) { this.nodes = nodes; return this; }
    public List<Edge> getEdges() { return edges; }
    public WorkflowDefinition setEdges(List<Edge> edges) { this.edges = edges; return this; }
}