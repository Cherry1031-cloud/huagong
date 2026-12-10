<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import { downloadFile } from '@/utils/download';
import { commissionExportUrl, fetchCommissionPage } from '@/service/api';
import type { CommissionView } from '@/service/api';
import { useDeptOptions } from '@/composables/use-dept-options';
import { useEmployeeOptions } from '@/composables/use-employee-options';

const message = useMessage();

defineOptions({
  name: 'PerformanceCommission'
});

const loading = ref(false);
const rows = ref<CommissionView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  period: '',
  employeeId: null as string | null,
  deptId: null as string | null
});
const { employeeOptions, loadEmployeeOptions } = useEmployeeOptions();
const { deptOptions, loadDeptOptions } = useDeptOptions();

const statusLabels: Record<string, string> = {
  PENDING: '待发放',
  PAID: '已发放'
};

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function percent(value: number | null | undefined) {
  return `${(Number(value || 0) * 100).toFixed(2)}%`;
}

const columns: DataTableColumns<CommissionView> = [
  { title: '合同编号', key: 'contractCode', width: 150 },
  { title: '合同主题', key: 'contractTitle', minWidth: 200, render: row => row.contractTitle || '-' },
  {
    title: '销售人员',
    key: 'sales',
    width: 140,
    render: row => row.realName || row.username || '-'
  },
  { title: '员工工号', key: 'employeeNo', width: 100, render: row => row.employeeNo || '-' },
  { title: '合同毛利', key: 'grossProfit', width: 130, render: row => money(row.grossProfit) },
  { title: '提成比例', key: 'rate', width: 110, render: row => percent(row.rate) },
  { title: '原始提成', key: 'originalAmount', width: 120, render: row => money(row.originalAmount) },
  { title: '退货冲回', key: 'reversedAmount', width: 120, render: row => money(row.reversedAmount) },
  { title: '净提成', key: 'amount', width: 130, render: row => money(row.amount) },
  { title: '所属月份', key: 'period', width: 110 },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'PAID' ? 'success' : 'warning' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '说明', key: 'remark', minWidth: 200, render: row => row.remark || '-' }
];

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    period?: string;
    employeeId?: string;
    deptId?: string;
  } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.period) params.period = query.period;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await fetchCommissionPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.period = '';
  query.employeeId = null;
  query.deptId = null;
  query.current = 1;
  load();
}

async function exportData() {
  try {
    await downloadFile(commissionExportUrl({ keyword: query.keyword, period: query.period }), '提成明细.xlsx');
  } catch {
    message.error('导出失败');
  }
}

function onPageChange(page: number) {
  query.current = page;
  load();
}

function onPageSizeChange(size: number) {
  query.size = size;
  query.current = 1;
  load();
}

onMounted(() => {
  void loadEmployeeOptions();
  void loadDeptOptions();
  void load();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="合同编号 / 主题"
          clearable
          @keyup.enter="search"
        />
        <NInput
          v-model:value="query.period"
          class="w-160px"
          placeholder="月份 YYYY-MM"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.employeeId"
          class="w-180px"
          :options="employeeOptions"
          placeholder="员工"
          filterable
          clearable
        />
        <NSelect
          v-model:value="query.deptId"
          class="w-160px"
          :options="deptOptions"
          placeholder="部门"
          filterable
          clearable
        />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <NButton @click="exportData">导出</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1640"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="onPageChange"
          @update:page-size="onPageSizeChange"
        />
      </div>
    </NCard>
  </div>
</template>
