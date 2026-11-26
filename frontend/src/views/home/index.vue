<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { fetchDashboardSummary } from '@/service/api';
import type { DashboardSummary } from '@/service/api';
import { useAuthStore } from '@/store/modules/auth';

const router = useRouter();
const authStore = useAuthStore();

const userName = computed(() => authStore.userInfo.userName || '用户');
const summary = ref<DashboardSummary | null>(null);

function money(value: number | null | undefined) {
  return value === null || value === undefined ? '--' : Number(value).toFixed(2);
}

const stats = computed(() => [
  {
    label: '客户总数',
    value: summary.value ? String(summary.value.customerCount) : '--',
    hint: `本月新增 ${summary.value?.newCustomerCount ?? 0}`
  },
  {
    label: '合同总额',
    value: money(summary.value?.contractAmount),
    hint: `合同数 ${summary.value?.contractCount ?? 0}`
  },
  {
    label: '待收款',
    value: money(summary.value?.receivableAmount),
    hint: '未收完计划合计'
  },
  {
    label: '逾期收款',
    value: money(summary.value?.overdueAmount),
    hint: '已过计划日期'
  }
]);

const shortcuts = [
  { label: '客户列表', desc: '客户档案与联系人', path: '/crm/customer' },
  { label: '合同列表', desc: '合同/明细/收款计划', path: '/sales/contract' },
  { label: '跟进记录', desc: '今日与逾期跟进', path: '/crm/follow-up' },
  { label: '用户管理', desc: '账号、角色、状态', path: '/system/user' }
];

function go(path: string) {
  router.push(path);
}

onMounted(async () => {
  const { data, error } = await fetchDashboardSummary();
  if (!error && data) {
    summary.value = data;
  }
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="flex flex-wrap items-center justify-between gap-16px">
        <div>
          <h2 class="m-0 text-22px">华工 ERP 工作台</h2>
          <p class="mt-8px mb-0 text-14px text-#888">
            你好，{{ userName }}。客户、合同与收款已打通，数据实时来自后端。
          </p>
        </div>
        <NTag type="success" round>系统运行正常</NTag>
      </div>
    </NCard>

    <NGrid class="mt-16px" :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi v-for="item in stats" :key="item.label" span="12 m:6">
        <NCard :bordered="false" class="card-wrapper">
          <div class="text-13px text-#888">{{ item.label }}</div>
          <div class="mt-8px text-26px font-600">{{ item.value }}</div>
          <div class="mt-4px text-12px text-#aaa">{{ item.hint }}</div>
        </NCard>
      </NGi>
    </NGrid>

    <NGrid class="mt-16px" :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi span="24 m:14">
        <NCard title="快捷入口" :bordered="false" class="card-wrapper">
          <div class="flex flex-wrap gap-12px">
            <NButton v-for="item in shortcuts" :key="item.path" secondary @click="go(item.path)">
              {{ item.label }}
            </NButton>
          </div>
          <div class="mt-16px flex flex-col gap-8px">
            <div v-for="item in shortcuts" :key="item.path" class="flex items-center justify-between text-14px">
              <span>{{ item.label }}</span>
              <span class="text-#888">{{ item.desc }}</span>
            </div>
          </div>
        </NCard>
      </NGi>
      <NGi span="24 m:10">
        <NCard title="当前进度" :bordered="false" class="card-wrapper">
          <NSteps :current="2" vertical>
            <NStep title="M0 平台基座" status="finish" />
            <NStep title="M1-01 ~ M1-04 客户/合同/收款" status="finish" />
            <NStep title="M1-05 列表/导出/工作台" status="process" />
            <NStep title="M2 采购/库存" status="wait" />
          </NSteps>
        </NCard>
      </NGi>
    </NGrid>
  </div>
</template>
