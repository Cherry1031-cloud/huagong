<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NTag } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { fetchInventoryPage, fetchInventoryTransactions, fetchWarehousePage } from '@/service/api';
import type { InventoryTransactionView, InventoryView, Warehouse } from '@/service/api';

defineOptions({
  name: 'InventoryStock'
});

const loading = ref(false);
const rows = ref<InventoryView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  warehouseId: null as string | null
});

const warehouses = ref<Warehouse[]>([]);
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

const bizLabels: Record<string, string> = {
  STOCK_IN: '入库',
  STOCK_OUT: '出库'
};

function quantity(value: number | null | undefined) {
  return Number(value || 0)
    .toFixed(4)
    .replace(/\.?0+$/, '');
}

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<InventoryView> = [
  { title: '产品编号', key: 'productCode', width: 120, render: row => row.productCode || '-' },
  { title: '产品名称', key: 'productName', minWidth: 180, render: row => row.productName || '-' },
  { title: '规格', key: 'spec', width: 130, render: row => row.spec || '-' },
  { title: '单位', key: 'unit', width: 80, render: row => row.unit || '-' },
  { title: '仓库', key: 'warehouseName', minWidth: 150, render: row => row.warehouseName || '-' },
  {
    title: '库存数量',
    key: 'quantity',
    width: 120,
    render: row =>
      h('span', { class: Number(row.quantity) <= 0 ? 'text-#d03050 font-500' : 'font-500' }, quantity(row.quantity))
  },
  { title: '更新时间', key: 'updatedAt', width: 160, render: row => time(row.updatedAt) },
  {
    title: '操作',
    key: 'actions',
    width: 110,
    render: row =>
      h(
        NButton,
        { size: 'small', type: 'info', ghost: true, onClick: () => openTransactions(row) },
        { default: () => '库存流水' }
      )
  }
];

const transactionColumns: DataTableColumns<InventoryTransactionView> = [
  { title: '发生时间', key: 'occurredAt', width: 160, render: row => time(row.occurredAt) },
  {
    title: '业务类型',
    key: 'bizType',
    width: 100,
    render: row => bizLabels[row.bizType] || row.bizType
  },
  { title: '单据编号', key: 'bizNo', width: 140, render: row => row.bizNo || '-' },
  { title: '批号', key: 'batchNo', width: 120, render: row => row.batchNo || '-' },
  {
    title: '方向',
    key: 'direction',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.direction === 'IN' ? 'success' : 'warning' },
        { default: () => (row.direction === 'IN' ? '入库' : '出库') }
      )
  },
  { title: '数量', key: 'quantity', width: 110, render: row => quantity(row.quantity) },
  { title: '变动前', key: 'beforeQty', width: 110, render: row => quantity(row.beforeQty) },
  { title: '变动后', key: 'afterQty', width: 110, render: row => quantity(row.afterQty) },
  { title: '单价', key: 'unitPrice', width: 100, render: row => money(row.unitPrice) }
];

const transactionVisible = ref(false);
const transactionLoading = ref(false);
const transactionRows = ref<InventoryTransactionView[]>([]);
const transactionTotal = ref(0);
const transactionTitle = ref('');
const transactionQuery = reactive({ current: 1, size: 10, productId: '', warehouseId: '' });

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; warehouseId?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.warehouseId) params.warehouseId = query.warehouseId;
  const { data, error } = await fetchInventoryPage(params);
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

async function loadTransactions() {
  transactionLoading.value = true;
  const { data, error } = await fetchInventoryTransactions({
    current: transactionQuery.current,
    size: transactionQuery.size,
    productId: transactionQuery.productId,
    warehouseId: transactionQuery.warehouseId
  });
  if (!error && data) {
    transactionRows.value = data.records;
    transactionTotal.value = data.total;
  }
  transactionLoading.value = false;
}

function openTransactions(row: InventoryView) {
  transactionQuery.productId = row.productId;
  transactionQuery.warehouseId = row.warehouseId;
  transactionQuery.current = 1;
  transactionTitle.value = `${row.productName || ''} · ${row.warehouseName || ''}`;
  transactionVisible.value = true;
  transactionRows.value = [];
  transactionTotal.value = 0;
  loadTransactions();
}

function onTransactionPageChange(page: number) {
  transactionQuery.current = page;
  loadTransactions();
}

function onTransactionPageSizeChange(size: number) {
  transactionQuery.size = size;
  transactionQuery.current = 1;
  loadTransactions();
}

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
          placeholder="产品名称 / 编号 / 规格"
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
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1100"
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

    <NDrawer v-model:show="transactionVisible" :width="860">
      <NDrawerContent :title="`库存流水 · ${transactionTitle}`" closable>
        <NDataTable
          :columns="transactionColumns"
          :data="transactionRows"
          :loading="transactionLoading"
          :row-key="row => row.id"
          :pagination="false"
          :scroll-x="1040"
        />
        <div class="mt-16px flex justify-end">
          <NPagination
            :page="transactionQuery.current"
            :page-size="transactionQuery.size"
            :item-count="transactionTotal"
            :page-sizes="[10, 20, 50]"
            show-size-picker
            @update:page="onTransactionPageChange"
            @update:page-size="onTransactionPageSizeChange"
          />
        </div>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
