<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NButton, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import { fetchPayablePage, fetchPayablePayments, fetchSupplierPage, payableExportUrl, payPayable } from '@/service/api';
import type { PayableView, PaymentRecordView, Supplier } from '@/service/api';
import ExcelImport from '@/components/custom/excel-import.vue';

defineOptions({
  name: 'FinancePayable'
});

const message = useMessage();

const statusLabels: Record<string, string> = {
  UNPAID: '未付款',
  PARTIAL: '部分付款',
  PAID: '已付清',
  OVERDUE: '已逾期'
};

const statusTypes: Record<string, 'default' | 'warning' | 'success' | 'error'> = {
  UNPAID: 'default',
  PARTIAL: 'warning',
  PAID: 'success',
  OVERDUE: 'error'
};

const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));
const methodLabels: Record<string, string> = {
  BANK: '银行转账',
  CASH: '现金',
  OTHER: '其他'
};

const methodOptions: SelectOption[] = Object.entries(methodLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<PayableView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  supplierId: null as string | null,
  status: null as string | null
});

const suppliers = ref<Supplier[]>([]);
const supplierOptions = computed<SelectOption[]>(() =>
  suppliers.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<PayableView> = [
  { title: '采购订单', key: 'orderCode', width: 150 },
  {
    title: '来源',
    key: 'sourceType',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.sourceType === 'PURCHASE_RECEIPT' ? 'warning' : 'default' },
        {
          default: () =>
            row.sourceType === 'PURCHASE_RECEIPT'
              ? '暂估'
              : row.sourceType === 'PURCHASE_INVOICE'
                ? '采购发票'
                : row.sourceType === 'EXPENSE'
                  ? '费用报销'
                  : row.sourceType || '-'
        }
      )
  },
  { title: '供应商', key: 'supplierName', minWidth: 200, render: row => row.supplierName || '-' },
  { title: '应付金额', key: 'totalAmount', width: 130, render: row => money(row.totalAmount) },
  { title: '币种', key: 'currency', width: 80, render: row => row.currency || 'CNY' },
  { title: '本位币金额', key: 'baseTotalAmount', width: 130, render: row => money(row.baseTotalAmount) },
  { title: '已付金额', key: 'paidAmount', width: 130, render: row => money(row.paidAmount) },
  { title: '未付金额', key: 'outstandingAmount', width: 130, render: row => money(row.outstandingAmount) },
  { title: '到期日', key: 'dueDate', width: 120, render: row => row.dueDate || '-' },
  {
    title: '状态',
    key: 'status',
    width: 110,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 180,
    render: row =>
      h('div', { class: 'flex gap-8px' }, [
        h(
          NButton,
          { size: 'small', type: 'info', ghost: true, onClick: () => openPayments(row) },
          { default: () => '付款记录' }
        ),
        row.status !== 'PAID' && row.sourceType !== 'PURCHASE_RECEIPT'
          ? h(
              NButton,
              { size: 'small', type: 'primary', ghost: true, onClick: () => openPay(row) },
              { default: () => '付款' }
            )
          : null
      ])
  }
];

const paymentColumns: DataTableColumns<PaymentRecordView> = [
  { title: '付款金额', key: 'amount', width: 120, render: row => money(row.amount) },
  { title: '付款日期', key: 'payDate', width: 120, render: row => row.payDate || '-' },
  {
    title: '方式',
    key: 'method',
    width: 110,
    render: row => methodLabels[row.method || ''] || row.method || '-'
  },
  { title: '备注', key: 'remark', minWidth: 180, render: row => row.remark || '-' },
  { title: '登记时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) }
];

const showPay = ref(false);
const paying = ref(false);
const payTarget = ref<PayableView | null>(null);
const payForm = reactive({
  amount: 0,
  payDate: Date.now() as number | null,
  method: 'BANK',
  exchangeRate: null as number | null,
  remark: ''
});

const paymentsVisible = ref(false);
const paymentsLoading = ref(false);
const paymentRows = ref<PaymentRecordView[]>([]);
const paymentTitle = ref('');

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    supplierId?: string;
    status?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.supplierId) params.supplierId = query.supplierId;
  if (query.status) params.status = query.status;
  const { data, error } = await fetchPayablePage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadSuppliers() {
  const { data, error } = await fetchSupplierPage({ current: 1, size: 200 });
  if (!error && data) suppliers.value = data.records;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.supplierId = null;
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
    await downloadFile(payableExportUrl({ keyword: query.keyword, status: query.status }), '应付明细.xlsx');
  } catch {
    message.error('导出失败');
  }
}

function openPay(row: PayableView) {
  payTarget.value = row;
  payForm.amount = Number(row.outstandingAmount || 0);
  payForm.payDate = Date.now();
  payForm.method = 'BANK';
  payForm.exchangeRate = Number(row.exchangeRate || 1);
  payForm.remark = '';
  showPay.value = true;
}

async function submitPay() {
  if (!payTarget.value) return;
  if (!payForm.amount || payForm.amount <= 0) {
    message.error('付款金额必须大于 0');
    return;
  }
  paying.value = true;
  const res = await payPayable(payTarget.value.id, {
    amount: payForm.amount,
    payDate: payForm.payDate ? dayjs(payForm.payDate).format('YYYY-MM-DD') : null,
    method: payForm.method,
    exchangeRate: payForm.exchangeRate,
    remark: payForm.remark || null
  });
  paying.value = false;
  if (res.error) return;
  message.success(res.data?.status === 'PENDING_APPROVAL' ? '已提交付款审批，通过后自动付款' : '付款登记成功');
  showPay.value = false;
  await load();
}

async function openPayments(row: PayableView) {
  paymentsVisible.value = true;
  paymentsLoading.value = true;
  paymentTitle.value = `${row.orderCode} · ${row.supplierName || ''}`;
  const { data, error } = await fetchPayablePayments(row.id);
  paymentsLoading.value = false;
  if (error || !data) return;
  paymentRows.value = data;
}

onActivated(() => {
  void loadSuppliers();
});

onMounted(async () => {
  await Promise.all([load(), loadSuppliers()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="采购订单号 / 备注"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.supplierId"
          class="w-220px"
          :options="supplierOptions"
          placeholder="供应商"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-150px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <NButton @click="exportData">导出</NButton>
        <ExcelImport type="opening-payables" title="期初应付" @success="load" />
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1660"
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

    <NModal v-model:show="showPay" preset="card" title="登记付款" style="width: 460px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="采购订单">
          <span>{{ payTarget?.orderCode || '-' }}</span>
        </NFormItem>
        <NFormItem label="未付金额">
          <span>{{ money(payTarget?.outstandingAmount) }}</span>
        </NFormItem>
        <NFormItem label="付款金额" required>
          <NInputNumber v-model:value="payForm.amount" class="w-full" :min="0" :precision="2" />
        </NFormItem>
        <NFormItem label="付款汇率">
          <NInputNumber v-model:value="payForm.exchangeRate" class="w-full" :min="0.000001" :precision="6" />
        </NFormItem>
        <NFormItem label="付款日期">
          <NDatePicker v-model:value="payForm.payDate" type="date" class="w-full" />
        </NFormItem>
        <NFormItem label="付款方式">
          <NSelect v-model:value="payForm.method" :options="methodOptions" />
        </NFormItem>
        <NFormItem label="备注"><NInput v-model:value="payForm.remark" type="textarea" :rows="2" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showPay = false">取消</NButton>
          <NButton type="primary" :loading="paying" @click="submitPay">确认付款</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="paymentsVisible" :width="720">
      <NDrawerContent :title="`付款记录 · ${paymentTitle}`" closable>
        <NDataTable
          :columns="paymentColumns"
          :data="paymentRows"
          :loading="paymentsLoading"
          :row-key="row => row.id"
          :pagination="false"
        />
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
