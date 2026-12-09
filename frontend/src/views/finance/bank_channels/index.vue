<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  createBankChannel,
  deleteBankChannel,
  fetchBankAccountOptions,
  fetchBankChannelPage,
  syncBankChannel,
  updateBankChannel
} from '@/service/api';
import type { BankAccountView, BankChannelPayload, BankChannelView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'FinanceBankChannels'
});

const message = useMessage();
const { has } = usePermission();
const enabledOptions = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];
const providerOptions: SelectOption[] = [
  { label: '通用银企网关', value: 'GENERIC' },
  { label: '自定义', value: 'CUSTOM' }
];

const loading = ref(false);
const rows = ref<BankChannelView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '' });
const accounts = ref<BankAccountView[]>([]);
const accountOptions = computed<SelectOption[]>(() =>
  accounts.value.map(item => ({ label: `${item.name}（${item.accountNo}）`, value: item.id }))
);

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<BankChannelView> = [
  { title: '渠道名称', key: 'name', minWidth: 160 },
  { title: '银行账户', key: 'bankAccountName', width: 180, render: row => row.bankAccountName || '-' },
  { title: '接口类型', key: 'provider', width: 120 },
  {
    title: '接口地址',
    key: 'apiUrl',
    minWidth: 260,
    render: row => h('span', { class: 'break-all text-12px' }, { default: () => row.apiUrl })
  },
  { title: 'App Key', key: 'appKey', width: 140, render: row => row.appKey || '-' },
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
  { title: '最近同步', key: 'lastSyncAt', width: 160, render: row => time(row.lastSyncAt) },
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
                disabled: !has('fin:bank:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => runSync(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'info', ghost: true, disabled: !has('fin:bank:update') },
                    { default: () => '同步' }
                  ),
                default: () => '将拉取最近 7 天流水并去重导入，是否继续？'
              }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('fin:bank:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该渠道配置？'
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
  bankAccountId: string | null;
  provider: string;
  apiUrl: string;
  appKey: string;
  appSecret: string;
  enabled: number;
  remark: string;
}

function emptyForm(): Form {
  return {
    id: '',
    name: '',
    bankAccountId: null,
    provider: 'GENERIC',
    apiUrl: '',
    appKey: '',
    appSecret: '',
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
  const params: { current: number; size: number; keyword?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  const { data, error } = await fetchBankChannelPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadAccounts() {
  const { data, error } = await fetchBankAccountOptions();
  if (!error && data) accounts.value = data;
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

function openEdit(row: BankChannelView) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    bankAccountId: row.bankAccountId,
    provider: row.provider,
    apiUrl: row.apiUrl,
    appKey: row.appKey || '',
    appSecret: '',
    enabled: row.enabled,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name || !form.bankAccountId || !form.apiUrl) {
    message.error('请填写渠道名称、银行账户与接口地址');
    return;
  }
  const payload: BankChannelPayload = {
    name: form.name,
    bankAccountId: form.bankAccountId,
    provider: form.provider,
    apiUrl: form.apiUrl,
    appKey: form.appKey || null,
    appSecret: form.appSecret || null,
    enabled: form.enabled,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateBankChannel(form.id, payload) : await createBankChannel(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runSync(row: BankChannelView) {
  const res = await syncBankChannel(row.id);
  if (res.error) return;
  message.success(`同步完成：新增 ${res.data?.imported ?? 0} 条，跳过 ${res.data?.skipped ?? 0} 条`);
  await load();
}

async function remove(row: BankChannelView) {
  const res = await deleteBankChannel(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

onMounted(async () => {
  await Promise.all([load(), loadAccounts()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NAlert type="info" :bordered="false" class="mb-16px">
        通用银企网关协议：POST 接口地址，JSON 参数 appKey/accountNo/from/to，Header 携带 X-App-Key 与
        X-Signature（HMAC-SHA256）；返回 data.transactions 数组，每条含 externalId、transactionDate、direction、amount。
      </NAlert>

      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-260px"
          placeholder="渠道名称 / 接口地址"
          clearable
          @keyup.enter="search"
        />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增直连渠道</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1390"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑渠道' : '新增直连渠道'" style="width: 640px">
      <NForm label-placement="left" label-width="100">
        <NFormItem label="渠道名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NFormItem label="银行账户" required>
          <NSelect v-model:value="form.bankAccountId" :options="accountOptions" filterable />
        </NFormItem>
        <NFormItem label="接口类型">
          <NSelect v-model:value="form.provider" :options="providerOptions" />
        </NFormItem>
        <NFormItem label="接口地址" required>
          <NInput v-model:value="form.apiUrl" placeholder="https://bank-gateway.example.com/sync" />
        </NFormItem>
        <NFormItem label="App Key"><NInput v-model:value="form.appKey" /></NFormItem>
        <NFormItem label="App Secret">
          <NInput v-model:value="form.appSecret" placeholder="留空则保持原密钥" />
        </NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.enabled" :options="enabledOptions" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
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
