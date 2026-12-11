package cn.aip.workflow.nodes.av;

import cn.aip.workflow.nodes.BillingType;
import cn.aip.workflow.nodes.NodeDefinition;
import cn.aip.workflow.nodes.NodeType;
import cn.aip.workflow.nodes.ParamDef;
import cn.aip.workflow.nodes.ParamDef.ParamType;

/**
 * 音视频节点工厂 — 视频生成/提取音频/提取帧。
 */
public final class AVNodes {

    private AVNodes() {
    }

    public static NodeDefinition createVideoGenNode(String modelId, String prompt) {
        return new NodeDefinition(NodeType.VIDEO_GEN)
                .setName("视频生成")
                .setDescription("文生视频")
                .setBillingType(BillingType.PLUGIN)
                .addInput(ParamDef.of("modelId", ParamType.STRING, true, "视频模型 ID").setDefaultValue(modelId))
                .addInput(ParamDef.of("prompt", ParamType.STRING, true, "视频描述").setDefaultValue(prompt))
                .addInput(ParamDef.of("durationSec", ParamType.INTEGER, false, "时长秒数").setDefaultValue(5))
                .addOutput(ParamDef.of("videoUrl", ParamType.STRING, true, "生成视频地址"));
    }

    public static NodeDefinition createVideoExtractAudioNode() {
        return new NodeDefinition(NodeType.VIDEO_EXTRACT_AUDIO)
                .setName("提取音频")
                .setDescription("从视频中分离音轨")
                .addInput(ParamDef.of("videoUrl", ParamType.STRING, true, "视频地址"))
                .addOutput(ParamDef.of("audioUrl", ParamType.STRING, true, "音频地址"));
    }

    public static NodeDefinition createVideoExtractFrameNode(double timestampSec) {
        return new NodeDefinition(NodeType.VIDEO_EXTRACT_FRAME)
                .setName("提取视频帧")
                .setDescription("截取指定时间点的画面")
                .addInput(ParamDef.of("videoUrl", ParamType.STRING, true, "视频地址"))
                .addInput(ParamDef.of("timestampSec", ParamType.NUMBER, false, "时间点（秒）").setDefaultValue(timestampSec))
                .addOutput(ParamDef.of("imageUrl", ParamType.IMAGE, true, "帧图像地址"));
    }
}