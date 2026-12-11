package cn.aip.common.core.crypto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 静态字段加解密自检：round-trip、明文兼容、掩码保留。
 */
class SecretCryptoTest {

    private final SecretCipherService cipher = new SecretCipherService("");

    @Test
    void encryptDecryptRoundTrip() {
        String secret = "sk-abc123中文密钥";
        String encrypted = cipher.encrypt(secret);
        assertThat(encrypted).startsWith("enc:").isNotEqualTo(secret);
        assertThat(cipher.decrypt(encrypted)).isEqualTo(secret);
    }

    @Test
    void blankPassthrough() {
        assertThat(cipher.encrypt("")).isEqualTo("");
        assertThat(cipher.encrypt(null)).isNull();
        assertThat(cipher.decrypt(null)).isNull();
    }

    @Test
    void decryptFallsBackToPlainForLegacyRows() {
        // 存量明文（无 enc: 前缀）原样返回
        assertThat(cipher.decrypt("123456")).isEqualTo("123456");
    }

    @Test
    void tamperedCipherFallsBackRatherThanThrowing() {
        String encrypted = cipher.encrypt("secret");
        String tampered = "enc:" + encrypted.substring(4).replaceFirst("[A-Za-z]", "Z");
        // 密钥校验失败不抛异常，回退原文（保证读路径功能不中断）
        assertThat(cipher.decrypt(tampered)).isEqualTo(tampered);
    }

    @Test
    void encryptIsDeterministicSafeForReuse() {
        // 同一密文两次解密结果一致（读路径幂等）
        String encrypted = cipher.encrypt("key-value");
        assertThat(cipher.decrypt(encrypted)).isEqualTo(cipher.decrypt(encrypted));
    }

    @Test
    void maskAndResolve() {
        assertThat(SecretMasker.mask("sk-real")).isEqualTo("******");
        assertThat(SecretMasker.mask("")).isEmpty();
        assertThat(SecretMasker.mask(null)).isNull();
        // 掩码/空白 → 保留原值；真实新值 → 覆盖
        assertThat(SecretMasker.resolveIncoming("******", "sk-old")).isEqualTo("sk-old");
        assertThat(SecretMasker.resolveIncoming("", "sk-old")).isEqualTo("sk-old");
        assertThat(SecretMasker.resolveIncoming(null, "sk-old")).isEqualTo("sk-old");
        assertThat(SecretMasker.resolveIncoming("sk-new", "sk-old")).isEqualTo("sk-new");
    }
}
