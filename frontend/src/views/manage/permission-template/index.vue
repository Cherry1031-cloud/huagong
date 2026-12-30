<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NDataTable, NInput, NModal, NPopconfirm, NSelect, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  applyPermissionTemplate,
  createPermissionTemplate,
  deletePermissionTemplate,
  fetchAllRoles,
  fetchMyCompanies,
  fetchPermissionChanges,
  fetchPermissionTemplates,
  fetchRoleMenuTree,
  fetchTenantCompanies,
  fetchTenantPage,
  updatePermissionTemplate
} from '@/service/api';
import type {
  Company,
  MenuNode,
  PermissionChange,
  PermissionTemplate,
  Role,
  TemplateItem,
  TemplateItemType,
  TemplatePayload,
  TenantView
} from '@/service/api';
import { useAuthStore } from '@/store/modules/auth';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemPermissionTemplate'
});

const message = useMessage();
const { has } = usePermission();
const authStore = useAuthStore();

const isPlatformAdmin = () => authStore.userInfo.tenantId === '1' && authStore.userInfo.roles.includes('R_SUPER');

const loading = ref(false);
const templates = ref<PermissionTemplate[]>([]);
const tenants = ref<TenantView[]>([]);
const selectedTenantId = ref<string | null>(null);
const keyword = ref('');
const status = ref<number | null>(null);

const statusOptions: SelectOption[] = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];
const itemTypeOptions: SelectOption[] = [
  { label: '菜单', value: 'MENU' },
  { label: '按钮', value: 'BUTTON' },
  { label: '数据范围', value: 'DATA_SCOPE' },
  { label: '部门', value: 'DEPT' },
  { label: '公司', value: 'COMPANY' },
  { label: '移动端', value: 'MOBILE' }
];
const dataScopeOptions: SelectOption[] = [
  { label: '全部', value: 'ALL' },
  { label: '本部门及下级', value: 'DEPT_AND_CHILD' },
  { label: '本部门', value: 'DEPT' },
  { label: '本人', value: 'SELF' },
  { label: '自定义', value: 'CUSTOM' }
];

const tenantOptions = () =>
  tenants.value.map(tenant => ({
    label: `${tenant.name} (${tenant.code})`,
    value: tenant.id
  }));

const companies = ref<Company[]>([]);
const mobileMenuOptions = ref<SelectOption[]>([]);

const companyOptions = computed<SelectOption[]>(() =>
  companies.value.map(company => ({ label: company.name, value: company.id }))
);

function collectMobileMenus(nodes: MenuNode[], inside = false, result: SelectOption[] = []) {
  for (const node of nodes) {
    const here = inside || node.routeName === 'mobile' || node.path === '/m';
    if (here && node.type !== 'M') {
      result.push({
        label: `${node.title}${node.permission ? ` (${node.permission})` : ''}`,
        value: node.permission || node.id
      });
    }
    if (node.children?.length) {
      collectMobileMenus(node.children, here, result);
    }
  }
  return result;
}

async function loadReferences() {
  const tenantId = tenantParam();
  const [companyRes, menuRes] = await Promise.all([
    tenantId ? fetchTenantCompanies(tenantId) : fetchMyCompanies(),
    fetchRoleMenuTree(tenantId)
  ]);
  companies.value = companyRes.error || !companyRes.data ? [] : companyRes.data;
  mobileMenuOptions.value = menuRes.error || !menuRes.data ? [] : collectMobileMenus(menuRes.data);
}

function tenantParam() {
  return isPlatformAdmin() && selectedTenantId.value ? selectedTenantId.value : undefined;
}

async function changeTenant(value: string | number | null) {
  selectedTenantId.value = value == null ? null : String(value);
  await loadReferences();
  await load();
}

const editorVisible = ref(false);
const editing = ref(false);
const editor = reactive<{
  id: string;
  code: string;
  name: string;
  scopeType: string;
  status: number;
  remark: string;
  items: TemplateItem[];
}>({
  id: '',
  code: '',
  name: '',
  scopeType: 'ROLE',
  status: 1,
  remark: '',
  items: []
});

const applyVisible = ref(false);
const applying = ref(false);
const applyTemplateId = ref('');
const applyRoleId = ref<string | null>(null);
const roles = ref<Role[]>([]);
const changes = ref<PermissionChange[]>([]);
const changesTotal = ref(0);

const changeColumns: DataTableColumns<PermissionChange> = [
  {
    title: '时间',
    key: 'createdAt',
    width: 170,
    render: row => row.createdAt.replace('T', ' ').slice(0, 19)
  },
  { title: '目标', key: 'target', width: 160, render: row => `${row.targetType}#${row.targetId}` },
  { title: '动作', key: 'action', width: 180 },
  { title: '操作人', key: 'actorId', width: 110, render: row => row.actorId || '-' },
  { title: 'IP', key: 'ip', width: 130, render: row => row.ip || '-' }
];

const columns: DataTableColumns<PermissionTemplate> = [
  { title: '编码', key: 'code', minWidth: 150 },
  { title: '名称', key: 'name', minWidth: 160 },
  { title: '类型', key: 'scopeType', width: 100 },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'error' },
        { default: () => (row.status === 1 ? '启用' : '停用') }
      )
  },
  {
    title: '权限项',
    key: 'items',
    minWidth: 260,
    render: row => row.items.map(item => `${item.itemType}:${item.itemValue}`).join('，') || '-'
  },
  { title: '备注', key: 'remark', minWidth: 160, render: row => row.remark || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 230,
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
                disabled: !has('system:permission-template:manage')
              },
              { default: () => '编辑' }
            ),
            h(
              NButton,
              {
                size: 'small',
                type: 'info',
                ghost: true,
                onClick: () => openApply(row.id)
              },
              { default: () => '应用到角色' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:permission-template:manage') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该权限模板？'
              }
            )
          ]
        }
      )
  }
];

function errorText(error: unknown) {
  const err = error as {
    response?: { status?: number; data?: { code?: string; msg?: string } };
    message?: string;
  };
  if (err?.response?.status === 401) return '登录已失效，请重新登录';
  const code = err?.response?.data?.code;
  if (code === 'A0401' || code === 'A0403') return '无权限管理权限模板';
  return err?.response?.data?.msg || err?.message || '操作失败';
}

async function loadTenants() {
  if (!isPlatformAdmin()) return;
  const { data, error } = await fetchTenantPage({ current: 1, size: 200 });
  if (error || !data) {
    message.error(errorText(error));
    return;
  }
  tenants.value = data.records;
  selectedTenantId.value = authStore.userInfo.tenantId || data.records[0]?.id || null;
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchPermissionTemplates({
    tenantId: tenantParam(),
    keyword: keyword.value || undefined,
    status: status.value ?? undefined
  });
  loading.value = false;
  if (error || !data) {
    message.error(errorText(error));
    return;
  }
  templates.value = data;
  await loadChanges();
}

async function loadChanges() {
  const { data, error } = await fetchPermissionChanges({
    tenantId: tenantParam(),
    page: 1,
    size: 20
  });
  if (error || !data) return;
  changes.value = data.records;
  changesTotal.value = data.total;
}

function itemRow(itemType: TemplateItemType = 'MENU'): TemplateItem {
  return { itemType, itemValue: '' };
}

function openCreate() {
  editing.value = false;
  Object.assign(editor, {
    id: '',
    code: '',
    name: '',
    scopeType: 'ROLE',
    status: 1,
    remark: '',
    items: [itemRow('MENU')]
  });
  editorVisible.value = true;
}

function openEdit(row: PermissionTemplate) {
  editing.value = true;
  Object.assign(editor, {
    id: row.id,
    code: row.code,
    name: row.name,
    scopeType: row.scopeType,
    status: row.status,
    remark: row.remark || '',
    items: row.items.map(item => ({ ...item }))
  });
  editorVisible.value = true;
}

function addItem() {
  editor.items.push(itemRow('MENU'));
}

function removeItem(index: number) {
  editor.items.splice(index, 1);
}

async function submitEditor() {
  if (!editor.code.trim() || !editor.name.trim()) {
    message.error('编码和名称必填');
    return;
  }
  const items = editor.items.filter(item => item.itemValue.trim());
  if (!items.length) {
    message.error('至少需要一个权限项');
    return;
  }
  const payload: TemplatePayload = {
    code: editor.code.trim(),
    name: editor.name.trim(),
    scopeType: editor.scopeType,
    status: editor.status,
    remark: editor.remark || null,
    items: items.map(item => ({
      itemType: item.itemType,
      itemValue: item.itemValue.trim()
    }))
  };
  const result = editing.value
    ? await updatePermissionTemplate(editor.id, payload, tenantParam())
    : await createPermissionTemplate(payload, tenantParam());
  if (result.error) {
    message.error(errorText(result.error));
    return;
  }
  message.success('保存成功');
  editorVisible.value = false;
  await load();
}

async function remove(row: PermissionTemplate) {
  const result = await deletePermissionTemplate(row.id, tenantParam());
  if (!result.error) {
    message.success('已删除');
    await load();
  }
}

async function openApply(templateId: string) {
  applyTemplateId.value = templateId;
  applyRoleId.value = null;
  const { data, error } = await fetchAllRoles();
  if (error || !data) {
    message.error(errorText(error));
    return;
  }
  roles.value = data;
  applyVisible.value = true;
}

async function submitApply() {
  if (!applyRoleId.value) {
    message.error('请选择角色');
    return;
  }
  applying.value = true;
  const { data, error } = await applyPermissionTemplate(applyTemplateId.value, applyRoleId.value, tenantParam());
  applying.value = false;
  if (error || !data) {
    message.error(errorText(error));
    return;
  }
  const companyText = data.companyCount ? `，${data.companyCount} 家公司` : '';
  message.success(`已应用：${data.menuCount} 个菜单/按钮，数据范围 ${data.dataScope}${companyText}`);
  applyVisible.value = false;
  await load();
}

onMounted(async () => {
  await loadTenants();
  await loadReferences();
  await load();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NSelect
          v-if="isPlatformAdmin()"
          :value="selectedTenantId"
          :options="tenantOptions()"
          class="w-260px"
          placeholder="选择租户"
          filterable
          @update:value="changeTenant"
        />
        <NInput v-model:value="keyword" class="w-220px" placeholder="编码 / 名称" clearable @keyup.enter="load" />
        <NSelect v-model:value="status" :options="statusOptions" class="w-120px" placeholder="状态" clearable />
        <NButton @click="load">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增模板</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="templates"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
      />
    </NCard>

    <NCard :bordered="false" class="mt-16px">
      <div class="mb-12px flex items-center justify-between">
        <div class="text-15px font-500">权限变更记录</div>
        <span class="text-13px text-#888">共 {{ changesTotal }} 条</span>
      </div>
      <NDataTable :columns="changeColumns" :data="changes" :row-key="row => row.id" :pagination="false" />
    </NCard>

    <NModal
      v-model:show="editorVisible"
      preset="card"
      :title="editing ? '编辑权限模板' : '新增权限模板'"
      style="width: 760px"
    >
      <NForm label-placement="left" label-width="110">
        <NFormItem label="编码" required>
          <NInput v-model:value="editor.code" placeholder="如 TPL-SALES" />
        </NFormItem>
        <NFormItem label="名称" required>
          <NInput v-model:value="editor.name" placeholder="模板名称" />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect v-model:value="editor.status" :options="statusOptions" />
        </NFormItem>
        <NFormItem label="备注">
          <NInput v-model:value="editor.remark" type="textarea" :rows="2" />
        </NFormItem>
        <NFormItem label="权限项">
          <div class="w-full">
            <div v-for="(item, index) in editor.items" :key="index" class="mb-8px flex items-center gap-8px">
              <NSelect v-model:value="item.itemType" :options="itemTypeOptions" class="w-140px" />
              <NSelect
                v-if="item.itemType === 'DATA_SCOPE'"
                v-model:value="item.itemValue"
                :options="dataScopeOptions"
                class="flex-1"
                placeholder="数据范围"
              />
              <NSelect
                v-else-if="item.itemType === 'COMPANY'"
                v-model:value="item.itemValue"
                :options="companyOptions"
                class="flex-1"
                filterable
                placeholder="选择公司"
              />
              <NSelect
                v-else-if="item.itemType === 'MOBILE'"
                v-model:value="item.itemValue"
                :options="mobileMenuOptions"
                class="flex-1"
                filterable
                placeholder="选择移动端菜单"
              />
              <NInput v-else v-model:value="item.itemValue" class="flex-1" placeholder="权限码 / 部门 ID" />
              <NButton size="small" type="error" ghost @click="removeItem(index)">移除</NButton>
            </div>
            <NButton size="small" dashed @click="addItem">添加权限项</NButton>
          </div>
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="editorVisible = false">取消</NButton>
          <NButton type="primary" @click="submitEditor">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="applyVisible" preset="card" title="应用权限模板到角色" style="width: 520px">
      <NForm label-placement="left" label-width="80">
        <NFormItem label="角色" required>
          <NSelect
            v-model:value="applyRoleId"
            :options="roles.map(role => ({ label: `${role.name} (${role.code})`, value: role.id }))"
            filterable
            placeholder="选择角色"
          />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="applyVisible = false">取消</NButton>
          <NButton type="primary" :loading="applying" @click="submitApply">应用</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
