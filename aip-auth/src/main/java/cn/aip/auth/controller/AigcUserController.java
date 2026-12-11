package cn.aip.auth.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;

import cn.aip.auth.entity.AigcUser;
import cn.aip.auth.security.PasswordHasher;
import cn.aip.auth.service.AigcUserService;
import cn.aip.common.core.ApiResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户管理控制器。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
@SaCheckPermission("agent-platform:user:list")
@RestController
@RequestMapping("/api/v1/auth/users")
@RequiredArgsConstructor
@Slf4j
public class AigcUserController {

    private final AigcUserService aigcUserService;
    private final PasswordHasher passwordHasher;
    private final cn.aip.auth.security.LoginCryptoService loginCryptoService;

    /** 解出管理员提交的明文密码：只接受 RSA 密文，明文字段一律忽略。 */
    private String resolvePlainPassword(AigcUser user) {
        if (user.getEncryptedPassword() == null || user.getEncryptedPassword().isBlank()) {
            throw new cn.aip.common.exception.BizException("USER_PASSWORD_ENCRYPTED_REQUIRED",
                    "密码必须经 RSA 公钥加密后提交（encryptedPassword）");
        }
        return loginCryptoService.decryptPassword(user.getEncryptedPassword());
    }

    @GetMapping
    public ApiResponse<List<AigcUser>> list() {
        List<AigcUser> users = aigcUserService.lambdaQuery().orderByDesc(AigcUser::getCreateTime).list();
        // 密码永不出参（即使密文存储也不回传）
        users.forEach(u -> u.setPassword(null));
        return ApiResponse.success(users);
    }

    @GetMapping("/{id}")
    public ApiResponse<AigcUser> detail(@PathVariable("id") String id) {
        AigcUser user = aigcUserService.getById(id);
        if (user != null) {
            user.setPassword(null);
        }
        return ApiResponse.success(user);
    }

    @PostMapping
    public ApiResponse<Boolean> create(@RequestBody AigcUser user) {
        log.info("新增用户，username={}", user.getUsername());
        // 只接受 RSA 密文；请求体 password 字段一律忽略
        String plainPassword = resolvePlainPassword(user);
        if (plainPassword.length() < 8) {
            throw new cn.aip.common.exception.BizException("USER_PASSWORD_WEAK", "密码长度至少 8 位");
        }
        user.setPassword(passwordHasher.encode(plainPassword));
        user.setEncryptedPassword(null);
        return ApiResponse.success(aigcUserService.save(user));
    }

    @PutMapping("/{id}")
    public ApiResponse<Boolean> update(@PathVariable("id") String id, @RequestBody AigcUser user) {
        user.setId(id);
        // 未携带 encryptedPassword 即为「不修改密码」；携带则必须为 RSA 密文
        AigcUser existing = aigcUserService.getById(id);
        if (user.getEncryptedPassword() == null || user.getEncryptedPassword().isBlank()) {
            user.setPassword(existing == null ? null : existing.getPassword());
        } else {
            String plainPassword = resolvePlainPassword(user);
            if (plainPassword.length() < 8) {
                throw new cn.aip.common.exception.BizException("USER_PASSWORD_WEAK", "密码长度至少 8 位");
            }
            user.setPassword(passwordHasher.encode(plainPassword));
        }
        user.setEncryptedPassword(null);
        log.info("更新用户，id={}", id);
        return ApiResponse.success(aigcUserService.updateById(user));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Boolean> remove(@PathVariable("id") String id) {
        log.info("删除用户，id={}", id);
        return ApiResponse.success(aigcUserService.removeById(id));
    }
}
