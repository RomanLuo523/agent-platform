package cn.aip.auth.security;

import cn.aip.common.core.crypto.SecretCipherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 密码哈希统一入口 — 存储 BCrypt，兼容存量 AES 密文并自动升级。
 *
 * <p>校验顺序：BCrypt 匹配 → enc: 前缀走 AES 解密比对（成功即 rehash 覆盖）。
 * 新建/重置密码一律经 {@link #encode} 产出 BCrypt。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PasswordHasher {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    private final SecretCipherService cipherService;

    /** 编码明文密码（BCrypt）。 */
    public String encode(String plain) {
        return ENCODER.encode(plain);
    }

    /**
     * 校验密码；存量 enc: 密文比对成功时返回 rehash 后的新值（调用方回写 DB 完成迁移）。
     *
     * @return 校验结果：{@code matched} 是否通过，{@code rehashed} 通过且需回写的新哈希（null 表示无需迁移）
     */
    public MatchResult verify(String stored, String plain) {
        if (stored == null || plain == null) {
            return MatchResult.fail();
        }
        // 新路径：BCrypt
        if (stored.startsWith("$2")) {
            return ENCODER.matches(plain, stored) ? MatchResult.ok() : MatchResult.fail();
        }
        // 存量路径：AES 密文（enc: 前缀）解密比对，通过则升级
        String decrypted = cipherService.decrypt(stored);
        if (plain.equals(decrypted)) {
            String rehashed = encode(plain);
            log.info("存量密码已升级为 BCrypt");
            return MatchResult.migrate(rehashed);
        }
        return MatchResult.fail();
    }

    /** 校验结果。 */
    public record MatchResult(boolean matched, String rehashed) {

        static MatchResult fail() {
            return new MatchResult(false, null);
        }

        static MatchResult ok() {
            return new MatchResult(true, null);
        }

        static MatchResult migrate(String rehashed) {
            return new MatchResult(true, rehashed);
        }
    }
}
