import { request } from '../request';

/**
 * Login
 *
 * @param userName User name
 * @param password Password
 */
export function fetchLogin(userName: string, password: string, tenantCode?: string, rememberMe = true) {
  return request<Api.Auth.LoginToken>({
    url: '/auth/login',
    method: 'post',
    data: {
      userName,
      password,
      tenantCode: tenantCode || null,
      rememberMe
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

export interface WebAuthnOptions {
  challengeId: string;
  publicKey: Record<string, any>;
}

export interface WebAuthnCredential {
  id: string;
  name: string;
  createdAt: string;
  lastUsedAt: string | null;
}

export function fetchWebAuthnRegisterOptions() {
  return request<WebAuthnOptions>({ url: '/auth/webauthn/register/options', method: 'post' });
}

export function verifyWebAuthnRegister(challengeId: string, credential: unknown, name?: string) {
  return request<WebAuthnCredential>({
    url: '/auth/webauthn/register',
    method: 'post',
    data: { challengeId, credential, name }
  });
}

export function fetchWebAuthnLoginOptions(userName: string, tenantCode?: string) {
  return request<WebAuthnOptions>({
    url: '/auth/webauthn/login/options',
    method: 'post',
    data: { userName, tenantCode: tenantCode || null }
  });
}

export function verifyWebAuthnLogin(challengeId: string, credential: unknown, rememberMe = true) {
  return request<Api.Auth.LoginToken>({
    url: '/auth/webauthn/login',
    method: 'post',
    data: { challengeId, credential, rememberMe }
  });
}

export function fetchWebAuthnCredentials() {
  return request<WebAuthnCredential[]>({ url: '/auth/webauthn/credentials' });
}

export function deleteWebAuthnCredential(id: string) {
  return request<void>({ url: `/auth/webauthn/credentials/${id}`, method: 'delete' });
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
