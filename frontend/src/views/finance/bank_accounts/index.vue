<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import { createBankAccount, deleteBankAccount, fetchBankAccountPage, updateBankAccount } from '@/service/api';
import type { BankAccountPayload, BankAccountView } from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'FinanceBankAccounts'
});

const message = useMessage();
const { has } = usePermission();
const statusOptions = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<BankAccountView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '' });

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<BankAccountView> = [
  { title: '账户名称', key: 'name', minWidth: 160 },
  { title: '银行账号', key: 'accountNo', width: 180 },
  { title: '开户行', key: 'bankName', width: 160, render: row => row.bankName || '-' },
  { title: '科目编码', key: 'glAccountCode', width: 110 },
  { title: '币种', key: 'currency', width: 80 },
  { title: '期初余额', key: 'openingBalance', width: 130, render: row => money(row.openingBalance) },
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
  { title: '备注', key: 'remark', minWidth: 160, render: row => row.remark || '-' },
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
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('fin:bank:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '已有流水的账户不能删除，是否继续？'
              }
            )
          ]
        }
      )
  }
];

interface Form {
  id: string;
  companyId: string | null;
  name: string;
  accountNo: string;
  bankName: string;
  glAccountCode: string;
  currency: string;
  openingBalance: number;
  status: number;
  remark: string;
}

function emptyForm(): Form {
  return {
    id: '',
    companyId: null,
    name: '',
    accountNo: '',
    bankName: '',
    glAccountCode: '1002',
    currency: 'CNY',
    openingBalance: 0,
    status: 1,
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  const { data, error } = await fetchBankAccountPage(params);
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
  form.companyId = defaultCompanyId.value;
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: BankAccountView) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    accountNo: row.accountNo,
    bankName: row.bankName || '',
    glAccountCode: row.glAccountCode,
    currency: row.currency,
    openingBalance: row.openingBalance,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name || !form.accountNo) {
    message.error('请填写账户名称与银行账号');
    return;
  }
  const payload: BankAccountPayload = {
    companyId: form.companyId,
    name: form.name,
    accountNo: form.accountNo,
    bankName: form.bankName || null,
    glAccountCode: form.glAccountCode || '1002',
    currency: form.currency || 'CNY',
    openingBalance: Number(form.openingBalance || 0),
    status: form.status,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateBankAccount(form.id, payload) : await createBankAccount(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: BankAccountView) {
  const res = await deleteBankAccount(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

onMounted(() => {
  load();
  loadCompanies();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-260px"
          placeholder="账户名称 / 账号 / 开户行"
          clearable
          @keyup.enter="search"
        />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增银行账户</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1200"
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
      :title="editing ? '编辑银行账户' : '新增银行账户'"
      style="width: 560px"
    >
      <NForm label-placement="left" label-width="100">
        <NFormItem label="账户名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NFormItem label="银行账号" required><NInput v-model:value="form.accountNo" /></NFormItem>
        <NFormItem label="开户行"><NInput v-model:value="form.bankName" /></NFormItem>
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="科目编码">
              <NInput v-model:value="form.glAccountCode" placeholder="默认 1002" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="币种"><NInput v-model:value="form.currency" placeholder="CNY" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="期初余额">
          <NInputNumber v-model:value="form.openingBalance" class="w-full" :precision="2" />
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
  </div>
</template>
