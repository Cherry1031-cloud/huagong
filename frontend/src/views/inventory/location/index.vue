<script setup lang="ts">
import { h, onActivated, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { createLocation, deleteLocation, fetchLocationPage, fetchWarehousePage, updateLocation } from '@/service/api';
import type { InventoryLocation, Warehouse } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({ name: 'InventoryLocation' });

const message = useMessage();
const { has } = usePermission();
const loading = ref(false);
const rows = ref<InventoryLocation[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', warehouseId: null as string | null });
const warehouses = ref<Warehouse[]>([]);
const warehouseOptions = ref<SelectOption[]>([]);

function zoneLabel(value?: string) {
  return (
    ({ NORMAL: '常温', COLD: '冷藏', FROZEN: '冷冻', CONTROLLED: '控温' } as Record<string, string>)[
      value || 'NORMAL'
    ] ||
    value ||
    '-'
  );
}

function isolationLabel(value?: string) {
  return (
    ({ NONE: '无', HAZMAT: '危化隔离', QUARANTINE: '待检隔离', RECALL: '召回隔离' } as Record<string, string>)[
      value || 'NONE'
    ] ||
    value ||
    '-'
  );
}

const columns: DataTableColumns<InventoryLocation> = [
  { title: '库位编码', key: 'code', width: 140 },
  { title: '库位名称', key: 'name', minWidth: 160 },
  { title: '仓库', key: 'warehouseName', width: 160, render: row => row.warehouseName || '-' },
  { title: '温区', key: 'temperatureZone', width: 110, render: row => zoneLabel(row.temperatureZone) },
  { title: '隔离区', key: 'isolationType', width: 120, render: row => isolationLabel(row.isolationType) },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'default' },
        { default: () => (row.status === 1 ? '正常' : '停用') }
      )
  },
  { title: '备注', key: 'remark', minWidth: 180, render: row => row.remark || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 160,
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
                default: () => '确认删除该库位？'
              }
            )
          ]
        }
      )
  }
];

interface Form {
  id: string;
  warehouseId: string | null;
  code: string;
  temperatureZone: string;
  isolationType: string;
  name: string;
  status: number;
  remark: string;
}
function emptyForm(): Form {
  return {
    id: '',
    warehouseId: null,
    temperatureZone: 'NORMAL',
    isolationType: 'NONE',
    code: '',
    name: '',
    status: 1,
    remark: ''
  };
}
const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; warehouseId?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.warehouseId) params.warehouseId = query.warehouseId;
  const { data, error } = await fetchLocationPage(params);
  loading.value = false;
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
}
function openCreate() {
  Object.assign(form, emptyForm());
  if (warehouses.value.length === 1) form.warehouseId = warehouses.value[0].id;
  editing.value = false;
  showModal.value = true;
}
function openEdit(row: InventoryLocation) {
  Object.assign(form, {
    id: row.id,
    warehouseId: row.warehouseId,
    temperatureZone: row.temperatureZone || 'NORMAL',
    isolationType: row.isolationType || 'NONE',
    code: row.code,
    name: row.name,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}
async function submit() {
  if (!form.warehouseId || !form.code.trim() || !form.name.trim()) {
    message.error('仓库、编码、名称必填');
    return;
  }
  saving.value = true;
  const payload = {
    warehouseId: form.warehouseId,
    temperatureZone: form.temperatureZone,
    isolationType: form.isolationType,
    code: form.code.trim(),
    name: form.name.trim(),
    status: form.status,
    remark: form.remark || undefined
  };
  const res = editing.value ? await updateLocation(form.id, payload) : await createLocation(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}
async function remove(row: InventoryLocation) {
  const res = await deleteLocation(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

async function loadWarehouses() {
  const { data } = await fetchWarehousePage({ current: 1, size: 200 });
  if (data) {
    warehouses.value = data.records;
    warehouseOptions.value = data.records.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }));
  }
}

onMounted(async () => {
  await loadWarehouses();
  await load();
});

onActivated(() => {
  void loadWarehouses();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-220px"
          placeholder="库位编码 / 名称"
          clearable
          @keyup.enter="
            query.current = 1;
            load();
          "
        />
        <NSelect
          v-model:value="query.warehouseId"
          class="w-180px"
          :options="warehouseOptions"
          placeholder="仓库"
          clearable
        />
        <NButton
          type="primary"
          @click="
            query.current = 1;
            load();
          "
        >
          查询
        </NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增库位</NButton>
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1160"
      />
      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          @update:page="
            page => {
              query.current = page;
              load();
            }
          "
        />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑库位' : '新增库位'" style="width: 520px">
      <NForm label-placement="left" label-width="80">
        <NFormItem label="仓库" required>
          <NSelect v-model:value="form.warehouseId" :options="warehouseOptions" />
        </NFormItem>
        <NFormItem label="库位编码" required><NInput v-model:value="form.code" /></NFormItem>
        <NFormItem label="库位名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NFormItem label="温区">
          <NSelect
            v-model:value="form.temperatureZone"
            :options="[
              { label: '常温', value: 'NORMAL' },
              { label: '冷藏', value: 'COLD' },
              { label: '冷冻', value: 'FROZEN' },
              { label: '控温', value: 'CONTROLLED' }
            ]"
          />
        </NFormItem>
        <NFormItem label="隔离区">
          <NSelect
            v-model:value="form.isolationType"
            :options="[
              { label: '无', value: 'NONE' },
              { label: '危化隔离', value: 'HAZMAT' },
              { label: '待检隔离', value: 'QUARANTINE' },
              { label: '召回隔离', value: 'RECALL' }
            ]"
          />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect
            v-model:value="form.status"
            :options="[
              { label: '正常', value: 1 },
              { label: '停用', value: 0 }
            ]"
          />
        </NFormItem>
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
