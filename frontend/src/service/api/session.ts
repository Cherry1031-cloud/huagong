import { request } from '../request';

export interface SessionInfo {
  sessionId: string;
  userId: string;
  username: string;
  ip: string | null;
  userAgent: string | null;
  loginAt: string;
  lastSeenAt: string;
  expiresAt: string;
}

export interface SessionPageResult {
  records: SessionInfo[];
  total: number;
  current: number;
  size: number;
}

export interface SessionQuery {
  tenantId?: string;
  current: number;
  size: number;
}

export function fetchSessions(params: SessionQuery) {
  return request<SessionPageResult>({ url: '/system/sessions', method: 'get', params });
}

export function kickSession(sessionId: string, params: { tenantId?: string; reason?: string }) {
  return request<boolean>({
    url: `/system/sessions/${sessionId}/kick`,
    method: 'post',
    params
  });
}

export function kickUserSessions(params: { tenantId?: string; userId: string; reason?: string }) {
  return request<number>({
    url: '/system/sessions/kick-user',
    method: 'post',
    params
  });
}
