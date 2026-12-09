<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  createCustomFieldDefinition,
  deleteCustomFieldDefinition,
  fetchCustomFieldDefinitions,
  updateCustomFieldDefinition
} from '@/service/api';
import type { CustomFieldDefinition, CustomFieldType } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'ManageCustomField'
});

const message = useMessage();
const { has } = usePermission();

const entityLabels: Record<string, string> = {
  CUSTOMER: '客户',
  LEAD: '线索',
  CONTRACT: '合同',
  PURCHASE_ORDER: '采购订单',
  EMPLOYEE: '员工',
  RECEIPT: '收款单'
};

const entityOptions: SelectOption[] = Object.entries(entityLabels).map(([value, label]) => ({
  label,
  value
}));

const typeLabels: Record<string, string> = {
  TEXT: '文本',
  NUMBER: '数字',
  DATE: '日期',
  SELECT: '下拉选项',
  BOOLEAN: '是/否'
};

const typeOptions: SelectOption[] = Object.entries(typeLabels).map(([value, label]) => ({
  label,
  value
}));

const statusOptions: SelectOption[] = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<CustomFieldDefinition[]>([]);
const entityFilter = ref<string | null>('CUSTOMER');

const columns: DataTableColumns<CustomFieldDefinition> = [
  {
    title: '业务对象',
    key: 'entityType',
    width: 120,
    render: row => entityLabels[row.entityType] || row.entityType
  },
  { title: '字段键', key: 'fieldKey', minWidth: 130 },
  { title: '显示名称', key: 'label', minWidth: 130 },
  { title: '类型', key: 'fieldType', width: 110, render: row => typeLabels[row.fieldType] || row.fieldType },
  {
    title: '选项',
    key: 'options',
    minWidth: 180,
    render: row => (row.options.length ? row.options.join(' / ') : '-')
  },
  {
    title: '必填',
    key: 'required',
    width: 80,
    render: row => (row.required ? h(NTag, { size: 'small', type: 'warning' }, { default: () => '必填' }) : '-')
  },
  { title: '排序', key: 'sort', width: 80 },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'default' },
        { default: () => (row.status === 1 ? '启用' : '停用') }
      )
  },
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
                disabled: !has('system:dict:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:dict:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '删除后该字段及其已填写内容将一并移除，确认？'
              }
            )
          ]
        }
      )
  }
];

interface FieldForm {
  id: string;
  entityType: string;
  fieldKey: string;
  label: string;
  fieldType: CustomFieldType;
  options: string[];
  required: boolean;
  sort: number;
  status: number;
}

function emptyForm(): FieldForm {
  return {
    id: '',
    entityType: entityFilter.value || 'CUSTOMER',
    fieldKey: '',
    label: '',
    fieldType: 'TEXT',
    options: [],
    required: false,
    sort: 0,
    status: 1
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<FieldForm>(emptyForm());
const allowOptions = computed(() => form.fieldType === 'SELECT');

async function load() {
  loading.value = true;
  const { data, error } = await fetchCustomFieldDefinitions(entityFilter.value || undefined);
  loading.value = false;
  if (error) return;
  rows.value = data || [];
}

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: CustomFieldDefinition) {
  Object.assign(form, {
    id: row.id,
    entityType: row.entityType,
    fieldKey: row.fieldKey,
    label: row.label,
    fieldType: row.fieldType,
    options: [...row.options],
    required: row.required,
    sort: row.sort,
    status: row.status
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.entityType || !form.fieldKey || !form.label) {
    message.error('业务对象、字段键和显示名称必填');
    return;
  }
  if (!/^[A-Za-z][A-Za-z0-9_]*$/.test(form.fieldKey)) {
    message.error('字段键只能包含字母、数字和下划线，且以字母开头');
    return;
  }
  if (allowOptions.value && !form.options.length) {
    message.error('下拉选项类型至少需要一个选项');
    return;
  }
  saving.value = true;
  const common = {
    label: form.label,
    options: allowOptions.value ? form.options : [],
    required: form.required,
    sort: form.sort,
    status: form.status
  };
  const res = editing.value
    ? await updateCustomFieldDefinition(form.id, common)
    : await createCustomFieldDefinition({
        ...common,
        entityType: form.entityType,
        fieldKey: form.fieldKey,
        fieldType: form.fieldType
      });
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: CustomFieldDefinition) {
  const res = await deleteCustomFieldDefinition(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NSelect
          v-model:value="entityFilter"
          :options="entityOptions"
          class="w-180px"
          placeholder="业务对象"
          clearable
          @update:value="load"
        />
        <span class="text-13px text-#888">字段会以动态表单项出现在对应业务的新增/编辑页</span>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增字段</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1000"
      />
    </NCard>

    <NModal
      v-model:show="showModal"
      preset="card"
      :title="editing ? '编辑自定义字段' : '新增自定义字段'"
      style="width: 620px"
    >
      <NForm label-placement="left" label-width="100">
        <NFormItem label="业务对象" required>
          <NSelect v-model:value="form.entityType" :options="entityOptions" :disabled="editing" />
        </NFormItem>
        <NFormItem label="字段键" required>
          <NInput v-model:value="form.fieldKey" :disabled="editing" placeholder="如 contract_no，保存后不可修改" />
        </NFormItem>
        <NFormItem label="显示名称" required>
          <NInput v-model:value="form.label" placeholder="如 合同编号" />
        </NFormItem>
        <NFormItem label="字段类型">
          <NSelect v-model:value="form.fieldType" :options="typeOptions" :disabled="editing" />
        </NFormItem>
        <NFormItem v-if="allowOptions" label="下拉选项">
          <NDynamicTags v-model:value="form.options" />
        </NFormItem>
        <NFormItem label="必填">
          <NSwitch v-model:value="form.required" />
        </NFormItem>
        <NFormItem label="排序">
          <NInputNumber v-model:value="form.sort" :min="0" class="w-full" />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect v-model:value="form.status" :options="statusOptions" />
        </NFormItem>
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
