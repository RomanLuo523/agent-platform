package cn.aip.auth.service;

import cn.aip.auth.domain.model.AuthUserProfile;
import cn.aip.auth.model.request.AuthLoginRequest;
import cn.aip.auth.model.response.AuthCurrentUserResponse;
import cn.aip.auth.model.response.AuthLoginResponse;
import java.util.Optional;

/**
 * 认证 Service 接口。
 *
 * @author agent-platform Team
 * @since 2026/3/24
 */
public interface AuthService {

    AuthLoginResponse login(AuthLoginRequest request);

    void logout();

    AuthCurrentUserResponse currentUser();

    Optional<AuthUserProfile> findByUserId(String userId);
}
