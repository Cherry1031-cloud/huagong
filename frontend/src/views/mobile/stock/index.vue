<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { fetchInventoryPage } from '@/service/api';
import type { InventoryView } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';
import ScanCode from '@/components/custom/scan-code.vue';

defineOptions({
  name: 'MobileStock'
});

const keyword = ref('');
const rows = ref<InventoryView[]>([]);
const total = ref(0);
const current = ref(1);
const loading = ref(false);
const size = 20;

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

async function load(reset = false) {
  if (loading.value) return;
  if (reset) current.value = 1;
  loading.value = true;
  const { data, error } = await fetchInventoryPage({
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
  <MobileShell title="库存查询">
    <div class="mb-12px flex gap-8px">
      <NInput v-model:value="keyword" placeholder="产品名称 / 编码" clearable @keyup.enter="search" />
      <ScanCode @scanned="onScanned" />
      <NButton type="primary" :loading="loading" @click="search">查询</NButton>
    </div>

    <NSpin :show="loading && !rows.length">
      <div v-if="rows.length" class="flex flex-col gap-8px">
        <div v-for="item in rows" :key="item.id" class="rounded-10px bg-white p-14px shadow-sm">
          <div class="flex items-start justify-between gap-8px">
            <div class="min-w-0">
              <div class="truncate text-14px font-500">{{ item.productName }}</div>
              <div class="mt-4px text-11px text-gray-400">
                {{ item.productCode }} · {{ item.spec || '-' }} · {{ item.warehouseName }}
              </div>
            </div>
            <span class="whitespace-nowrap text-15px font-600 text-blue-600">
              {{ Number(item.quantity || 0) }} {{ item.unit || '' }}
            </span>
          </div>
          <div class="mt-6px flex justify-between text-11px text-gray-400">
            <span>成本价 ¥{{ money(item.avgCost) }}</span>
            <span>金额 ¥{{ money(item.amount) }}</span>
          </div>
        </div>
        <NButton v-if="rows.length < total" block secondary :loading="loading" @click="loadMore">
          加载更多（{{ rows.length }}/{{ total }}）
        </NButton>
      </div>
      <div v-else-if="!loading" class="rounded-10px bg-white p-24px text-center text-13px text-gray-400">
        没有找到库存记录
      </div>
    </NSpin>
  </MobileShell>
</template>
