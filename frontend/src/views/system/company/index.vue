<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import {
  NButton,
  NCard,
  NDataTable,
  NFormItem,
  NInput,
  NInputNumber,
  NModal,
  NPopconfirm,
  NSpace,
  NSwitch,
  NTag,
  useMessage
} from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import { notifyDataChanged } from '@/utils/data-refresh';
import { createTenantCompany, deleteTenantCompany, fetchCurrentCompanies, updateTenantCompany } from '@/service/api';
import type { Company, CompanyPayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemCompany'
});

const message = useMessage();
const { has } = usePermission();
const loading = ref(false);
const saving = ref(false);
const rows = ref<Company[]>([]);

const showModal = ref(false);
const editingId = ref<string | null>(null);
const form = reactive({
  code: '',
  name: '',
  sort: 0,
  status: 1,
  isDefault: false
});

const columns: DataTableColumns<Company> = [
  { title: '公司编码', key: 'code', width: 160 },
  { title: '公司名称', key: 'name', minWidth: 220 },
  {
    title: '默认',
    key: 'isDefault',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.isDefault ? 'success' : 'default' },
        { default: () => (row.isDefault ? '默认' : '-') }
      )
  },
  { title: '排序', key: 'sort', width: 90 },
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
    width: 180,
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
                disabled: !has('system:company:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: row.isDefault },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该公司？'
              }
            )
          ]
        }
      )
  }
];

async function load() {
  loading.value = true;
  const { data, error } = await fetchCurrentCompanies();
  loading.value = false;
  if (error) return;
  rows.value = data || [];
}

function openCreate() {
  editingId.value = null;
  form.code = '';
  form.name = '';
  form.sort = rows.value.length;
  form.status = 1;
  form.isDefault = rows.value.length === 0;
  showModal.value = true;
}

function openEdit(row: Company) {
  editingId.value = row.id;
  form.code = row.code;
  form.name = row.name;
  form.sort = row.sort || 0;
  form.status = row.status == null ? 1 : row.status;
  form.isDefault = !!row.isDefault;
  showModal.value = true;
}

async function submit() {
  if (!form.code.trim() || !form.name.trim()) {
    message.error('请填写公司编码和名称');
    return;
  }
  const payload: CompanyPayload = {
    code: form.code.trim(),
    name: form.name.trim(),
    sort: form.sort,
    status: form.status,
    isDefault: form.isDefault
  };
  saving.value = true;
  const res = editingId.value
    ? await updateTenantCompany(editingId.value, payload)
    : await createTenantCompany(payload);
  saving.value = false;
  if (res.error) return;
  message.success(editingId.value ? '公司已更新' : '公司已新增');
  showModal.value = false;
  await load();
  notifyDataChanged('company');
}

async function remove(row: Company) {
  const res = await deleteTenantCompany(row.id);
  if (res.error) return;
  message.success('公司已删除');
  await load();
  notifyDataChanged('company');
}

onMounted(load);
</script>

<template>
  <div class="flex-col-stretch gap-16px">
    <NCard :bordered="false" size="small" class="card-wrapper">
      <div class="flex items-center justify-between">
        <div>
          <div class="text-16px font-500">公司管理</div>
          <div class="mt-4px text-12px text-gray-500">
            用于区分三个公司主体下的客户、报价、合同和采购订单；默认公司用于新建单据。
          </div>
        </div>
        <NButton type="primary" @click="openCreate">新增公司</NButton>
      </div>
    </NCard>

    <NDataTable :columns="columns" :data="rows" :loading="loading" :row-key="(row: Company) => row.id" />

    <NModal v-model:show="showModal" preset="card" :title="editingId ? '编辑公司' : '新增公司'" style="width: 520px">
      <div class="flex flex-col gap-14px">
        <NFormItem label="公司编码" required>
          <NInput v-model:value="form.code" placeholder="如 YS / YS2 / YS3" :disabled="!!editingId" />
        </NFormItem>
        <NFormItem label="公司名称" required>
          <NInput v-model:value="form.name" placeholder="公司全称" />
        </NFormItem>
        <NFormItem label="排序">
          <NInputNumber v-model:value="form.sort" :min="0" class="w-full" />
        </NFormItem>
        <NFormItem label="默认公司">
          <NSwitch v-model:value="form.isDefault" />
        </NFormItem>
        <NFormItem label="状态">
          <NSwitch v-model:value="form.status" :checked-value="1" :unchecked-value="0">
            <template #checked>正常</template>
            <template #unchecked>停用</template>
          </NSwitch>
        </NFormItem>
      </div>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
