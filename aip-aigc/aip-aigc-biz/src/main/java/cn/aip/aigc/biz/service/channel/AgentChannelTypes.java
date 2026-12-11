package cn.aip.aigc.biz.service.channel;

import java.util.List;
import java.util.Map;

/**
 * 发布渠道类型注册表（批次④）：支持类型与各类型必填配置字段。
 */
public final class AgentChannelTypes {

    public static final List<String> SUPPORTED =
            List.of("FEISHU", "WECOM", "WECHAT_MP", "WECHAT_MINI", "WECHAT_KF");

    private static final Map<String, List<String>> REQUIRED_FIELDS = Map.of(
            "FEISHU", List.of("appId", "appSecret"),
            "WECOM", List.of("corpId", "agentId", "corpSecret"),
            "WECHAT_MP", List.of("appId", "appSecret"),
            "WECHAT_MINI", List.of("appId", "appSecret"),
            "WECHAT_KF", List.of("corpId", "corpSecret"));

    private AgentChannelTypes() {
    }

    public static boolean isSupported(String channelType) {
        return channelType != null && SUPPORTED.contains(channelType);
    }

    public static List<String> requiredFields(String channelType) {
        return REQUIRED_FIELDS.getOrDefault(channelType, List.of());
    }

    /** 返回缺失/空白的必填字段，全齐返回空列表。 */
    public static List<String> missingFields(String channelType, Map<String, String> config) {
        List<String> required = requiredFields(channelType);
        if (required.isEmpty()) {
            return List.of();
        }
        return required.stream()
                .filter(field -> config == null || config.get(field) == null || config.get(field).isBlank())
                .toList();
    }
}
