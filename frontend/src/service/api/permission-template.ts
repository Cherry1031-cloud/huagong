import { request } from '../request';

export type TemplateItemType = 'MENU' | 'BUTTON' | 'DATA_SCOPE' | 'DEPT' | 'COMPANY' | 'MOBILE';

export interface TemplateItem {
  itemType: TemplateItemType;
  itemValue: string;
}

export interface PermissionTemplate {
  id: string;
  code: string;
  name: string;
  scopeType: string;
  status: number;
  remark: string | null;
  items: TemplateItem[];
}

export interface TemplatePayload {
  code: string;
  name: string;
  scopeType: string;
  status: number;
  remark?: string | null;
  items: TemplateItem[];
}

export interface ApplyResult {
  roleId: string;
  dataScope: string;
  menuCount: number;
  deptCount: number;
  companyCount: number;
}

export function fetchPermissionTemplates(params: { tenantId?: string; keyword?: string; status?: number }) {
  return request<PermissionTemplate[]>({
    url: '/system/permission-templates',
    method: 'get',
    params
  });
}

export function fetchPermissionTemplate(id: string, tenantId?: string) {
  return request<PermissionTemplate>({
    url: `/system/permission-templates/${id}`,
    method: 'get',
    params: { tenantId }
  });
}

export function createPermissionTemplate(payload: TemplatePayload, tenantId?: string) {
  return request<string>({
    url: '/system/permission-templates',
    method: 'post',
    params: { tenantId },
    data: payload
  });
}

export function updatePermissionTemplate(id: string, payload: TemplatePayload, tenantId?: string) {
  return request<void>({
    url: `/system/permission-templates/${id}`,
    method: 'put',
    params: { tenantId },
    data: payload
  });
}

export function deletePermissionTemplate(id: string, tenantId?: string) {
  return request<void>({
    url: `/system/permission-templates/${id}`,
    method: 'delete',
    params: { tenantId }
  });
}

export function applyPermissionTemplate(id: string, roleId: string, tenantId?: string) {
  return request<ApplyResult>({
    url: `/system/permission-templates/${id}/apply`,
    method: 'post',
    params: { tenantId },
    data: { roleId }
  });
}

export interface PermissionChange {
  id: string;
  targetType: string;
  targetId: string;
  actorId: string | null;
  action: string;
  beforeJson: string | null;
  afterJson: string | null;
  ip: string | null;
  ua: string | null;
  createdAt: string;
}

export interface PermissionChangePage {
  records: PermissionChange[];
  total: number;
  current: number;
  size: number;
}

export function fetchPermissionChanges(params: {
  tenantId?: string;
  targetType?: string;
  page?: number;
  size?: number;
}) {
  return request<PermissionChangePage>({
    url: '/system/permission-changes',
    method: 'get',
    params
  });
}

export function fetchUserRoles(userId: string, tenantId?: string) {
  return request<string[]>({
    url: `/system/roles/users/${userId}`,
    method: 'get',
    params: { tenantId }
  });
}

export function assignUserRoles(userId: string, roleIds: string[], tenantId?: string) {
  return request<void>({
    url: `/system/roles/users/${userId}`,
    method: 'put',
    params: { tenantId },
    data: { roleIds }
  });
}
