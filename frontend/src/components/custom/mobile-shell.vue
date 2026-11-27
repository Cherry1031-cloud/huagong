<script setup lang="ts">
import { computed } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useBrandingStore } from '@/store/modules/branding';

defineProps<{
  title: string;
}>();

const router = useRouter();
const route = useRoute();
const branding = useBrandingStore();

const tabs = [
  { label: '首页', path: '/m/home', icon: 'carbon:home' },
  { label: '审批', path: '/m/approvals', icon: 'carbon:task-approved' },
  { label: '跟进', path: '/m/followups', icon: 'carbon:chat' },
  { label: '应收', path: '/m/receivables', icon: 'carbon:receipt' },
  { label: '我的', path: '/m/me', icon: 'carbon:user-avatar' }
];

const activePath = computed(() => route.path);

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
        <div class="text-11px text-gray-400">{{ branding.name || '厘果 CRM' }} · 移动端</div>
      </div>
      <NButton text type="primary" size="small" @click="toDesktop">桌面版</NButton>
    </header>

    <main class="px-12px py-12px">
      <slot />
    </main>

    <nav class="fixed bottom-0 left-0 right-0 z-10 flex border-t border-gray-200 bg-white">
      <button
        v-for="tab in tabs"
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
