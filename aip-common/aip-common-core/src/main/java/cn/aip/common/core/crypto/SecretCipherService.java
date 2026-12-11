package cn.aip.common.core.crypto;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 静态敏感字段加解密（AES-256-GCM）。
 *
 * <p>密钥来源：配置 {@code agent-platform.security.data-key}（Base64 的 32 字节）；
 * 未配置时首次自动生成并落盘 {@code .agent-platform-secret.key}（工作目录），重启可解密。
 * 解密失败时返回原文以兼容存量明文数据（写路径会转为密文，读路径逐步迁移）。
 */
@Component
@Slf4j
public class SecretCipherService {

    private static final String KEY_FILE = ".agent-platform-secret.key";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;

    private final SecretKey key;
    private final SecureRandom random = new SecureRandom();

    public SecretCipherService(
            @Value("${agent-platform.security.data-key:}") String configuredKey) {
        // 未配置时使用默认逻辑：自动生成并落盘 .agent-platform-secret.key（重启可解密）
        this.key = resolveKey(configuredKey);
        AesSecretTypeHandler.setCipher(this);
    }

    private SecretKey resolveKey(String configuredKey) {
        try {
            if (configuredKey != null && !configuredKey.isBlank()) {
                return new SecretKeySpec(Base64.getDecoder().decode(configuredKey.trim()), "AES");
            }
            Path keyFile = Path.of(KEY_FILE);
            if (Files.exists(keyFile)) {
                return new SecretKeySpec(Base64.getDecoder().decode(Files.readString(keyFile).trim()), "AES");
            }
            KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(256);
            String generated = Base64.getEncoder().encodeToString(generator.generateKey().getEncoded());
            Files.writeString(keyFile, generated);
            log.info("已生成静态字段加密密钥并写入 {}", keyFile.toAbsolutePath());
            return new SecretKeySpec(Base64.getDecoder().decode(generated), "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("静态字段加密密钥初始化失败", ex);
        }
    }

    /** 加密：返回 iv+密文 的 Base64。 */
    public String encrypt(String plain) {
        if (plain == null || plain.isBlank()) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherText = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + cipherText.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(cipherText, 0, out, iv.length, cipherText.length);
            return "enc:" + Base64.getEncoder().encodeToString(out);
        } catch (Exception ex) {
            throw new IllegalStateException("敏感字段加密失败", ex);
        }
    }

    /** 解密：非 enc: 前缀或解密失败时返回原文（兼容存量明文）。 */
    public String decrypt(String stored) {
        if (stored == null || !stored.startsWith("enc:")) {
            return stored;
        }
        try {
            byte[] all = Base64.getDecoder().decode(stored.substring(4));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, all, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            log.warn("敏感字段解密失败（密钥变更或数据损坏），按原文返回");
            return stored;
        }
    }
}
