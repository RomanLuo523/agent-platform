package cn.aip.aigc.biz.service.channel;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 渠道类型注册表自检：支持类型、必填字段与缺失检测。
 */
class AgentChannelTypesTest {

    @Test
    void supportsFiveChannelTypes() {
        assertThat(AgentChannelTypes.SUPPORTED)
                .containsExactly("FEISHU", "WECOM", "WECHAT_MP", "WECHAT_MINI", "WECHAT_KF");
        assertThat(AgentChannelTypes.isSupported("FEISHU")).isTrue();
        assertThat(AgentChannelTypes.isSupported("API")).isFalse();
        assertThat(AgentChannelTypes.isSupported(null)).isFalse();
    }

    @Test
    void requiredFieldsMatchChannelKind() {
        assertThat(AgentChannelTypes.requiredFields("FEISHU")).containsExactly("appId", "appSecret");
        assertThat(AgentChannelTypes.requiredFields("WECHAT_MP")).containsExactly("appId", "appSecret");
        assertThat(AgentChannelTypes.requiredFields("WECHAT_MINI")).containsExactly("appId", "appSecret");
        assertThat(AgentChannelTypes.requiredFields("WECOM")).containsExactly("corpId", "agentId", "corpSecret");
        assertThat(AgentChannelTypes.requiredFields("WECHAT_KF")).containsExactly("corpId", "corpSecret");
    }

    @Test
    void missingFieldsDetectsBlankOrNullValues() {
        assertThat(AgentChannelTypes.missingFields(
                "FEISHU", Map.of("appId", "cli_a", "appSecret", "  ")))
                .containsExactly("appSecret");
        assertThat(AgentChannelTypes.missingFields(
                "WECOM", Map.of("corpId", "c1", "agentId", "", "corpSecret", "s")))
                .containsExactly("agentId");
        assertThat(AgentChannelTypes.missingFields("FEISHU", null))
                .containsExactly("appId", "appSecret");
    }
}
