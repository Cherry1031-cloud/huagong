<script setup lang="ts">
import { h, onMounted, ref } from 'vue';
import { NTag } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import { fetchMenuTree } from '@/service/api';
import type { MenuNode } from '@/service/api';

defineOptions({
  name: 'SystemMenu'
});

const loading = ref(false);
const rows = ref<MenuNode[]>([]);

const typeLabels: Record<string, string> = {
  M: '目录',
  C: '菜单',
  F: '按钮'
};

const columns: DataTableColumns<MenuNode> = [
  { title: '名称', key: 'title', minWidth: 160 },
  {
    title: '类型',
    key: 'type',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.type === 'M' ? 'info' : row.type === 'C' ? 'success' : 'default' },
        { default: () => typeLabels[row.type] || row.type }
      )
  },
  { title: '路由名', key: 'routeName', minWidth: 140 },
  { title: '路径', key: 'path', minWidth: 150 },
  { title: '组件', key: 'component', minWidth: 180 },
  { title: '权限标识', key: 'permission', minWidth: 160 },
  { title: '排序', key: 'sort', width: 80 },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'error' },
        { default: () => (row.status === 1 ? '正常' : '停用') }
      )
  }
];

async function load() {
  loading.value = true;
  const { data, error } = await fetchMenuTree();
  if (!error && data) {
    rows.value = data;
  }
  loading.value = false;
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex items-center justify-between">
        <div class="text-16px font-500">菜单与按钮权限</div>
        <NButton @click="load">刷新</NButton>
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :default-expand-all="true"
        :scroll-x="1100"
      />
    </NCard>
  </div>
</template>
