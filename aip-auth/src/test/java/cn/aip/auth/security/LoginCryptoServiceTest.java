package cn.aip.auth.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;
import javax.crypto.Cipher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 登录密码 RSA 传输加解密自检（前端 Web Crypto RSA-OAEP-SHA256 对齐）。
 */
class LoginCryptoServiceTest {

    private final LoginCryptoService service = new LoginCryptoService();

    @Test
    void encryptDecryptRoundTripMatchesFrontendCipher() throws Exception {
        // 用后端公钥按前端等价方式加密（Java 模拟 Web Crypto RSA-OAEP-SHA256）
        String publicKeyBase64 = service.publicKeyBase64();
        var kf = java.security.KeyFactory.getInstance("RSA");
        var spec = new java.security.spec.X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64));
        var publicKey = kf.generatePublic(spec);

        String password = "123456密码!@#";
        Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        // 与前端 Web Crypto 对齐：MGF1 也用 SHA-256
        cipher.init(Cipher.ENCRYPT_MODE, publicKey, new javax.crypto.spec.OAEPParameterSpec(
                "SHA-256", "MGF1", java.security.spec.MGF1ParameterSpec.SHA256,
                javax.crypto.spec.PSource.PSpecified.DEFAULT));
        String encrypted = Base64.getEncoder().encodeToString(cipher.doFinal(password.getBytes()));

        assertThat(service.decryptPassword(encrypted)).isEqualTo(password);
    }

    @Test
    void wrongCipherTextIsRejected() {
        assertThatThrownBy(() -> service.decryptPassword("not-base64-!!!"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("刷新");
    }
}
