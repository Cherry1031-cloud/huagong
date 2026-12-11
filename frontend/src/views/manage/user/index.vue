<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSelect, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption, TreeSelectOption } from 'naive-ui';
import {
  assignUserRoles,
  createUser,
  deleteUser,
  fetchAllRoles,
  fetchDeptTree,
  fetchMyCompanies,
  fetchPosts,
  fetchPermissionCatalog,
  fetchUserPage,
  fetchUserPermissions,
  resetUserMfa,
  resetUserPassword,
  updateUser,
  updateUserPermissions,
  updateUserStatus
} from '@/service/api';
import type { Company, DeptNode, Post, Role, UserPayload, UserView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemUser'
});

const message = useMessage();
const { has } = usePermission();
const identityRoleAssignment = import.meta.env.VITE_IDENTITY_ROLE_ASSIGNMENT === 'Y';

const loading = ref(false);
const rows = ref<UserView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as number | null
});

const depts = ref<DeptNode[]>([]);
const posts = ref<Post[]>([]);
const roles = ref<Role[]>([]);
const companies = ref<Company[]>([]);

const statusOptions: SelectOption[] = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];

function toDeptOptions(nodes: DeptNode[]): TreeSelectOption[] {
  return nodes.map(node => ({
    label: node.name,
    key: node.id,
    children: node.children?.length ? toDeptOptions(node.children) : undefined
  }));
}

const deptOptions = computed<TreeSelectOption[]>(() => toDeptOptions(depts.value));
const postOptions = computed<SelectOption[]>(() => posts.value.map(item => ({ label: item.name, value: item.id })));
const roleOptions = computed<SelectOption[]>(() =>
  roles.value.map(item => ({ label: `${item.name} (${item.code})`, value: item.id }))
);
const companyOptions = computed<SelectOption[]>(() =>
  companies.value.map(item => ({ label: item.name, value: item.id }))
);

const columns: DataTableColumns<UserView> = [
  { title: '用户名', key: 'username', minWidth: 110 },
  { title: '姓名', key: 'realName', minWidth: 100 },
  { title: '手机号', key: 'phone', minWidth: 120 },
  { title: '部门', key: 'deptName', minWidth: 100 },
  { title: '岗位', key: 'postName', minWidth: 90 },
  {
    title: '员工档案',
    key: 'employeeName',
    minWidth: 120,
    render: row => (row.employeeName ? `${row.employeeName}（${row.employeeNo || '-'}）` : '未关联')
  },
  {
    title: '角色',
    key: 'roles',
    minWidth: 140,
    render: row =>
      row.roles.length
        ? h(
            NSpace,
            { size: 4 },
            {
              default: () =>
                row.roles.map(role => h(NTag, { size: 'small', bordered: false }, { default: () => role.name }))
            }
          )
        : '-'
  },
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
  {
    title: '创建时间',
    key: 'createdAt',
    width: 170,
    render: row => (row.createdAt ? row.createdAt.replace('T', ' ').slice(0, 19) : '-')
  },
  {
    title: '操作',
    key: 'actions',
    width: 470,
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
                disabled: !has('system:user:update')
              },
              { default: () => '编辑' }
            ),
            h(NButton, { size: 'small', onClick: () => openPassword(row) }, { default: () => '重置密码' }),
            h(
              NButton,
              { size: 'small', type: 'info', ghost: true, onClick: () => openPermissions(row) },
              { default: () => '单独授权' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => resetMfa(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'warning', ghost: true, disabled: !has('system:user:update') },
                    { default: () => '重置2FA' }
                  ),
                default: () => '确认重置该用户的两步验证？用户下次登录后可重新绑定。'
              }
            ),
            h(
              NButton,
              {
                size: 'small',
                type: row.status === 1 ? 'warning' : 'success',
                ghost: true,
                onClick: () => toggleStatus(row),
                disabled: !has('system:user:update')
              },
              { default: () => (row.status === 1 ? '停用' : '启用') }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:user:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该用户？'
              }
            )
          ]
        }
      )
  }
];

type PermissionEffect = 'DEFAULT' | 'GRANT' | 'DENY';

const permissionModal = ref(false);
const permissionSaving = ref(false);
const permissionTarget = ref<UserView | null>(null);
const permissionCatalog = ref<string[]>([]);
const permissionOverrides = reactive<Record<string, PermissionEffect>>({});
const permissionSearch = ref('');
const permissionEffectOptions = [
  { label: '跟随角色', value: 'DEFAULT' },
  { label: '额外授予', value: 'GRANT' },
  { label: '拒绝', value: 'DENY' }
];

const permissionRows = computed(() =>
  permissionCatalog.value
    .filter(code => !permissionSearch.value || code.includes(permissionSearch.value.trim()))
    .map(code => ({ code, effect: permissionOverrides[code] || ('DEFAULT' as PermissionEffect) }))
);

const permissionColumns: DataTableColumns<{ code: string; effect: PermissionEffect }> = [
  { title: '权限编码', key: 'code', minWidth: 280 },
  {
    title: '设置',
    key: 'effect',
    width: 160,
    render: row =>
      h(NSelect, {
        value: row.effect,
        options: permissionEffectOptions,
        size: 'small',
        onUpdateValue: (value: string) => {
          permissionOverrides[row.code] = value as PermissionEffect;
        }
      })
  }
];

async function openPermissions(row: UserView) {
  permissionTarget.value = row;
  permissionSearch.value = '';
  Object.keys(permissionOverrides).forEach(key => delete permissionOverrides[key]);
  const [{ data: catalog }, { data: current }] = await Promise.all([
    fetchPermissionCatalog(),
    fetchUserPermissions(row.id)
  ]);
  permissionCatalog.value = catalog || [];
  (current?.grants || []).forEach(code => {
    permissionOverrides[code] = 'GRANT';
  });
  (current?.denies || []).forEach(code => {
    permissionOverrides[code] = 'DENY';
  });
  permissionModal.value = true;
}

async function savePermissions() {
  if (!permissionTarget.value) return;
  const grants: string[] = [];
  const denies: string[] = [];
  Object.entries(permissionOverrides).forEach(([code, effect]) => {
    if (effect === 'GRANT') grants.push(code);
    if (effect === 'DENY') denies.push(code);
  });
  permissionSaving.value = true;
  const res = await updateUserPermissions(permissionTarget.value.id, { grants, denies });
  permissionSaving.value = false;
  if (res.error) return;
  message.success('权限已更新，用户下次请求即生效');
  permissionModal.value = false;
}

interface UserForm {
  id: string;
  username: string;
  password: string;
  realName: string;
  nickname: string;
  phone: string;
  email: string;
  deptId: string | null;
  postId: string | null;
  status: number;
  roleIds: string[];
  companyIds: string[];
}

function emptyForm(): UserForm {
  return {
    id: '',
    username: '',
    password: '',
    realName: '',
    nickname: '',
    phone: '',
    email: '',
    deptId: null,
    postId: null,
    status: 1,
    roleIds: [],
    companyIds: []
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<UserForm>(emptyForm());

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: UserView) {
  Object.assign(form, {
    id: row.id,
    username: row.username,
    password: '',
    realName: row.realName || '',
    nickname: row.nickname || '',
    phone: row.phone || '',
    email: row.email || '',
    deptId: row.deptId,
    postId: row.postId,
    status: row.status,
    roleIds: row.roles.map(role => role.id),
    companyIds: row.companyIds || []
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
  const { data, error } = await fetchUserPage(params);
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
  if (!editing.value && (!form.username || form.password.length < 8)) {
    message.error('用户名必填，密码至少 8 位');
    return;
  }
  if (!editing.value && (!/[A-Za-z]/.test(form.password) || !/\d/.test(form.password))) {
    message.error('密码必须同时包含字母和数字');
    return;
  }
  saving.value = true;
  const payload: UserPayload = {
    realName: form.realName || null,
    nickname: form.nickname || null,
    phone: form.phone || null,
    email: form.email || null,
    deptId: form.deptId,
    postId: form.postId,
    status: form.status,
    roleIds: identityRoleAssignment ? undefined : form.roleIds,
    companyIds: form.companyIds
  };
  const res = editing.value
    ? await updateUser(form.id, payload)
    : await createUser({ ...payload, username: form.username, password: form.password });
  if (res.error) {
    saving.value = false;
    return;
  }
  if (identityRoleAssignment) {
    const userId = editing.value ? form.id : String(res.data || '');
    if (!userId) {
      saving.value = false;
      message.error('用户已保存，但无法获取用户 ID');
      return;
    }
    const assignment = await assignUserRoles(userId, form.roleIds);
    if (assignment.error) {
      saving.value = false;
      message.error('用户已保存，但角色分配失败');
      return;
    }
  }
  saving.value = false;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: UserView) {
  const res = await deleteUser(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

const passwordModal = ref(false);
const passwordTarget = ref<UserView | null>(null);
const newPassword = ref('');
const passwordSaving = ref(false);

function openPassword(row: UserView) {
  passwordTarget.value = row;
  newPassword.value = '';
  passwordModal.value = true;
}

async function savePassword() {
  if (!passwordTarget.value || newPassword.value.length < 8) {
    message.error('新密码至少 8 位');
    return;
  }
  passwordSaving.value = true;
  const res = await resetUserPassword(passwordTarget.value.id, newPassword.value);
  passwordSaving.value = false;
  if (res.error) {
    return;
  }
  message.success('密码已重置');
  passwordModal.value = false;
}

async function resetMfa(row: UserView) {
  const res = await resetUserMfa(row.id);
  if (!res.error) {
    message.success('两步验证已重置，用户下次登录后可重新绑定');
  }
}

async function toggleStatus(row: UserView) {
  const next = row.status === 1 ? 0 : 1;
  const res = await updateUserStatus(row.id, next);
  if (!res.error) {
    message.success(next === 1 ? '已启用' : '已停用');
    await load();
  }
}

onMounted(async () => {
  const [deptRes, postRes, roleRes, companyRes] = await Promise.all([
    fetchDeptTree(),
    fetchPosts(),
    fetchAllRoles(),
    fetchMyCompanies()
  ]);
  if (!deptRes.error && deptRes.data) {
    depts.value = deptRes.data;
  }
  if (!postRes.error && postRes.data) {
    posts.value = postRes.data;
  }
  if (!roleRes.error && roleRes.data) {
    roles.value = roleRes.data;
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
          placeholder="用户名 / 姓名 / 手机号"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增用户</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1550"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑用户' : '新增用户'" style="width: 600px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="用户名" required>
          <NInput v-model:value="form.username" :disabled="editing" placeholder="字母/数字/下划线，3-64 位" />
        </NFormItem>
        <NFormItem v-if="!editing" label="密码" required>
          <NInput
            v-model:value="form.password"
            type="password"
            show-password-on="click"
            placeholder="至少 8 位，必须含字母和数字"
          />
        </NFormItem>
        <NFormItem label="姓名">
          <NInput v-model:value="form.realName" />
        </NFormItem>
        <NFormItem label="手机号">
          <NInput v-model:value="form.phone" />
        </NFormItem>
        <NFormItem label="邮箱">
          <NInput v-model:value="form.email" />
        </NFormItem>
        <NFormItem label="部门">
          <NTreeSelect v-model:value="form.deptId" :options="deptOptions" clearable placeholder="选择部门" />
        </NFormItem>
        <NFormItem label="岗位">
          <NSelect v-model:value="form.postId" :options="postOptions" clearable placeholder="选择岗位" />
        </NFormItem>
        <NFormItem label="角色">
          <NSelect
            v-model:value="form.roleIds"
            :options="roleOptions"
            multiple
            clearable
            filterable
            placeholder="选择角色"
          />
        </NFormItem>
        <NFormItem label="可见公司">
          <NSelect
            v-model:value="form.companyIds"
            :options="companyOptions"
            multiple
            clearable
            placeholder="不选则可见全部公司"
          />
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

    <NModal
      v-model:show="permissionModal"
      preset="card"
      :title="`单独授权 - ${permissionTarget?.username || ''}`"
      style="width: 760px"
    >
      <NAlert type="info" :bordered="false" class="mb-12px">
        角色权限来自角色模板；“额外授予/拒绝”只影响该用户，拒绝优先。
      </NAlert>
      <NInput v-model:value="permissionSearch" class="mb-12px" placeholder="搜索权限编码" clearable />
      <NDataTable
        :columns="permissionColumns"
        :data="permissionRows"
        :row-key="row => row.code"
        :pagination="false"
        :max-height="420"
        virtual-scroll
      />
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="permissionModal = false">取消</NButton>
          <NButton type="primary" :loading="permissionSaving" @click="savePermissions">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal
      v-model:show="passwordModal"
      preset="card"
      :title="`重置密码 - ${passwordTarget?.username || ''}`"
      style="width: 420px"
    >
      <NForm label-placement="left" label-width="110">
        <NFormItem label="新密码" required>
          <NInput v-model:value="newPassword" type="password" show-password-on="click" placeholder="至少 8 位" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="passwordModal = false">取消</NButton>
          <NButton type="primary" :loading="passwordSaving" @click="savePassword">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
