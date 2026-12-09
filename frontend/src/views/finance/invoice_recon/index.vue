<script setup lang="ts">
import { h, onMounted, ref } from 'vue';
import { NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import { fetchInvoiceReconciliation, invoiceReconExportUrl } from '@/service/api';
import type { InvoiceReconRow, InvoiceReconSummary } from '@/service/api';

const message = useMessage();

defineOptions({
  name: 'FinanceInvoiceRecon'
});

const loading = ref(false);
const keyword = ref('');
const range = ref<[number, number] | null>(null);
const rows = ref<InvoiceReconRow[]>([]);
const summary = ref<InvoiceReconSummary | null>(null);

const statusLabels: Record<string, string> = {
  INVOICED: '已开票',
  PARTIAL: '部分开票',
  UNINVOICED: '未开票',
  OVER_INVOICED: '超额开票'
};
const statusTypes: Record<string, 'success' | 'warning' | 'default' | 'error'> = {
  INVOICED: 'success',
  PARTIAL: 'warning',
  UNINVOICED: 'default',
  OVER_INVOICED: 'error'
};

function money(value: number | null | undefined) {
  return Number(value || 0).toLocaleString('zh-CN', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });
}

const columns: DataTableColumns<InvoiceReconRow> = [
  { title: '合同编号', key: 'contractCode', width: 160 },
  { title: '合同标题', key: 'contractTitle', minWidth: 180, ellipsis: { tooltip: true } },
  { title: '客户', key: 'customerName', minWidth: 160, ellipsis: { tooltip: true } },
  { title: '合同金额', key: 'contractAmount', width: 130, align: 'right', render: row => money(row.contractAmount) },
  { title: '已开票', key: 'invoicedAmount', width: 130, align: 'right', render: row => money(row.invoicedAmount) },
  {
    title: '未开票',
    key: 'uninvoicedAmount',
    width: 130,
    align: 'right',
    render: row =>
      h('span', { style: Number(row.uninvoicedAmount) < 0 ? 'color:#d03050' : '' }, money(row.uninvoicedAmount))
  },
  { title: '已收款', key: 'receivedAmount', width: 130, align: 'right', render: row => money(row.receivedAmount) },
  {
    title: '合同未收',
    key: 'outstandingAmount',
    width: 130,
    align: 'right',
    render: row => money(row.outstandingAmount)
  },
  {
    title: '开票未收',
    key: 'invoiceOutstandingAmount',
    width: 130,
    align: 'right',
    render: row => money(row.invoiceOutstandingAmount)
  },
  { title: '发票数', key: 'invoiceCount', width: 80, align: 'center' },
  {
    title: '对账状态',
    key: 'status',
    width: 110,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  }
];

function dateParams() {
  return {
    from: range.value ? dayjs(range.value[0]).format('YYYY-MM-DD') : undefined,
    to: range.value ? dayjs(range.value[1]).format('YYYY-MM-DD') : undefined
  };
}

async function load() {
  loading.value = true;
  const { from, to } = dateParams();
  const { data, error } = await fetchInvoiceReconciliation(keyword.value.trim() || undefined, from, to);
  loading.value = false;
  if (error || !data) {
    return;
  }
  rows.value = data.rows;
  summary.value = data.summary;
}

async function exportExcel() {
  const { from, to } = dateParams();
  await downloadFile(invoiceReconExportUrl(keyword.value.trim() || undefined, from, to), '发票应收对账.xlsx');
  message.success('导出已开始');
}

function reset() {
  keyword.value = '';
  range.value = null;
  load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard title="发票应收对账" :bordered="false" class="card-wrapper">
      <template #header-extra>
        <NInput
          v-model:value="keyword"
          placeholder="合同编号 / 标题 / 客户"
          clearable
          class="w-220px"
          @keyup.enter="load"
        />
        <NDatePicker v-model:value="range" type="daterange" clearable class="ml-8px w-240px" />
        <NButton class="ml-8px" type="primary" @click="load">查询</NButton>
        <NButton class="ml-8px" @click="reset">重置</NButton>
        <NButton class="ml-8px" @click="exportExcel">导出</NButton>
      </template>

      <NGrid :x-gap="12" :y-gap="12" cols="2 s:3 m:4 l:7" responsive="screen" class="mb-16px">
        <NGi>
          <NStatistic label="合同数" :value="summary?.contractCount || 0" />
        </NGi>
        <NGi>
          <NStatistic label="合同金额" :value="money(summary?.contractAmount)" />
        </NGi>
        <NGi>
          <NStatistic label="已开票" :value="money(summary?.invoicedAmount)" />
        </NGi>
        <NGi>
          <NStatistic label="未开票" :value="money(summary?.uninvoicedAmount)" />
        </NGi>
        <NGi>
          <NStatistic label="已收款" :value="money(summary?.receivedAmount)" />
        </NGi>
        <NGi>
          <NStatistic label="合同未收" :value="money(summary?.outstandingAmount)" />
        </NGi>
        <NGi>
          <NStatistic label="未关联发票" :value="summary?.unlinkedInvoiceCount || 0">
            <template #suffix>
              <span class="text-12px text-#999">张 / {{ money(summary?.unlinkedInvoiceAmount) }}</span>
            </template>
          </NStatistic>
        </NGi>
      </NGrid>

      <NAlert type="default" :bordered="false" class="mb-12px">
        金额均为本位币。未开票 = 合同金额 - 已开票；开票未收 = 已开票 -
        已收款，负数表示已预收。选择日期区间后按开票日期与收款日期统计；销售发票累计开票不得超过合同金额，采购发票不得超过采购订单金额。
      </NAlert>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="(row: InvoiceReconRow) => row.contractId"
        :scroll-x="1510"
        :pagination="false"
      />
    </NCard>
  </div>
</template>
