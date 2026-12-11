package cn.aip.core.runtime.memory;

import cn.aip.aigc.biz.entity.AigcMessage;
import cn.aip.aigc.biz.service.AigcMessageService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 会话短期记忆（Redis 层，参照 OpenViking Session 消息管理）。
 *
 * <p>写路径：消息落库后同步推入 Redis（最新在尾）并裁剪至窗口容量；
 * 读路径：优先读 Redis，缺失/不足时回源 MySQL 最近 N 条并回填（cache-aside）。
 * 多节点无状态：Redis/MySQL 均为中间件，服务本身不持有状态。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/8
 */
@Slf4j
@Service
public class ConversationMemoryService {

    /** 短期记忆窗口：上下文带入的最近消息条数（与历史窗口一致）。 */
    public static final int WINDOW = 20;
    private static final Duration TTL = Duration.ofDays(7);
    private static final String KEY_PREFIX = "aip:conv:history:";

    private final StringRedisTemplate redisTemplate;
    private final AigcMessageService aigcMessageService;
    private final ObjectMapper objectMapper;

    public ConversationMemoryService(
            org.springframework.beans.factory.ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            AigcMessageService aigcMessageService,
            ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplateProvider.getIfAvailable();
        this.aigcMessageService = aigcMessageService;
        this.objectMapper = objectMapper;
    }

    /** 窗口消息（角色+内容）。 */
    public record WindowMessage(String role, String message) {
    }

    private String key(String conversationId) {
        return KEY_PREFIX + conversationId;
    }

    /** 写路径：消息落库后同步推入 Redis 短期记忆（Redis 不可用时静默降级）。 */
    public void append(String conversationId, String role, String message) {
        if (redisTemplate == null || !hasText(conversationId) || !hasText(message)) {
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(new WindowMessage(role, message));
            String key = key(conversationId);
            redisTemplate.opsForList().rightPush(key, payload);
            redisTemplate.opsForList().trim(key, -WINDOW, -1);
            redisTemplate.expire(key, TTL);
        } catch (Exception ex) {
            log.warn("写入会话短期记忆失败，conversationId={}：{}", conversationId, ex.getMessage());
        }
    }

    /** 读路径：优先 Redis；缺失/不足时回源 MySQL 最近 limit 条并回填。 */
    public List<WindowMessage> recent(String conversationId, int limit) {
        if (!hasText(conversationId) || limit <= 0) {
            return List.of();
        }
        List<WindowMessage> cached = readFromRedis(conversationId, limit);
        if (cached != null && cached.size() >= limit) {
            return cached;
        }
        List<WindowMessage> fromDb = loadFromDatabase(conversationId, limit);
        if (fromDb.isEmpty()) {
            return cached == null ? List.of() : cached;
        }
        writeBack(conversationId, fromDb);
        return fromDb;
    }

    private List<WindowMessage> readFromRedis(String conversationId, int limit) {
        if (redisTemplate == null) {
            return null;
        }
        try {
            List<String> cached = redisTemplate.opsForList().range(key(conversationId), -limit, -1);
            if (cached == null || cached.isEmpty()) {
                return null;
            }
            List<WindowMessage> messages = new ArrayList<>();
            for (String payload : cached) {
                messages.add(objectMapper.readValue(payload, WindowMessage.class));
            }
            return messages;
        } catch (Exception ex) {
            log.warn("读取会话短期记忆失败，回源数据库，conversationId={}：{}", conversationId, ex.getMessage());
            return null;
        }
    }

    /** SQL 层 limit 下推：只取最近 limit 条，不再全表拉取。 */
    private List<WindowMessage> loadFromDatabase(String conversationId, int limit) {
        Page<AigcMessage> page = new Page<>(1, limit);
        List<AigcMessage> records = aigcMessageService.lambdaQuery()
                .eq(AigcMessage::getConversationId, conversationId)
                .orderByDesc(AigcMessage::getCreateTime)
                .page(page)
                .getRecords();
        java.util.Collections.reverse(records);
        if (records.isEmpty()) {
            return List.of();
        }
        List<WindowMessage> messages = new ArrayList<>();
        for (AigcMessage record : records) {
            if (hasText(record.getMessage())) {
                messages.add(new WindowMessage(
                        record.getRole() == null ? "" : record.getRole().toLowerCase(),
                        record.getMessage()));
            }
        }
        return messages;
    }

    private void writeBack(String conversationId, List<WindowMessage> messages) {
        if (redisTemplate == null || messages.isEmpty()) {
            return;
        }
        try {
            String key = key(conversationId);
            List<String> payloads = messages.stream()
                    .map(m -> {
                        try {
                            return objectMapper.writeValueAsString(m);
                        } catch (Exception ex) {
                            return null;
                        }
                    })
                    .filter(java.util.Objects::nonNull)
                    .toList();
            redisTemplate.delete(key);
            redisTemplate.opsForList().rightPushAll(key, payloads);
            redisTemplate.opsForList().trim(key, -WINDOW, -1);
            redisTemplate.expire(key, TTL);
        } catch (Exception ex) {
            log.warn("回填会话短期记忆失败，conversationId={}：{}", conversationId, ex.getMessage());
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
