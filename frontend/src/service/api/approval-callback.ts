import { request } from '../request';

export interface ApprovalCallback {
  id: string;
  instanceId: string;
  bizType: string;
  bizId: string | null;
  bizNo: string | null;
  approved: boolean;
  status: 'PENDING' | 'SENDING' | 'SENT' | 'FAILED';
  attempts: number;
  nextAttemptAt: string | null;
  lastError: string | null;
  updatedAt: string | null;
}

export interface ApprovalCallbackPage {
  records: ApprovalCallback[];
  total: number;
  current: number;
  size: number;
}

export interface ApprovalCallbackSummary {
  counts: Record<string, number>;
  failed: number;
  pending: number;
  healthy: boolean;
}

export function fetchApprovalCallbacks(params: { page: number; size: number; status?: string | null }) {
  return request<ApprovalCallbackPage>({
    url: '/approval/decision-callbacks',
    method: 'get',
    params
  });
}

export function fetchApprovalCallbackSummary() {
  return request<ApprovalCallbackSummary>({
    url: '/approval/decision-callbacks/summary',
    method: 'get'
  });
}

export function retryApprovalCallback(id: string) {
  return request<void>({ url: `/approval/decision-callbacks/${id}/retry`, method: 'post' });
}
