<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption, UploadFileInfo } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  autoMatchBankStatements,
  bankStatementTemplateUrl,
  createBankStatement,
  deleteBankStatement,
  fetchBankAccountOptions,
  fetchBankMatchCandidates,
  fetchBankStatementPage,
  fetchBankSummary,
  importBankStatements,
  matchBankStatement,
  unmatchBankStatement
} from '@/service/api';
import type {
  BankAccountView,
  BankMatchCandidate,
  BankStatementPayload,
  BankStatementView,
  BankSummaryView,
  ImportResult
} from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'FinanceBankRecon'
});

const message = useMessage();
const { has } = usePermission();

const accounts = ref<BankAccountView[]>([]);
const accountId = ref<string | null>(null);
const summary = ref<BankSummaryView | null>(null);
const loading = ref(false);
const rows = ref<BankStatementView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  status: null as string | null,
  range: null as [number, number] | null
});

const accountOptions = computed<SelectOption[]>(() =>
  accounts.value.map(item => ({ label: `${item.name}（${item.accountNo}）`, value: item.id }))
);

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<BankStatementView> = [
  { title: '交易日期', key: 'transactionDate', width: 120 },
  {
    title: '收支',
    key: 'direction',
    width: 80,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.direction === 'IN' ? 'success' : 'warning' },
        { default: () => (row.direction === 'IN' ? '收入' : '支出') }
      )
  },
  { title: '金额', key: 'amount', width: 130, render: row => money(row.amount) },
  { title: '对方单位', key: 'counterparty', minWidth: 160, render: row => row.counterparty || '-' },
  { title: '摘要', key: 'summary', minWidth: 180, render: row => row.summary || '-' },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'MATCHED' ? 'success' : 'default' },
        { default: () => (row.status === 'MATCHED' ? '已匹配' : '未匹配') }
      )
  },
  { title: '匹配凭证', key: 'matchedNo', width: 150, render: row => row.matchedNo || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 230,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () =>
            [
              row.status === 'UNMATCHED'
                ? h(
                    NButton,
                    { size: 'small', type: 'primary', ghost: true, onClick: () => openCandidates(row) },
                    { default: () => '匹配' }
                  )
                : h(
                    NButton,
                    {
                      size: 'small',
                      type: 'warning',
                      ghost: true,
                      onClick: () => runUnmatch(row),
                      disabled: !has('fin:recon:update')
                    },
                    { default: () => '取消匹配' }
                  ),
              row.status === 'UNMATCHED'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => remove(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'error', ghost: true, disabled: !has('fin:recon:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该银行流水？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

interface StatementForm {
  bankAccountId: string | null;
  transactionDate: number | null;
  direction: string;
  amount: number | null;
  counterparty: string;
  summary: string;
  remark: string;
}

function emptyForm(): StatementForm {
  return {
    bankAccountId: accountId.value,
    transactionDate: Date.now(),
    direction: 'IN',
    amount: null,
    counterparty: '',
    summary: '',
    remark: ''
  };
}

const showModal = ref(false);
const saving = ref(false);
const form = reactive<StatementForm>(emptyForm());

const importVisible = ref(false);
const importing = ref(false);
const importFile = ref<File | null>(null);
const importFileList = ref<UploadFileInfo[]>([]);
const importResult = ref<ImportResult | null>(null);

const candidateVisible = ref(false);
const candidateLoading = ref(false);
const candidates = ref<BankMatchCandidate[]>([]);
const currentStatement = ref<BankStatementView | null>(null);

async function loadAccounts() {
  const { data, error } = await fetchBankAccountOptions();
  if (!error && data) {
    accounts.value = data;
    if (!accountId.value && data.length) accountId.value = data[0].id;
  }
}

async function load() {
  if (!accountId.value) return;
  loading.value = true;
  const params: {
    current: number;
    size: number;
    bankAccountId: string;
    status?: string;
    from?: string;
    to?: string;
  } = { current: query.current, size: query.size, bankAccountId: accountId.value };
  if (query.status) params.status = query.status;
  if (query.range) {
    params.from = dayjs(query.range[0]).format('YYYY-MM-DD');
    params.to = dayjs(query.range[1]).format('YYYY-MM-DD');
  }
  const [pageRes, summaryRes] = await Promise.all([
    fetchBankStatementPage(params),
    fetchBankSummary({ bankAccountId: accountId.value })
  ]);
  if (!pageRes.error && pageRes.data) {
    rows.value = pageRes.data.records;
    total.value = pageRes.data.total;
  }
  if (!summaryRes.error && summaryRes.data) summary.value = summaryRes.data;
  loading.value = false;
}

async function onAccountChange(value: string) {
  accountId.value = value;
  query.current = 1;
  await load();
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
  if (!accountId.value) {
    message.error('请先选择银行账户');
    return;
  }
  Object.assign(form, emptyForm());
  showModal.value = true;
}

async function submit() {
  if (!form.bankAccountId || !form.amount) {
    message.error('请填写银行账户与金额');
    return;
  }
  const payload: BankStatementPayload = {
    bankAccountId: form.bankAccountId,
    transactionDate: dayjs(form.transactionDate || Date.now()).format('YYYY-MM-DD'),
    direction: form.direction,
    amount: Number(form.amount),
    counterparty: form.counterparty || null,
    summary: form.summary || null,
    remark: form.remark || null
  };
  saving.value = true;
  const res = await createBankStatement(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

function openImport() {
  if (!accountId.value) {
    message.error('请先选择银行账户');
    return;
  }
  importVisible.value = true;
  importFile.value = null;
  importFileList.value = [];
  importResult.value = null;
}

function onImportFileChange(options: { fileList: UploadFileInfo[] }) {
  importFileList.value = options.fileList.slice(-1);
  importFile.value = importFileList.value[0]?.file ?? null;
  importResult.value = null;
}

async function downloadTemplate() {
  try {
    await downloadFile(bankStatementTemplateUrl(), '银行流水导入模板.xlsx');
  } catch {
    message.error('模板下载失败');
  }
}

async function submitImport() {
  if (!accountId.value || !importFile.value) {
    message.error('请选择 Excel 文件');
    return;
  }
  importing.value = true;
  const res = await importBankStatements(accountId.value, importFile.value);
  importing.value = false;
  if (res.error || !res.data) return;
  importResult.value = res.data;
  if (res.data.success > 0) {
    message.success(`成功导入 ${res.data.success} 条流水`);
    await load();
  } else {
    message.error('导入失败，请按错误提示修改后重试');
  }
}

async function runAutoMatch() {
  if (!accountId.value) return;
  const res = await autoMatchBankStatements(accountId.value);
  if (res.error) return;
  message.success(`自动匹配 ${res.data ?? 0} 条`);
  await load();
}

async function openCandidates(row: BankStatementView) {
  currentStatement.value = row;
  candidateVisible.value = true;
  candidateLoading.value = true;
  const { data, error } = await fetchBankMatchCandidates(row.id);
  candidateLoading.value = false;
  if (error || !data) return;
  candidates.value = data;
}

async function runMatch(candidate: BankMatchCandidate) {
  if (!currentStatement.value) return;
  const res = await matchBankStatement(currentStatement.value.id, candidate.id);
  if (res.error) return;
  message.success('匹配成功');
  candidateVisible.value = false;
  await load();
}

async function runUnmatch(row: BankStatementView) {
  const res = await unmatchBankStatement(row.id);
  if (res.error) return;
  message.success('已取消匹配');
  await load();
}

async function remove(row: BankStatementView) {
  const res = await deleteBankStatement(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

onMounted(async () => {
  await loadAccounts();
  await load();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NSelect
          :value="accountId"
          class="w-300px"
          :options="accountOptions"
          placeholder="选择银行账户"
          @update:value="onAccountChange"
        />
        <NSelect
          v-model:value="query.status"
          class="w-130px"
          :options="[
            { label: '未匹配', value: 'UNMATCHED' },
            { label: '已匹配', value: 'MATCHED' }
          ]"
          placeholder="状态"
          clearable
        />
        <NDatePicker v-model:value="query.range" type="daterange" class="w-260px" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton @click="runAutoMatch">自动匹配</NButton>
        <NButton @click="openImport">导入流水</NButton>
        <NButton type="primary" @click="openCreate">新增流水</NButton>
      </div>

      <div v-if="summary" class="mb-16px grid grid-cols-4 gap-12px">
        <div class="rounded-8px bg-gray-50 p-12px">
          <div class="text-12px text-gray-500">账面余额</div>
          <div class="mt-4px text-18px font-600">{{ money(summary.bookBalance) }}</div>
        </div>
        <div class="rounded-8px bg-gray-50 p-12px">
          <div class="text-12px text-gray-500">银行流水余额</div>
          <div class="mt-4px text-18px font-600">{{ money(summary.statementBalance) }}</div>
        </div>
        <div class="rounded-8px bg-gray-50 p-12px">
          <div class="text-12px text-gray-500">差异</div>
          <div
            class="mt-4px text-18px font-600"
            :class="Number(summary.difference) === 0 ? 'text-green-600' : 'text-red-500'"
          >
            {{ money(summary.difference) }}
          </div>
        </div>
        <div class="rounded-8px bg-gray-50 p-12px">
          <div class="text-12px text-gray-500">未匹配流水</div>
          <div class="mt-4px text-18px font-600">{{ summary.unmatchedCount }}</div>
        </div>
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
          @update:page="onPageChange"
          @update:page-size="onPageSizeChange"
        />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" title="新增银行流水" style="width: 560px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="银行账户" required>
          <NSelect v-model:value="form.bankAccountId" :options="accountOptions" />
        </NFormItem>
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="交易日期" required>
              <NDatePicker v-model:value="form.transactionDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="收支方向" required>
              <NSelect
                v-model:value="form.direction"
                :options="[
                  { label: '收入', value: 'IN' },
                  { label: '支出', value: 'OUT' }
                ]"
              />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="金额" required>
          <NInputNumber v-model:value="form.amount" class="w-full" :min="0.01" :precision="2" />
        </NFormItem>
        <NFormItem label="对方单位"><NInput v-model:value="form.counterparty" /></NFormItem>
        <NFormItem label="摘要"><NInput v-model:value="form.summary" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="importVisible" preset="card" title="导入银行流水" style="width: 640px">
      <NAlert type="info" :bordered="false" class="mb-16px">
        列名：交易日期、收支方向、金额、对方单位、摘要；方向填“收入/支出”或 IN/OUT；存在错误行时整批不导入。
      </NAlert>
      <div class="flex items-center gap-12px">
        <NButton @click="downloadTemplate">下载模板</NButton>
        <NUpload
          :default-upload="false"
          :max="1"
          accept=".xlsx,.xls"
          :file-list="importFileList"
          @change="onImportFileChange"
        >
          <NButton>选择文件</NButton>
        </NUpload>
      </div>
      <template v-if="importResult">
        <NAlert class="mt-16px" :type="importResult.success > 0 ? 'success' : 'error'" :bordered="false">
          共 {{ importResult.total }} 行，成功 {{ importResult.success }} 行，错误 {{ importResult.errors.length }} 行
        </NAlert>
        <div v-if="importResult.errors.length" class="mt-12px max-h-220px overflow-y-auto">
          <div v-for="err in importResult.errors" :key="`${err.row}-${err.message}`" class="text-13px text-#d03050">
            第 {{ err.row }} 行：{{ err.message }}
          </div>
        </div>
      </template>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="importVisible = false">关闭</NButton>
          <NButton type="primary" :loading="importing" @click="submitImport">开始导入</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="candidateVisible" preset="card" title="选择匹配凭证" style="width: 760px">
      <NSpin :show="candidateLoading">
        <NDataTable
          v-if="candidates.length"
          :columns="[
            { title: '凭证号', key: 'code', width: 140 },
            { title: '凭证日期', key: 'voucherDate', width: 120 },
            {
              title: '来源单号',
              key: 'sourceNo',
              width: 140,
              render: (row: BankMatchCandidate) => row.sourceNo || '-'
            },
            {
              title: '借方',
              key: 'totalDebit',
              width: 110,
              render: (row: BankMatchCandidate) => money(row.totalDebit)
            },
            {
              title: '贷方',
              key: 'totalCredit',
              width: 110,
              render: (row: BankMatchCandidate) => money(row.totalCredit)
            },
            {
              title: '操作',
              key: 'actions',
              width: 90,
              render: (row: BankMatchCandidate) =>
                h(
                  NButton,
                  { size: 'small', type: 'primary', onClick: () => runMatch(row), disabled: !has('fin:recon:update') },
                  { default: () => '匹配' }
                )
            }
          ]"
          :data="candidates"
          :row-key="(row: BankMatchCandidate) => row.id"
          :pagination="false"
        />
        <div v-else class="py-24px text-center text-13px text-gray-400">没有金额与方向一致的已过账凭证</div>
      </NSpin>
    </NModal>
  </div>
</template>
