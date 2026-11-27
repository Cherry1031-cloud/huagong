import { request } from '../request';

/**
 * Login
 *
 * @param userName User name
 * @param password Password
 */
export function fetchLogin(userName: string, password: string, tenantCode?: string) {
  return request<Api.Auth.LoginToken>({
    url: '/auth/login',
    method: 'post',
    data: {
      userName,
      password,
      tenantCode: tenantCode || null
    }
  });
}

/** Complete login with a TOTP code or a recovery code */
export function fetchVerifyMfa(mfaToken: string, code: string) {
  return request<Api.Auth.LoginToken>({
    url: '/auth/mfa/verify',
    method: 'post',
    data: { mfaToken, code }
  });
}

/** Get two-factor authentication status */
export function fetchMfaStatus() {
  return request<Api.Auth.MfaStatus>({ url: '/auth/mfa' });
}

/** Start TOTP enrollment */
export function fetchMfaSetup() {
  return request<Api.Auth.MfaSetup>({ url: '/auth/mfa/setup', method: 'post' });
}

/** Confirm enrollment (password + code) and receive recovery codes */
export function fetchMfaEnable(code: string, password: string) {
  return request<{ codes: string[] }>({
    url: '/auth/mfa/enable',
    method: 'post',
    data: { code, password }
  });
}

/** Disable two-factor authentication */
export function fetchMfaDisable(password: string, code: string) {
  return request<void>({
    url: '/auth/mfa/disable',
    method: 'post',
    data: { password, code }
  });
}

/** Regenerate recovery codes */
export function fetchMfaRegenerateRecoveryCodes(code: string) {
  return request<{ codes: string[] }>({
    url: '/auth/mfa/recovery-codes',
    method: 'post',
    data: { code }
  });
}

export interface TenantBranding {
  code: string;
  name: string;
  logoUrl: string | null;
  themeColor: string | null;
  domain: string | null;
}

/** Public tenant branding looked up by tenant code or request host */
export function fetchTenantBranding(tenantCode?: string) {
  return request<TenantBranding>({
    url: '/public/tenant/branding',
    method: 'get',
    params: { tenantCode }
  });
}

/** Get user info */
export function fetchGetUserInfo() {
  return request<Api.Auth.UserInfo>({ url: '/auth/getUserInfo' });
}

/**
 * Refresh token
 *
 * @param refreshToken Refresh token
 */
export function fetchRefreshToken(refreshToken: string) {
  return request<Api.Auth.LoginToken>({
    url: '/auth/refreshToken',
    method: 'post',
    data: {
      refreshToken
    }
  });
}

/**
 * return custom backend error
 *
 * @param code error code
 * @param msg error message
 */
export function fetchCustomBackendError(code: string, msg: string) {
  return request({ url: '/auth/error', params: { code, msg } });
}
