<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { createRole, deleteRole, fetchRolePage, updateRole } from '@/service/api';
import type { Role, RolePayload } from '@/service/api';

defineOptions({
  name: 'SystemRole'
});

const message = useMessage();

const loading = ref(false);
const rows = ref<Role[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as number | null
});

const statusOptions: SelectOption[] = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];

const dataScopeLabels: Record<string, string> = {
  ALL: '全部',
  DEPT: '本部门',
  DEPT_AND_CHILD: '本部门及下级',
  SELF: '本人',
  CUSTOM: '自定义'
};

const dataScopeOptions: SelectOption[] = Object.entries(dataScopeLabels).map(([value, label]) => ({
  label,
  value
}));

const columns: DataTableColumns<Role> = [
  { title: '角色编码', key: 'code', minWidth: 140 },
  { title: '角色名称', key: 'name', minWidth: 120 },
  {
    title: '数据范围',
    key: 'dataScope',
    width: 130,
    render: row => dataScopeLabels[row.dataScope] || row.dataScope
  },
  { title: '排序', key: 'sort', width: 80 },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { type: row.status === 1 ? 'success' : 'error', size: 'small' },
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
              { size: 'small', type: 'primary', ghost: true, onClick: () => openEdit(row) },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () => h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
                default: () => '确认删除该角色？'
              }
            )
          ]
        }
      )
  }
];

interface RoleForm {
  id: string;
  code: string;
  name: string;
  dataScope: string;
  sort: number;
  status: number;
  remark: string;
}

function emptyForm(): RoleForm {
  return { id: '', code: '', name: '', dataScope: 'SELF', sort: 0, status: 1, remark: '' };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<RoleForm>(emptyForm());

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: Role) {
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    dataScope: row.dataScope,
    sort: row.sort,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: number } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) {
    params.keyword = query.keyword;
  }
  if (query.status !== null) {
    params.status = query.status;
  }
  const { data, error } = await fetchRolePage(params);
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

async function submit() {
  if (!form.code || !form.name) {
    message.error('角色编码和名称必填');
    return;
  }
  saving.value = true;
  const payload: RolePayload = {
    code: form.code,
    name: form.name,
    dataScope: form.dataScope,
    sort: form.sort,
    status: form.status,
    remark: form.remark || null
  };
  const res = editing.value ? await updateRole(form.id, payload) : await createRole(payload);
  saving.value = false;
  if (res.error) {
    return;
  }
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: Role) {
  const res = await deleteRole(row.id);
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
          placeholder="角色编码 / 名称"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增角色</NButton>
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑角色' : '新增角色'" style="width: 520px">
      <NForm label-placement="left" label-width="90">
        <NFormItem label="角色编码" required>
          <NInput v-model:value="form.code" placeholder="如 R_SALES" />
        </NFormItem>
        <NFormItem label="角色名称" required>
          <NInput v-model:value="form.name" />
        </NFormItem>
        <NFormItem label="数据范围">
          <NSelect v-model:value="form.dataScope" :options="dataScopeOptions" />
        </NFormItem>
        <NFormItem label="排序">
          <NInputNumber v-model:value="form.sort" :min="0" class="w-full" />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect v-model:value="form.status" :options="statusOptions" />
        </NFormItem>
        <NFormItem label="备注">
          <NInput v-model:value="form.remark" type="textarea" :rows="2" />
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
