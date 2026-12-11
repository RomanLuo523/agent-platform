package cn.aip.workflow.canvas;

import cn.aip.workflow.WorkflowJson;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 插件节点翻译自检：Coze 插件节点（type=4）的 apiParam 标识必须落成
 * 运行时可用的 pluginId/toolName 入参。
 */
class CozePluginTranslateTest {

    @Test
    void pluginApiParamMapsToPluginIdAndToolName() throws Exception {
        String canvas = """
            {
              "nodes": [
                {"id": "200001", "type": "4", "data": {"inputs": {
                  "apiParam": [
                    {"name": "apiID", "input": {"type": "literal", "content": "p1:getWeather"}},
                    {"name": "apiName", "input": {"type": "literal", "content": "getWeather"}},
                    {"name": "pluginID", "input": {"type": "literal", "content": "p1"}},
                    {"name": "pluginName", "input": {"type": "literal", "content": "天气查询"}}
                  ],
                  "inputParameters": [
                    {"name": "city", "input": {"type": "string", "value": {"type": "literal", "content": "北京"}}},
                    {"name": "cityRef", "input": {"type": "string", "value": {"type": "ref", "content": {"source": "block-output", "blockID": "100001", "name": "input"}, "rawMeta": {"type": 1}}}}
                  ]
                }}}
              ],
              "edges": [],
              "versions": {}
            }
            """;
        CozeCanvasModels.Canvas parsed = WorkflowJson.WORKFLOW_MAPPER.readValue(canvas, CozeCanvasModels.Canvas.class);
        NodeDefinition plugin = CozeCanvasTranslator.translate(parsed).getNodes().get(0);

        assertThat(plugin.getType()).isEqualTo(NodeType.PLUGIN);
        assertThat(plugin.getInputParams().stream().map(ParamDef::getName))
                .containsExactlyInAnyOrder("pluginId", "toolName", "city", "cityRef");
        assertThat(param(plugin, "pluginId").getDefaultValue()).isEqualTo("p1");
        assertThat(param(plugin, "toolName").getDefaultValue()).isEqualTo("getWeather");
        assertThat(param(plugin, "city").getDefaultValue()).isEqualTo("北京");
        // 引用形态：ref → upstreamRef（执行期从状态键取值）
        assertThat(param(plugin, "cityRef").getUpstreamRef()).isEqualTo("node.100001.input");
    }

    private ParamDef param(NodeDefinition node, String name) {
        return node.getInputParams().stream().filter(p -> name.equals(p.getName())).findFirst().orElseThrow();
    }
}
