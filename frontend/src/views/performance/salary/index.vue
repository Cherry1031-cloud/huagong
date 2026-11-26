<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { createSalary, deleteSalary, fetchSalaryPage, fetchUserPage, updateSalary } from '@/service/api';
import type { SalaryPayload, SalaryView, UserView } from '@/service/api';

defineOptions({
  name: 'PerformanceSalary'
});

const message = useMessage();

const loading = ref(false);
const rows = ref<SalaryView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', status: null as number | null });

const users = ref<UserView[]>([]);
const userOptions = computed<SelectOption[]>(() =>
  users.value.map(user => ({ label: `${user.realName || user.username}（${user.username}）`, value: user.id }))
);

const statusOptions: SelectOption[] = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<SalaryView> = [
  {
    title: '员工',
    key: 'employee',
    minWidth: 180,
    render: row => `${row.realName || ''}${row.realName ? ' / ' : ''}${row.username || '-'}`
  },
  { title: '基本工资', key: 'baseSalary', width: 140, render: row => money(row.baseSalary) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'error' },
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
              { size: 'small', type: 'primary', ghost: true, onClick: () => openEdit(row) },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () => h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
                default: () => '确认删除该薪资配置？'
              }
            )
          ]
        }
      )
  }
];

interface SalaryForm {
  id: string;
  userId: string | null;
  baseSalary: number;
  status: number;
  remark: string;
}

function emptyForm(): SalaryForm {
  return { id: '', userId: null, baseSalary: 0, status: 1, remark: '' };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<SalaryForm>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: number } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status !== null) params.status = query.status;
  const { data, error } = await fetchSalaryPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadUsers() {
  const { data, error } = await fetchUserPage({ current: 1, size: 200 });
  if (!error && data) users.value = data.records;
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

function openEdit(row: SalaryView) {
  Object.assign(form, {
    id: row.id,
    userId: row.userId,
    baseSalary: Number(row.baseSalary || 0),
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.userId) {
    message.error('请选择员工');
    return;
  }
  const payload: SalaryPayload = {
    userId: form.userId,
    baseSalary: form.baseSalary,
    status: form.status,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateSalary(form.id, payload) : await createSalary(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: SalaryView) {
  const res = await deleteSalary(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

onMounted(async () => {
  await Promise.all([load(), loadUsers()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="员工姓名 / 用户名"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增薪资</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="900"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑薪资' : '新增薪资'" style="width: 520px">
      <NForm label-placement="left" label-width="90">
        <NFormItem label="员工" required>
          <NSelect v-model:value="form.userId" :options="userOptions" placeholder="选择员工" filterable />
        </NFormItem>
        <NFormItem label="基本工资" required>
          <NInputNumber v-model:value="form.baseSalary" class="w-full" :min="0" :precision="2" />
        </NFormItem>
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
