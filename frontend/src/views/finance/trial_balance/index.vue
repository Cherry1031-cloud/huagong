<script setup lang="ts">
import { h, onMounted, ref } from 'vue';
import { NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import { closeProfit, fetchTrialBalance } from '@/service/api';
import type { TrialBalanceRow, TrialBalanceView } from '@/service/api';

defineOptions({
  name: 'FinanceTrialBalance'
});

const message = useMessage();

const categoryLabels: Record<string, string> = {
  ASSET: '资产',
  LIABILITY: '负债',
  EQUITY: '所有者权益',
  INCOME: '收入',
  EXPENSE: '费用'
};

const loading = ref(false);
const range = ref<[number, number] | null>([dayjs().startOf('month').valueOf(), dayjs().endOf('month').valueOf()]);
const data = ref<TrialBalanceView | null>(null);
const closing = ref(false);

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function balanceText(row: TrialBalanceRow) {
  const balance = Number(row.balance || 0);
  if (balance === 0) return '0.00';
  return `${balance > 0 ? '借' : '贷'} ${Math.abs(balance).toFixed(2)}`;
}

const columns: DataTableColumns<TrialBalanceRow> = [
  { title: '科目编码', key: 'code', width: 120 },
  { title: '科目名称', key: 'name', minWidth: 180 },
  {
    title: '类别',
    key: 'category',
    width: 120,
    render: row => categoryLabels[row.category || ''] || row.category || '-'
  },
  {
    title: '余额方向',
    key: 'direction',
    width: 100,
    render: row =>
      h(NTag, { size: 'small', type: 'default' }, { default: () => (row.direction === 'DEBIT' ? '借' : '贷') })
  },
  { title: '借方发生额', key: 'debitTotal', width: 140, render: row => money(row.debitTotal) },
  { title: '贷方发生额', key: 'creditTotal', width: 140, render: row => money(row.creditTotal) },
  { title: '余额', key: 'balance', width: 140, render: row => balanceText(row) }
];

async function load() {
  loading.value = true;
  const params: { from?: string; to?: string } = {};
  if (range.value) {
    params.from = dayjs(range.value[0]).format('YYYY-MM-DD');
    params.to = dayjs(range.value[1]).format('YYYY-MM-DD');
  }
  const { data: result, error } = await fetchTrialBalance(params);
  loading.value = false;
  if (error) {
    message.error('查询失败');
    return;
  }
  data.value = result;
}

function search() {
  load();
}

async function runClose() {
  const period = dayjs(range.value ? range.value[1] : undefined).format('YYYY-MM');
  closing.value = true;
  const res = await closeProfit(period);
  closing.value = false;
  if (res.error) return;
  message.success(`已完成 ${period} 损益结转`);
  range.value = [dayjs(period).startOf('month').valueOf(), dayjs(period).endOf('month').valueOf()];
  await load();
}

function resetQuery() {
  range.value = [dayjs().startOf('month').valueOf(), dayjs().endOf('month').valueOf()];
  load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NDatePicker v-model:value="range" type="daterange" class="w-280px" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NPopconfirm @positive-click="runClose">
          <template #trigger>
            <NButton type="warning" :loading="closing">期末结转</NButton>
          </template>
          将所选期间收入/费用余额结转至本年利润，并生成已过账凭证，是否继续？
        </NPopconfirm>
        <span class="text-12px text-gray-500">仅统计已过账凭证，余额 = 借方发生额 - 贷方发生额</span>
      </div>

      <NDataTable
        :columns="columns"
        :data="data?.rows || []"
        :loading="loading"
        :row-key="row => row.accountId"
        :pagination="false"
        :scroll-x="1000"
      />

      <div v-if="data" class="mt-16px flex justify-end gap-32px text-14px">
        <span>借方合计：{{ money(data.totalDebit) }}</span>
        <span>贷方合计：{{ money(data.totalCredit) }}</span>
        <span :class="Number(data.totalDebit) === Number(data.totalCredit) ? 'text-green-600' : 'text-red-500'">
          {{ Number(data.totalDebit) === Number(data.totalCredit) ? '借贷平衡' : '借贷不平' }}
        </span>
      </div>
    </NCard>
  </div>
</template>
