import { baseRequestClient, requestClient } from '#/api/request';

export namespace AuthApi {
  /** 登录接口参数 */
  export interface LoginParams {
    password?: string;
    username?: string;
  }

  /** 登录接口返回值 */
  export interface LoginResult {
    accessToken: string;
    tokenName: string;
  }

  export interface BackendAuthCurrentUserResponse {
    displayName?: string;
    permissions?: string[];
    roles?: string[];
    tenantId?: string;
    userId: string;
    username: string;
  }

  export interface BackendAuthLoginResponse extends BackendAuthCurrentUserResponse {
    tokenName?: string;
    tokenValue: string;
  }

  export interface RefreshTokenResult {
    data: string;
    status: number;
  }
}

/**
 * 登录密码 RSA-OAEP(SHA-256) 加密：拉取后端公钥 → Web Crypto 加密 → Base64。
 * 与后端 LoginCryptoService 的 OAEPWithSHA-256AndMGF1Padding 匹配。
 */
export async function encryptPassword(password: string): Promise<string> {
  const publicKeyBase64 = await requestClient.get<string>('/v1/auth/public-key');
  const der = Uint8Array.from(atob(publicKeyBase64), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey(
    'spki',
    der.buffer as ArrayBuffer,
    { hash: 'SHA-256', name: 'RSA-OAEP' },
    false,
    ['encrypt'],
  );
  const encrypted = await crypto.subtle.encrypt(
    { name: 'RSA-OAEP' },
    key,
    new TextEncoder().encode(password),
  );
  return btoa(String.fromCharCode(...new Uint8Array(encrypted)));
}

/**
 * 登录（密码加密传输）
 */
export async function loginApi(data: AuthApi.LoginParams) {
  const encryptedPassword =
    data.password ? await encryptPassword(data.password) : '';
  const response = await requestClient.post<AuthApi.BackendAuthLoginResponse>(
    '/v1/auth/login',
    {
      encryptedPassword,
      password: '',
      username: data.username,
    },
  );
  return {
    accessToken: response.tokenValue,
    tokenName: response.tokenName || 'Authorization',
  };
}

/**
 * 刷新accessToken
 */
export async function refreshTokenApi() {
  return baseRequestClient.post<AuthApi.RefreshTokenResult>(
    '/v1/auth/refresh',
    {
      withCredentials: true,
    },
  );
}

/**
 * 退出登录
 */
export async function logoutApi() {
  return requestClient.post<boolean>('/v1/auth/logout');
}

/**
 * 获取用户权限码
 */
export async function getAccessCodesApi() {
  const response =
    await requestClient.get<AuthApi.BackendAuthCurrentUserResponse>(
      '/v1/auth/me',
    );
  return response.permissions ?? [];
}
