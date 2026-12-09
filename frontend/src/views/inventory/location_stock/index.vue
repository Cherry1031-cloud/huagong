<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue';
import { NCard, NDataTable, NSelect, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { fetchLocationPage, fetchLocationStock, fetchWarehousePage } from '@/service/api';
import type { InventoryLocation, LocationStockRow, Warehouse } from '@/service/api';

defineOptions({
  name: 'InventoryLocationStock'
});

const message = useMessage();
const loading = ref(false);
const warehouseId = ref<string | null>(null);
const locationId = ref<string | null>(null);
const rows = ref<LocationStockRow[]>([]);
const warehouses = ref<Warehouse[]>([]);
const locations = ref<InventoryLocation[]>([]);

const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const locationOptions = computed<SelectOption[]>(() =>
  locations.value
    .filter(item => !warehouseId.value || item.warehouseId === warehouseId.value)
    .map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

const columns: DataTableColumns<LocationStockRow> = [
  { title: '仓库', key: 'warehouseName', minWidth: 150 },
  { title: '库位', key: 'locationName', minWidth: 150 },
  { title: '产品编码', key: 'productCode', width: 130 },
  { title: '产品', key: 'productName', minWidth: 180 },
  {
    title: '数量',
    key: 'quantity',
    width: 130,
    render: row =>
      Number(row.quantity || 0)
        .toFixed(4)
        .replace(/\.?0+$/, '')
  }
];

async function loadOptions() {
  const [warehouseRes, locationRes] = await Promise.all([
    fetchWarehousePage({ current: 1, size: 200 }),
    fetchLocationPage({ current: 1, size: 500 })
  ]);
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data.records;
  if (!locationRes.error && locationRes.data) locations.value = locationRes.data.records;
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchLocationStock({
    warehouseId: warehouseId.value || undefined,
    locationId: locationId.value || undefined
  });
  loading.value = false;
  if (error) {
    message.error('库位库存加载失败');
    return;
  }
  rows.value = data || [];
}

function onWarehouseChange() {
  if (!locationOptions.value.some(item => item.value === locationId.value)) {
    locationId.value = null;
  }
  load();
}

onMounted(async () => {
  await loadOptions();
  load();
});
</script>

<template>
  <div class="location-stock p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px">
        <div class="text-16px font-600">库位库存</div>
        <div class="mt-4px text-12px text-gray-500">入库、出库、调拨、盘点确认后同步库位余额</div>
      </div>
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NSelect
          v-model:value="warehouseId"
          :options="warehouseOptions"
          clearable
          filterable
          placeholder="全部仓库"
          class="w-220px"
          @update:value="onWarehouseChange"
        />
        <NSelect
          v-model:value="locationId"
          :options="locationOptions"
          clearable
          filterable
          placeholder="全部库位"
          class="w-220px"
          @update:value="load"
        />
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => `${row.productId}-${row.warehouseId}-${row.locationId}`"
        :pagination="false"
        :scroll-x="800"
      />
    </NCard>
  </div>
</template>
