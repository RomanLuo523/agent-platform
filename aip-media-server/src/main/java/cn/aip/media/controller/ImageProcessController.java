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
import java.util.ArrayList;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地图像处理端点（预置"图像处理"插件的执行后端）。
 *
 * <p>挂在 /v1 层：插件节点执行器（RestClient）不带登录态，与 OpenAI
 * 兼容端点同层。入参 image 支持 dataURI 与 http(s) URL；输出写入 OSS，
 * 返回可访问 URL。仅提供不依赖厂商 CV API 的本地能力：
 * resize / rotate / crop。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@RestController
@RequestMapping("/v1/image")
@RequiredArgsConstructor
@Slf4j
public class ImageProcessController {

    private final OssService ossService;

    @PostMapping("/process")
    public Map<String, Object> process(@RequestBody Map<String, Object> body) {
        String action = String.valueOf(body.getOrDefault("action", "")).toLowerCase();
        BufferedImage image = readImage(body);
        BufferedImage result = switch (action) {
            case "resize" -> ImageOps.resize(image, intOf(body, "width"), intOf(body, "height"));
            case "rotate" -> ImageOps.rotate(image, doubleOf(body, "angle"));
            case "crop" -> ImageOps.crop(image,
                    intOf(body, "x"), intOf(body, "y"), intOf(body, "width"), intOf(body, "height"));
            case "compose" -> ImageOps.compose(image, parseTextLines(body), null);
            default -> throw new BizException(CommonErrorCode.BAD_REQUEST.code(),
                    "不支持的图像处理动作: " + action + "（支持 resize/rotate/crop/compose）");
        };
        return Map.of("url", upload(result, action));
    }

    /** 解析画板文字行：texts = [{text,x,y,size}]。 */
    private List<ImageOps.TextLine> parseTextLines(Map<String, Object> body) {
        List<ImageOps.TextLine> lines = new ArrayList<>();
        Object texts = body.get("texts");
        if (texts instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    lines.add(new ImageOps.TextLine(
                            String.valueOf(map.get("text")),
                            intOf(String.valueOf(map.get("x")), 0),
                            intOf(String.valueOf(map.get("y")), 0),
                            intOf(String.valueOf(map.get("size")), 16)));
                }
            }
        }
        return lines;
    }

    private int intOf(String raw, int fallback) {
        try {
            return Integer.parseInt(raw);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private BufferedImage readImage(Map<String, Object> body) {
        String image = String.valueOf(body.getOrDefault("image", ""));
        if (image.isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "image 不能为空（dataURI 或 http url）");
        }
        try {
            if (image.startsWith("data:")) {
                String base64 = image.substring(image.indexOf(";base64,") + ";base64,".length());
                return ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64)));
            }
            try (InputStream in = URI.create(image).toURL().openStream()) {
                return ImageIO.read(in);
            }
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "图片读取失败: " + ex.getMessage());
        }
    }

    private String upload(BufferedImage image, String action) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "jpg", out);
            OssObject ossObject = ossService.upload(new OssUploadRequest(
                    "image-" + action + "-" + System.currentTimeMillis() + ".jpg",
                    "image/jpeg",
                    out.toByteArray(),
                    new LinkedHashMap<>(Map.of("source", "image-process"))));
            return ossObject.url();
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("图像处理结果上传失败", ex);
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "图像处理结果上传失败");
        }
    }

    private int intOf(Map<String, Object> body, String key) {
        Object value = body.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "参数 " + key + " 必须为整数");
        }
    }

    private double doubleOf(Map<String, Object> body, String key) {
        Object value = body.get(key);
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "参数 " + key + " 必须为数字");
        }
    }
}
