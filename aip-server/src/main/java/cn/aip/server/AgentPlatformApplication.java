package cn.aip.server;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 企业级智能体平台 — 启动入口。
 *
 * <p>集成：Spring AI Alibaba Agent 工作流 + Docker 沙箱。
 */
@ConfigurationPropertiesScan("cn.aip")
// 必须用 annotationClass 限定，否则 cn.aip 下所有业务接口都会被注册成 MyBatis Mapper 代理
@MapperScan(basePackages = "cn.aip", annotationClass = Mapper.class)
@SpringBootApplication(scanBasePackages = "cn.aip")
public class AgentPlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentPlatformApplication.class, args);
    }
}