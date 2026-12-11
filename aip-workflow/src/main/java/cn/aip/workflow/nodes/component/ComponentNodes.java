package cn.aip.workflow.nodes.component;

import cn.aip.workflow.nodes.ErrorPolicy;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 组件节点工厂 — HTTP/问答/文本处理/JSON 序列化与反序列化。
 */
public final class ComponentNodes {

    /** 问答节点等待人工回复的上限：24 小时。 */
    private static final int QUESTION_TIMEOUT_SEC = 24 * 60 * 60;

    private ComponentNodes() {
    }

    public static NodeDefinition createHttpNode(String method, String url) {
        return new NodeDefinition(NodeType.HTTP)
                .setName("HTTP 请求")
                .setDescription("调用外部 HTTP 接口")
                .addInput(ParamDef.of("method", ParamType.STRING, true, "请求方法").setDefaultValue(method))
                .addInput(ParamDef.of("url", ParamType.STRING, true, "请求地址").setDefaultValue(url))
                .addInput(ParamDef.of("headers", ParamType.OBJECT, false, "请求头"))
                .addInput(ParamDef.of("body", ParamType.OBJECT, false, "请求体"))
                .addInput(ParamDef.of("timeoutSec", ParamType.INTEGER, false, "超时秒数").setDefaultValue(30))
                .addOutput(ParamDef.of("statusCode", ParamType.INTEGER, true, "响应状态码"))
                .addOutput(ParamDef.of("body", ParamType.STRING, true, "响应体"));
    }

    /**
     * 问答节点 — Human-in-the-Loop：中断流程等待用户回答，最长 24 小时，
     * 超时按 ABORT 处理。
     */
    public static NodeDefinition createQuestionNode(String question) {
        return new NodeDefinition(NodeType.QUESTION)
                .setName("问答")
                .setDescription("向用户提问并等待回答（最长 24 小时）")
                .setInterrupt(true)
                .setErrorPolicy(ErrorPolicy.defaults()
                        .setOverallTimeoutSec(QUESTION_TIMEOUT_SEC)
                        .setFailureMode(ErrorPolicy.FailureMode.ABORT))
                .addInput(ParamDef.of("question", ParamType.STRING, true, "问题内容").setDefaultValue(question))
                .addInput(ParamDef.of("options", ParamType.ARRAY, false, "选项列表，为空则自由回答"))
                .addOutput(ParamDef.of("answer", ParamType.STRING, true, "用户回答"));
    }

    public static NodeDefinition createTextProcessNode(String template) {
        return new NodeDefinition(NodeType.TEXT_PROCESS)
                .setName("文本处理")
                .setDescription("字符串拼接或分隔（对齐 Coze 文本处理节点）")
                .addInput(ParamDef.of("operation", ParamType.STRING, true, "操作：join 拼接 / split 分隔")
                        .setDefaultValue("join"))
                .addInput(ParamDef.of("content", ParamType.OBJECT, true,
                        "拼接：内容（字符串或数组，数组以逗号连接）；分隔：待分隔字符串")
                        .setDefaultValue(template))
                .addInput(ParamDef.of("separator", ParamType.STRING, false, "分隔符（支持多字符）")
                        .setDefaultValue(","))
                .addOutput(ParamDef.of("text", ParamType.STRING, true,
                        "join=拼接后的字符串；split=分段后的数组"));
    }

    public static NodeDefinition createJsonSerializeNode() {
        return new NodeDefinition(NodeType.JSON_SERIALIZE)
                .setName("JSON 序列化")
                .setDescription("对象转 JSON 字符串")
                .addInput(ParamDef.of("value", ParamType.OBJECT, true, "待序列化对象"))
                .addOutput(ParamDef.of("json", ParamType.STRING, true, "JSON 字符串"));
    }

    public static NodeDefinition createJsonDeserializeNode() {
        return new NodeDefinition(NodeType.JSON_DESERIALIZE)
                .setName("JSON 反序列化")
                .setDescription("JSON 字符串转对象")
                .addInput(ParamDef.of("json", ParamType.STRING, true, "JSON 字符串"))
                .addOutput(ParamDef.of("value", ParamType.OBJECT, true, "解析后的对象"));
    }
    /** 图像生成节点（对齐 Coze ImageGenerate）。 */
    public static NodeDefinition createImageGenNode() {
        return new NodeDefinition(NodeType.IMAGE_GEN)
                .setName("图像生成")
                .setDescription("调用图像生成模型，根据提示词生成图片")
                .addInput(ParamDef.of("modelId", ParamType.STRING, false, "图像模型 ID（缺省取平台默认）"))
                .addInput(ParamDef.of("prompt", ParamType.STRING, true, "提示词（支持引用）"))
                .addInput(ParamDef.of("size", ParamType.STRING, false, "尺寸，如 1024x1024"))
                .addInput(ParamDef.of("n", ParamType.INTEGER, false, "张数"))
                .addOutput(ParamDef.of("url", ParamType.STRING, true, "图片 URL"));
    }
}
