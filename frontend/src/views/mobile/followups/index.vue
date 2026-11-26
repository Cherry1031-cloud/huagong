<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { NButton, NInput, NModal, NSelect, useMessage } from 'naive-ui';
import type { SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { createFollowUp, fetchCustomerPage, fetchFollowUpReminders } from '@/service/api';
import type { CustomerView, FollowUpPayload, FollowUpView } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileFollowUps'
});

const message = useMessage();
const loading = ref(false);
const scope = ref<'TODAY' | 'OVERDUE'>('TODAY');
const rows = ref<FollowUpView[]>([]);
const total = ref(0);
const customers = ref<CustomerView[]>([]);

const customerOptions = computed<SelectOption[]>(() =>
  customers.value.map(item => ({ label: item.name, value: item.id }))
);

const typeLabels: Record<string, string> = {
  PHONE: '电话',
  VISIT: '拜访',
  WECHAT: '微信',
  EMAIL: '邮件',
  OTHER: '其他'
};

const showModal = ref(false);
const saving = ref(false);
const form = reactive({
  customerId: null as string | null,
  type: 'PHONE',
  content: '',
  nextTime: null as number | null
});

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('MM-DD HH:mm') : '-';
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchFollowUpReminders(scope.value, { current: 1, size: 50 });
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function switchScope(value: 'TODAY' | 'OVERDUE') {
  scope.value = value;
  await load();
}

async function loadCustomers() {
  const { data, error } = await fetchCustomerPage({ current: 1, size: 200, status: 1 });
  if (!error && data) customers.value = data.records;
}

function openCreate() {
  form.customerId = null;
  form.type = 'PHONE';
  form.content = '';
  form.nextTime = Date.now();
  showModal.value = true;
}

async function submit() {
  if (!form.customerId || !form.content.trim()) {
    message.error('请选择客户并填写跟进内容');
    return;
  }
  const payload: FollowUpPayload = {
    customerId: form.customerId,
    type: form.type,
    content: form.content.trim(),
    nextTime: form.nextTime ? dayjs(form.nextTime).format('YYYY-MM-DD HH:mm:ss') : null
  };
  saving.value = true;
  const res = await createFollowUp(payload);
  saving.value = false;
  if (res.error) return;
  message.success('跟进已记录');
  showModal.value = false;
  await load();
}

onMounted(async () => {
  await Promise.all([load(), loadCustomers()]);
});
</script>

<template>
  <MobileShell title="客户跟进">
    <div class="mb-10px flex items-center justify-between">
      <div class="flex rounded-8px bg-gray-200 p-2px">
        <button
          class="rounded-6px px-14px py-6px text-12px"
          :class="scope === 'TODAY' ? 'bg-white font-500 shadow-sm' : 'text-gray-500'"
          @click="switchScope('TODAY')"
        >
          今日
        </button>
        <button
          class="rounded-6px px-14px py-6px text-12px"
          :class="scope === 'OVERDUE' ? 'bg-white font-500 shadow-sm' : 'text-gray-500'"
          @click="switchScope('OVERDUE')"
        >
          已逾期
        </button>
      </div>
      <NButton type="primary" size="small" @click="openCreate">新增跟进</NButton>
    </div>

    <NSpin :show="loading">
      <div v-if="rows.length" class="flex flex-col gap-10px">
        <div v-for="row in rows" :key="row.id" class="rounded-12px bg-white p-15px shadow-sm">
          <div class="flex items-center justify-between">
            <span class="text-14px font-500">{{ row.customerName || '客户' }}</span>
            <span class="rounded-4px bg-blue-50 px-6px py-2px text-11px text-blue-600">
              {{ typeLabels[row.type || ''] || row.type || '-' }}
            </span>
          </div>
          <div class="mt-8px text-13px text-gray-600">{{ row.content }}</div>
          <div class="mt-8px flex justify-between text-11px text-gray-400">
            <span>计划：{{ time(row.nextTime) }}</span>
            <span>{{ row.ownerName || '' }}</span>
          </div>
        </div>
      </div>
      <div v-else class="rounded-12px bg-white p-24px text-center text-13px text-gray-400">
        {{ scope === 'TODAY' ? '今日暂无跟进' : '没有逾期跟进' }}
      </div>
    </NSpin>

    <NModal v-model:show="showModal" preset="card" title="新增跟进" style="width: 92vw; max-width: 460px">
      <div class="flex flex-col gap-12px">
        <NSelect v-model:value="form.customerId" :options="customerOptions" placeholder="选择客户" filterable />
        <NSelect
          v-model:value="form.type"
          :options="[
            { label: '电话', value: 'PHONE' },
            { label: '拜访', value: 'VISIT' },
            { label: '微信', value: 'WECHAT' },
            { label: '邮件', value: 'EMAIL' },
            { label: '其他', value: 'OTHER' }
          ]"
        />
        <NInput v-model:value="form.content" type="textarea" :rows="4" placeholder="跟进内容" />
        <NDatePicker v-model:value="form.nextTime" type="datetime" class="w-full" placeholder="下次跟进时间" />
      </div>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </MobileShell>
</template>
