<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import { closePeriod, fetchPeriodPage, reopenPeriod } from '@/service/api';
import type { PeriodView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'FinancePeriod'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const closing = ref(false);
const rows = ref<PeriodView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10 });
const targetPeriod = ref(dayjs().format('YYYY-MM'));

const statusLabels: Record<string, string> = {
  OPEN: '未月结',
  CLOSED: '已月结'
};

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<PeriodView> = [
  { title: '期间', key: 'period', width: 120 },
  {
    title: '状态',
    key: 'status',
    width: 110,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'CLOSED' ? 'success' : 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '月结时间', key: 'closedAt', width: 170, render: row => time(row.closedAt) },
  { title: '操作人', key: 'closedByName', width: 120, render: row => row.closedByName || '-' },
  { title: '备注', key: 'remark', minWidth: 160, render: row => row.remark || '-' },
  { title: '更新时间', key: 'updatedAt', width: 170, render: row => time(row.updatedAt) },
  {
    title: '操作',
    key: 'actions',
    width: 130,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () =>
            row.status === 'CLOSED'
              ? [
                  h(
                    NPopconfirm,
                    { onPositiveClick: () => runReopen(row.period) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'warning', ghost: true, disabled: !has('fin:period:update') },
                          { default: () => '反月结' }
                        ),
                      default: () => '反月结后该期间单据可再次修改，是否继续？'
                    }
                  )
                ]
              : [
                  h(
                    NPopconfirm,
                    { onPositiveClick: () => runClose(row.period) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'primary', ghost: true, disabled: !has('fin:period:update') },
                          { default: () => '月结' }
                        ),
                      default: () => '月结后该期间库存单据将被锁定，是否继续？'
                    }
                  )
                ]
        }
      )
  }
];

async function load() {
  loading.value = true;
  const { data, error } = await fetchPeriodPage({ current: query.current, size: query.size });
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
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

async function runClose(period: string) {
  closing.value = true;
  const res = await closePeriod(period);
  closing.value = false;
  if (res.error) return;
  message.success(`期间 ${period} 已月结`);
  await load();
}

async function runReopen(period: string) {
  const res = await reopenPeriod(period);
  if (res.error) return;
  message.success(`期间 ${period} 已反月结`);
  await load();
}

async function closeTarget() {
  if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(targetPeriod.value)) {
    message.error('期间格式应为 YYYY-MM');
    return;
  }
  await runClose(targetPeriod.value);
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <span class="text-14px">月结期间</span>
        <NInput v-model:value="targetPeriod" class="w-150px" placeholder="YYYY-MM" />
        <NButton type="primary" :loading="closing" @click="closeTarget">月结</NButton>
        <span class="text-12px text-#888">月结后该期间入库、出库、调拨、盘点单据将被锁定</span>
        <div class="flex-1"></div>
        <NButton @click="load">刷新</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1000"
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
