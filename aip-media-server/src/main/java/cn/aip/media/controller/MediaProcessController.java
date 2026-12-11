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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 媒体处理端点（FFmpeg，开源工具类能力）。
 *
 * <p>action：extract_frames（按 fps 抽帧为图片列表）/ extract_audio（提取音轨 mp3）/
 * cut（按起止时间截段）/ compress（压缩）。输入视频 URL，输出写 OSS。
 * 依赖部署机安装 ffmpeg；命令一律参数数组化调用（防注入）。</p>
 *
 * @author agent-platform Team
 * @since 2026/12/9
 */
@RestController
@RequestMapping("/v1/media")
@RequiredArgsConstructor
@Slf4j
public class MediaProcessController {

    private final OssService ossService;

    @PostMapping("/process")
    public Map<String, Object> process(@RequestBody Map<String, Object> body) {
        String action = String.valueOf(body.getOrDefault("action", "")).toLowerCase();
        String videoUrl = String.valueOf(body.getOrDefault("video", ""));
        if (videoUrl.isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "video 不能为空（视频 URL）");
        }
        Path work = null;
        try {
            work = Files.createTempDirectory("media-process-");
            Path input = work.resolve("input.mp4");
            download(videoUrl, input);

            return switch (action) {
                case "extract_frames" -> extractFrames(body, input, work);
                case "extract_audio" -> extractAudio(input, work);
                case "cut" -> cut(body, input, work);
                case "compress" -> compress(input, work);
                default -> throw new BizException(CommonErrorCode.BAD_REQUEST.code(),
                        "不支持的媒体处理动作: " + action);
            };
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("媒体处理失败，action={}", action, ex);
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "媒体处理失败: " + ex.getMessage());
        } finally {
            cleanup(work);
        }
    }

    /** 按帧率抽帧：fps 默认 1，输出为图片 URL 列表。 */
    private Map<String, Object> extractFrames(Map<String, Object> body, Path input, Path work) throws Exception {
        int fps = intOf(body, "fps", 1);
        Path frames = work.resolve("frames");
        Files.createDirectories(frames);
        ffmpeg(work, "ffmpeg", "-i", input.toString(), "-vf", "fps=" + fps,
                frames.resolve("frame_%04d.jpg").toString());
        List<String> urls = new ArrayList<>();
        try (var stream = Files.list(frames)) {
            for (Path frame : stream.sorted().toList()) {
                urls.add(upload(frame, "image/jpeg", "frame"));
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("urls", urls);
        return result;
    }

    /** 提取音轨为 mp3。 */
    private Map<String, Object> extractAudio(Path input, Path work) throws Exception {
        Path audio = work.resolve("audio.mp3");
        ffmpeg(work, "ffmpeg", "-y", "-i", input.toString(), "-vn",
                "-acodec", "libmp3lame", "-q:a", "4", audio.toString());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("url", upload(audio, "audio/mpeg", "audio"));
        return result;
    }

    /** 按起止时间截段（start/end 秒，流复制不重编码）。 */
    private Map<String, Object> cut(Map<String, Object> body, Path input, Path work) throws Exception {
        String start = String.valueOf(body.getOrDefault("start", "0"));
        String end = String.valueOf(body.getOrDefault("end", ""));
        if (end.isBlank()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "cut 需要 end（结束时间，秒）");
        }
        Path output = work.resolve("cut.mp4");
        ffmpeg(work, "ffmpeg", "-y", "-ss", start, "-to", end, "-i", input.toString(),
                "-c", "copy", output.toString());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("url", upload(output, "video/mp4", "cut"));
        return result;
    }

    /** 压缩（x264 crf 28）。 */
    private Map<String, Object> compress(Path input, Path work) throws Exception {
        Path output = work.resolve("compressed.mp4");
        ffmpeg(work, "ffmpeg", "-y", "-i", input.toString(),
                "-vcodec", "libx264", "-crf", "28", output.toString());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("url", upload(output, "video/mp4", "compressed"));
        return result;
    }

    /** 参数数组化执行 ffmpeg（防注入），失败时携带 stderr。 */
    private void ffmpeg(Path work, String... command) {
        try {
            Process process = new ProcessBuilder(command)
                    .directory(work.toFile())
                    .redirectErrorStream(false)
                    .start();
            boolean finished = process.waitFor(10, TimeUnit.MINUTES);
            if (!finished) {
                process.destroyForcibly();
                throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "ffmpeg 执行超时");
            }
            if (process.exitValue() != 0) {
                String stderr = new String(process.getErrorStream().readAllBytes());
                throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                        "ffmpeg 执行失败: " + tail(stderr, 300));
            }
        } catch (IOException ex) {
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(),
                    "ffmpeg 不可用，请确认部署机已安装 ffmpeg");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BizException(CommonErrorCode.INTERNAL_ERROR.code(), "媒体处理被中断");
        }
    }

    private void download(String url, Path target) throws IOException {
        try (InputStream in = URI.create(url).toURL().openStream()) {
            Files.copy(in, target);
        }
    }

    private String upload(Path file, String contentType, String tag) throws IOException {
        OssObject ossObject = ossService.upload(new OssUploadRequest(
                "media-" + tag + "-" + System.currentTimeMillis() + suffix(file.toString()),
                contentType,
                Files.readAllBytes(file),
                new LinkedHashMap<>(Map.of("source", "media-process"))));
        return ossObject.url();
    }

    private void cleanup(Path work) {
        if (work == null) {
            return;
        }
        try (var stream = Files.walk(work)) {
            stream.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // 清理失败不阻断主流程
                }
            });
        } catch (IOException ignored) {
            // 同上
        }
    }

    private int intOf(Map<String, Object> body, String key, int fallback) {
        Object value = body.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private String suffix(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot) : "";
    }

    private String tail(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(text.length() - max);
    }
}
