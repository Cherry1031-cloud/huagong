import { request } from '../request';

export type CustomFieldType = 'TEXT' | 'NUMBER' | 'DATE' | 'SELECT' | 'BOOLEAN';

export interface CustomFieldDefinition {
  id: string;
  entityType: string;
  fieldKey: string;
  label: string;
  fieldType: CustomFieldType;
  options: string[];
  required: boolean;
  sort: number;
  status: number;
}

export interface CustomFieldPayload {
  entityType: string;
  fieldKey: string;
  label: string;
  fieldType: CustomFieldType;
  options?: string[];
  required?: boolean;
  sort?: number;
  status?: number;
}

export interface CustomFieldUpdatePayload {
  label: string;
  options?: string[];
  required?: boolean;
  sort?: number;
  status?: number;
}

export interface CustomFieldValues {
  entityType: string;
  entityId: string;
  values: Record<string, string>;
}

export function fetchCustomFieldDefinitions(entityType?: string) {
  return request<CustomFieldDefinition[]>({
    url: '/system/custom-fields',
    method: 'get',
    params: { entityType }
  });
}

export function createCustomFieldDefinition(data: CustomFieldPayload) {
  return request<string>({ url: '/system/custom-fields', method: 'post', data });
}

export function updateCustomFieldDefinition(id: string, data: CustomFieldUpdatePayload) {
  return request<void>({ url: `/system/custom-fields/${id}`, method: 'put', data });
}

export function deleteCustomFieldDefinition(id: string) {
  return request<void>({ url: `/system/custom-fields/${id}`, method: 'delete' });
}

export function fetchCustomFieldValues(entityType: string, entityId: string) {
  return request<CustomFieldValues>({
    url: '/system/custom-fields/values',
    method: 'get',
    params: { entityType, entityId }
  });
}

export function saveCustomFieldValues(entityType: string, entityId: string, values: Record<string, string>) {
  return request<void>({
    url: '/system/custom-fields/values',
    method: 'put',
    data: { entityType, entityId, values }
  });
}

export interface PrintTemplate {
  id: string;
  bizType: string;
  code: string;
  name: string;
  content: string;
  status: number;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface PrintTemplatePayload {
  bizType: string;
  code: string;
  name: string;
  content: string;
  status?: number;
}

export interface PrintRenderResult {
  html: string;
  missing: string[];
}

export function fetchPrintTemplates(bizType?: string) {
  return request<PrintTemplate[]>({
    url: '/system/print-templates',
    method: 'get',
    params: { bizType }
  });
}

export function fetchPrintTemplate(id: string) {
  return request<PrintTemplate>({ url: `/system/print-templates/${id}`, method: 'get' });
}

export function createPrintTemplate(data: PrintTemplatePayload) {
  return request<string>({ url: '/system/print-templates', method: 'post', data });
}

export function updatePrintTemplate(id: string, data: PrintTemplatePayload) {
  return request<void>({ url: `/system/print-templates/${id}`, method: 'put', data });
}

export function deletePrintTemplate(id: string) {
  return request<void>({ url: `/system/print-templates/${id}`, method: 'delete' });
}

export function renderPrintTemplate(id: string, data: Record<string, string>) {
  return request<PrintRenderResult>({
    url: `/system/print-templates/${id}/render`,
    method: 'post',
    data: { data }
  });
}
