<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue';
import { NButton, NCard, NDataTable, NPagination, NPopconfirm, NSelect, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import { fetchApprovalCallbackSummary, fetchApprovalCallbacks, retryApprovalCallback } from '@/service/api';
import type { ApprovalCallback, ApprovalCallbackSummary } from '@/service/api';

defineOptions({
  name: 'ApprovalCallbacks'
});

const message = useMessage();
const loading = ref(false);
const rows = ref<ApprovalCallback[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const status = ref<string | null>(null);
const summary = ref<ApprovalCallbackSummary | null>(null);

const statusOptions = [
  { label: '待投递', value: 'PENDING' },
  { label: '投递中', value: 'SENDING' },
  { label: '已投递', value: 'SENT' },
  { label: '失败', value: 'FAILED' }
];

const statusLabels: Record<string, string> = {
  PENDING: '待投递',
  SENDING: '投递中',
  SENT: '已投递',
  FAILED: '失败'
};

const statusTypes: Record<string, 'default' | 'info' | 'success' | 'error'> = {
  PENDING: 'default',
  SENDING: 'info',
  SENT: 'success',
  FAILED: 'error'
};

const columns = computed<DataTableColumns<ApprovalCallback>>(() => [
  { title: '实例', key: 'instanceId', width: 190 },
  { title: '业务类型', key: 'bizType', width: 150 },
  { title: '业务单号', key: 'bizNo', width: 140, render: row => row.bizNo || '-' },
  {
    title: '结果',
    key: 'approved',
    width: 80,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.approved ? 'success' : 'error' },
        {
          default: () => (row.approved ? '通过' : '驳回')
        }
      )
  },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        {
          default: () => statusLabels[row.status] || row.status
        }
      )
  },
  { title: '尝试次数', key: 'attempts', width: 90 },
  {
    title: '最后错误',
    key: 'lastError',
    minWidth: 220,
    ellipsis: { tooltip: true },
    render: row => row.lastError || '-'
  },
  {
    title: '更新时间',
    key: 'updatedAt',
    width: 170,
    render: row => (row.updatedAt ? dayjs(row.updatedAt).format('YYYY-MM-DD HH:mm:ss') : '-')
  },
  {
    title: '操作',
    key: 'actions',
    width: 100,
    render: row =>
      row.status === 'FAILED'
        ? h(
            NPopconfirm,
            { onPositiveClick: () => retry(row) },
            {
              trigger: () => h(NButton, { size: 'small', type: 'primary' }, { default: () => '重放' }),
              default: () => '重置尝试次数并重新投递该回调？'
            }
          )
        : null
  }
]);

const pagination = computed(() => ({
  page: page.value,
  pageSize: size.value,
  itemCount: total.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50],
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

async function loadSummary() {
  const { data } = await fetchApprovalCallbackSummary();
  summary.value = data;
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchApprovalCallbacks({
    page: page.value,
    size: size.value,
    status: status.value
  });
  loading.value = false;
  if (error) {
    message.error('审批回调加载失败');
    return;
  }
  rows.value = data.records || [];
  total.value = data.total || 0;
}

async function retry(row: ApprovalCallback) {
  const { error } = await retryApprovalCallback(row.id);
  if (error) {
    message.error('重放失败，只有 FAILED 回调可以重放');
    return;
  }
  message.success('已重新入队');
  await Promise.all([load(), loadSummary()]);
}

function search() {
  page.value = 1;
  load();
}

onMounted(() => {
  load();
  loadSummary();
});
</script>

<template>
  <div class="approval-callbacks p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center justify-between gap-12px">
        <div>
          <div class="text-16px font-600">审批回调</div>
          <div class="mt-4px text-12px text-gray-500">最终审批决定通过持久化回调驱动业务单据；FAILED 可手动重放</div>
        </div>
        <div class="flex items-center gap-12px">
          <NTag :type="summary?.healthy ? 'success' : 'error'">FAILED {{ summary?.failed ?? 0 }}</NTag>
          <NTag>待投递 {{ summary?.pending ?? 0 }}</NTag>
          <NTag type="success">已投递 {{ summary?.counts?.SENT ?? 0 }}</NTag>
        </div>
      </div>

      <div class="mb-12px flex items-center gap-8px">
        <NSelect
          v-model:value="status"
          :options="statusOptions"
          clearable
          placeholder="全部状态"
          class="callback-status w-150px"
          @update:value="search"
        />
        <NButton @click="search">刷新</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1200"
        size="small"
      />
      <div class="mt-12px flex items-center justify-between">
        <span class="text-12px text-gray-500">共 {{ total }} 条</span>
        <NPagination v-bind="pagination" />
      </div>
    </NCard>
  </div>
</template>
