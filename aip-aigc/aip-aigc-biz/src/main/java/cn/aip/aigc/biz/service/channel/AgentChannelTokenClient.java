package cn.aip.aigc.biz.service.channel;

import java.util.Map;

/**
 * 渠道访问凭证换取客户端（按渠道类型调用厂商 token 接口）。
 */
public interface AgentChannelTokenClient {

    /** 换取访问凭证，失败抛异常。 */
    String fetchAccessToken(String channelType, Map<String, String> config);
}
