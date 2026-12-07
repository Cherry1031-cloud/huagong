<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import {
  NButton,
  NCard,
  NDataTable,
  NDatePicker,
  NEmpty,
  NInput,
  NInputNumber,
  NMenu,
  NPagination,
  NSpin,
  NTag,
  useMessage
} from 'naive-ui';
import type { DataTableColumns, MenuOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import { fetchReportCatalog, queryReport, reportExportUrl } from '@/service/api';
import type { ReportCatalogGroup, ReportColumn, ReportDefinition } from '@/service/api';

defineOptions({
  name: 'ReportCenter'
});

const message = useMessage();

const loading = ref(false);
const catalogLoading = ref(false);
const groups = ref<ReportCatalogGroup[]>([]);
const selectedCode = ref<string | null>(null);
const selected = ref<ReportDefinition | null>(null);
const params = ref<Record<string, any>>({});
const columns = ref<ReportColumn[]>([]);
const rows = ref<unknown[][]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const exporting = ref(false);

const menuOptions = computed<MenuOption[]>(() =>
  groups.value.map(group => ({
    key: `category-${group.category}`,
    label: group.category,
    type: 'group',
    children: group.reports.map(report => ({ key: report.code, label: report.name }))
  }))
);

const tableColumns = computed<DataTableColumns<Record<string, unknown>>>(() =>
  columns.value.map(column => ({
    title: column.label,
    key: column.key,
    minWidth: 120,
    ellipsis: { tooltip: true },
    render: row => formatCell(row[column.key])
  }))
);

const tableData = computed<Record<string, unknown>[]>(() =>
  rows.value.map((values, rowIndex) => {
    const record: Record<string, unknown> = { __index: rowIndex };
    columns.value.forEach((column, index) => {
      record[column.key] = values[index];
    });
    return record;
  })
);

function rowKey(row: Record<string, unknown>) {
  return Number(row.__index);
}

const pagination = computed(() => ({
  page: page.value,
  pageSize: size.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  onChange: (value: number) => {
    page.value = value;
    load();
  },
  onUpdatePageSize: (value: number) => {
    size.value = value;
    page.value = 1;
    load();
  }
}));

function formatCell(value: unknown) {
  if (value === null || value === undefined || value === '') return '-';
  if (typeof value === 'number') return Number.isInteger(value) ? String(value) : Number(value).toFixed(2);
  return String(value);
}

function initParams(report: ReportDefinition) {
  const values: Record<string, any> = {};
  report.parameters.forEach(parameter => {
    values[parameter.key] = null;
  });
  params.value = values;
}

function collectParams(): Record<string, string> {
  const result: Record<string, string> = {};
  if (!selected.value) return result;
  selected.value.parameters.forEach(parameter => {
    const value = params.value[parameter.key];
    if (value === null || value === undefined || value === '') return;
    if (parameter.type === 'DATE') {
      result[parameter.key] = dayjs(Number(value)).format('YYYY-MM-DD');
    } else {
      result[parameter.key] = String(value).trim();
    }
  });
  return result;
}

function selectReport(code: string) {
  const report = groups.value.flatMap(group => group.reports).find(item => item.code === code);
  if (!report) return;
  selectedCode.value = code;
  selected.value = report;
  columns.value = [];
  rows.value = [];
  total.value = 0;
  page.value = 1;
  initParams(report);
  load();
}

async function loadCatalog() {
  catalogLoading.value = true;
  const { data, error } = await fetchReportCatalog();
  catalogLoading.value = false;
  if (error) {
    message.error('报表目录加载失败');
    return;
  }
  groups.value = data || [];
  const first = groups.value[0]?.reports[0];
  if (first) selectReport(first.code);
}

async function load() {
  const report = selected.value;
  if (!report) return;
  const code = report.code;
  loading.value = true;
  const { data, error } = await queryReport(code, {
    params: collectParams(),
    page: page.value,
    size: size.value
  });
  // Ignore a slower response for a report the user already switched away from.
  if (selected.value?.code !== code) return;
  loading.value = false;
  if (error) {
    message.error('报表查询失败，请检查参数');
    return;
  }
  columns.value = data.columns || [];
  rows.value = data.rows || [];
  total.value = data.total || 0;
}

function search() {
  page.value = 1;
  load();
}

async function exportExcel() {
  if (!selected.value) return;
  exporting.value = true;
  try {
    await downloadFile(reportExportUrl(selected.value.code, collectParams()), `${selected.value.name}.xlsx`);
  } catch {
    message.error('报表导出失败');
  } finally {
    exporting.value = false;
  }
}

onMounted(loadCatalog);
</script>

<template>
  <div class="report-center p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NSpin :show="catalogLoading">
        <div class="flex gap-16px">
          <div class="w-220px shrink-0 border-r border-gray-100 pr-12px">
            <div class="mb-12px px-12px text-16px font-600">报表目录</div>
            <NMenu
              :value="selectedCode || undefined"
              :options="menuOptions"
              :indent="16"
              @update:value="selectReport"
            />
            <NEmpty v-if="!groups.length && !catalogLoading" description="暂无可用报表" class="mt-24px" />
          </div>

          <div class="min-w-0 flex-1">
            <template v-if="selected">
              <div class="mb-12px flex flex-wrap items-center justify-between gap-12px">
                <div>
                  <div class="flex items-center gap-8px">
                    <span class="text-16px font-600">{{ selected.name }}</span>
                    <NTag size="small" :bordered="false">{{ selected.category }}</NTag>
                  </div>
                  <div v-if="selected.description" class="mt-4px text-12px text-gray-500">
                    {{ selected.description }}
                  </div>
                </div>
                <div class="flex items-center gap-8px">
                  <NButton :loading="loading" @click="search">查询</NButton>
                  <NButton type="primary" :loading="exporting" @click="exportExcel">导出 Excel</NButton>
                </div>
              </div>

              <div v-if="selected.parameters.length" class="mb-16px flex flex-wrap items-end gap-12px">
                <div v-for="parameter in selected.parameters" :key="parameter.key" class="w-220px">
                  <div class="mb-4px text-12px text-gray-500">
                    {{ parameter.label }}
                    <span v-if="parameter.required" class="text-red-500">*</span>
                  </div>
                  <NDatePicker
                    v-if="parameter.type === 'DATE'"
                    v-model:value="params[parameter.key]"
                    type="date"
                    clearable
                    class="w-full"
                  />
                  <NInputNumber
                    v-else-if="parameter.type === 'NUMBER'"
                    v-model:value="params[parameter.key]"
                    clearable
                    class="w-full"
                  />
                  <NInput
                    v-else
                    v-model:value="params[parameter.key]"
                    clearable
                    :placeholder="`请输入${parameter.label}`"
                  />
                </div>
              </div>

              <NDataTable
                remote
                :columns="tableColumns"
                :data="tableData"
                :loading="loading"
                :row-key="rowKey"
                :pagination="false"
                :scroll-x="900"
                size="small"
              />
              <div class="mt-12px flex items-center justify-between">
                <span class="text-12px text-gray-500">共 {{ total }} 条</span>
                <NPagination v-bind="pagination" />
              </div>
            </template>
            <NEmpty v-else description="请选择左侧报表" class="mt-48px" />
          </div>
        </div>
      </NSpin>
    </NCard>
  </div>
</template>
