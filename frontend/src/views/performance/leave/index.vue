<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NTag } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { fetchLeaveAdminPage } from '@/service/api';
import type { LeaveRequestView } from '@/service/api';

defineOptions({
  name: 'PerformanceLeave'
});

const loading = ref(false);
const rows = ref<LeaveRequestView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as string | null,
  month: dayjs().format('YYYY-MM') as string | null
});

const statusLabels: Record<string, string> = {
  PENDING: '审批中',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  CANCELLED: '已撤销'
};
const statusTypes: Record<string, 'warning' | 'success' | 'error' | 'default'> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'error',
  CANCELLED: 'default'
};
const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<LeaveRequestView> = [
  {
    title: '员工',
    key: 'employee',
    minWidth: 150,
    render: row => `${row.realName || ''}${row.realName ? ' / ' : ''}${row.username || '-'}`
  },
  { title: '类型', key: 'typeName', width: 100 },
  {
    title: '请假日期',
    key: 'dates',
    width: 220,
    render: row =>
      `${row.startDate} ~ ${row.endDate}${row.halfDay ? `（${row.halfDay === 'AM' ? '上午' : '下午'}）` : ''}`
  },
  { title: '天数', key: 'days', width: 80, align: 'right', render: row => Number(row.days || 0) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '理由', key: 'reason', minWidth: 200, ellipsis: { tooltip: true } },
  { title: '申请时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) }
];

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    status?: string;
    month?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  if (query.month) params.month = query.month;
  const { data, error } = await fetchLeaveAdminPage(params);
  loading.value = false;
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
}

function search() {
  query.current = 1;
  load();
}

function reset() {
  query.keyword = '';
  query.status = null;
  query.month = dayjs().format('YYYY-MM');
  query.current = 1;
  load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="姓名 / 类型 / 理由 / 单号"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-140px" :options="statusOptions" placeholder="状态" clearable />
        <NInput v-model:value="query.month" class="w-140px" placeholder="YYYY-MM" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="reset">重置</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1100"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="
            query.current = $event;
            load();
          "
          @update:page-size="
            query.size = $event;
            query.current = 1;
            load();
          "
        />
      </div>
    </NCard>
  </div>
</template>
