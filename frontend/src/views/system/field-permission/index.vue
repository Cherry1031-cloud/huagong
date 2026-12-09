<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  deleteFieldPermission,
  fetchAllRoles,
  fetchFieldPermissions,
  fetchUserPage,
  upsertFieldPermission
} from '@/service/api';
import type { FieldPermissionRule, Role, UserView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({ name: 'SystemFieldPermission' });

const message = useMessage();
const { has } = usePermission();
const loading = ref(false);
const saving = ref(false);
const rows = ref<FieldPermissionRule[]>([]);
const roles = ref<Role[]>([]);
const users = ref<UserView[]>([]);
const bizType = ref('CUSTOMER');

const bizOptions: SelectOption[] = [
  { label: '客户', value: 'CUSTOMER' },
  { label: '联系人', value: 'CONTACT' }
];

const fieldOptions: Record<string, SelectOption[]> = {
  CUSTOMER: [
    { label: '电话', value: 'phone' },
    { label: '邮箱', value: 'email' },
    { label: '税号', value: 'taxno' }
  ],
  CONTACT: [
    { label: '电话', value: 'phone' },
    { label: '手机', value: 'mobile' },
    { label: '邮箱', value: 'email' },
    { label: '微信', value: 'wechat' }
  ]
};

const modeOptions: SelectOption[] = [
  { label: '明文', value: 'VISIBLE' },
  { label: '脱敏', value: 'MASK' },
  { label: '隐藏', value: 'HIDE' }
];

const form = reactive({
  fieldKey: null as string | null,
  scope: 'ROLE' as 'ROLE' | 'USER',
  roleId: null as string | null,
  userId: null as string | null,
  mode: 'MASK'
});

const roleOptions = ref<SelectOption[]>([]);
const userOptions = ref<SelectOption[]>([]);

function scopeLabel(row: FieldPermissionRule) {
  if (row.user_id) {
    const user = users.value.find(item => item.id === row.user_id);
    return `用户：${user?.realName || user?.username || row.user_id}`;
  }
  const role = roles.value.find(item => item.id === row.role_id);
  return `角色：${role?.name || row.role_id}`;
}

const columns: DataTableColumns<FieldPermissionRule> = [
  { title: '业务', key: 'biz_type', width: 110 },
  { title: '字段', key: 'field_key', width: 140 },
  { title: '作用范围', key: 'scope', minWidth: 200, render: row => scopeLabel(row) },
  {
    title: '方式',
    key: 'mode',
    width: 100,
    render: row =>
      h(
        NTag,
        {
          size: 'small',
          type: row.mode === 'HIDE' ? 'error' : row.mode === 'MASK' ? 'warning' : 'success'
        },
        { default: () => modeOptions.find(option => option.value === row.mode)?.label || row.mode }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 100,
    render: row =>
      h(
        NPopconfirm,
        { onPositiveClick: () => remove(row) },
        {
          trigger: () =>
            h(
              NButton,
              { size: 'small', type: 'error', ghost: true, disabled: !has('system:field:permission:delete') },
              { default: () => '删除' }
            ),
          default: () => '确认删除该字段权限规则？'
        }
      )
  }
];

async function load() {
  loading.value = true;
  const { data, error } = await fetchFieldPermissions(bizType.value);
  loading.value = false;
  if (!error && data) rows.value = data;
}

async function save() {
  if (!form.fieldKey || (form.scope === 'ROLE' ? !form.roleId : !form.userId)) {
    message.warning('请选择字段与作用范围');
    return;
  }
  saving.value = true;
  const res = await upsertFieldPermission({
    bizType: bizType.value,
    fieldKey: form.fieldKey,
    roleId: form.scope === 'ROLE' ? form.roleId : null,
    userId: form.scope === 'USER' ? form.userId : null,
    mode: form.mode
  });
  saving.value = false;
  if (res.error) return;
  message.success('规则已保存');
  await load();
}

async function remove(row: FieldPermissionRule) {
  const res = await deleteFieldPermission(row.id);
  if (!res.error) await load();
}

onMounted(async () => {
  await Promise.all([
    load(),
    fetchAllRoles().then(({ data }) => {
      roles.value = data || [];
      roleOptions.value = roles.value.map(role => ({ label: role.name, value: role.id }));
    }),
    fetchUserPage({ current: 1, size: 200, status: 1 }).then(({ data }) => {
      users.value = data?.records || [];
      userOptions.value = users.value.map(user => ({
        label: user.realName || user.username,
        value: user.id
      }));
    })
  ]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NAlert type="info" :bordered="false" class="mb-12px">
        未配置时按默认策略：负责人本人与管理员可见明文，其他人脱敏。用户规则优先于角色规则。
      </NAlert>
      <div class="mb-16px flex flex-wrap items-end gap-10px">
        <NSelect v-model:value="bizType" class="w-140px" :options="bizOptions" @update:value="load" />
        <NSelect v-model:value="form.fieldKey" class="w-150px" :options="fieldOptions[bizType]" placeholder="字段" />
        <NSelect
          v-model:value="form.scope"
          class="w-120px"
          :options="[
            { label: '按角色', value: 'ROLE' },
            { label: '按用户', value: 'USER' }
          ]"
        />
        <NSelect
          v-if="form.scope === 'ROLE'"
          v-model:value="form.roleId"
          class="w-180px"
          :options="roleOptions"
          filterable
          placeholder="角色"
        />
        <NSelect
          v-else
          v-model:value="form.userId"
          class="w-180px"
          :options="userOptions"
          filterable
          placeholder="用户"
        />
        <NSelect v-model:value="form.mode" class="w-120px" :options="modeOptions" />
        <NButton type="primary" :loading="saving" @click="save">新增/覆盖</NButton>
      </div>
      <NDataTable :columns="columns" :data="rows" :loading="loading" :row-key="row => row.id" :pagination="false" />
    </NCard>
  </div>
</template>
