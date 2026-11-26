<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { NButton, NInput, NInputNumber, NModal, NTag, useMessage } from 'naive-ui';
import { fetchReceivablePage, receiveReceivable } from '@/service/api';
import type { ReceivableView } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileReceivables'
});

const message = useMessage();
const loading = ref(false);
const scope = ref<'OVERDUE' | 'PENDING'>('OVERDUE');
const rows = ref<ReceivableView[]>([]);
const total = ref(0);

const statusLabels: Record<string, string> = {
  PENDING: '待收',
  PARTIAL: '部分收款',
  OVERDUE: '已逾期',
  PAID: '已收清'
};

const showModal = ref(false);
const saving = ref(false);
const current = ref<ReceivableView | null>(null);
const form = reactive({ amount: 0, remark: '' });

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchReceivablePage({ current: 1, size: 50, status: scope.value });
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function switchScope(value: 'OVERDUE' | 'PENDING') {
  scope.value = value;
  await load();
}

function openReceive(row: ReceivableView) {
  current.value = row;
  form.amount = Number(row.outstandingAmount || 0);
  form.remark = '';
  showModal.value = true;
}

async function submitReceive() {
  if (!current.value || !form.amount) {
    message.error('请填写收款金额');
    return;
  }
  if (form.amount > Number(current.value.outstandingAmount || 0)) {
    message.error('收款金额不能超过未收金额');
    return;
  }
  saving.value = true;
  const res = await receiveReceivable(current.value.id, {
    amount: Number(form.amount),
    remark: form.remark || null
  });
  saving.value = false;
  if (res.error) return;
  message.success(res.data?.status === 'PENDING_APPROVAL' ? '已提交收款审批' : '收款已登记');
  showModal.value = false;
  await load();
}

onMounted(load);
</script>

<template>
  <MobileShell title="应收催收">
    <div class="mb-10px flex items-center justify-between">
      <div class="flex rounded-8px bg-gray-200 p-2px">
        <button
          class="rounded-6px px-14px py-6px text-12px"
          :class="scope === 'OVERDUE' ? 'bg-white font-500 shadow-sm' : 'text-gray-500'"
          @click="switchScope('OVERDUE')"
        >
          已逾期
        </button>
        <button
          class="rounded-6px px-14px py-6px text-12px"
          :class="scope === 'PENDING' ? 'bg-white font-500 shadow-sm' : 'text-gray-500'"
          @click="switchScope('PENDING')"
        >
          待收
        </button>
      </div>
      <span class="text-12px text-gray-500">共 {{ total }} 期</span>
    </div>

    <NSpin :show="loading">
      <div v-if="rows.length" class="flex flex-col gap-10px">
        <div v-for="row in rows" :key="row.id" class="rounded-12px bg-white p-15px shadow-sm">
          <div class="flex items-start justify-between gap-8px">
            <div class="min-w-0">
              <div class="truncate text-14px font-500">{{ row.customerName || '客户' }}</div>
              <div class="mt-4px text-11px text-gray-400">
                {{ row.contractCode || '-' }} · 第 {{ row.seq }} 期 · {{ row.planDate || '-' }}
              </div>
            </div>
            <NTag size="small" :type="row.status === 'OVERDUE' ? 'error' : 'warning'">
              {{ statusLabels[row.status] || row.status }}
            </NTag>
          </div>
          <div class="mt-10px flex items-end justify-between">
            <div>
              <div class="text-11px text-gray-400">未收</div>
              <div class="text-18px font-600 text-red-500">¥ {{ money(row.outstandingAmount) }}</div>
            </div>
            <div class="text-right text-11px text-gray-400">
              <div>应收 ¥{{ money(row.amount) }}</div>
              <div>已收 ¥{{ money(row.receivedAmount) }}</div>
            </div>
          </div>
          <div class="mt-10px flex justify-end">
            <NButton size="small" type="primary" ghost @click="openReceive(row)">登记收款</NButton>
          </div>
        </div>
      </div>
      <div v-else class="rounded-12px bg-white p-24px text-center text-13px text-gray-400">
        {{ scope === 'OVERDUE' ? '暂无逾期应收' : '暂无待收款项' }}
      </div>
    </NSpin>

    <NModal v-model:show="showModal" preset="card" title="登记收款" style="width: 92vw; max-width: 440px">
      <div class="flex flex-col gap-12px">
        <div class="text-13px text-gray-500">
          {{ current?.customerName }} · 未收 ¥{{ money(current?.outstandingAmount) }}
        </div>
        <NInputNumber v-model:value="form.amount" class="w-full" :min="0.01" :precision="2" placeholder="收款金额" />
        <NInput v-model:value="form.remark" placeholder="备注（可选）" />
        <div class="text-11px text-gray-400">若已配置收款审批流，提交后将进入审批中心。</div>
      </div>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submitReceive">提交</NButton>
        </div>
      </template>
    </NModal>
  </MobileShell>
</template>
