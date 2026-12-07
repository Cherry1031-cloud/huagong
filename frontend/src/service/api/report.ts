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

export function reportExportUrl(code: string, params: Record<string, string>) {
  const query = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') query.set(key, value);
  });
  const suffix = query.toString();
  return `${import.meta.env.VITE_SERVICE_BASE_URL}/reports/${code}/export${suffix ? `?${suffix}` : ''}`;
}
