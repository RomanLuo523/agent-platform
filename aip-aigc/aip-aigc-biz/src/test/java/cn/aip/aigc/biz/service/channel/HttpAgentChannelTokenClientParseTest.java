package cn.aip.aigc.biz.service.channel;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 渠道 token 响应解析自检（飞书/企业微信/微信公众号三种响应族）。
 */
class HttpAgentChannelTokenClientParseTest {

    @Test
    void parsesFeishuTenantAccessToken() {
        String token = HttpAgentChannelTokenClient.parseTokenResponse(
                "FEISHU", "{\"code\":0,\"tenant_access_token\":\"t-abc\"}");
        assertThat(token).isEqualTo("t-abc");
    }

    @Test
    void feishuErrorThrowsWithMessage() {
        assertThatThrownBy(() -> HttpAgentChannelTokenClient.parseTokenResponse(
                "FEISHU", "{\"code\":10003,\"msg\":\"invalid app_id\"}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("10003");
    }

    @Test
    void parsesWecomAccessToken() {
        assertThat(HttpAgentChannelTokenClient.parseTokenResponse(
                "WECOM", "{\"errcode\":0,\"access_token\":\"w-tok\"}")).isEqualTo("w-tok");
        assertThat(HttpAgentChannelTokenClient.parseTokenResponse(
                "WECHAT_KF", "{\"errcode\":0,\"access_token\":\"kf-tok\"}")).isEqualTo("kf-tok");
    }

    @Test
    void wecomErrorThrowsWithErrcode() {
        assertThatThrownBy(() -> HttpAgentChannelTokenClient.parseTokenResponse(
                "WECOM", "{\"errcode\":40013,\"errmsg\":\"invalid corpid\"}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid corpid");
    }

    @Test
    void parsesWechatMpAccessToken() {
        assertThat(HttpAgentChannelTokenClient.parseTokenResponse(
                "WECHAT_MP", "{\"access_token\":\"mp-tok\",\"expires_in\":7200}"))
                .isEqualTo("mp-tok");
        assertThat(HttpAgentChannelTokenClient.parseTokenResponse(
                "WECHAT_MINI", "{\"access_token\":\"mini-tok\"}")).isEqualTo("mini-tok");
    }

    @Test
    void wechatMpErrorThrowsWithErrmsg() {
        assertThatThrownBy(() -> HttpAgentChannelTokenClient.parseTokenResponse(
                "WECHAT_MP", "{\"errcode\":40013,\"errmsg\":\"invalid appid\"}"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid appid");
    }
}
