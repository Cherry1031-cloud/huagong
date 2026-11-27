<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import { createTenantPaymentOrder, fetchMyTenantBills } from '@/service/api';
import type { TenantBill, TenantPaymentOrder } from '@/service/api';

defineOptions({
  name: 'BillingMy'
});

const message = useMessage();

const loading = ref(false);
const rows = ref<TenantBill[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10 });

const statusLabels: Record<string, string> = { UNPAID: '未支付', PAID: '已支付', VOID: '已作废' };
const statusTypes: Record<string, 'warning' | 'success' | 'default' | 'error'> = {
  UNPAID: 'warning',
  PAID: 'success',
  VOID: 'default'
};

const paymentOrder = ref<TenantPaymentOrder | null>(null);
const payVisible = ref(false);
const payLoading = ref(false);

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

async function load() {
  loading.value = true;
  const res = await fetchMyTenantBills({ current: query.current, size: query.size });
  loading.value = false;
  if (!res.error && res.data) {
    rows.value = res.data.records;
    total.value = res.data.total;
  }
}

async function createPayLink(row: TenantBill) {
  payLoading.value = true;
  const res = await createTenantPaymentOrder(row.id);
  payLoading.value = false;
  if (res.error || !res.data) {
    return;
  }
  paymentOrder.value = res.data;
  payVisible.value = true;
}

async function copyText(value: string) {
  try {
    await navigator.clipboard.writeText(value);
    message.success('已复制');
  } catch {
    message.error('复制失败，请手动复制');
  }
}

async function refreshAfterPay() {
  payVisible.value = false;
  await load();
}

const columns: DataTableColumns<TenantBill> = [
  { title: '账单号', key: 'billNo', width: 170 },
  { title: '套餐', key: 'plan', width: 100 },
  { title: '用户数', key: 'seats', width: 80, align: 'center' },
  {
    title: '账期',
    key: 'period',
    width: 200,
    render: row => `${row.periodStart} ~ ${row.periodEnd}`
  },
  { title: '金额', key: 'amount', width: 120, align: 'right', render: row => `¥${money(row.amount)}` },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row => {
      const overdue = row.status === 'UNPAID' && row.overdue;
      return h(
        NTag,
        { size: 'small', type: overdue ? 'error' : statusTypes[row.status] || 'default' },
        { default: () => (overdue ? '已逾期' : statusLabels[row.status] || row.status) }
      );
    }
  },
  { title: '支付时间', key: 'paidAt', width: 160, render: row => time(row.paidAt) },
  {
    title: '操作',
    key: 'actions',
    width: 110,
    render: row =>
      row.status === 'UNPAID'
        ? h(
            NButton,
            { size: 'small', type: 'primary', loading: payLoading.value, onClick: () => createPayLink(row) },
            { default: () => '去支付' }
          )
        : '-'
  }
];

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <template #header>
        <div class="flex items-center justify-between">
          <span>账单中心</span>
          <NButton size="small" :loading="loading" @click="load">刷新</NButton>
        </div>
      </template>

      <NAlert type="info" :bordered="false" class="mb-16px">
        账单由平台生成。未支付账单可在线支付；支付结果以渠道回调为准，支付完成后可刷新查看。
      </NAlert>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        size="small"
      />

      <div class="mt-12px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          @update:page="
            query.current = $event;
            load();
          "
        />
      </div>
    </NCard>

    <NModal v-model:show="payVisible" preset="card" title="在线支付" class="w-520px max-w-92vw">
      <NDescriptions v-if="paymentOrder" :column="1" label-placement="left" bordered>
        <NDescriptionsItem label="订单号">{{ paymentOrder.orderNo }}</NDescriptionsItem>
        <NDescriptionsItem label="渠道">{{ paymentOrder.channel }}</NDescriptionsItem>
        <NDescriptionsItem label="金额">¥{{ money(paymentOrder.amount) }}</NDescriptionsItem>
        <NDescriptionsItem label="状态">{{ paymentOrder.status }}</NDescriptionsItem>
        <NDescriptionsItem label="支付地址">
          <a :href="paymentOrder.payUrl" target="_blank" rel="noopener noreferrer" class="break-all text-primary">
            {{ paymentOrder.payUrl }}
          </a>
        </NDescriptionsItem>
      </NDescriptions>
      <p class="mt-12px text-12px text-#999">
        打开支付页完成付款后，请返回本页点击“刷新”。若渠道暂未配置，请联系平台管理员。
      </p>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton v-if="paymentOrder" @click="copyText(paymentOrder.payUrl)">复制链接</NButton>
          <NButton v-if="paymentOrder" tag="a" :href="paymentOrder.payUrl" target="_blank" type="primary" ghost>
            打开支付页
          </NButton>
          <NButton type="primary" @click="refreshAfterPay">我已支付，刷新</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
