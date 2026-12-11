package cn.aip.common.oss.service;

import cn.aip.common.oss.model.OssObject;
import cn.aip.common.oss.model.OssUploadRequest;

/**
 * OSS 存储服务接口。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
public interface OssService {

    /**
     * 上传文件。
     */
    OssObject upload(OssUploadRequest request);

    /**
     * 下载文件内容。
     *
     * @param objectKey 对象键
     * @return 文件字节内容
     */
    byte[] download(String objectKey);

    /**
     * 生成临时下载 URL（预签名，桶私有化后对象只能经此访问）。
     *
     * @param objectKey 对象键
     * @param ttl 有效期
     * @return 预签名 GET URL
     */
    default String presignDownloadUrl(String objectKey, java.time.Duration ttl) {
        throw new UnsupportedOperationException("当前存储实现不支持预签名下载");
    }

    /**
     * 删除文件。
     */
    boolean delete(String objectKey);
}
