<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { createWarehouse, deleteWarehouse, fetchWarehousePage, updateWarehouse } from '@/service/api';
import type { Warehouse, WarehousePayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'InvWarehouse'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const rows = ref<Warehouse[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', status: null as number | null });

const statusOptions: SelectOption[] = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];

const columns: DataTableColumns<Warehouse> = [
  { title: '仓库编码', key: 'code', width: 140 },
  { title: '仓库名称', key: 'name', minWidth: 160 },
  { title: '地址', key: 'address', minWidth: 200 },
  { title: '负责人', key: 'manager', width: 120 },
  { title: '电话', key: 'phone', width: 140 },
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
  },
  {
    title: '操作',
    key: 'actions',
    width: 150,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NButton,
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('inv:warehouse:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('inv:warehouse:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该仓库？'
              }
            )
          ]
        }
      )
  }
];

interface WarehouseForm {
  id: string;
  code: string;
  name: string;
  address: string;
  manager: string;
  phone: string;
  status: number;
  remark: string;
}

function emptyForm(): WarehouseForm {
  return { id: '', code: '', name: '', address: '', manager: '', phone: '', status: 1, remark: '' };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<WarehouseForm>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: number } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status !== null) params.status = query.status;
  const { data, error } = await fetchWarehousePage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.status = null;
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

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: Warehouse) {
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    address: row.address || '',
    manager: row.manager || '',
    phone: row.phone || '',
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.code || !form.name) {
    message.error('仓库编码和名称必填');
    return;
  }
  saving.value = true;
  const payload: WarehousePayload = {
    code: form.code,
    name: form.name,
    address: form.address || null,
    manager: form.manager || null,
    phone: form.phone || null,
    status: form.status,
    remark: form.remark || null
  };
  const res = editing.value ? await updateWarehouse(form.id, payload) : await createWarehouse(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: Warehouse) {
  const res = await deleteWarehouse(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="仓库编码 / 名称"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增仓库</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1000"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑仓库' : '新增仓库'" style="width: 560px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="仓库编码" required><NInput v-model:value="form.code" /></NFormItem>
        <NFormItem label="仓库名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NFormItem label="地址"><NInput v-model:value="form.address" /></NFormItem>
        <NFormItem label="负责人"><NInput v-model:value="form.manager" /></NFormItem>
        <NFormItem label="电话"><NInput v-model:value="form.phone" /></NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
