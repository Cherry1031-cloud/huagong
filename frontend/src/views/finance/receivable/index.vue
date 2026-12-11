<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { downloadFile } from '@/utils/download';
import { fetchReceivablePage, receivableExportUrl, receiveReceivable } from '@/service/api';
import type { ReceivableView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import ExcelImport from '@/components/custom/excel-import.vue';

defineOptions({
  name: 'FinanceReceivable'
});

const message = useMessage();
const { has } = usePermission();

const statusLabels: Record<string, string> = {
  PENDING: '待收款',
  PARTIAL: '部分收款',
  PAID: '已收款',
  OVERDUE: '已逾期'
};

const statusTypes: Record<string, 'default' | 'warning' | 'success' | 'error'> = {
  PENDING: 'default',
  PARTIAL: 'warning',
  PAID: 'success',
  OVERDUE: 'error'
};

const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<ReceivableView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', status: null as string | null });

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<ReceivableView> = [
  { title: '合同编号', key: 'contractCode', width: 150 },
  { title: '合同主题', key: 'contractTitle', minWidth: 200 },
  { title: '客户', key: 'customerName', minWidth: 160, render: row => row.customerName || '-' },
  { title: '期次', key: 'seq', width: 80, render: row => `第 ${row.seq} 期` },
  { title: '计划收款日', key: 'planDate', width: 120, render: row => row.planDate || '-' },
  { title: '计划金额', key: 'amount', width: 120, render: row => money(row.amount) },
  { title: '已收', key: 'receivedAmount', width: 110, render: row => money(row.receivedAmount) },
  { title: '未收', key: 'outstandingAmount', width: 110, render: row => money(row.outstandingAmount) },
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
  {
    title: '操作',
    key: 'actions',
    width: 100,
    render: row =>
      row.status === 'PAID'
        ? '-'
        : h(
            NButton,
            {
              size: 'small',
              type: 'primary',
              ghost: true,
              onClick: () => openReceive(row),
              disabled: !has('fin:receivable:receive')
            },
            { default: () => '收款' }
          )
  }
];

const showReceive = ref(false);
const receiving = ref(false);
const receiveTarget = ref<ReceivableView | null>(null);
const receiveForm = reactive({ amount: 0, remark: '' });

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  const { data, error } = await fetchReceivablePage(params);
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
  query.status = null;
  query.current = 1;
  load();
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

async function exportData() {
  try {
    await downloadFile(receivableExportUrl({ keyword: query.keyword, status: query.status }), '应收明细.xlsx');
  } catch {
    message.error('导出失败');
  }
}

function openReceive(row: ReceivableView) {
  receiveTarget.value = row;
  receiveForm.amount = Number(row.outstandingAmount || 0);
  receiveForm.remark = '';
  showReceive.value = true;
}

async function submitReceive() {
  if (!receiveTarget.value) return;
  if (!receiveForm.amount || receiveForm.amount <= 0) {
    message.error('收款金额必须大于 0');
    return;
  }
  receiving.value = true;
  const res = await receiveReceivable(receiveTarget.value.id, {
    amount: receiveForm.amount,
    remark: receiveForm.remark || null
  });
  receiving.value = false;
  if (res.error) return;
  message.success(res.data?.status === 'PENDING_APPROVAL' ? '已提交收款审批，通过后自动入账' : '收款登记成功');
  showReceive.value = false;
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-280px"
          placeholder="合同编号 / 主题 / 客户"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-150px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <NButton @click="exportData">导出</NButton>
        <ExcelImport type="opening-receivables" title="期初应收" @success="load" />
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1300"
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

    <NModal v-model:show="showReceive" preset="card" title="登记收款" style="width: 440px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="合同">
          <span>{{ receiveTarget?.contractTitle || '-' }}</span>
        </NFormItem>
        <NFormItem label="未收金额">
          <span>{{ money(receiveTarget?.outstandingAmount) }}</span>
        </NFormItem>
        <NFormItem label="收款金额" required>
          <NInputNumber v-model:value="receiveForm.amount" class="w-full" :min="0" :precision="2" />
        </NFormItem>
        <NFormItem label="备注"><NInput v-model:value="receiveForm.remark" type="textarea" :rows="2" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showReceive = false">取消</NButton>
          <NButton type="primary" :loading="receiving" @click="submitReceive">确认收款</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
