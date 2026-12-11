<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { downloadFile } from '@/utils/download';
import { createSupplier, deleteSupplier, fetchSupplierPage, supplierExportUrl, updateSupplier } from '@/service/api';
import type { Supplier, SupplierPayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';
import ExcelImport from '@/components/custom/excel-import.vue';

defineOptions({
  name: 'PurchaseSupplier'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const rows = ref<Supplier[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', status: null as number | null });

const statusOptions: SelectOption[] = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];

const columns: DataTableColumns<Supplier> = [
  { title: '供应商编号', key: 'code', width: 130 },
  { title: '供应商名称', key: 'name', minWidth: 200 },
  { title: '联系人', key: 'contact', width: 120, render: row => row.contact || '-' },
  { title: '电话', key: 'phone', width: 140, render: row => row.phone || '-' },
  { title: '邮箱', key: 'email', width: 180, render: row => row.email || '-' },
  { title: '地址', key: 'address', minWidth: 200, render: row => row.address || '-' },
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
                disabled: !has('pur:supplier:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('pur:supplier:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该供应商？'
              }
            )
          ]
        }
      )
  }
];

interface SupplierForm {
  id: string;
  name: string;
  contact: string;
  phone: string;
  email: string;
  address: string;
  status: number;
  remark: string;
}

function emptyForm(): SupplierForm {
  return { id: '', name: '', contact: '', phone: '', email: '', address: '', status: 1, remark: '' };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<SupplierForm>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: number } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status !== null) params.status = query.status;
  const { data, error } = await fetchSupplierPage(params);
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

function openEdit(row: Supplier) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    contact: row.contact || '',
    phone: row.phone || '',
    email: row.email || '',
    address: row.address || '',
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name) {
    message.error('供应商名称必填');
    return;
  }
  const payload: SupplierPayload = {
    name: form.name,
    contact: form.contact || null,
    phone: form.phone || null,
    email: form.email || null,
    address: form.address || null,
    status: form.status,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateSupplier(form.id, payload) : await createSupplier(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function exportData() {
  try {
    await downloadFile(supplierExportUrl({ keyword: query.keyword, status: query.status }), '供应商列表.xlsx');
  } catch {
    message.error('导出失败');
  }
}

async function remove(row: Supplier) {
  const res = await deleteSupplier(row.id);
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
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="供应商名称 / 编号 / 联系人 / 电话"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <NButton @click="exportData">导出</NButton>
        <div class="flex-1"></div>
        <ExcelImport type="suppliers" title="供应商" @success="load" />
        <NButton v-if="has('pur:supplier:create')" type="primary" @click="openCreate">新增供应商</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1250"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑供应商' : '新增供应商'" style="width: 720px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="供应商名称" required><NInput v-model:value="form.name" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="联系人"><NInput v-model:value="form.contact" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="电话"><NInput v-model:value="form.phone" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="邮箱"><NInput v-model:value="form.email" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="地址"><NInput v-model:value="form.address" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>
        <div v-if="editing && form.id">
          <AttachmentPanel biz-type="SUPPLIER" :biz-id="form.id" />
        </div>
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
