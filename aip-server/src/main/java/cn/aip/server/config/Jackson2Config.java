package cn.aip.server.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Jackson 2 显式装配 — Boot 4 默认只自动装配 Jackson 3（tools.jackson），
 * 项目内部序列化（会话快照 / MCP 配置 / 模型参数）仍统一使用 Jackson 2，
 * 这里补一个应用级 ObjectMapper Bean 供注入。
 *
 * <p>HTTP 消息转换由 Boot 4 的 Jackson 3 转换器承担，两者互不干扰。</p>
 */
@Configuration
public class Jackson2Config {

    @Bean
    public ObjectMapper objectMapper() {
        return new ObjectMapper();
    }
}
