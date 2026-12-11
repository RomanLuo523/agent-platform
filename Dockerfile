# agent-platform 后端镜像（K8s 部署用）
# 运行层内置 ffmpeg：媒体处理插件（/v1/media/process）在容器内以 ProcessBuilder
# 调用本地 ffmpeg，K8s 多副本无状态保持（不依赖宿主机）。
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
# 父 POM 与各模块（依赖下载建议配内网镜像源加速首建）
COPY pom.xml .
COPY aip-common aip-common
COPY aip-agent-core aip-agent-core
COPY aip-auth aip-auth
COPY aip-aigc aip-aigc
COPY aip-core aip-core
COPY aip-datasource aip-datasource
COPY aip-monitor aip-monitor
COPY aip-workflow aip-workflow
COPY aip-server aip-server
RUN mvn -q package -DskipTests -T 1C

FROM eclipse-temurin:17-jre
# 媒体处理插件依赖 ffmpeg（容器内 ProcessBuilder 调用）
RUN apt-get update \
    && apt-get install -y --no-install-recommends ffmpeg \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /build/aip-server/target/aip-server-*.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
