<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { localStg } from '@/utils/storage';
import { fetchMyCompanies } from '@/service/api';
import type { Company } from '@/service/api';
import { useBrandingStore } from '@/store/modules/branding';
import { useAuth } from '@/hooks/business/auth';

defineProps<{
  title: string;
}>();

const router = useRouter();
const route = useRoute();
const branding = useBrandingStore();
const { hasAuth } = useAuth();

const tabs = [
  { label: '首页', path: '/m/home', icon: 'carbon:home', auth: '' },
  { label: '审批', path: '/m/approvals', icon: 'carbon:task-approved', auth: 'approval:query' },
  { label: '跟进', path: '/m/followups', icon: 'carbon:chat', auth: 'crm:followup:query' },
  { label: '应收', path: '/m/receivables', icon: 'carbon:receipt', auth: 'fin:receivable:query' },
  { label: '我的', path: '/m/me', icon: 'carbon:user-avatar', auth: '' }
];

const visibleTabs = computed(() => tabs.filter(tab => !tab.auth || hasAuth(tab.auth)));

const activePath = computed(() => route.path);

const companies = ref<Company[]>([]);
const companyId = ref(localStg.get('companyId') || 'ALL');
const companyOptions = computed(() => [
  { label: '全部公司', value: 'ALL' },
  ...companies.value.map(item => ({ label: item.name, value: item.id }))
]);

async function loadCompanies() {
  const { data, error } = await fetchMyCompanies();
  if (error || !data?.length) return;
  companies.value = data;
  if (companyId.value === 'ALL') return;
  if (!data.some(item => item.id === companyId.value)) {
    companyId.value = 'ALL';
    localStg.set('companyId', 'ALL');
    window.location.reload();
  }
}

function changeCompany(value: string) {
  localStg.set('companyId', value);
  window.location.reload();
}

onMounted(loadCompanies);

function go(path: string) {
  if (path !== route.path) router.push(path);
}

function toDesktop() {
  router.push('/');
}
</script>

<template>
  <div class="min-h-screen bg-#f5f6f8 pb-70px">
    <header class="sticky top-0 z-10 flex items-center justify-between bg-white px-16px py-14px shadow-sm">
      <div>
        <div class="text-17px font-600">{{ title }}</div>
        <div class="text-11px text-gray-400">{{ branding.name || '山东宇硕化工有限公司' }} · 移动端</div>
      </div>
      <div class="flex items-center gap-6px">
        <NSelect
          v-if="companies.length > 1"
          :value="companyId"
          :options="companyOptions"
          size="small"
          class="w-110px"
          @update:value="changeCompany"
        />
        <NButton text type="primary" size="small" @click="toDesktop">桌面版</NButton>
      </div>
    </header>

    <main class="px-12px py-12px">
      <slot />
    </main>

    <nav class="fixed bottom-0 left-0 right-0 z-10 flex border-t border-gray-200 bg-white">
      <button
        v-for="tab in visibleTabs"
        :key="tab.path"
        class="flex flex-1 flex-col items-center gap-2px py-10px text-12px"
        :class="activePath === tab.path ? 'text-primary' : 'text-gray-500'"
        @click="go(tab.path)"
      >
        <SvgIcon :icon="tab.icon" class="text-22px" />
        <span>{{ tab.label }}</span>
      </button>
    </nav>
  </div>
</template>
