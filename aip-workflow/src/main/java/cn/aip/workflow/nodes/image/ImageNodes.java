package cn.aip.workflow.nodes.image;

import cn.aip.workflow.nodes.BillingType;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 图像节点工厂 — 图像生成/画板/图像插件。
 */
public final class ImageNodes {

    private ImageNodes() {
    }

    public static NodeDefinition createImgGenNode(String modelId, String prompt) {
        return new NodeDefinition(NodeType.IMG_GEN)
                .setName("图像生成")
                .setDescription("文生图")
                .setBillingType(BillingType.PLUGIN)
                .addInput(ParamDef.of("modelId", ParamType.STRING, true, "图像模型 ID").setDefaultValue(modelId))
                .addInput(ParamDef.of("prompt", ParamType.STRING, true, "图像描述").setDefaultValue(prompt))
                .addInput(ParamDef.of("size", ParamType.STRING, false, "尺寸").setDefaultValue("1024x1024"))
                .addOutput(ParamDef.of("imageUrl", ParamType.IMAGE, true, "生成图像地址"));
    }

    /**
     * 画板节点 — 在底图上按元素配置合成图像。
     */
    public static NodeDefinition createCanvasNode() {
        return new NodeDefinition(NodeType.CANVAS)
                .setName("画板")
                .setDescription("在底图上合成文字与图片元素")
                .addInput(ParamDef.of("background", ParamType.IMAGE, false, "底图"))
                .addInput(ParamDef.of("elements", ParamType.ARRAY, false, "元素及其位置配置"))
                .addOutput(ParamDef.of("image", ParamType.IMAGE, true, "合成结果"));
    }

    public static NodeDefinition createImgPluginNode(String pluginId) {
        return new NodeDefinition(NodeType.IMG_PLUGIN)
                .setName("图像插件")
                .setDescription("调用图像处理插件")
                .setBillingType(BillingType.PLUGIN)
                .addInput(ParamDef.of("pluginId", ParamType.STRING, true, "插件 ID").setDefaultValue(pluginId))
                .addInput(ParamDef.of("params", ParamType.OBJECT, false, "插件入参"))
                .addOutput(ParamDef.of("image", ParamType.IMAGE, true, "处理后的图像"));
    }
}