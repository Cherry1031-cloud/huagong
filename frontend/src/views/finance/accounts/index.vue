<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { createAccount, deleteAccount, fetchAccountPage, updateAccount } from '@/service/api';
import type { AccountPayload, AccountView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'FinanceAccounts'
});

const message = useMessage();
const { has } = usePermission();

const categoryLabels: Record<string, string> = {
  ASSET: '资产',
  LIABILITY: '负债',
  EQUITY: '所有者权益',
  INCOME: '收入',
  EXPENSE: '费用'
};
const directionLabels: Record<string, string> = { DEBIT: '借方', CREDIT: '贷方' };
const categoryOptions: SelectOption[] = Object.entries(categoryLabels).map(([value, label]) => ({ label, value }));
const directionOptions: SelectOption[] = Object.entries(directionLabels).map(([value, label]) => ({ label, value }));
const statusOptions: SelectOption[] = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<AccountView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 20,
  keyword: '',
  category: null as string | null,
  status: 1 as number | null
});

const columns: DataTableColumns<AccountView> = [
  { title: '科目编码', key: 'code', width: 130 },
  {
    title: '科目名称',
    key: 'name',
    minWidth: 180,
    render: row => `${'　'.repeat(Math.max(0, (row.level || 1) - 1))}${row.name}`
  },
  { title: '类别', key: 'category', width: 120, render: row => categoryLabels[row.category] || row.category },
  { title: '余额方向', key: 'direction', width: 100, render: row => directionLabels[row.direction] || row.direction },
  { title: '上级科目', key: 'parentName', width: 140, render: row => row.parentName || '-' },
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
  { title: '备注', key: 'remark', minWidth: 180, render: row => row.remark || '-' },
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
                disabled: !has('fin:account:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('fin:account:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该科目？已被凭证使用或存在下级时不能删除。'
              }
            )
          ]
        }
      )
  }
];

interface AccountForm {
  id: string;
  code: string;
  name: string;
  category: string;
  direction: string;
  status: number;
  remark: string;
}

function emptyForm(): AccountForm {
  return { id: '', code: '', name: '', category: 'ASSET', direction: 'DEBIT', status: 1, remark: '' };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<AccountForm>(emptyForm());

const previewCategory = computed(() => categoryLabels[form.category] || form.category);

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; category?: string; status?: number } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.category) params.category = query.category;
  if (query.status !== null) params.status = query.status;
  const { data, error } = await fetchAccountPage(params);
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
  query.category = null;
  query.status = 1;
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

function openEdit(row: AccountView) {
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    category: row.category,
    direction: row.direction,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.code || !form.name) {
    message.error('请填写科目编码与名称');
    return;
  }
  const payload: AccountPayload = {
    code: form.code,
    name: form.name,
    category: form.category,
    direction: form.direction,
    status: form.status,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateAccount(form.id, payload) : await createAccount(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: AccountView) {
  const res = await deleteAccount(row.id);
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
          placeholder="科目编码 / 名称"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.category"
          class="w-160px"
          :options="categoryOptions"
          placeholder="科目类别"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增科目</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1200"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          :page-sizes="[20, 50, 100]"
          show-size-picker
          @update:page="onPageChange"
          @update:page-size="onPageSizeChange"
        />
      </div>
    </NCard>

    <NModal
      v-model:show="showModal"
      preset="card"
      :title="editing ? '编辑会计科目' : '新增会计科目'"
      style="width: 520px"
    >
      <NForm label-placement="left" label-width="110">
        <NFormItem label="科目编码" required><NInput v-model:value="form.code" /></NFormItem>
        <NFormItem label="科目名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NFormItem label="科目类别" required>
          <NSelect v-model:value="form.category" :options="categoryOptions" />
        </NFormItem>
        <NFormItem label="余额方向" required>
          <NSelect v-model:value="form.direction" :options="directionOptions" />
        </NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
        <div class="text-12px text-gray-500">
          {{ previewCategory }}类科目，{{ directionLabels[form.direction] }}余额。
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
