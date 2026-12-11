package cn.aip.aigc.biz.service.channel;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 渠道凭证校验状态流转自检：缺配置不触网、成功 BOUND、失败 ERROR。
 */
class AgentChannelVerifierTest {

    /** 记录调用并按预设返回/抛出的假 token 客户端。 */
    private static class FakeTokenClient implements AgentChannelTokenClient {
        final List<String> calls = new ArrayList<>();
        String token = "tok";
        RuntimeException failure;

        @Override
        public String fetchAccessToken(String channelType, Map<String, String> config) {
            calls.add(channelType);
            if (failure != null) {
                throw failure;
            }
            return token;
        }
    }

    @Test
    void unsupportedTypeMarksErrorWithoutNetworkCall() {
        FakeTokenClient client = new FakeTokenClient();
        AgentChannelVerifier verifier = new AgentChannelVerifier(client);

        AgentChannelVerifier.VerifyResult result =
                verifier.verify("API", Map.of("appId", "a", "appSecret", "b"));

        assertThat(result.bindStatus()).isEqualTo("ERROR");
        assertThat(result.bindError()).contains("API");
        assertThat(client.calls).isEmpty();
    }

    @Test
    void missingRequiredFieldsMarksErrorAndSkipsTokenClient() {
        FakeTokenClient client = new FakeTokenClient();
        AgentChannelVerifier verifier = new AgentChannelVerifier(client);

        AgentChannelVerifier.VerifyResult result =
                verifier.verify("FEISHU", Map.of("appId", "cli_a"));

        assertThat(result.bindStatus()).isEqualTo("ERROR");
        assertThat(result.bindError()).contains("appSecret");
        assertThat(client.calls).isEmpty();
    }

    @Test
    void successfulFetchMarksBoundWithoutError() {
        FakeTokenClient client = new FakeTokenClient();
        AgentChannelVerifier verifier = new AgentChannelVerifier(client);

        AgentChannelVerifier.VerifyResult result = verifier.verify(
                "FEISHU", Map.of("appId", "cli_a", "appSecret", "s"));

        assertThat(result.bindStatus()).isEqualTo("BOUND");
        assertThat(result.bindError()).isNull();
        assertThat(client.calls).containsExactly("FEISHU");
    }

    @Test
    void failedFetchMarksErrorWithMessage() {
        FakeTokenClient client = new FakeTokenClient();
        client.failure = new IllegalStateException("invalid app_id");
        AgentChannelVerifier verifier = new AgentChannelVerifier(client);

        AgentChannelVerifier.VerifyResult result = verifier.verify(
                "FEISHU", Map.of("appId", "cli_a", "appSecret", "s"));

        assertThat(result.bindStatus()).isEqualTo("ERROR");
        assertThat(result.bindError()).contains("invalid app_id");
    }
}
