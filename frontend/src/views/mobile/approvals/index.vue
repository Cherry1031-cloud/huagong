<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { NButton, NPopconfirm, NTag, useMessage } from 'naive-ui';
import dayjs from 'dayjs';
import { approveApproval, fetchApprovalPage, rejectApproval } from '@/service/api';
import type { ApprovalInstanceView } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileApprovals'
});

const message = useMessage();
const loading = ref(false);
const rows = ref<ApprovalInstanceView[]>([]);
const total = ref(0);

const bizLabels: Record<string, string> = {
  PURCHASE_ORDER: '采购订单',
  PAYABLE_PAYMENT: '付款审批',
  RECEIVABLE_RECEIVE: '收款审批',
  CONTRACT_DISCOUNT: '合同折扣',
  EXPENSE_REIMBURSEMENT: '费用报销',
  LEAVE_REQUEST: '请假申请'
};

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('MM-DD HH:mm') : '';
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchApprovalPage({ current: 1, size: 50, status: 'PENDING' });
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function approve(row: ApprovalInstanceView) {
  const res = await approveApproval(row.id, '移动端审批通过');
  if (res.error) return;
  message.success('已通过');
  await load();
}

async function reject(row: ApprovalInstanceView) {
  const res = await rejectApproval(row.id, '移动端驳回');
  if (res.error) return;
  message.success('已驳回');
  await load();
}

onMounted(load);
</script>

<template>
  <MobileShell title="待办审批">
    <div class="mb-10px flex items-center justify-between text-12px text-gray-500">
      <span>待处理 {{ total }} 条</span>
      <NButton text type="primary" size="small" @click="load">刷新</NButton>
    </div>

    <NSpin :show="loading">
      <div v-if="rows.length" class="flex flex-col gap-10px">
        <div v-for="row in rows" :key="row.id" class="rounded-12px bg-white p-15px shadow-sm">
          <div class="flex items-start justify-between gap-8px">
            <div class="min-w-0 flex-1">
              <div class="truncate text-14px font-500">{{ row.title }}</div>
              <div class="mt-4px text-11px text-gray-400">
                {{ row.bizNo }} · {{ row.applicantName || '-' }} · {{ time(row.createdAt) }}
              </div>
            </div>
            <NTag size="small" type="warning">{{ bizLabels[row.bizType] || row.bizType }}</NTag>
          </div>
          <div class="mt-10px flex items-center justify-between">
            <span class="text-16px font-600 text-red-500">¥ {{ money(row.amount) }}</span>
            <div class="flex gap-8px">
              <NPopconfirm @positive-click="reject(row)">
                <template #trigger>
                  <NButton size="small" type="error" ghost>驳回</NButton>
                </template>
                确认驳回该审批？
              </NPopconfirm>
              <NPopconfirm @positive-click="approve(row)">
                <template #trigger>
                  <NButton size="small" type="success">通过</NButton>
                </template>
                确认通过该审批？
              </NPopconfirm>
            </div>
          </div>
        </div>
      </div>
      <div v-else class="rounded-12px bg-white p-24px text-center text-13px text-gray-400">暂无待办审批</div>
    </NSpin>
  </MobileShell>
</template>
