<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NTag } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { fetchBatchPage, fetchWarehousePage } from '@/service/api';
import type { BatchView, Warehouse } from '@/service/api';

defineOptions({
  name: 'InventoryBatch'
});

const loading = ref(false);
const rows = ref<BatchView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  warehouseId: null as string | null,
  expiryStatus: null as string | null
});

const warehouses = ref<Warehouse[]>([]);
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

const statusLabels: Record<string, string> = {
  EXPIRED: '已过期',
  EXPIRING: '临期',
  NORMAL: '正常'
};

const statusTypes: Record<string, 'error' | 'warning' | 'success'> = {
  EXPIRED: 'error',
  EXPIRING: 'warning',
  NORMAL: 'success'
};

const statusOptions: SelectOption[] = [
  { label: '已过期', value: 'EXPIRED' },
  { label: '30 天内到期', value: 'EXPIRING' },
  { label: '正常', value: 'NORMAL' }
];

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function quantity(value: number | null | undefined) {
  return Number(value || 0)
    .toFixed(4)
    .replace(/\.?0+$/, '');
}

const columns: DataTableColumns<BatchView> = [
  { title: '产品编号', key: 'productCode', width: 120, render: row => row.productCode || '-' },
  { title: '产品名称', key: 'productName', minWidth: 180, render: row => row.productName || '-' },
  { title: '仓库', key: 'warehouseName', minWidth: 140, render: row => row.warehouseName || '-' },
  { title: '批号', key: 'batchNo', width: 140 },
  { title: '生产日期', key: 'productionDate', width: 120, render: row => row.productionDate || '-' },
  { title: '到期日期', key: 'expiryDate', width: 120, render: row => row.expiryDate || '-' },
  {
    title: '剩余天数',
    key: 'daysToExpiry',
    width: 110,
    render: row => (row.daysToExpiry == null ? '-' : `${row.daysToExpiry} 天`)
  },
  {
    title: '效期状态',
    key: 'status',
    width: 110,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  {
    title: '质检状态',
    key: 'qualityStatus',
    width: 110,
    render: row => {
      const qs = row.qualityStatus || 'RELEASED';
      const map: Record<string, [string, 'success' | 'warning' | 'error']> = {
        RELEASED: ['合格可用', 'success'],
        HOLD: ['待检冻结', 'warning'],
        REJECTED: ['质检不合格', 'error']
      };
      const [label, type] = map[qs] || [qs, 'success'];
      return h(NTag, { size: 'small', type }, { default: () => label });
    }
  },
  { title: '批次数量', key: 'quantity', width: 120, render: row => quantity(row.quantity) },
  { title: '批次成本价', key: 'unitCost', width: 120, render: row => money(row.unitCost) },
  { title: '批次金额', key: 'amount', width: 120, render: row => money(row.amount) }
];

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    warehouseId?: string;
    expiryStatus?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.warehouseId) params.warehouseId = query.warehouseId;
  if (query.expiryStatus) params.expiryStatus = query.expiryStatus;
  const { data, error } = await fetchBatchPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadWarehouses() {
  const { data, error } = await fetchWarehousePage({ current: 1, size: 200 });
  if (!error && data) warehouses.value = data.records;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.warehouseId = null;
  query.expiryStatus = null;
  query.current = 1;
  load();
}

function onPageChange(page: number) {
  query.current = page;
  load();
}

function onPageSizeChange(size: number) {
  query.size = size;
  query.current = 1;
  load();
}

onActivated(() => {
  void loadWarehouses();
});

onMounted(async () => {
  await Promise.all([load(), loadWarehouses()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="产品名称 / 编号 / 批号"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.warehouseId"
          class="w-200px"
          :options="warehouseOptions"
          placeholder="仓库"
          clearable
        />
        <NSelect
          v-model:value="query.expiryStatus"
          class="w-160px"
          :options="statusOptions"
          placeholder="效期状态"
          clearable
        />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1440"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="onPageChange"
          @update:page-size="onPageSizeChange"
        />
      </div>
    </NCard>
  </div>
</template>
