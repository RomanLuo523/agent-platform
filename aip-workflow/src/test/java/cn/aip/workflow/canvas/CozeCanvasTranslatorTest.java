package cn.aip.workflow.canvas;

import cn.aip.aigc.biz.entity.AigcWorkflow;
import cn.aip.workflow.WorkflowJson;
import cn.aip.workflow.flow.WorkflowDefinition;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.executor.EndNodeExecutor;
import cn.aip.workflow.nodes.executor.StartNodeExecutor;
import cn.aip.workflow.runtime.NodeExecutorRegistry;
import cn.aip.workflow.runtime.WorkflowGraphCompiler;
import cn.aip.workflow.runtime.WorkflowRuntimeService;
import com.alibaba.cloud.ai.graph.OverAllState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Coze 画布翻译自检：用 Coze 编辑器实际保存的画布结构（node.type 为数字 ID）
 * 验证「引用变量」能从开始节点一路传到结束节点输出。
 */
class CozeCanvasTranslatorTest {

    /**
     * Coze 编辑器保存的最小画布：开始(1) → 结束(2)，结束的 output 引用开始的 input。
     * 结束节点支持两种输出形态，由 terminatePlan 决定：
     * returnVariables（返回变量，默认）/ useAnswerContent（返回文本，回答内容是模板）。
     */
    private static String canvas(String terminatePlan, String answerContent) {
        String content = answerContent == null ? ""
                : ",\n  \"content\": {\"type\": \"string\", "
                  + "\"value\": {\"type\": \"literal\", \"content\": \"%s\"}}".formatted(answerContent);
        return """
            {
              "nodes": [
                {
                  "id": "100001", "type": "1",
                  "meta": {"position": {"x": 120, "y": 220}},
                  "data": {
                    "nodeMeta": {"title": "开始"},
                    "outputs": [{"name": "input", "type": "string", "required": false}],
                    "trigger_parameters": []
                  }
                },
                {
                  "id": "100002", "type": "2",
                  "meta": {"position": {"x": 560, "y": 220}},
                  "data": {
                    "nodeMeta": {"title": "结束"},
                    "inputs": {
                      "terminatePlan": "%s",
                      "inputParameters": [
                        {"name": "output", "input": {"type": "string", "value": {
                          "type": "ref",
                          "content": {"source": "block-output", "blockID": "100001", "name": "input"},
                          "rawMeta": {"type": 1}
                        }}}
                      ]%s
                    }
                  }
                }
              ],
              "edges": [{"sourceNodeID": "100001", "targetNodeID": "100002", "sourcePortID": ""}],
              "versions": {}
            }
            """.formatted(terminatePlan, content);
    }

    private static final String CANVAS = canvas("returnVariables", null);

    private OverAllState run(String canvasJson) {
        AigcWorkflow wf = new AigcWorkflow();
        wf.setId("coze-canvas-test");
        wf.setName("Coze 画布自检");
        // 走运行时真实入口：definitionJson 是 Coze 画布 JSON，由 parseDefinitionAny 识别并翻译
        wf.setDefinitionJson(canvasJson);
        return new WorkflowRuntimeService(
                new WorkflowGraphCompiler(new NodeExecutorRegistry(List.of(
                        new StartNodeExecutor(), new EndNodeExecutor()))), null, null, 100)
                .invoke(wf, Map.of("input", "hello-from-coze-editor"), "run-1", false);
    }

    private WorkflowDefinition translate() throws Exception {
        CozeCanvasModels.Canvas canvas = WorkflowJson.WORKFLOW_MAPPER.readValue(CANVAS, CozeCanvasModels.Canvas.class);
        return CozeCanvasTranslator.translate(canvas);
    }

    @Test
    void endOutputReferencePointsToStartInput() throws Exception {
        NodeDefinition end = translate().getNodes().stream()
                .filter(n -> n.getType() == NodeType.END)
                .findFirst().orElseThrow();

        assertThat(end.getInputParams()).hasSize(1);
        assertThat(end.getInputParams().get(0).getName()).isEqualTo("output");
        assertThat(end.getInputParams().get(0).getUpstreamRef()).isEqualTo("node.100001.input");
    }

    @Test
    void runCarriesStartInputToReferencedEndOutput() throws Exception {
        OverAllState state = run(CANVAS);

        assertThat(state.value("node.100001.input").orElse(null)).isEqualTo("hello-from-coze-editor");
        assertThat(state.value("node.100002.output").orElse(null)).isEqualTo("hello-from-coze-editor");
    }

    /** 返回文本：回答内容是模板，{{变量名}} 引用结束节点自己的输出变量（已求值）。 */
    @Test
    void answerContentRendersTemplateOverOutputVariables() throws Exception {
        OverAllState state = run(canvas("useAnswerContent", "结果：{{output}}！"));

        assertThat(state.value("node.100002.output").orElse(null)).isEqualTo("结果：hello-from-coze-editor！");
    }

    /** LLM 节点：modleName（Coze 上游拼写，前后端一致）映射到运行时 modelId。 */
    @Test
    void llmModleNameMapsToModelId() throws Exception {
        String canvas = """
            {
              "nodes": [
                {"id": "100001", "type": "1", "data": {"outputs": [{"name": "input", "type": "string"}]}},
                {"id": "100002", "type": "3", "data": {
                  "inputs": {"llmParam": [
                    {"name": "modleName", "input": {"type": "string", "value": {"type": "literal", "content": "deepseek-flash"}}},
                    {"name": "prompt", "input": {"type": "string", "value": {"type": "literal", "content": "你好"}}}
                  ]}
                }}
              ],
              "edges": [],
              "versions": {}
            }
            """;
        CozeCanvasModels.Canvas parsed = WorkflowJson.WORKFLOW_MAPPER.readValue(canvas, CozeCanvasModels.Canvas.class);
        WorkflowDefinition def = CozeCanvasTranslator.translate(parsed);
        cn.aip.workflow.nodes.base.LLMNodeDefinition llm = (cn.aip.workflow.nodes.base.LLMNodeDefinition) def.getNodes().stream()
                .filter(n -> n.getType() == NodeType.LLM).findFirst().orElseThrow();
        assertThat(llm.getModelId()).isEqualTo("deepseek-flash");
        assertThat(llm.getUserPrompt()).isEqualTo("你好");
    }

    /** 返回变量模式下回答内容不参与输出（与 Coze 一致）。 */
    @Test
    void answerContentIsIgnoredInReturnVariablesMode() throws Exception {
        OverAllState state = run(canvas("returnVariables", "不应出现：{{output}}"));

        assertThat(state.value("node.100002.output").orElse(null)).isEqualTo("hello-from-coze-editor");
    }
}
