<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { createApiKey, deleteApiKey, fetchApiKeyPage, rotateApiKey, updateApiKey } from '@/service/api';
import type { ApiKeyCreatedView, ApiKeyPayload, ApiKeyView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemOpenApi'
});

const message = useMessage();
const { has } = usePermission();

const scopeLabels: Record<string, string> = {
  READ_CUSTOMERS: '读取客户',
  READ_CONTRACTS: '读取合同',
  READ_RECEIVABLES: '读取应收'
};
const scopeOptions: SelectOption[] = Object.entries(scopeLabels).map(([value, label]) => ({ label, value }));
const statusOptions = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<ApiKeyView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '' });

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

function scopesText(value: string) {
  return value
    .split(',')
    .filter(Boolean)
    .map(item => scopeLabels[item] || item)
    .join('、');
}

const columns: DataTableColumns<ApiKeyView> = [
  { title: '应用名称', key: 'name', minWidth: 160 },
  { title: 'Access Key', key: 'accessKey', width: 200 },
  { title: '权限范围', key: 'scopes', minWidth: 200, render: row => scopesText(row.scopes) },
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
  { title: '调用次数', key: 'requestCount', width: 100, render: row => row.requestCount ?? 0 },
  { title: '最近调用', key: 'lastUsedAt', width: 160, render: row => time(row.lastUsedAt) },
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
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('system:openapi:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => runRotate(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'warning', ghost: true, disabled: !has('system:openapi:update') },
                    { default: () => '重置密钥' }
                  ),
                default: () => '重置后旧 Secret 立即失效，是否继续？'
              }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:openapi:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该 API Key？'
              }
            )
          ]
        }
      )
  }
];

interface Form {
  id: string;
  name: string;
  scopes: string[];
  status: number;
  remark: string;
}

function emptyForm(): Form {
  return { id: '', name: '', scopes: ['READ_CUSTOMERS'], status: 1, remark: '' };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());

const secretVisible = ref(false);
const createdKey = ref<ApiKeyCreatedView | null>(null);

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  const { data, error } = await fetchApiKeyPage(params);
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

function openEdit(row: ApiKeyView) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    scopes: row.scopes.split(',').filter(Boolean),
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name || !form.scopes.length) {
    message.error('请填写名称并选择权限范围');
    return;
  }
  const payload: ApiKeyPayload = {
    name: form.name,
    scopes: form.scopes.join(','),
    status: form.status,
    remark: form.remark || null
  };
  saving.value = true;
  if (editing.value) {
    const res = await updateApiKey(form.id, payload);
    saving.value = false;
    if (res.error) return;
    message.success('保存成功');
    showModal.value = false;
    await load();
    return;
  }
  const res = await createApiKey(payload);
  saving.value = false;
  if (res.error) return;
  showModal.value = false;
  if (res.data) {
    createdKey.value = res.data;
    secretVisible.value = true;
  }
  await load();
}

async function runRotate(row: ApiKeyView) {
  const res = await rotateApiKey(row.id);
  if (res.error) return;
  if (res.data) {
    createdKey.value = res.data;
    secretVisible.value = true;
  }
  await load();
}

async function remove(row: ApiKeyView) {
  const res = await deleteApiKey(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function copy(value: string) {
  try {
    await navigator.clipboard.writeText(value);
    message.success('已复制');
  } catch {
    message.error('复制失败，请手动选择');
  }
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NAlert type="info" :bordered="false" class="mb-16px">
        开放接口：
        <code>GET /api/open/v1/customers</code>
        、
        <code>/contracts</code>
        、
        <code>/receivables</code>
        ； 请求头携带
        <code>X-Api-Key</code>
        与
        <code>X-Api-Secret</code>
        ，每分钟限 120 次。
      </NAlert>

      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-260px"
          placeholder="名称 / Access Key"
          clearable
          @keyup.enter="search"
        />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">创建 API Key</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1300"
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

    <NModal
      v-model:show="showModal"
      preset="card"
      :title="editing ? '编辑 API Key' : '创建 API Key'"
      style="width: 560px"
    >
      <NForm label-placement="left" label-width="100">
        <NFormItem label="应用名称" required>
          <NInput v-model:value="form.name" placeholder="如：第三方报表系统" />
        </NFormItem>
        <NFormItem label="权限范围" required>
          <NSelect v-model:value="form.scopes" multiple :options="scopeOptions" />
        </NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="secretVisible" preset="card" title="请保存 Secret（仅显示一次）" style="width: 620px">
      <div v-if="createdKey" class="flex flex-col gap-12px">
        <NAlert type="warning" :bordered="false">Secret 只在此处显示一次，关闭后无法再次查看，只能重置。</NAlert>
        <div>
          <div class="mb-4px text-12px text-gray-500">Access Key</div>
          <div class="flex items-center gap-8px">
            <NInput :value="createdKey.accessKey" readonly />
            <NButton @click="copy(createdKey.accessKey)">复制</NButton>
          </div>
        </div>
        <div>
          <div class="mb-4px text-12px text-gray-500">Secret</div>
          <div class="flex items-center gap-8px">
            <NInput :value="createdKey.secret" readonly />
            <NButton @click="copy(createdKey.secret)">复制</NButton>
          </div>
        </div>
      </div>
      <template #footer>
        <div class="flex justify-end">
          <NButton type="primary" @click="secretVisible = false">我已保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
