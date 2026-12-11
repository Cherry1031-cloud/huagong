<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  createVoucher,
  deleteVoucher,
  fetchAccountOptions,
  fetchVoucher,
  fetchVoucherPage,
  postVoucher,
  updateVoucher
} from '@/service/api';
import type { AccountView, VoucherEntryView, VoucherPayload, VoucherView } from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'FinanceVoucher'
});

const message = useMessage();
const { has } = usePermission();

const statusLabels: Record<string, string> = { DRAFT: '草稿', POSTED: '已过账' };
const sourceLabels: Record<string, string> = {
  INVOICE: '发票登记',
  INVOICE_VOID: '发票作废',
  MANUAL: '手工凭证',
  OPERATING: '经营活动',
  INVESTING: '投资活动',
  FINANCING: '筹资活动'
};
const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));
const sourceOptions: SelectOption[] = Object.entries(sourceLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<VoucherView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  period: dayjs().format('YYYY-MM') as string | null,
  status: null as string | null,
  sourceType: null as string | null
});

const accounts = ref<AccountView[]>([]);
const accountOptions = computed<SelectOption[]>(() =>
  accounts.value.map(item => ({ label: `${item.code} ${item.name}`, value: item.id }))
);

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<VoucherView> = [
  { title: '凭证号', key: 'code', width: 150 },
  { title: '凭证日期', key: 'voucherDate', width: 120 },
  { title: '会计期间', key: 'period', width: 100 },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'POSTED' ? 'success' : 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  {
    title: '来源',
    key: 'sourceType',
    width: 120,
    render: row => sourceLabels[row.sourceType || ''] || row.sourceType || '手工'
  },
  { title: '来源单号', key: 'sourceNo', width: 150, render: row => row.sourceNo || '-' },
  { title: '借方合计', key: 'totalDebit', width: 120, render: row => money(row.totalDebit) },
  { title: '贷方合计', key: 'totalCredit', width: 120, render: row => money(row.totalCredit) },
  { title: '备注', key: 'remark', minWidth: 180, render: row => row.remark || '-' },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 250,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () =>
            [
              h(
                NButton,
                { size: 'small', type: 'info', ghost: true, onClick: () => openDetail(row) },
                { default: () => '详情' }
              ),
              row.status === 'DRAFT'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'primary',
                      ghost: true,
                      onClick: () => openEdit(row),
                      disabled: !has('fin:voucher:update')
                    },
                    { default: () => '编辑' }
                  )
                : null,
              row.status === 'DRAFT'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runPost(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'success', ghost: true, disabled: !has('fin:voucher:update') },
                          { default: () => '过账' }
                        ),
                      default: () => '过账后不可修改，是否继续？'
                    }
                  )
                : null,
              row.status === 'DRAFT'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => remove(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'error', ghost: true, disabled: !has('fin:voucher:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该凭证？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

const entryColumns: DataTableColumns<VoucherEntryView> = [
  { title: '摘要', key: 'summary', minWidth: 160, render: row => row.summary || '-' },
  { title: '科目编码', key: 'accountCode', width: 110 },
  { title: '科目名称', key: 'accountName', width: 160 },
  { title: '借方', key: 'debit', width: 120, render: row => money(row.debit) },
  { title: '贷方', key: 'credit', width: 120, render: row => money(row.credit) }
];

interface EntryForm {
  accountId: string | null;
  summary: string;
  debit: number | null;
  credit: number | null;
}

interface VoucherForm {
  id: string;
  companyId: string | null;
  voucherDate: number | null;
  remark: string;
  sourceType: string | null;
  entries: EntryForm[];
}

function emptyEntry(): EntryForm {
  return { accountId: null, summary: '', debit: null, credit: null };
}

function emptyForm(): VoucherForm {
  return {
    id: '',
    companyId: null,
    voucherDate: Date.now(),
    remark: '',
    sourceType: 'MANUAL',
    entries: [emptyEntry(), emptyEntry()]
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<VoucherForm>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const previewDebit = computed(() => form.entries.reduce((sum, item) => sum + Number(item.debit || 0), 0));
const previewCredit = computed(() => form.entries.reduce((sum, item) => sum + Number(item.credit || 0), 0));

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<VoucherView | null>(null);

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    period?: string;
    status?: string;
    sourceType?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.period) params.period = query.period;
  if (query.status) params.status = query.status;
  if (query.sourceType) params.sourceType = query.sourceType;
  const { data, error } = await fetchVoucherPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadAccounts() {
  const { data, error } = await fetchAccountOptions();
  if (!error && data) accounts.value = data;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.period = dayjs().format('YYYY-MM');
  query.status = null;
  query.sourceType = null;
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

function addEntry() {
  form.entries.push(emptyEntry());
}

function removeEntry(index: number) {
  form.entries.splice(index, 1);
}

function openCreate() {
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  editing.value = false;
  showModal.value = true;
}

async function openEdit(row: VoucherView) {
  const { data, error } = await fetchVoucher(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    voucherDate: dayjs(data.voucherDate).valueOf(),
    remark: data.remark || '',
    sourceType: data.sourceType || 'MANUAL',
    entries: data.entries.map(entry => ({
      accountId: entry.accountId,
      summary: entry.summary || '',
      debit: entry.debit || null,
      credit: entry.credit || null
    }))
  });
  if (!form.entries.length) form.entries = [emptyEntry(), emptyEntry()];
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.voucherDate) {
    message.error('请选择凭证日期');
    return;
  }
  const entries = form.entries.filter(item => item.accountId && (Number(item.debit) > 0 || Number(item.credit) > 0));
  if (entries.length < 2) {
    message.error('至少需要两条有效分录');
    return;
  }
  if (Number(previewDebit.value.toFixed(2)) !== Number(previewCredit.value.toFixed(2))) {
    message.error('借贷不平衡，不能保存');
    return;
  }
  const payload: VoucherPayload = {
    companyId: form.companyId,
    voucherDate: dayjs(form.voucherDate).format('YYYY-MM-DD'),
    remark: form.remark || null,
    sourceType: form.sourceType,
    entries: entries.map(item => ({
      accountId: item.accountId as string,
      summary: item.summary || null,
      debit: Number(item.debit || 0),
      credit: Number(item.credit || 0)
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateVoucher(form.id, payload) : await createVoucher(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runPost(row: VoucherView) {
  const res = await postVoucher(row.id);
  if (res.error) return;
  message.success('已过账');
  await load();
}

async function remove(row: VoucherView) {
  const res = await deleteVoucher(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: VoucherView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchVoucher(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
}

onMounted(async () => {
  await Promise.all([load(), loadAccounts()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-220px"
          placeholder="凭证号 / 来源单号"
          clearable
          @keyup.enter="search"
        />
        <NInput v-model:value="query.period" class="w-130px" placeholder="YYYY-MM" clearable />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NSelect
          v-model:value="query.sourceType"
          class="w-140px"
          :options="sourceOptions"
          placeholder="来源"
          clearable
        />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增凭证</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1600"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑凭证' : '新增凭证'" style="width: 960px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="3" :x-gap="16">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="凭证日期" required>
              <NDatePicker v-model:value="form.voucherDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="现金流类别">
              <NSelect
                v-model:value="form.sourceType"
                :options="[
                  { label: '未指定（计入经营）', value: 'MANUAL' },
                  { label: '经营活动', value: 'OPERATING' },
                  { label: '投资活动', value: 'INVESTING' },
                  { label: '筹资活动', value: 'FINANCING' }
                ]"
              />
            </NFormItem>
            <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
          </NGi>
        </NGrid>

        <div class="mb-10px flex items-center justify-between">
          <span class="text-15px font-500">凭证分录</span>
          <NButton size="small" type="primary" ghost @click="addEntry">添加分录</NButton>
        </div>
        <div v-for="(entry, index) in form.entries" :key="index" class="mb-8px flex items-center gap-8px">
          <div class="min-w-220px flex-1">
            <NSelect v-model:value="entry.accountId" :options="accountOptions" placeholder="选择科目" filterable />
          </div>
          <NInput v-model:value="entry.summary" class="w-200px flex-none" placeholder="摘要" />
          <NInputNumber
            v-model:value="entry.debit"
            class="w-120px flex-none"
            :min="0"
            :precision="2"
            placeholder="借方"
          />
          <NInputNumber
            v-model:value="entry.credit"
            class="w-120px flex-none"
            :min="0"
            :precision="2"
            placeholder="贷方"
          />
          <NButton text type="error" :disabled="form.entries.length <= 2" @click="removeEntry(index)">删除</NButton>
        </div>
        <div class="mt-12px flex justify-end gap-24px text-14px">
          <span>借方合计：{{ money(previewDebit) }}</span>
          <span>贷方合计：{{ money(previewCredit) }}</span>
        </div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="820">
      <NDrawerContent :title="detail?.code || '凭证详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="凭证日期">{{ detail.voucherDate }}</NDescriptionsItem>
              <NDescriptionsItem label="会计期间">{{ detail.period }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="来源">
                {{ sourceLabels[detail.sourceType || ''] || detail.sourceType || '手工' }}
              </NDescriptionsItem>
              <NDescriptionsItem label="来源单号">{{ detail.sourceNo || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="过账时间">{{ time(detail.postedAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>
            <div class="mb-12px mt-20px text-16px font-500">分录</div>
            <NDataTable :columns="entryColumns" :data="detail.entries" :row-key="row => row.id" :pagination="false" />
            <div class="mt-12px flex justify-end gap-24px text-14px">
              <span>借方合计：{{ money(detail.totalDebit) }}</span>
              <span>贷方合计：{{ money(detail.totalCredit) }}</span>
            </div>
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
