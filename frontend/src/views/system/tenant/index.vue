<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import { createTenant, fetchTenantPage, updateTenant } from '@/service/api';
import type { TenantPayload, TenantView } from '@/service/api';

defineOptions({
  name: 'SystemTenant'
});

const message = useMessage();
const statusOptions = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<TenantView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '' });

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<TenantView> = [
  { title: '租户编码', key: 'code', width: 140 },
  { title: '租户名称', key: 'name', minWidth: 160 },
  { title: '套餐', key: 'plan', width: 110 },
  { title: '用户上限', key: 'maxUsers', width: 100, render: row => row.maxUsers ?? '-' },
  { title: '独立域名', key: 'domain', width: 180, render: row => row.domain || '-' },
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
  { title: '到期日', key: 'expireAt', width: 120, render: row => row.expireAt || '长期' },
  { title: '备注', key: 'remark', minWidth: 180, render: row => row.remark || '-' },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 100,
    render: row =>
      h(
        NButton,
        { size: 'small', type: 'primary', ghost: true, onClick: () => openEdit(row) },
        {
          default: () => '编辑'
        }
      )
  }
];

interface Form {
  id: string;
  code: string;
  name: string;
  plan: string;
  maxUsers: number;
  logoUrl: string;
  domain: string;
  status: number;
  expireAt: number | null;
  adminUsername: string;
  adminPassword: string;
  remark: string;
}

function emptyForm(): Form {
  return {
    id: '',
    code: '',
    name: '',
    plan: 'STANDARD',
    maxUsers: 50,
    logoUrl: '',
    domain: '',
    status: 1,
    expireAt: null,
    adminUsername: 'admin',
    adminPassword: 'Admin@123',
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  const { data, error } = await fetchTenantPage(params);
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

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: TenantView) {
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    plan: row.plan || 'STANDARD',
    maxUsers: row.maxUsers || 50,
    logoUrl: row.logoUrl || '',
    domain: row.domain || '',
    status: row.status,
    expireAt: row.expireAt ? dayjs(row.expireAt).valueOf() : null,
    adminUsername: '',
    adminPassword: '',
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.code || !form.name) {
    message.error('请填写租户编码与名称');
    return;
  }
  const payload: TenantPayload = {
    code: form.code,
    name: form.name,
    plan: form.plan,
    maxUsers: Number(form.maxUsers || 0),
    logoUrl: form.logoUrl || null,
    domain: form.domain || null,
    status: form.status,
    expireAt: form.expireAt ? dayjs(form.expireAt).format('YYYY-MM-DD') : null,
    adminUsername: editing.value ? null : form.adminUsername || null,
    adminPassword: editing.value ? null : form.adminPassword || null,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateTenant(form.id, payload) : await createTenant(payload);
  saving.value = false;
  if (res.error) return;
  message.success(editing.value ? '保存成功' : '租户已创建，管理员可直接登录');
  showModal.value = false;
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NAlert type="info" :bordered="false" class="mb-16px">
        新建租户会自动初始化菜单、角色、部门、岗位、编号规则、字典、会计科目与管理员账号。
        登录时选择/填写租户编码，默认租户为
        <code>default</code>
        。
      </NAlert>

      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-260px"
          placeholder="租户编码 / 名称"
          clearable
          @keyup.enter="search"
        />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增租户</NButton>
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
          @update:page="
            query.current = $event;
            load();
          "
          @update:page-size="
            query.size = $event;
            query.current = 1;
            load();
          "
        />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑租户' : '新增租户'" style="width: 600px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="租户编码" required>
          <NInput v-model:value="form.code" :disabled="editing" placeholder="小写字母/数字/下划线" />
        </NFormItem>
        <NFormItem label="租户名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="套餐">
              <NSelect
                v-model:value="form.plan"
                :options="[
                  { label: '基础版', value: 'BASIC' },
                  { label: '标准版', value: 'STANDARD' },
                  { label: '专业版', value: 'PRO' }
                ]"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="用户上限">
              <NInputNumber v-model:value="form.maxUsers" class="w-full" :min="1" :precision="0" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="Logo 地址"><NInput v-model:value="form.logoUrl" /></NFormItem>
        <NFormItem label="独立域名"><NInput v-model:value="form.domain" placeholder="erp.example.com" /></NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
        <NFormItem label="到期日">
          <NDatePicker v-model:value="form.expireAt" type="date" class="w-full" clearable />
        </NFormItem>
        <template v-if="!editing">
          <NFormItem label="管理员账号"><NInput v-model:value="form.adminUsername" /></NFormItem>
          <NFormItem label="管理员密码"><NInput v-model:value="form.adminPassword" type="password" /></NFormItem>
        </template>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">{{ editing ? '保存' : '创建租户' }}</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
