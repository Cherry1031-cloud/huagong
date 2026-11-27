<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { fetchContract, fetchContractPage } from '@/service/api';
import type { ContractView } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileContracts'
});

const keyword = ref('');
const status = ref<string | null>(null);
const rows = ref<ContractView[]>([]);
const total = ref(0);
const current = ref(1);
const loading = ref(false);
const size = 20;

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<ContractView | null>(null);

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  PENDING: '审批中',
  ACTIVE: '执行中',
  COMPLETED: '已完成',
  REJECTED: '已驳回',
  CANCELLED: '已取消'
};

const statusOptions = computed(() => Object.entries(statusLabels).map(([value, label]) => ({ label, value })));

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

async function load(reset = false) {
  if (loading.value) return;
  if (reset) current.value = 1;
  loading.value = true;
  const { data, error } = await fetchContractPage({
    current: current.value,
    size,
    keyword: keyword.value.trim() || undefined,
    status: status.value || undefined
  });
  loading.value = false;
  if (error || !data) return;
  rows.value = reset ? data.records : [...rows.value, ...data.records];
  total.value = data.total;
}

function search() {
  load(true);
}

function loadMore() {
  if (rows.value.length >= total.value) return;
  current.value += 1;
  load();
}

async function openDetail(row: ContractView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchContract(row.id);
  detailLoading.value = false;
  if (!error && data) detail.value = data;
}

onMounted(() => load(true));
</script>

<template>
  <MobileShell title="合同查询">
    <div class="mb-10px flex gap-8px">
      <NInput v-model:value="keyword" placeholder="合同号 / 标题 / 客户" clearable @keyup.enter="search" />
      <NButton type="primary" :loading="loading" @click="search">查询</NButton>
    </div>
    <NSelect
      v-model:value="status"
      class="mb-12px"
      :options="statusOptions"
      placeholder="全部状态"
      clearable
      @update:value="search"
    />

    <NSpin :show="loading && !rows.length">
      <div v-if="rows.length" class="flex flex-col gap-8px">
        <div
          v-for="item in rows"
          :key="item.id"
          class="rounded-10px bg-white p-14px shadow-sm active:opacity-70"
          @click="openDetail(item)"
        >
          <div class="flex items-start justify-between gap-8px">
            <div class="min-w-0">
              <div class="truncate text-14px font-500">{{ item.title }}</div>
              <div class="mt-4px text-11px text-gray-400">{{ item.code }} · {{ item.customerName || '-' }}</div>
            </div>
            <NTag size="small" :type="item.status === 'COMPLETED' ? 'success' : 'info'">
              {{ statusLabels[item.status] || item.status }}
            </NTag>
          </div>
          <div class="mt-8px flex items-center justify-between">
            <span class="text-16px font-600 text-blue-600">¥{{ money(item.totalAmount) }}</span>
            <span class="text-11px text-gray-400">{{ item.signDate || item.createdAt?.slice(0, 10) }}</span>
          </div>
        </div>
        <NButton v-if="rows.length < total" block secondary :loading="loading" @click="loadMore">
          加载更多（{{ rows.length }}/{{ total }}）
        </NButton>
      </div>
      <div v-else-if="!loading" class="rounded-10px bg-white p-24px text-center text-13px text-gray-400">
        没有找到合同
      </div>
    </NSpin>

    <NModal v-model:show="detailVisible" preset="card" title="合同详情" class="w-92vw max-w-560px">
      <NSpin :show="detailLoading">
        <template v-if="detail">
          <div class="text-16px font-600">{{ detail.title }}</div>
          <div class="mt-4px text-12px text-gray-500">
            {{ detail.code }} · {{ detail.customerName || '-' }} · {{ statusLabels[detail.status] || detail.status }}
          </div>
          <NDescriptions class="mt-12px" :column="2" label-placement="left" bordered size="small">
            <NDescriptionsItem label="含税金额">¥{{ money(detail.totalAmount) }}</NDescriptionsItem>
            <NDescriptionsItem label="不含税">¥{{ money(detail.amountExclTax) }}</NDescriptionsItem>
            <NDescriptionsItem label="税额">¥{{ money(detail.taxAmount) }}</NDescriptionsItem>
            <NDescriptionsItem label="毛利">¥{{ money(detail.actualGrossProfit) }}</NDescriptionsItem>
            <NDescriptionsItem label="签订日期">{{ detail.signDate || '-' }}</NDescriptionsItem>
            <NDescriptionsItem label="负责人">{{ detail.ownerName || '-' }}</NDescriptionsItem>
          </NDescriptions>
          <div class="mb-6px mt-14px text-13px font-500">明细</div>
          <div
            v-for="(line, index) in detail.items || []"
            :key="line.id || index"
            class="border-b border-gray-100 py-8px"
          >
            <div class="flex items-center justify-between text-13px">
              <span>{{ line.productName }}</span>
              <span>¥{{ money(line.amountInclTax) }}</span>
            </div>
            <div class="mt-2px text-11px text-gray-400">
              {{ line.quantity }} {{ line.unit || '' }} × ¥{{ money(line.unitPrice) }}
            </div>
          </div>
        </template>
      </NSpin>
    </NModal>
  </MobileShell>
</template>
