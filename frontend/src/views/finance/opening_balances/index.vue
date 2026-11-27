<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NInputNumber, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import { fetchOpeningBalances, saveOpeningBalances } from '@/service/api';
import type { OpeningBalanceRow } from '@/service/api';

defineOptions({
  name: 'FinanceOpeningBalances'
});

const message = useMessage();
const year = ref(dayjs().year());
const loading = ref(false);
const saving = ref(false);
const rows = ref<OpeningBalanceRow[]>([]);

const categoryLabels: Record<string, string> = {
  ASSET: '资产',
  LIABILITY: '负债',
  EQUITY: '所有者权益'
};

const totalDebit = computed(() => rows.value.reduce((sum, row) => sum + Number(row.debit || 0), 0));
const totalCredit = computed(() => rows.value.reduce((sum, row) => sum + Number(row.credit || 0), 0));
const balanced = computed(() => Number(totalDebit.value.toFixed(2)) === Number(totalCredit.value.toFixed(2)));

const columns: DataTableColumns<OpeningBalanceRow> = [
  { title: '科目编码', key: 'code', width: 120 },
  { title: '科目名称', key: 'name', minWidth: 180 },
  { title: '类别', key: 'category', width: 120, render: row => categoryLabels[row.category] || row.category },
  {
    title: '方向',
    key: 'direction',
    width: 90,
    render: row => h(NTag, { size: 'small' }, { default: () => (row.direction === 'DEBIT' ? '借' : '贷') })
  },
  {
    title: '借方期初',
    key: 'debit',
    width: 180,
    render: row =>
      h(NInputNumber, {
        value: row.debit,
        min: 0,
        precision: 2,
        class: 'w-full',
        'onUpdate:value': value => {
          row.debit = Number(value || 0);
          if (row.debit > 0) row.credit = 0;
        }
      })
  },
  {
    title: '贷方期初',
    key: 'credit',
    width: 180,
    render: row =>
      h(NInputNumber, {
        value: row.credit,
        min: 0,
        precision: 2,
        class: 'w-full',
        'onUpdate:value': value => {
          row.credit = Number(value || 0);
          if (row.credit > 0) row.debit = 0;
        }
      })
  }
];

async function load() {
  loading.value = true;
  const { data, error } = await fetchOpeningBalances(year.value);
  loading.value = false;
  if (error || !data) return;
  rows.value = data.rows.map(row => ({ ...row, debit: Number(row.debit || 0), credit: Number(row.credit || 0) }));
}

async function save() {
  if (!balanced.value) {
    message.error('期初借贷不平衡，不能保存');
    return;
  }
  const entries = rows.value
    .filter(row => Number(row.debit || 0) > 0 || Number(row.credit || 0) > 0)
    .map(row => ({
      accountId: row.accountId,
      debit: Number(row.debit || 0),
      credit: Number(row.credit || 0)
    }));
  saving.value = true;
  const res = await saveOpeningBalances({ year: year.value, entries });
  saving.value = false;
  if (res.error) return;
  message.success('期初余额已保存');
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInputNumber v-model:value="year" class="w-140px" :min="2000" :max="2100" :precision="0" />
        <NButton type="primary" :loading="loading" @click="load">查询</NButton>
        <div class="flex-1"></div>
        <NTag :type="balanced ? 'success' : 'error'">
          {{ balanced ? '借贷平衡' : '借贷不平衡' }}
        </NTag>
        <NButton type="primary" :loading="saving" @click="save">保存期初</NButton>
      </div>

      <NAlert type="info" :bordered="false" class="mb-16px">
        录入资产/负债/所有者权益科目的年度期初余额；保存后资产负债表会自动包含该年度期初。
      </NAlert>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.accountId"
        :pagination="false"
        :scroll-x="900"
      />

      <div class="mt-16px flex justify-end gap-32px text-14px">
        <span>借方合计：{{ Number(totalDebit || 0).toFixed(2) }}</span>
        <span>贷方合计：{{ Number(totalCredit || 0).toFixed(2) }}</span>
      </div>
    </NCard>
  </div>
</template>
