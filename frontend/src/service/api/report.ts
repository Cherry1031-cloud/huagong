import { request } from '../request';

export interface ReportParameter {
  key: string;
  label: string;
  type: 'STRING' | 'NUMBER' | 'DATE';
  required: boolean;
}

export interface ReportDefinition {
  code: string;
  name: string;
  category: string;
  description: string | null;
  parameters: ReportParameter[];
}

export interface ReportCatalogGroup {
  category: string;
  reports: ReportDefinition[];
}

export interface ReportColumn {
  key: string;
  label: string;
}

export interface ReportQueryResult {
  columns: ReportColumn[];
  rows: unknown[][];
  total: number;
  page: number;
  size: number;
}

export interface ReportQueryPayload {
  params: Record<string, string>;
  page: number;
  size: number;
}

export function fetchReportCatalog() {
  return request<ReportCatalogGroup[]>({ url: '/reports/catalog', method: 'get' });
}

export function queryReport(code: string, data: ReportQueryPayload) {
  return request<ReportQueryResult>({ url: `/reports/${code}/query`, method: 'post', data });
}

export interface ReportAggregateResult {
  columns: ReportColumn[];
  rows: unknown[][];
  groups: number;
  sourceTotal: number;
  scannedRows: number;
  truncated: boolean;
}

export function aggregateReport(
  code: string,
  data: { params: Record<string, string>; dimension: string; metric: string }
) {
  return request<ReportAggregateResult>({ url: `/reports/${code}/aggregate`, method: 'post', data });
}

export function reportExportUrl(code: string, params: Record<string, string>) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') query.set(key, value);
  });
  const suffix = query.toString();
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/reports/${code}/export${suffix ? `?${suffix}` : ''}`;
}

export interface CustomReportSourceColumn {
  key: string;
  label: string;
  type: 'STRING' | 'NUMBER' | 'DATE';
  operators: string[];
}

export interface CustomReportJoin {
  key: string;
  label: string;
  columns: CustomReportSourceColumn[];
}

export interface CustomReportSource {
  key: string;
  label: string;
  columns: CustomReportSourceColumn[];
  joins: CustomReportJoin[];
}

export interface CustomReportFilter {
  field: string;
  operator: string;
  value: string;
}

export interface CustomReportComputedField {
  key: string;
  label: string;
  expression: string;
}

export interface CustomReportDefinition {
  id: string;
  name: string;
  sourceKey: string;
  sourceLabel: string;
  joinKey: string | null;
  joinLabel: string | null;
  fields: CustomReportSourceColumn[];
  filters: CustomReportFilter[];
  computedFields: CustomReportComputedField[];
  ownerId: string;
  shared: boolean;
  status: number;
  updatedAt: string;
}

export interface CustomReportSavePayload {
  name: string;
  sourceKey: string;
  joinKey: string | null;
  fields: string[];
  filters: CustomReportFilter[];
  computedFields: CustomReportComputedField[];
  shared: boolean;
  status?: number;
}

export function fetchCustomReportSources() {
  return request<CustomReportSource[]>({ url: '/reports/custom/sources', method: 'get' });
}

export function fetchCustomReports() {
  return request<CustomReportDefinition[]>({ url: '/reports/custom', method: 'get' });
}

export function createCustomReport(data: CustomReportSavePayload) {
  return request<string>({ url: '/reports/custom', method: 'post', data });
}

export function updateCustomReport(id: string, data: CustomReportSavePayload) {
  return request<void>({ url: `/reports/custom/${id}`, method: 'put', data });
}

export function deleteCustomReport(id: string) {
  return request<void>({ url: `/reports/custom/${id}`, method: 'delete' });
}

export function queryCustomReport(id: string, page: number, size: number, params: Record<string, string> = {}) {
  return request<ReportQueryResult>({
    url: `/reports/custom/${id}/query`,
    method: 'post',
    data: { params, page, size }
  });
}

export function customReportExportUrl(id: string) {
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/reports/custom/${id}/export`;
}
