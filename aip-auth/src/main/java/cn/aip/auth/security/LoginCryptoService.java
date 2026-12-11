package cn.aip.auth.security;

import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;

/**
 * 登录密码 RSA 传输加密（OAEP-SHA256）。
 *
 * <p>密钥对进程内生成（重启轮换），前端每次登录前拉取公钥；
 * 私钥不出后端，解密失败抛出由登录校验按凭证无效处理。
 */
@Component
public class LoginCryptoService {

    private static final String CIPHER_ALGO = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";

    private final KeyPair keyPair;

    public LoginCryptoService() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            this.keyPair = generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("RSA 密钥对生成失败", ex);
        }
    }

    /** X.509 公钥（Base64），供前端 Web Crypto RSA-OAEP 使用。 */
    public String publicKeyBase64() {
        PublicKey publicKey = keyPair.getPublic();
        return Base64.getEncoder().encodeToString(publicKey.getEncoded());
    }

    /** 解密前端 RSA-OAEP(SHA-256) 加密的密码。 */
    public String decryptPassword(String encryptedBase64) {
        try {
            PrivateKey privateKey = keyPair.getPrivate();
            Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
            // 显式 MGF1=SHA-256：与 Web Crypto / openssl 对齐（SunJCE 默认 MGF1-SHA1 会解密失败）
            cipher.init(Cipher.DECRYPT_MODE, privateKey, new javax.crypto.spec.OAEPParameterSpec(
                    "SHA-256", "MGF1", java.security.spec.MGF1ParameterSpec.SHA256,
                    javax.crypto.spec.PSource.PSpecified.DEFAULT));
            byte[] plain = cipher.doFinal(Base64.getDecoder().decode(encryptedBase64));
            return new String(plain, java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalArgumentException("密码解密失败（公钥已轮换或密文非法），请刷新后重试");
        }
    }
}
