<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  createDictItem,
  createDictType,
  deleteDictItem,
  deleteDictType,
  fetchDictItems,
  fetchDictTypePage,
  updateDictItem,
  updateDictType
} from '@/service/api';
import type { DictItem, DictType } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemDict'
});
const { has } = usePermission();

const message = useMessage();

const statusOptions: SelectOption[] = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];

const loadingTypes = ref(false);
const types = ref<DictType[]>([]);
const typeTotal = ref(0);
const typeQuery = reactive({ current: 1, size: 10, keyword: '' });

const loadingItems = ref(false);
const items = ref<DictItem[]>([]);
const selectedType = ref('');

const typeColumns: DataTableColumns<DictType> = [
  { title: '类型编码', key: 'type', minWidth: 160 },
  { title: '名称', key: 'name', minWidth: 140 },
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
  { title: '备注', key: 'remark', minWidth: 160 },
  {
    title: '操作',
    key: 'actions',
    width: 190,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NButton,
              { size: 'small', type: 'info', ghost: true, onClick: () => selectType(row.type) },
              { default: () => '字典项' }
            ),
            h(
              NButton,
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEditType(row),
                disabled: !has('system:dict:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => removeType(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:dict:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该字典类型？'
              }
            )
          ]
        }
      )
  }
];

const itemColumns: DataTableColumns<DictItem> = [
  { title: '标签', key: 'label', minWidth: 140 },
  { title: '值', key: 'value', minWidth: 120 },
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
  },
  { title: '备注', key: 'remark', minWidth: 160 },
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
                onClick: () => openEditItem(row),
                disabled: !has('system:dict:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => removeItem(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:dict:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该字典项？'
              }
            )
          ]
        }
      )
  }
];

interface TypeForm {
  id: string;
  type: string;
  name: string;
  status: number;
  remark: string;
}

interface ItemForm {
  id: string;
  label: string;
  value: string;
  sort: number;
  status: number;
  remark: string;
}

const typeModal = ref(false);
const editingType = ref(false);
const typeForm = reactive<TypeForm>({ id: '', type: '', name: '', status: 1, remark: '' });

const itemModal = ref(false);
const editingItem = ref(false);
const itemForm = reactive<ItemForm>({ id: '', label: '', value: '', sort: 0, status: 1, remark: '' });

async function loadTypes() {
  loadingTypes.value = true;
  const params: { current: number; size: number; keyword?: string } = {
    current: typeQuery.current,
    size: typeQuery.size
  };
  if (typeQuery.keyword) {
    params.keyword = typeQuery.keyword;
  }
  const { data, error } = await fetchDictTypePage(params);
  if (!error && data) {
    types.value = data.records;
    typeTotal.value = data.total;
    if (!selectedType.value && data.records.length) {
      selectType(data.records[0].type);
    }
  }
  loadingTypes.value = false;
}

async function selectType(type: string) {
  selectedType.value = type;
  loadingItems.value = true;
  const { data, error } = await fetchDictItems(type);
  if (!error && data) {
    items.value = data;
  }
  loadingItems.value = false;
}

function openCreateType() {
  Object.assign(typeForm, { id: '', type: '', name: '', status: 1, remark: '' });
  editingType.value = false;
  typeModal.value = true;
}

function openEditType(row: DictType) {
  Object.assign(typeForm, {
    id: row.id,
    type: row.type,
    name: row.name,
    status: row.status,
    remark: row.remark || ''
  });
  editingType.value = true;
  typeModal.value = true;
}

async function submitType() {
  if (!typeForm.type || !typeForm.name) {
    message.error('类型编码和名称必填');
    return;
  }
  const payload = {
    type: typeForm.type,
    name: typeForm.name,
    status: typeForm.status,
    remark: typeForm.remark || null
  };
  const res = editingType.value ? await updateDictType(typeForm.id, payload) : await createDictType(payload);
  if (res.error) {
    return;
  }
  message.success('保存成功');
  typeModal.value = false;
  await loadTypes();
}

async function removeType(row: DictType) {
  const res = await deleteDictType(row.id);
  if (!res.error) {
    message.success('已删除');
    await loadTypes();
  }
}

function openCreateItem() {
  if (!selectedType.value) {
    message.warning('请先选择字典类型');
    return;
  }
  Object.assign(itemForm, { id: '', label: '', value: '', sort: 0, status: 1, remark: '' });
  editingItem.value = false;
  itemModal.value = true;
}

function openEditItem(row: DictItem) {
  Object.assign(itemForm, {
    id: row.id,
    label: row.label,
    value: row.value,
    sort: row.sort,
    status: row.status,
    remark: row.remark || ''
  });
  editingItem.value = true;
  itemModal.value = true;
}

async function submitItem() {
  if (!itemForm.label || !itemForm.value) {
    message.error('标签和值必填');
    return;
  }
  const payload = {
    type: selectedType.value,
    label: itemForm.label,
    value: itemForm.value,
    sort: itemForm.sort,
    status: itemForm.status,
    remark: itemForm.remark || null
  };
  const res = editingItem.value ? await updateDictItem(itemForm.id, payload) : await createDictItem(payload);
  if (res.error) {
    return;
  }
  message.success('保存成功');
  itemModal.value = false;
  await selectType(selectedType.value);
}

async function removeItem(row: DictItem) {
  const res = await deleteDictItem(row.id);
  if (!res.error) {
    message.success('已删除');
    await selectType(selectedType.value);
  }
}

onMounted(loadTypes);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="typeQuery.keyword"
          class="w-240px"
          placeholder="类型编码 / 名称"
          clearable
          @keyup.enter="loadTypes"
        />
        <NButton type="primary" @click="loadTypes">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreateType">新增字典类型</NButton>
      </div>

      <NDataTable
        :columns="typeColumns"
        :data="types"
        :loading="loadingTypes"
        :row-key="row => row.id"
        :pagination="false"
        :row-props="row => ({ style: 'cursor: pointer', onClick: () => selectType(row.type) })"
      />

      <div class="mt-12px flex justify-end">
        <NPagination
          v-model:page="typeQuery.current"
          v-model:page-size="typeQuery.size"
          :item-count="typeTotal"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="loadTypes"
          @update:page-size="loadTypes"
        />
      </div>
    </NCard>

    <NCard class="mt-16px" :bordered="false">
      <div class="mb-16px flex items-center justify-between">
        <div class="text-16px font-500">
          字典项
          <span class="ml-8px text-13px text-#888">{{ selectedType || '未选择类型' }}</span>
        </div>
        <NButton type="primary" :disabled="!selectedType" @click="openCreateItem">新增字典项</NButton>
      </div>
      <NDataTable
        :columns="itemColumns"
        :data="items"
        :loading="loadingItems"
        :row-key="row => row.id"
        :pagination="false"
      />
    </NCard>

    <NModal
      v-model:show="typeModal"
      preset="card"
      :title="editingType ? '编辑字典类型' : '新增字典类型'"
      style="width: 520px"
    >
      <NForm label-placement="left" label-width="110">
        <NFormItem label="类型编码" required>
          <NInput v-model:value="typeForm.type" placeholder="如 customer_type" />
        </NFormItem>
        <NFormItem label="名称" required>
          <NInput v-model:value="typeForm.name" />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect v-model:value="typeForm.status" :options="statusOptions" />
        </NFormItem>
        <NFormItem label="备注">
          <NInput v-model:value="typeForm.remark" type="textarea" :rows="2" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="typeModal = false">取消</NButton>
          <NButton type="primary" @click="submitType">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal
      v-model:show="itemModal"
      preset="card"
      :title="editingItem ? '编辑字典项' : '新增字典项'"
      style="width: 520px"
    >
      <NForm label-placement="left" label-width="110">
        <NFormItem label="标签" required>
          <NInput v-model:value="itemForm.label" />
        </NFormItem>
        <NFormItem label="值" required>
          <NInput v-model:value="itemForm.value" />
        </NFormItem>
        <NFormItem label="排序">
          <NInputNumber v-model:value="itemForm.sort" :min="0" class="w-full" />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect v-model:value="itemForm.status" :options="statusOptions" />
        </NFormItem>
        <NFormItem label="备注">
          <NInput v-model:value="itemForm.remark" type="textarea" :rows="2" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="itemModal = false">取消</NButton>
          <NButton type="primary" @click="submitItem">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
