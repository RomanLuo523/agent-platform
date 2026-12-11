package cn.aip.aigc.biz.service.impl;

import cn.aip.aigc.biz.entity.AigcAgentApiKey;
import cn.aip.aigc.biz.mapper.AigcAgentApiKeyMapper;
import cn.aip.aigc.biz.service.AigcAgentApiKeyService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.security.SecureRandom;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.Primary;

/**
 * Agent API Key Service 实现。
 *
 * @author agent-platform Team
 * @since 2026/9/26
 */
@Primary
@Service
public class AigcAgentApiKeyServiceImpl extends ServiceImpl<AigcAgentApiKeyMapper, AigcAgentApiKey>
        implements AigcAgentApiKeyService {

    private static final char[] KEY_CHARS =
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".toCharArray();

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public AigcAgentApiKey getByApiKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            return null;
        }
        return lambdaQuery().eq(AigcAgentApiKey::getApiKey, apiKey).one();
    }

    @Override
    public String generateApiKey() {
        StringBuilder builder = new StringBuilder("sk-agent-platform-");
        for (int i = 0; i < 40; i++) {
            builder.append(KEY_CHARS[secureRandom.nextInt(KEY_CHARS.length)]);
        }
        return builder.toString();
    }

    @Override
    public void recordCall(String apiKeyId, Long inputTokens, Long outputTokens) {
        AigcAgentApiKey key = getById(apiKeyId);
        if (key == null) {
            return;
        }
        AigcAgentApiKey update = new AigcAgentApiKey();
        update.setId(apiKeyId);
        update.setCallCount((key.getCallCount() == null ? 0 : key.getCallCount()) + 1);
        update.setInputTokens(
                (key.getInputTokens() == null ? 0L : key.getInputTokens()) + (inputTokens == null ? 0L : inputTokens));
        update.setOutputTokens(
                (key.getOutputTokens() == null ? 0L : key.getOutputTokens())
                        + (outputTokens == null ? 0L : outputTokens));
        update.setLastCallTime(System.currentTimeMillis());
        updateById(update);
    }
}
