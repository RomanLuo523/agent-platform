package cn.aip.aigc.biz.service.channel;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 渠道凭证校验：产出 bind_status/bind_error 状态流转。
 */
@Component
public class AgentChannelVerifier {

    private final AgentChannelTokenClient tokenClient;

    public AgentChannelVerifier(AgentChannelTokenClient tokenClient) {
        this.tokenClient = tokenClient;
    }

    public VerifyResult verify(String channelType, Map<String, String> config) {
        if (!AgentChannelTypes.isSupported(channelType)) {
            return new VerifyResult("ERROR", "不支持的渠道类型: " + channelType);
        }
        List<String> missing = AgentChannelTypes.missingFields(channelType, config);
        if (!missing.isEmpty()) {
            return new VerifyResult("ERROR", "缺少必填配置: " + String.join("、", missing));
        }
        try {
            tokenClient.fetchAccessToken(channelType, config);
            return new VerifyResult("BOUND", null);
        } catch (Exception ex) {
            return new VerifyResult("ERROR", ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
        }
    }

    /** 校验结果。 */
    public record VerifyResult(String bindStatus, String bindError) {
    }
}
