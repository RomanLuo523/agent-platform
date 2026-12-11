package cn.aip.auth.model.request;

import jakarta.validation.constraints.NotBlank;

/**
 * 登录请求对象。
 *
 * <p>前端用 GET /auth/public-key 下发的 RSA 公钥（OAEP-SHA256）加密密码后放
 * {@code encryptedPassword} 传输，明文密码不再被接受。
 *
 * @param username 用户名
 * @param encryptedPassword RSA 加密密码
 * @author agent-platform Team
 * @since 2026/3/24
 */
public record AuthLoginRequest(
        @NotBlank(message = "username 不能为空") String username,
        @NotBlank(message = "encryptedPassword 不能为空") String encryptedPassword
) {

    /** RSA 解密出明文密码。 */
    public String effectivePassword(cn.aip.auth.security.LoginCryptoService crypto) {
        return crypto.decryptPassword(encryptedPassword);
    }
}
