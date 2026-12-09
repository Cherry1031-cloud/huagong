<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue';
import { NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import {
  fetchArReconciliation,
  fetchBalanceSheet,
  fetchCashFlow,
  fetchEquityStatement,
  fetchIncomeStatement
} from '@/service/api';
import type {
  BalanceSheetView,
  CashFlowRow,
  ArReconciliationRow,
  ArReconciliationView,
  CashFlowView,
  EquityStatementRow,
  EquityStatementView,
  FinancialReportRow,
  IncomeStatementView
} from '@/service/api';

defineOptions({
  name: 'FinanceReports'
});

const message = useMessage();
const tab = ref<'income' | 'balance' | 'cash' | 'equity' | 'ar'>('income');
const loading = ref(false);

const incomeRange = ref<[number, number] | null>([dayjs().startOf('month').valueOf(), dayjs().valueOf()]);
const income = ref<IncomeStatementView | null>(null);
const asOf = ref<number>(Date.now());
const balance = ref<BalanceSheetView | null>(null);
const cash = ref<CashFlowView | null>(null);
const equity = ref<EquityStatementView | null>(null);
const ar = ref<ArReconciliationView | null>(null);

const categoryLabels: Record<string, string> = {
  ASSET: '资产',
  LIABILITY: '负债',
  EQUITY: '所有者权益',
  INCOME: '收入',
  EXPENSE: '费用'
};

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<FinancialReportRow> = [
  { title: '科目编码', key: 'code', width: 120 },
  { title: '项目', key: 'name', minWidth: 200 },
  {
    title: '类别',
    key: 'category',
    width: 130,
    render: row => categoryLabels[row.category || ''] || row.category || '-'
  },
  { title: '金额', key: 'amount', width: 160, render: row => money(row.amount) }
];

const cashCategoryLabels: Record<string, string> = {
  OPERATING: '经营活动',
  INVESTING: '投资活动',
  FINANCING: '筹资活动'
};

const cashColumns: DataTableColumns<CashFlowRow> = [
  { title: '来源', key: 'label', minWidth: 180 },
  {
    title: '活动类别',
    key: 'category',
    width: 130,
    render: row => cashCategoryLabels[row.category] || row.category || '-'
  },
  { title: '净现金流', key: 'amount', width: 160, render: row => money(row.amount) }
];

const arColumns: DataTableColumns<ArReconciliationRow> = [
  { title: '客户', key: 'customerName', minWidth: 220, render: row => row.customerName || '-' },
  { title: '未收金额', key: 'subledgerOutstanding', width: 180, render: row => money(row.subledgerOutstanding) }
];

const equityColumns: DataTableColumns<EquityStatementRow> = [
  { title: '科目编码', key: 'code', width: 120 },
  { title: '项目', key: 'name', minWidth: 200 },
  { title: '期初余额', key: 'opening', width: 150, render: row => money(row.opening) },
  { title: '本期增加', key: 'increase', width: 150, render: row => money(row.increase) },
  { title: '本期减少', key: 'decrease', width: 150, render: row => money(row.decrease) },
  { title: '期末余额', key: 'ending', width: 150, render: row => money(row.ending) }
];

const balanced = computed(() => {
  if (!balance.value) return false;
  return (
    Number(balance.value.totalAssets).toFixed(2) ===
    (Number(balance.value.totalLiabilities) + Number(balance.value.totalEquity)).toFixed(2)
  );
});

async function loadIncome() {
  loading.value = true;
  const params: { from?: string; to?: string } = {};
  if (incomeRange.value) {
    params.from = dayjs(incomeRange.value[0]).format('YYYY-MM-DD');
    params.to = dayjs(incomeRange.value[1]).format('YYYY-MM-DD');
  }
  const { data, error } = await fetchIncomeStatement(params);
  loading.value = false;
  if (error) {
    message.error('利润表查询失败');
    return;
  }
  income.value = data;
}

async function loadBalance() {
  loading.value = true;
  const { data, error } = await fetchBalanceSheet({
    asOf: dayjs(asOf.value).format('YYYY-MM-DD')
  });
  loading.value = false;
  if (error) {
    message.error('资产负债表查询失败');
    return;
  }
  balance.value = data;
}

async function loadCash() {
  loading.value = true;
  const params: { from?: string; to?: string } = {};
  if (incomeRange.value) {
    params.from = dayjs(incomeRange.value[0]).format('YYYY-MM-DD');
    params.to = dayjs(incomeRange.value[1]).format('YYYY-MM-DD');
  }
  const { data, error } = await fetchCashFlow(params);
  loading.value = false;
  if (error) {
    message.error('现金流量表查询失败');
    return;
  }
  cash.value = data;
}

async function loadEquity() {
  loading.value = true;
  const { data, error } = await fetchEquityStatement({
    asOf: dayjs(asOf.value).format('YYYY-MM-DD')
  });
  loading.value = false;
  if (error) {
    message.error('所有者权益变动表查询失败');
    return;
  }
  equity.value = data;
}

async function loadAr() {
  loading.value = true;
  const { data, error } = await fetchArReconciliation({
    asOf: dayjs(asOf.value).format('YYYY-MM-DD')
  });
  loading.value = false;
  if (error) {
    message.error('应收对账查询失败');
    return;
  }
  ar.value = data;
}

function onTabChange(value: 'income' | 'balance' | 'cash' | 'equity' | 'ar') {
  tab.value = value;
  if (value === 'income' && !income.value) loadIncome();
  if (value === 'balance' && !balance.value) loadBalance();
  if (value === 'cash' && !cash.value) loadCash();
  if (value === 'equity' && !equity.value) loadEquity();
  if (value === 'ar' && !ar.value) loadAr();
}

onMounted(loadIncome);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NTabs :value="tab" type="line" animated @update:value="onTabChange">
        <NTab name="income" tab="利润表" />
        <NTab name="balance" tab="资产负债表" />
        <NTab name="cash" tab="现金流量表" />
        <NTab name="equity" tab="所有者权益变动表" />
        <NTab name="ar" tab="应收对账" />
      </NTabs>

      <div v-if="tab === 'income'" class="mt-16px">
        <div class="mb-16px flex flex-wrap items-center gap-12px">
          <NDatePicker v-model:value="incomeRange" type="daterange" class="w-280px" clearable />
          <NButton type="primary" :loading="loading" @click="loadIncome">查询</NButton>
          <span class="text-12px text-gray-500">仅统计已过账凭证，已排除期末结转凭证</span>
        </div>
        <div v-if="income" class="mb-16px grid grid-cols-3 gap-12px">
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">营业收入</div>
            <div class="mt-4px text-18px font-600 text-green-600">{{ money(income.revenue) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">营业成本及费用</div>
            <div class="mt-4px text-18px font-600 text-red-500">{{ money(income.expense) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">净利润</div>
            <div class="mt-4px text-18px font-600">{{ money(income.profit) }}</div>
          </div>
        </div>
        <NDataTable
          :columns="columns"
          :data="income?.rows || []"
          :loading="loading"
          :row-key="row => row.code"
          :pagination="false"
          :scroll-x="800"
        />
      </div>

      <div v-else-if="tab === 'cash'" class="mt-16px">
        <div class="mb-16px flex flex-wrap items-center gap-12px">
          <NDatePicker v-model:value="incomeRange" type="daterange" class="w-280px" clearable />
          <NButton type="primary" :loading="loading" @click="loadCash">查询</NButton>
          <span class="text-12px text-gray-500">现金/银行存款科目净变动，按业务来源汇总</span>
        </div>
        <div v-if="cash" class="mb-16px grid grid-cols-4 gap-12px">
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">经营活动净现金流</div>
            <div class="mt-4px text-18px font-600">{{ money(cash.operatingNet) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">投资活动净现金流</div>
            <div class="mt-4px text-18px font-600">{{ money(cash.investingNet) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">筹资活动净现金流</div>
            <div class="mt-4px text-18px font-600">{{ money(cash.financingNet) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">现金净增加额</div>
            <div class="mt-4px text-18px font-600">{{ money(cash.net) }}</div>
          </div>
        </div>
        <NDataTable
          :columns="cashColumns"
          :data="cash?.rows || []"
          :loading="loading"
          :row-key="row => row.sourceType"
          :pagination="false"
          :scroll-x="600"
        />
      </div>

      <div v-else-if="tab === 'ar'" class="mt-16px">
        <div class="mb-16px flex flex-wrap items-center gap-12px">
          <NDatePicker v-model:value="asOf" type="date" class="w-180px" />
          <NButton type="primary" :loading="loading" @click="loadAr">查询</NButton>
          <NTag v-if="ar" :type="ar.matched ? 'success' : 'error'">
            {{ ar.matched ? 'GL 与子台账一致' : 'GL 与子台账存在差异' }}
          </NTag>
        </div>
        <div v-if="ar" class="mb-16px grid grid-cols-3 gap-12px">
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">GL 应收账款余额</div>
            <div class="mt-4px text-18px font-600">{{ money(ar.glBalance) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">应收子台账未收</div>
            <div class="mt-4px text-18px font-600">{{ money(ar.subledgerBalance) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">差异</div>
            <div class="mt-4px text-18px font-600">{{ money(ar.difference) }}</div>
          </div>
        </div>
        <NDataTable
          :columns="arColumns"
          :data="ar?.rows || []"
          :loading="loading"
          :row-key="row => row.customerId || row.customerName || ''"
          :pagination="false"
          :scroll-x="700"
        />
      </div>

      <div v-else-if="tab === 'equity'" class="mt-16px">
        <div class="mb-16px flex flex-wrap items-center gap-12px">
          <NDatePicker v-model:value="asOf" type="date" class="w-180px" />
          <NButton type="primary" :loading="loading" @click="loadEquity">查询</NButton>
          <span class="text-12px text-gray-500">权益类科目期初余额及本期增减变动</span>
        </div>
        <div v-if="equity" class="mb-16px grid grid-cols-4 gap-12px">
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">期初合计</div>
            <div class="mt-4px text-18px font-600">{{ money(equity.openingTotal) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">本期增加</div>
            <div class="mt-4px text-18px font-600 text-green-600">{{ money(equity.increaseTotal) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">本期减少</div>
            <div class="mt-4px text-18px font-600 text-red-500">{{ money(equity.decreaseTotal) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">期末合计</div>
            <div class="mt-4px text-18px font-600">{{ money(equity.endingTotal) }}</div>
          </div>
        </div>
        <NDataTable
          :columns="equityColumns"
          :data="equity?.rows || []"
          :loading="loading"
          :row-key="row => row.code"
          :pagination="false"
          :scroll-x="920"
        />
      </div>

      <div v-else class="mt-16px">
        <div class="mb-16px flex flex-wrap items-center gap-12px">
          <NDatePicker v-model:value="asOf" type="date" class="w-180px" />
          <NButton type="primary" :loading="loading" @click="loadBalance">查询</NButton>
          <NTag v-if="balance" :type="balanced ? 'success' : 'error'">
            {{ balanced ? '资产 = 负债 + 所有者权益' : '报表不平衡，请检查凭证' }}
          </NTag>
        </div>
        <div v-if="balance" class="mb-16px grid grid-cols-3 gap-12px">
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">资产合计</div>
            <div class="mt-4px text-18px font-600">{{ money(balance.totalAssets) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">负债合计</div>
            <div class="mt-4px text-18px font-600">{{ money(balance.totalLiabilities) }}</div>
          </div>
          <div class="rounded-8px bg-gray-50 p-12px">
            <div class="text-12px text-gray-500">所有者权益合计</div>
            <div class="mt-4px text-18px font-600">{{ money(balance.totalEquity) }}</div>
          </div>
        </div>
        <NDataTable
          :columns="columns"
          :data="balance?.rows || []"
          :loading="loading"
          :row-key="row => row.code"
          :pagination="false"
          :scroll-x="800"
        />
      </div>
    </NCard>
  </div>
</template>
