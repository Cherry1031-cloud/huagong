<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import { createWebhook, deleteWebhook, fetchWebhookPage, testWebhook, updateWebhook } from '@/service/api';
import type { WebhookPayload, WebhookView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemWebhook'
});

const message = useMessage();
const { has } = usePermission();

const channelLabels: Record<string, string> = {
  GENERIC: '通用 Webhook',
  WECHAT_WORK: '企业微信机器人',
  DINGTALK: '钉钉机器人'
};
const channelOptions = Object.entries(channelLabels).map(([value, label]) => ({ label, value }));
const enabledOptions = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<WebhookView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', enabled: null as number | null });

const columns: DataTableColumns<WebhookView> = [
  { title: '名称', key: 'name', minWidth: 160 },
  { title: '渠道', key: 'channel', width: 140, render: row => channelLabels[row.channel] || row.channel },
  {
    title: 'Webhook 地址',
    key: 'webhookUrl',
    minWidth: 320,
    render: row => h('span', { class: 'break-all text-12px' }, { default: () => row.webhookUrl })
  },
  { title: '订阅事件', key: 'events', width: 220, render: row => row.events || '-' },
  {
    title: '状态',
    key: 'enabled',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.enabled === 1 ? 'success' : 'default' },
        { default: () => (row.enabled === 1 ? '启用' : '停用') }
      )
  },
  { title: '备注', key: 'remark', minWidth: 160, render: row => row.remark || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 220,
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
                onClick: () => runTest(row),
                disabled: !has('system:webhook:update')
              },
              { default: () => '测试' }
            ),
            h(
              NButton,
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('system:webhook:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:webhook:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该 Webhook 配置？'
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
  channel: string;
  webhookUrl: string;
  secret: string;
  events: string;
  enabled: number;
  remark: string;
}

function emptyForm(): Form {
  return {
    id: '',
    name: '',
    channel: 'GENERIC',
    webhookUrl: '',
    secret: '',
    events: 'APPROVAL_PENDING',
    enabled: 1,
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; enabled?: number } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.enabled !== null) params.enabled = query.enabled;
  const { data, error } = await fetchWebhookPage(params);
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

function openEdit(row: WebhookView) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    channel: row.channel,
    webhookUrl: row.webhookUrl,
    secret: '',
    events: row.events,
    enabled: row.enabled,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name || !form.webhookUrl) {
    message.error('请填写名称与 Webhook 地址');
    return;
  }
  const payload: WebhookPayload = {
    name: form.name,
    channel: form.channel,
    webhookUrl: form.webhookUrl,
    secret: form.secret || null,
    events: form.events || 'APPROVAL_PENDING',
    enabled: form.enabled,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateWebhook(form.id, payload) : await createWebhook(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runTest(row: WebhookView) {
  const res = await testWebhook(row.id);
  if (res.error) return;
  message.success('测试消息已发送');
}

async function remove(row: WebhookView) {
  const res = await deleteWebhook(row.id);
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
          class="w-260px"
          placeholder="名称 / 地址"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.enabled" class="w-120px" :options="enabledOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增 Webhook</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1400"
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

    <NModal
      v-model:show="showModal"
      preset="card"
      :title="editing ? '编辑 Webhook' : '新增 Webhook'"
      style="width: 620px"
    >
      <NForm label-placement="left" label-width="100">
        <NFormItem label="名称" required><NInput v-model:value="form.name" placeholder="如：销售群机器人" /></NFormItem>
        <NFormItem label="渠道" required>
          <NSelect v-model:value="form.channel" :options="channelOptions" />
        </NFormItem>
        <NFormItem label="Webhook 地址" required>
          <NInput
            v-model:value="form.webhookUrl"
            placeholder="https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=..."
          />
        </NFormItem>
        <NFormItem label="签名密钥">
          <NInput v-model:value="form.secret" placeholder="钉钉机器人加签密钥，可留空" />
        </NFormItem>
        <NFormItem label="订阅事件">
          <NInput v-model:value="form.events" placeholder="APPROVAL_PENDING,ALL" />
        </NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.enabled" :options="enabledOptions" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
        <div class="text-12px text-gray-500">当前支持事件：APPROVAL_PENDING（审批待办）。填 ALL 表示订阅全部事件。</div>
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
