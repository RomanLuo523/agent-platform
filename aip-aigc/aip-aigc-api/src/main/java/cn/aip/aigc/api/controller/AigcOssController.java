package cn.aip.aigc.api.controller;

import cn.aip.aigc.biz.entity.AigcOss;
import cn.aip.aigc.biz.service.AigcOssService;
import cn.aip.common.core.ApiResponse;
import cn.aip.common.core.CommonErrorCode;
import cn.aip.common.exception.BizException;
import cn.aip.common.oss.model.OssObject;
import cn.aip.common.oss.model.OssUploadRequest;
import cn.aip.common.oss.service.OssService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

/**
 * 资源文件管理控制器。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@RestController
@RequestMapping("/api/v1/aigc/oss")
@RequiredArgsConstructor
@Slf4j
public class AigcOssController {

    private static final long MAX_UPLOAD_SIZE = 20L * 1024 * 1024;

    /** 禁止上传的可执行/可脚本扩展名（小写）。 */
    private static final java.util.Set<String> BLOCKED_EXTENSIONS = java.util.Set.of(
            "html", "htm", "svg", "js", "jsp", "jspx", "php", "asp", "aspx", "exe", "bat", "sh", "cmd", "dll", "war", "jar");

    private final AigcOssService aigcOssService;
    private final OssService ossService;

    /**
     * 登录态文件下载：302 到预签名 URL（桶私有化，匿名不可直接访问）。
     */
    @GetMapping("/{id}/download")
    public ResponseEntity<Void> download(@PathVariable("id") String id) {
        AigcOss oss = aigcOssService.getById(id);
        if (oss == null) {
            throw new cn.aip.common.exception.BizException("OSS_NOT_FOUND", "文件不存在");
        }
        String url = ossService.presignDownloadUrl(oss.getFilename(), java.time.Duration.ofMinutes(10));
        return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, url)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(oss.getOriginalFilename() == null ? "file" : oss.getOriginalFilename(),
                                StandardCharsets.UTF_8)
                        .build().toString())
                .build();
    }

    @GetMapping
    public ApiResponse<List<AigcOss>> list() {
        return ApiResponse.success(aigcOssService.lambdaQuery().orderByDesc(AigcOss::getCreateTime).list());
    }

    @GetMapping("/{id}")
    public ApiResponse<AigcOss> detail(@PathVariable("id") String id) {
        return ApiResponse.success(aigcOssService.getById(id));
    }

    /**
     * 上传聊天附件，实际存储位置由 agent-platform.storage 配置决定。
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AigcOss> upload(@RequestParam("file") MultipartFile file) throws IOException {
        validateUpload(file);
        String originalFilename = resolveOriginalFilename(file);
        OssObject object = ossService.upload(new OssUploadRequest(
                originalFilename,
                file.getContentType(),
                file.getBytes(),
                Map.of("source", "chat")
        ));

        AigcOss oss = new AigcOss();
        oss.setFilename(object.objectKey());
        oss.setOriginalFilename(originalFilename);
        oss.setUrl(object.url());
        oss.setPath(object.url());
        oss.setSize(safeFileSize(object.size()));
        oss.setExt(resolveExtension(originalFilename));
        oss.setContentType(file.getContentType());
        oss.setPlatform(object.platform());
        aigcOssService.save(oss);
        log.info("上传聊天附件成功，ossId={}, originalFilename={}", oss.getId(), originalFilename);
        return ApiResponse.success(oss);
    }

    @PostMapping
    public ApiResponse<Boolean> create(@RequestBody AigcOss oss) {
        log.info("新增资源文件，filename={}", oss.getFilename());
        return ApiResponse.success(aigcOssService.save(oss));
    }

    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id, @RequestBody AigcOss oss) {
        oss.setId(id);
        log.info("更新资源文件，id={}", id);
        return ApiResponse.success(aigcOssService.updateById(oss));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> remove(@PathVariable("id") String id) {
        log.info("删除资源文件，id={}", id);
        return ApiResponse.success(aigcOssService.removeById(id));
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "上传文件不能为空");
        }
        if (file.getSize() > MAX_UPLOAD_SIZE) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "上传文件不能超过 20 MB");
        }
        String ext = resolveExtension(resolveOriginalFilename(file));
        if (!ext.isEmpty() && BLOCKED_EXTENSIONS.contains(ext)) {
            throw new BizException(CommonErrorCode.BAD_REQUEST.code(), "不允许上传该类型文件: " + ext);
        }
    }

    private String resolveOriginalFilename(MultipartFile file) {
        String filename = file.getOriginalFilename();
        if (!StringUtils.hasText(filename)) {
            return "attachment";
        }
        String normalized = filename.replace((char) 92, '/');
        return normalized.substring(normalized.lastIndexOf('/') + 1);
    }

    private String resolveExtension(String filename) {
        int index = filename.lastIndexOf('.');
        return index > -1 && index < filename.length() - 1
                ? filename.substring(index + 1).toLowerCase()
                : "";
    }

    private Integer safeFileSize(Long size) {
        if (size == null || size <= 0) {
            return 0;
        }
        return size > Integer.MAX_VALUE ? Integer.MAX_VALUE : size.intValue();
    }
}
