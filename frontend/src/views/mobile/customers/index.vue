<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { fetchCustomerPage } from '@/service/api';
import type { CustomerView } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';
import ScanCode from '@/components/custom/scan-code.vue';

defineOptions({
  name: 'MobileCustomers'
});

const keyword = ref('');
const rows = ref<CustomerView[]>([]);
const total = ref(0);
const current = ref(1);
const loading = ref(false);
const size = 20;

async function load(reset = false) {
  if (loading.value) return;
  if (reset) {
    current.value = 1;
  }
  loading.value = true;
  const { data, error } = await fetchCustomerPage({
    current: current.value,
    size,
    keyword: keyword.value.trim() || undefined
  });
  loading.value = false;
  if (error || !data) return;
  rows.value = reset ? data.records : [...rows.value, ...data.records];
  total.value = data.total;
}

function search() {
  load(true);
}

function onScanned(value: string) {
  keyword.value = value;
  load(true);
}

function loadMore() {
  if (rows.value.length >= total.value) return;
  current.value += 1;
  load();
}

onMounted(() => load(true));
</script>

<template>
  <MobileShell title="客户查询">
    <div class="mb-12px flex gap-8px">
      <NInput v-model:value="keyword" placeholder="客户名称 / 编码" clearable @keyup.enter="search" />
      <ScanCode @scanned="onScanned" />
      <NButton type="primary" :loading="loading" @click="search">查询</NButton>
    </div>

    <NSpin :show="loading && !rows.length">
      <div v-if="rows.length" class="flex flex-col gap-8px">
        <div v-for="item in rows" :key="item.id" class="rounded-10px bg-white p-14px shadow-sm">
          <div class="flex items-start justify-between gap-8px">
            <div class="min-w-0">
              <div class="truncate text-14px font-500">{{ item.name }}</div>
              <div class="mt-4px text-11px text-gray-400">
                {{ item.code }} · {{ item.level || '未分级' }} · {{ item.ownerName || '未分配' }}
              </div>
            </div>
            <NTag size="small" :type="item.status === 1 ? 'success' : 'default'">
              {{ item.status === 1 ? '正常' : '停用' }}
            </NTag>
          </div>
          <div v-if="item.phone" class="mt-8px">
            <a :href="`tel:${item.phone}`" class="text-13px text-blue-600">{{ item.phone }}</a>
          </div>
          <div v-if="item.address" class="mt-4px text-12px text-gray-500">{{ item.address }}</div>
        </div>
        <NButton v-if="rows.length < total" block secondary :loading="loading" @click="loadMore">
          加载更多（{{ rows.length }}/{{ total }}）
        </NButton>
      </div>
      <div v-else-if="!loading" class="rounded-10px bg-white p-24px text-center text-13px text-gray-400">
        没有找到客户
      </div>
    </NSpin>
  </MobileShell>
</template>
