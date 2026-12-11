package cn.aip.aigc.biz.service.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/**
 * 厂商 token 接口 HTTP 客户端（飞书/企业微信/微信公众号）。
 *
 * <p>仅用于发布渠道凭证校验（批次④）；消息收发回调在后续里程碑接入。</p>
 */
@Slf4j
@Component
public class HttpAgentChannelTokenClient implements AgentChannelTokenClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String FEISHU_TOKEN_URL =
            "https://open.feishu.cn/open-apis/auth/v3/tenant_access_token/internal";
    private static final String WECOM_TOKEN_URL = "https://qyapi.weixin.qq.com/cgi-bin/gettoken";
    private static final String WECHAT_MP_TOKEN_URL = "https://api.weixin.qq.com/cgi-bin/token";

    private final RestClient restClient;

    public HttpAgentChannelTokenClient() {
        // 自建实例：Boot 4 本项目 classpath 未提供 RestClient.Builder bean，不依赖容器装配
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String fetchAccessToken(String channelType, Map<String, String> config) {
        String body = switch (channelType) {
            case "FEISHU" -> restClient.post()
                    .uri(FEISHU_TOKEN_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("app_id", config.get("appId"), "app_secret", config.get("appSecret")))
                    .retrieve()
                    .body(String.class);
            case "WECOM", "WECHAT_KF" -> restClient.get()
                    .uri(UriComponentsBuilder.fromUriString(WECOM_TOKEN_URL)
                            .queryParam("corpid", config.get("corpId"))
                            .queryParam("corpsecret", config.get("corpSecret"))
                            .build()
                            .toUri())
                    .retrieve()
                    .body(String.class);
            // WECHAT_MP / WECHAT_MINI 共用公众号 token 端点
            default -> restClient.get()
                    .uri(UriComponentsBuilder.fromUriString(WECHAT_MP_TOKEN_URL)
                            .queryParam("grant_type", "client_credential")
                            .queryParam("appid", config.get("appId"))
                            .queryParam("secret", config.get("appSecret"))
                            .build()
                            .toUri())
                    .retrieve()
                    .body(String.class);
        };
        log.info("渠道凭证校验请求完成，channelType={}", channelType);
        return parseTokenResponse(channelType, body);
    }

    /** 解析厂商 token 响应，失败抛 IllegalStateException。 */
    static String parseTokenResponse(String channelType, String body) {
        JsonNode node;
        try {
            node = MAPPER.readTree(body == null ? "" : body);
        } catch (Exception ex) {
            throw new IllegalStateException("渠道响应解析失败: " + ex.getMessage());
        }
        return switch (channelType) {
            case "FEISHU" -> {
                String token = node.path("tenant_access_token").asText();
                if (node.path("code").asInt(-1) == 0 && !token.isEmpty()) {
                    yield token;
                }
                yield fail("飞书", String.valueOf(node.path("code").asInt()), node.path("msg").asText());
            }
            case "WECOM", "WECHAT_KF" -> {
                String token = node.path("access_token").asText();
                if (node.path("errcode").asInt(-1) == 0 && !token.isEmpty()) {
                    yield token;
                }
                yield fail("企业微信", node.path("errmsg").asText(), String.valueOf(node.path("errcode").asInt()));
            }
            // WECHAT_MP / WECHAT_MINI
            default -> {
                String token = node.path("access_token").asText();
                if (!token.isEmpty()) {
                    yield token;
                }
                yield fail("微信", node.path("errmsg").asText(), String.valueOf(node.path("errcode").asInt()));
            }
        };
    }

    private static String fail(String vendor, String message, String code) {
        throw new IllegalStateException(vendor + "凭证校验失败: " + message + " (code=" + code + ")");
    }
}
