<script setup lang="ts">
import { computed, h, onMounted, ref, watch } from 'vue';
import {
  NAlert,
  NButton,
  NCard,
  NDataTable,
  NDatePicker,
  NEmpty,
  NInput,
  NInputNumber,
  NMenu,
  NModal,
  NPagination,
  NRadioButton,
  NRadioGroup,
  NSelect,
  NSpace,
  NSpin,
  NTag,
  useMessage
} from 'naive-ui';
import type { DataTableColumns, MenuOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  aggregateReport,
  createReportSubscription,
  deleteReportSubscription,
  fetchReportCatalog,
  fetchReportSubscriptions,
  queryReport,
  reportExportUrl,
  runReportSubscription
} from '@/service/api';
import type { ReportSubscription, ReportCatalogGroup, ReportColumn, ReportDefinition } from '@/service/api';
import ReportChart from './components/report-chart.vue';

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

const subscriptionVisible = ref(false);
const subscriptions = ref<ReportSubscription[]>([]);
const subscriptionTitle = ref('');
const subscriptionCron = ref('0 0 8 * * *');
const subscriptionSaving = ref(false);

async function openSubscriptions() {
  subscriptionVisible.value = true;
  subscriptionTitle.value = selected.value ? `${selected.value.name}订阅` : '报表订阅';
  const { data } = await fetchReportSubscriptions();
  subscriptions.value = data || [];
}

async function saveSubscription() {
  if (!selected.value || !subscriptionTitle.value.trim()) {
    message.warning('请填写订阅名称');
    return;
  }
  subscriptionSaving.value = true;
  const res = await createReportSubscription({
    reportCode: selected.value.code,
    title: subscriptionTitle.value.trim(),
    cronExpression: subscriptionCron.value.trim(),
    params: Object.fromEntries(Object.entries(collectParams()).map(([key, value]) => [key, String(value ?? '')]))
  });
  subscriptionSaving.value = false;
  if (res.error) return;
  message.success('订阅已创建，到期会在通知中心提示');
  await openSubscriptions();
}

async function runSubscription(row: ReportSubscription) {
  const res = await runReportSubscription(row.id);
  if (!res.error) message.success('已生成一条订阅通知');
}

async function removeSubscription(row: ReportSubscription) {
  const res = await deleteReportSubscription(row.id);
  if (!res.error) await openSubscriptions();
}

const subscriptionColumns: DataTableColumns<ReportSubscription> = [
  { title: '名称', key: 'title', minWidth: 160 },
  { title: '报表', key: 'reportCode', width: 180 },
  { title: 'Cron', key: 'cronExpression', width: 150 },
  { title: '最近运行', key: 'lastRunAt', width: 170, render: row => row.lastRunAt || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 140,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(NButton, { size: 'small', onClick: () => runSubscription(row) }, { default: () => '立即运行' }),
            h(
              NButton,
              { size: 'small', type: 'error', ghost: true, onClick: () => removeSubscription(row) },
              { default: () => '删除' }
            )
          ]
        }
      )
  }
];

const viewMode = ref<'table' | 'chart'>('table');
const chartType = ref('line');
const dimensionKey = ref<string | null>(null);
const metricKey = ref<string | null>(null);
const chartLoading = ref(false);
const chartRows = ref<unknown[][]>([]);
const chartTotal = ref(0);
const chartScanned = ref(0);
let chartRequestId = 0;

const chartTypeOptions = [
  { label: '折线图', value: 'line' },
  { label: '柱状图', value: 'bar' },
  { label: '饼图', value: 'pie' }
];

const chartSourceRows = computed(() => (viewMode.value === 'chart' ? chartRows.value : rows.value));

const numericColumnKeys = computed(() =>
  columns.value
    .filter((_column, index) => chartSourceRows.value.some(row => typeof row[index] === 'number'))
    .map(column => column.key)
);

const dimensionOptions = computed(() => columns.value.map(column => ({ label: column.label, value: column.key })));

const metricOptions = computed(() =>
  columns.value
    .filter(column => numericColumnKeys.value.includes(column.key))
    .map(column => ({ label: column.label, value: column.key }))
);

const chartTruncated = ref(false);

const chartSummary = computed(() => {
  if (chartLoading.value) return '正在汇总…';
  if (chartTruncated.value) {
    return `已汇总 ${chartScanned.value} / 共 ${chartTotal.value} 行（超出服务端扫描上限）`;
  }
  return `服务端汇总 ${chartTotal.value} 行，共 ${chartRows.value.length} 个分组`;
});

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

function prepareChartSelectors() {
  if (!columns.value.some(column => column.key === dimensionKey.value)) {
    dimensionKey.value = columns.value[0]?.key || null;
  }
  if (!numericColumnKeys.value.includes(metricKey.value || '')) {
    metricKey.value = numericColumnKeys.value[0] || null;
  }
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
  chartRows.value = [];
  chartTotal.value = 0;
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
  if (viewMode.value === 'chart') {
    await loadChartRows();
    return;
  }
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
  prepareChartSelectors();
}

async function loadChartRows() {
  const report = selected.value;
  if (!report || !dimensionKey.value || !metricKey.value) return;
  const code = report.code;
  const queryParams = collectParams();
  const dimension = dimensionKey.value;
  const metric = metricKey.value;
  const requestId = ++chartRequestId;
  chartLoading.value = true;
  chartRows.value = [];
  chartTotal.value = 0;
  chartScanned.value = 0;
  chartTruncated.value = false;

  try {
    const { data, error } = await aggregateReport(code, {
      params: queryParams,
      dimension,
      metric
    });
    if (requestId !== chartRequestId || selected.value?.code !== code) return;
    if (error) {
      message.error('图表聚合失败，请检查参数');
      return;
    }
    columns.value = data.columns || [];
    chartRows.value = data.rows || [];
    chartTotal.value = data.sourceTotal || 0;
    chartScanned.value = data.scannedRows || 0;
    chartTruncated.value = Boolean(data.truncated);
    prepareChartSelectors();
  } finally {
    if (requestId === chartRequestId) chartLoading.value = false;
  }
}

function search() {
  page.value = 1;
  load();
}

watch(viewMode, mode => {
  if (mode === 'chart') loadChartRows();
  else load();
});

watch([dimensionKey, metricKey], () => {
  if (viewMode.value === 'chart') loadChartRows();
});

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

              <div v-if="columns.length" class="mb-12px flex flex-wrap items-center gap-8px">
                <NRadioGroup v-model:value="viewMode" size="small">
                  <NRadioButton value="table">表格</NRadioButton>
                  <NRadioButton value="chart">图表</NRadioButton>
                </NRadioGroup>
                <template v-if="viewMode === 'chart'">
                  <NSelect
                    v-model:value="chartType"
                    :options="chartTypeOptions"
                    class="chart-type w-110px"
                    size="small"
                  />
                  <NSelect
                    v-model:value="dimensionKey"
                    :options="dimensionOptions"
                    class="chart-dimension w-150px"
                    size="small"
                    placeholder="维度"
                  />
                  <NSelect
                    v-model:value="metricKey"
                    :options="metricOptions"
                    class="chart-metric w-150px"
                    size="small"
                    placeholder="数值指标"
                  />
                  <span class="chart-summary text-12px text-gray-500">{{ chartSummary }}</span>
                </template>
              </div>

              <template v-if="viewMode === 'table'">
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
              </template>
              <template v-else>
                <NAlert v-if="chartTruncated" class="chart-truncated mb-12px" type="warning" :show-icon="true">
                  数据量超过服务端单次扫描上限，图表仅汇总已扫描部分；请缩小筛选范围或导出 Excel。
                </NAlert>
                <NSpin v-if="metricKey" :show="chartLoading" class="w-full">
                  <ReportChart
                    :columns="columns"
                    :rows="chartRows"
                    :dimension-key="dimensionKey"
                    :metric-key="metricKey"
                    :chart-type="chartType"
                  />
                </NSpin>
                <NEmpty v-else description="当前报表没有可绘制的数值列" class="py-48px" />
              </template>

              <div v-if="viewMode === 'table'" class="mt-12px flex items-center justify-between">
                <span class="text-12px text-gray-500">共 {{ total }} 条</span>
                <NPagination v-bind="pagination" />
              </div>
            </template>
            <NEmpty v-else description="请选择左侧报表" class="mt-48px" />
          </div>
        </div>
      </NSpin>
    </NCard>
    <NModal v-model:show="subscriptionVisible" preset="card" title="报表订阅" style="width: 860px">
      <div class="mb-12px flex items-end gap-8px">
        <NInput v-model:value="subscriptionTitle" class="w-240px" placeholder="订阅名称" />
        <NInput v-model:value="subscriptionCron" class="w-220px" placeholder="Cron（秒 分 时 日 月 周）" />
        <NButton type="primary" :loading="subscriptionSaving" @click="saveSubscription">新增订阅</NButton>
      </div>
      <NAlert type="info" :bordered="false" class="mb-12px">
        定时运行后在站内通知中心生成提醒，不发送邮件；Cron 使用 6 段格式，例如每天 8 点为 0 0 8 * * *。
      </NAlert>
      <NDataTable :columns="subscriptionColumns" :data="subscriptions" :row-key="row => row.id" :pagination="false" />
    </NModal>
  </div>
</template>
