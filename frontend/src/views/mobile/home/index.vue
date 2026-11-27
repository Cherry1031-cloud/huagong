<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import dayjs from 'dayjs';
import { fetchApprovalPage, fetchDashboardInsights, fetchFollowUpReminders, fetchReceivablePage } from '@/service/api';
import type { FollowUpView } from '@/service/api';
import { useAuth } from '@/hooks/business/auth';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileHome'
});

const router = useRouter();
const { hasAuth } = useAuth();
const pendingApprovals = ref(0);
const overdueReceivables = ref(0);
const todayFollowUps = ref(0);
const lowStock = ref(0);
const reminders = ref<FollowUpView[]>([]);
const loading = ref(false);

const cards = [
  {
    key: 'approval',
    label: '待办审批',
    icon: 'carbon:task-approved',
    color: '#2563eb',
    path: '/m/approvals',
    auth: 'approval:query'
  },
  {
    key: 'followup',
    label: '今日跟进',
    icon: 'carbon:chat',
    color: '#16a34a',
    path: '/m/followups',
    auth: 'crm:followup:query'
  },
  {
    key: 'receivable',
    label: '逾期应收',
    icon: 'carbon:receipt',
    color: '#dc2626',
    path: '/m/receivables',
    auth: 'fin:receivable:query'
  },
  {
    key: 'stock',
    label: '低库存',
    icon: 'carbon:warning-alt',
    color: '#d97706',
    path: '/m/stock',
    auth: 'inv:stock:query'
  }
];

const shortcuts = [
  { label: '考勤打卡', icon: 'carbon:time', path: '/m/attendance', auth: '' },
  { label: '请假', icon: 'carbon:calendar', path: '/m/leave', auth: '' },
  { label: '客户查询', icon: 'carbon:user-multiple', path: '/m/customers', auth: 'crm:customer:query' },
  { label: '合同查询', icon: 'carbon:document', path: '/m/contracts', auth: 'sal:contract:query' },
  { label: '库存查询', icon: 'carbon:inventory-management', path: '/m/stock', auth: 'inv:stock:query' }
];

const visibleCards = computed(() => cards.filter(card => hasAuth(card.auth)));
const visibleShortcuts = computed(() => shortcuts.filter(item => !item.auth || hasAuth(item.auth)));

function countOf(key: string) {
  if (key === 'approval') return pendingApprovals.value;
  if (key === 'followup') return todayFollowUps.value;
  if (key === 'receivable') return overdueReceivables.value;
  return lowStock.value;
}

async function load() {
  loading.value = true;
  const approvalRes = hasAuth('approval:query')
    ? await fetchApprovalPage({ current: 1, size: 1, status: 'PENDING' })
    : null;
  const receivableRes = hasAuth('fin:receivable:query')
    ? await fetchReceivablePage({ current: 1, size: 1, status: 'OVERDUE' })
    : null;
  const reminderRes = hasAuth('crm:followup:query')
    ? await fetchFollowUpReminders('TODAY', { current: 1, size: 5 })
    : null;
  const insightRes = hasAuth('inv:stock:query') ? await fetchDashboardInsights() : null;

  if (approvalRes && !approvalRes.error && approvalRes.data) pendingApprovals.value = approvalRes.data.total;
  if (receivableRes && !receivableRes.error && receivableRes.data) {
    overdueReceivables.value = receivableRes.data.total;
  }
  if (reminderRes && !reminderRes.error && reminderRes.data) {
    todayFollowUps.value = reminderRes.data.total;
    reminders.value = reminderRes.data.records;
  }
  if (insightRes && !insightRes.error && insightRes.data) lowStock.value = insightRes.data.lowStock?.length || 0;
  loading.value = false;
}

function go(path: string) {
  router.push(path);
}

onMounted(load);
</script>

<template>
  <MobileShell title="移动工作台">
    <div class="mb-14px rounded-12px bg-gradient-to-r from-blue-600 to-blue-500 p-18px text-white">
      <div class="text-16px font-500">你好，{{ dayjs().format('MM 月 DD 日') }}</div>
      <div class="mt-6px text-12px text-white/80">随时处理审批、跟进与回款</div>
    </div>

    <div class="grid grid-cols-2 gap-10px">
      <div
        v-for="card in visibleCards"
        :key="card.key"
        class="rounded-12px bg-white p-16px shadow-sm active:opacity-70"
        @click="go(card.path)"
      >
        <div class="flex items-center justify-between">
          <SvgIcon :icon="card.icon" class="text-24px" :style="{ color: card.color }" />
          <span class="text-24px font-600" :style="{ color: card.color }">{{ countOf(card.key) }}</span>
        </div>
        <div class="mt-8px text-13px text-gray-600">{{ card.label }}</div>
      </div>
    </div>

    <div class="mb-8px mt-18px text-15px font-500">快捷查询</div>
    <div class="grid grid-cols-3 gap-8px">
      <div
        v-for="item in visibleShortcuts"
        :key="item.path"
        class="flex flex-col items-center gap-6px rounded-10px bg-white py-14px shadow-sm active:opacity-70"
        @click="go(item.path)"
      >
        <SvgIcon :icon="item.icon" class="text-22px text-blue-600" />
        <span class="text-12px text-gray-600">{{ item.label }}</span>
      </div>
    </div>

    <div v-if="hasAuth('crm:followup:query')" class="mb-8px mt-18px flex items-center justify-between">
      <span class="text-15px font-500">今日跟进</span>
      <NButton text type="primary" size="small" @click="go('/m/followups')">全部</NButton>
    </div>
    <NSpin v-if="hasAuth('crm:followup:query')" :show="loading">
      <div v-if="reminders.length" class="flex flex-col gap-8px">
        <div
          v-for="item in reminders"
          :key="item.id"
          class="rounded-10px bg-white p-14px shadow-sm"
          @click="go('/m/followups')"
        >
          <div class="flex items-center justify-between">
            <span class="text-14px font-500">{{ item.customerName || '客户' }}</span>
            <span class="text-11px text-gray-400">
              {{ item.nextTime ? dayjs(item.nextTime).format('MM-DD HH:mm') : '' }}
            </span>
          </div>
          <div class="mt-6px text-12px text-gray-500">{{ item.content }}</div>
        </div>
      </div>
      <div v-else class="rounded-10px bg-white p-20px text-center text-13px text-gray-400">今日暂无跟进提醒</div>
    </NSpin>
  </MobileShell>
</template>
