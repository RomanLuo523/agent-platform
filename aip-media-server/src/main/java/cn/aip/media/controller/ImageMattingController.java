package cn.aip.media.controller;

import cn.aip.media.support.ImageOps;
import cn.aip.common.core.CommonErrorCode;
import cn.aip.common.exception.BizException;
import cn.aip.common.oss.model.OssObject;
import cn.aip.common.oss.model.OssUploadRequest;
import cn.aip.common.oss.service.OssService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 智能抠图端点（开源 rembg 服务封装，服务地址见 agent-platform.rembg.url）。
 *
 * <p>rembg 独立容器部署（danielgatis/rembg，MIT，CPU 可跑），本端点负责
 * 图片获取（URL/dataURI）→ rembg 抠图 → 结果写 OSS 返回 URL。
 * rembg 不可用时给出明确指引。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@RestController
@RequestMapping("/v1/image")
@RequiredArgsConstructor
@Slf4j
public class ImageMattingController {

    private final OssService ossService;

    @org.springframework.beans.factory.annotation.Value("${agent-platform.rembg.url:http://localhost:7000/}")
    private String rembgUrl;

    @PostMapping("/matting")
    public Map<String, Object> matting(@RequestBody Map<String, Object> body) {
        String image = String.valueOf(body.getOrDefault("image", ""));
        if (image.isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "image 不能为空（dataURI 或 http url）");
        }
        try {
            // rembg HTTP server：GET /?url=... 返回透明背景 PNG 字节；
            // dataURI 输入时先解码为原始图，经 URL 无法传递，故统一转本机可达形式后调用
            String target = image.startsWith("data:") ? toDataUrlReadable(image) : image;
            byte[] matted = rembgClient(target);
            BufferedImage result = ImageIO.read(new ByteArrayInputStream(matted));
            if (result == null) {
                throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "rembg 返回内容不是有效图片");
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(keepAlpha(result), "png", png);
            OssObject ossObject = ossService.upload(new OssUploadRequest(
                    "image-matting-" + System.currentTimeMillis() + ".png",
                    "image/png",
                    png.toByteArray(),
                    new LinkedHashMap<>(Map.of("source", "image-matting"))));
            log.info("抠图完成，输出={}", ossObject.url());
            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("url", ossObject.url());
            return resp;
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("抠图失败：{}", ex.getMessage());
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                    "抠图失败，请确认 rembg 服务已启动（docker run -d -p 7000:7000 danielgatis/rembg s -h 0.0.0.0:7000）");
        }
    }

    /** dataURI 直接作为 rembg 请求体（rembg server 同时接受 multipart/原始字节流）。 */
    private String toDataUrlReadable(String dataUri) {
        return dataUri;
    }

    /** 调 rembg server：POST 原始图片字节到 /，返回抠图结果 PNG。 */
    private byte[] rembgClient(String image) throws Exception {
        byte[] payload = resolveImageBytes(image);
        java.net.http.HttpClient client = java.net.http.HttpClient.newBuilder()
                .connectTimeout(java.time.Duration.ofSeconds(5))
                .proxy(java.net.ProxySelector.of(null))
                .build();
        java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                .uri(URI.create(trimSlash(rembgUrl)))
                .header("Content-Type", "application/octet-stream")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(payload))
                .timeout(java.time.Duration.ofSeconds(120))
                .build();
        java.net.http.HttpResponse<byte[]> response =
                client.send(request, java.net.http.HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("rembg 响应状态 " + response.statusCode());
        }
        return response.body();
    }

    private byte[] resolveImageBytes(String image) throws Exception {
        if (image.startsWith("data:")) {
            String base64 = image.substring(image.indexOf(";base64,") + ";base64,".length());
            return Base64.getDecoder().decode(base64);
        }
        try (InputStream in = URI.create(image).toURL().openStream()) {
            return in.readAllBytes();
        }
    }

    /** 抠图结果保留透明通道输出 PNG。 */
    private BufferedImage keepAlpha(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_INT_ARGB) {
            return image;
        }
        BufferedImage argb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = argb.createGraphics();
        graphics.drawImage(image, null, null);
        graphics.dispose();
        return argb;
    }

    private String trimSlash(String url) {
        String value = url == null ? "" : url.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
