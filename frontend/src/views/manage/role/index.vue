<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NAlert, NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption, TreeOption } from 'naive-ui';
import {
  assignRoleCompanies,
  assignRoleDataScope,
  assignRoleMenus,
  createRole,
  deleteRole,
  fetchDeptTree,
  fetchMyCompanies,
  fetchRoleDetail,
  fetchRoleMenuTree,
  fetchRolePage,
  updateRole
} from '@/service/api';
import type { Company, DeptNode, MenuNode, Role, RolePayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemRole'
});

const message = useMessage();
const { has } = usePermission();
const rbacWritable =
  import.meta.env.VITE_IDENTITY_ROLE_ASSIGNMENT === 'Y' || import.meta.env.VITE_LEGACY_RBAC_WRITE_ENABLED !== 'N';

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

function toDeptOptions(nodes: DeptNode[]): TreeOption[] {
  return nodes.map(node => ({
    label: node.name,
    key: node.id,
    children: node.children?.length ? toDeptOptions(node.children) : undefined
  }));
}

function toMenuOptions(nodes: MenuNode[]): TreeOption[] {
  return nodes.map(node => ({
    label: node.title,
    key: node.id,
    children: node.children?.length ? toMenuOptions(node.children) : undefined
  }));
}

const deptOptions = ref<TreeOption[]>([]);
const menuOptions = ref<TreeOption[]>([]);
const companies = ref<Company[]>([]);

const companyOptions = computed<SelectOption[]>(() =>
  companies.value.map(company => ({ label: company.name, value: company.id }))
);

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
    width: 240,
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
                type: 'info',
                ghost: true,
                disabled: !rbacWritable,
                onClick: () => openMenus(row)
              },
              { default: () => '菜单权限' }
            ),
            h(
              NButton,
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                disabled: !rbacWritable || !has('system:role:update'),
                onClick: () => openEdit(row)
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
                    { size: 'small', type: 'error', ghost: true, disabled: !rbacWritable },
                    { default: () => '删除' }
                  ),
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
  deptIds: string[];
  companyIds: string[];
}

function emptyForm(): RoleForm {
  return {
    id: '',
    code: '',
    name: '',
    dataScope: 'SELF',
    sort: 0,
    status: 1,
    remark: '',
    deptIds: [],
    companyIds: []
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<RoleForm>(emptyForm());

const menuModal = ref(false);
const menuSaving = ref(false);
const menuRole = ref<Role | null>(null);
const checkedMenuIds = ref<string[]>([]);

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

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

async function openEdit(row: Role) {
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    dataScope: row.dataScope,
    sort: row.sort,
    status: row.status,
    remark: row.remark || '',
    deptIds: [],
    companyIds: []
  });
  editing.value = true;
  const { data, error } = await fetchRoleDetail(row.id);
  if (!error && data) {
    form.deptIds = data.deptIds || [];
    form.companyIds = data.companyIds || [];
  }
  showModal.value = true;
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
  if (res.error) {
    saving.value = false;
    return;
  }
  const roleId = editing.value ? form.id : res.data;
  if (roleId) {
    await assignRoleDataScope(roleId, form.dataScope, form.dataScope === 'CUSTOM' ? form.deptIds : []);
    await assignRoleCompanies(roleId, form.companyIds);
  }
  saving.value = false;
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

async function openMenus(row: Role) {
  menuRole.value = row;
  const detailRes = await fetchRoleDetail(row.id);
  if (!detailRes.error && detailRes.data) {
    checkedMenuIds.value = detailRes.data.menuIds || [];
  } else {
    checkedMenuIds.value = [];
  }
  menuModal.value = true;
}

async function saveMenus() {
  if (!menuRole.value) return;
  menuSaving.value = true;
  const res = await assignRoleMenus(menuRole.value.id, checkedMenuIds.value);
  menuSaving.value = false;
  if (res.error) {
    return;
  }
  message.success('菜单权限已保存');
  menuModal.value = false;
}

onMounted(async () => {
  const [deptRes, menuRes, companyRes] = await Promise.all([fetchDeptTree(), fetchRoleMenuTree(), fetchMyCompanies()]);
  if (!deptRes.error && deptRes.data) {
    deptOptions.value = toDeptOptions(deptRes.data);
  }
  if (!menuRes.error && menuRes.data) {
    menuOptions.value = toMenuOptions(menuRes.data);
  }
  if (!companyRes.error && companyRes.data) {
    companies.value = companyRes.data;
  }
  await load();
});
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
        <NButton type="primary" :disabled="!rbacWritable" @click="openCreate">新增角色</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1100"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑角色' : '新增角色'" style="width: 560px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="角色编码" required>
          <NInput v-model:value="form.code" placeholder="如 R_SALES" />
        </NFormItem>
        <NFormItem label="角色名称" required>
          <NInput v-model:value="form.name" placeholder="角色名称" />
        </NFormItem>
        <NFormItem label="数据范围">
          <NSelect v-model:value="form.dataScope" :options="dataScopeOptions" />
        </NFormItem>
        <NFormItem v-if="form.dataScope === 'CUSTOM'" label="可见部门">
          <NTreeSelect
            v-model:value="form.deptIds"
            :options="deptOptions"
            multiple
            checkable
            cascade
            clearable
            placeholder="选择部门"
          />
        </NFormItem>
        <NFormItem label="可见公司">
          <NSelect
            v-model:value="form.companyIds"
            :options="companyOptions"
            multiple
            clearable
            filterable
            placeholder="不选则不按公司限制"
          />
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
          <NButton type="primary" :loading="saving" :disabled="!rbacWritable" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="menuModal" preset="card" :title="`菜单权限 - ${menuRole?.name || ''}`" style="width: 560px">
      <NAlert type="info" :bordered="false" class="mb-12px">
        勾选「移动端」下的菜单，可控制员工在 App / 手机 H5 中看到的功能。
      </NAlert>
      <NTree
        :data="menuOptions"
        :checked-keys="checkedMenuIds"
        checkable
        cascade
        default-expand-all
        block-line
        @update:checked-keys="keys => (checkedMenuIds = keys as string[])"
      />
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="menuModal = false">取消</NButton>
          <NButton type="primary" :loading="menuSaving" :disabled="!rbacWritable" @click="saveMenus">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
