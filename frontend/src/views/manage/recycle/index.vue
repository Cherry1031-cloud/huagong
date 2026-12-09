<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NCard, NDataTable, NInput, NPopconfirm, NSelect, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { batchPurgeRecycleItems, batchRestoreRecycleItems, fetchRecycleBin, restoreRecycleItem } from '@/service/api';
import type { RecycleBinRow } from '@/service/api';

defineOptions({ name: 'ManageRecycle' });

const message = useMessage();
const loading = ref(false);
const rows = ref<RecycleBinRow[]>([]);
const total = ref(0);
const checked = ref<string[]>([]);
const query = reactive({ entity: 'customers', current: 1, size: 10, keyword: '' });

const entityOptions: SelectOption[] = [
  { label: '客户', value: 'customers' },
  { label: '联系人', value: 'contacts' },
  { label: '线索', value: 'leads' },
  { label: '跟进', value: 'follow-ups' },
  { label: '合同', value: 'contracts' },
  { label: '报价', value: 'quotations' },
  { label: '供应商', value: 'suppliers' },
  { label: '采购订单', value: 'purchase-orders' },
  { label: '产品', value: 'products' },
  { label: '仓库', value: 'warehouses' }
];

const columns: DataTableColumns<RecycleBinRow> = [
  { type: 'selection' },
  { title: '名称', key: 'name', minWidth: 220, render: row => row.name || '-' },
  { title: '删除时间', key: 'deletedAt', width: 170, render: row => row.deletedAt || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 110,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NPopconfirm,
              { onPositiveClick: () => restore(row) },
              {
                trigger: () => h(NButton, { size: 'small', type: 'primary', ghost: true }, { default: () => '恢复' }),
                default: () => '确认恢复该记录？'
              }
            )
          ]
        }
      )
  }
];

function moneyLabel() {
  return '';
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchRecycleBin({
    entity: query.entity,
    current: query.current,
    size: query.size,
    keyword: query.keyword.trim() || undefined
  });
  loading.value = false;
  if (error || !data) return;
  rows.value = data.records;
  total.value = data.total;
}

async function restore(row: RecycleBinRow) {
  const { error } = await restoreRecycleItem(query.entity, row.id);
  if (error) return;
  message.success('已恢复');
  await load();
}

async function batchRestore() {
  if (!checked.value.length) {
    message.warning('请选择记录');
    return;
  }
  const { error } = await batchRestoreRecycleItems(query.entity, checked.value);
  if (error) return;
  message.success('批量恢复完成');
  checked.value = [];
  await load();
}

async function batchPurge() {
  if (!checked.value.length) {
    message.warning('请选择记录');
    return;
  }
  const { error } = await batchPurgeRecycleItems(query.entity, checked.value);
  if (error) return;
  message.success('批量删除完成');
  checked.value = [];
  await load();
}

function onEntityChange() {
  checked.value = [];
  query.current = 1;
  load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <div class="text-16px font-600">回收站</div>
        <NSelect v-model:value="query.entity" :options="entityOptions" class="w-180px" @update:value="onEntityChange" />
        <NInput v-model:value="query.keyword" class="w-220px" clearable placeholder="名称关键字" @keyup.enter="load" />
        <NButton :loading="loading" @click="load">查询</NButton>
        <NButton type="primary" ghost :disabled="!checked.length" @click="batchRestore">批量恢复</NButton>
        <NPopconfirm @positive-click="batchPurge">
          <template #trigger>
            <NButton type="error" ghost :disabled="!checked.length">批量彻底删除</NButton>
          </template>
          彻底删除后不可恢复，确认继续？
        </NPopconfirm>
        <NTag :bordered="false">共 {{ total }} 条</NTag>
      </div>
      <NDataTable
        v-model:checked-row-keys="checked"
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="{ page: query.current, pageSize: query.size, itemCount: total }"
        remote
        @update:page="
          page => {
            query.current = page;
            load();
          }
        "
      />
    </NCard>
  </div>
</template>
