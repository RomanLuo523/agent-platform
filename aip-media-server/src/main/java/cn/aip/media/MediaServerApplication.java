package cn.aip.media;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 插件/媒体处理服务（独立部署，K8s 独立 Deployment）。
 *
 * <p>承载重计算端点：图像处理(/v1/image/process)、媒体处理(/v1/media/process，
 * 容器内置 ffmpeg)、抠图(/v1/image/matting，依赖 rembg 服务)、视频生成
 * (/v1/video/generations，大模型 API)。主服务(aip-server)不承载重计算，
 * 画布插件节点经插件执行器按配置的 URL 调用本服务。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@SpringBootApplication(scanBasePackages = {"cn.aip.media", "cn.aip.common", "cn.aip.starter"})
@ConfigurationPropertiesScan({"cn.aip.media", "cn.aip.common"})
public class MediaServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MediaServerApplication.class, args);
    }
}
