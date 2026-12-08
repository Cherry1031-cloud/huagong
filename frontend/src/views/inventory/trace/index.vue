<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue';
import { NButton, NCard, NDataTable, NInput, NSelect, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { fetchBatchTrace, fetchProductPage, fetchWarehousePage } from '@/service/api';
import type { BatchTraceBatch, BatchTraceEvent, Product, Warehouse } from '@/service/api';

defineOptions({
  name: 'InventoryTrace'
});

const message = useMessage();
const loading = ref(false);
const batchNo = ref('');
const productId = ref<string | null>(null);
const warehouseId = ref<string | null>(null);
const batches = ref<BatchTraceBatch[]>([]);
const events = ref<BatchTraceEvent[]>([]);
const eventRows = computed(() => events.value.map((event, index) => ({ ...event, __index: index })));
const products = ref<Product[]>([]);
const warehouses = ref<Warehouse[]>([]);

const productOptions = computed<SelectOption[]>(() =>
  products.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

const batchColumns: DataTableColumns<BatchTraceBatch> = [
  { title: '产品', key: 'productName', minWidth: 160 },
  { title: '仓库', key: 'warehouseName', minWidth: 140 },
  { title: '批号', key: 'batchNo', width: 120 },
  { title: '生产日期', key: 'productionDate', width: 120, render: row => row.productionDate || '-' },
  { title: '到期日期', key: 'expiryDate', width: 120, render: row => row.expiryDate || '-' },
  {
    title: '当前数量',
    key: 'quantity',
    width: 120,
    render: row =>
      Number(row.quantity || 0)
        .toFixed(4)
        .replace(/\.?0+$/, '')
  }
];

const eventColumns: DataTableColumns<BatchTraceEvent> = [
  {
    title: '方向',
    key: 'direction',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.direction === 'IN' ? 'success' : 'warning' },
        {
          default: () => (row.direction === 'IN' ? '入库' : '出库')
        }
      )
  },
  { title: '数量', key: 'quantity', width: 110 },
  { title: '业务类型', key: 'bizType', width: 150, render: row => row.bizType || '-' },
  { title: '业务单号', key: 'bizNo', width: 150, render: row => row.bizNo || '-' },
  { title: '往来单位', key: 'party', minWidth: 150, render: row => row.party || '-' },
  { title: '仓库', key: 'warehouseName', width: 130 },
  {
    title: '时间',
    key: 'occurredAt',
    width: 180,
    render: row => (row.occurredAt ? dayjs(row.occurredAt).format('YYYY-MM-DD HH:mm:ss') : '-')
  }
];

async function loadOptions() {
  const [productRes, warehouseRes] = await Promise.all([
    fetchProductPage({ current: 1, size: 200, status: 1 }),
    fetchWarehousePage({ current: 1, size: 200 })
  ]);
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data.records;
}

async function search() {
  if (!batchNo.value.trim()) {
    message.warning('请输入批号');
    return;
  }
  loading.value = true;
  const { data, error } = await fetchBatchTrace({
    batchNo: batchNo.value.trim(),
    productId: productId.value || undefined,
    warehouseId: warehouseId.value || undefined
  });
  loading.value = false;
  if (error) {
    batches.value = [];
    events.value = [];
    message.error('未找到该批号的追溯记录');
    return;
  }
  batches.value = data.batches || [];
  events.value = data.events || [];
}

onMounted(loadOptions);
</script>

<template>
  <div class="inventory-trace p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px">
        <div class="text-16px font-600">批次追溯</div>
        <div class="mt-4px text-12px text-gray-500">按批号查询库存分布与出入库流水，显示关联客户/供应商</div>
      </div>
      <div class="mb-16px flex flex-wrap items-end gap-12px">
        <div class="w-220px">
          <div class="mb-4px text-12px text-gray-500">批号</div>
          <NInput v-model:value="batchNo" placeholder="输入批号" @keyup.enter="search" />
        </div>
        <div class="w-220px">
          <div class="mb-4px text-12px text-gray-500">产品（可选）</div>
          <NSelect v-model:value="productId" :options="productOptions" clearable filterable />
        </div>
        <div class="w-220px">
          <div class="mb-4px text-12px text-gray-500">仓库（可选）</div>
          <NSelect v-model:value="warehouseId" :options="warehouseOptions" clearable filterable />
        </div>
        <NButton type="primary" :loading="loading" @click="search">查询</NButton>
      </div>

      <div v-if="batches.length" class="mb-16px">
        <div class="mb-8px text-14px font-500">当前库存</div>
        <NDataTable
          :columns="batchColumns"
          :data="batches"
          :row-key="row => `${row.productId}-${row.warehouseId}`"
          :pagination="false"
        />
      </div>

      <div v-if="events.length">
        <div class="mb-8px text-14px font-500">出入库流水</div>
        <NDataTable :columns="eventColumns" :data="eventRows" :row-key="row => row.__index" :pagination="false" />
      </div>
      <div v-if="!batches.length && !loading" class="py-48px text-center text-13px text-gray-400">
        输入批号后查询追溯记录
      </div>
    </NCard>
  </div>
</template>
