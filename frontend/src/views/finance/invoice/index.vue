<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  autoMatchInvoice,
  clearInvoiceMatching,
  createInvoice,
  deleteInvoice,
  fetchInvoiceMatching,
  fetchInvoiceReceiptOptions,
  manualMatchInvoice,
  fetchContractPage,
  fetchCurrencyOptions,
  fetchCustomerOptions,
  fetchInvoicePage,
  fetchOrderPage,
  fetchSupplierOptions,
  updateInvoice,
  voidInvoice,
  redInvoice
} from '@/service/api';
import type {
  ContractView,
  CurrencyView,
  OptionItem,
  InvoiceMatchAllocation,
  InvoiceMatchView,
  InvoicePayload,
  InvoiceView,
  OrderView
} from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import { usePermission } from '@/composables/use-permission';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';

defineOptions({
  name: 'FinanceInvoice'
});

const message = useMessage();
const { has } = usePermission();

const directionLabels: Record<string, string> = { SALES: '销售发票', PURCHASE: '采购发票' };
const typeLabels: Record<string, string> = { SPECIAL: '专用发票', NORMAL: '普通发票', OTHER: '其他' };
const statusLabels: Record<string, string> = { NORMAL: '正常', VOID: '已作废' };
const statusTypes: Record<string, 'success' | 'error'> = { NORMAL: 'success', VOID: 'error' };
const typeOptions: SelectOption[] = Object.entries(typeLabels).map(([value, label]) => ({ label, value }));
const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<InvoiceView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  direction: 'SALES' as string,
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null,
  range: null as [number, number] | null
});

const customers = ref<OptionItem[]>([]);
const suppliers = ref<OptionItem[]>([]);
const contracts = ref<ContractView[]>([]);
const orders = ref<OrderView[]>([]);
const currencies = ref<CurrencyView[]>([]);
const currencyOptions = computed<SelectOption[]>(() =>
  currencies.value.map(item => ({ label: `${item.code} ${item.name}`, value: item.code }))
);

const partnerOptions = computed<SelectOption[]>(() =>
  form.direction === 'SALES'
    ? customers.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
    : suppliers.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const contractOptions = computed<SelectOption[]>(() =>
  contracts.value
    .filter(item => !form.partnerId || item.customerId === form.partnerId)
    .map(item => ({ label: `${item.code}（${item.title}）`, value: item.id }))
);
const orderOptions = computed<SelectOption[]>(() =>
  orders.value
    .filter(item => !form.partnerId || item.supplierId === form.partnerId)
    .map(item => ({ label: `${item.code}（${item.supplierName || ''}）`, value: item.id }))
);

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<InvoiceView> = [
  { title: '发票号码', key: 'invoiceNo', width: 160 },
  { title: '发票类型', key: 'invoiceType', width: 110, render: row => typeLabels[row.invoiceType] || row.invoiceType },
  { title: '币种', key: 'currency', width: 80, render: row => row.currency || 'CNY' },
  { title: '往来单位', key: 'partnerName', minWidth: 180 },
  { title: '开票日期', key: 'invoiceDate', width: 120, render: row => row.invoiceDate || '-' },
  {
    title: '经办员工',
    key: 'employeeName',
    width: 140,
    render: row => (row.employeeName ? `${row.employeeName}（${row.employeeNo || '-'}）` : '-')
  },
  { title: '不含税', key: 'amountExclTax', width: 120, render: row => money(row.amountExclTax) },
  { title: '税率', key: 'taxRate', width: 80, render: row => `${(Number(row.taxRate || 0) * 100).toFixed(1)}%` },
  { title: '税额', key: 'taxAmount', width: 110, render: row => money(row.taxAmount) },
  { title: '价税合计', key: 'totalAmount', width: 130, render: row => money(row.totalAmount) },
  {
    title: '本位币合计',
    key: 'baseTotalAmount',
    width: 130,
    render: row => money(row.baseTotalAmount || row.totalAmount)
  },
  {
    title: '关联单据',
    key: 'source',
    width: 150,
    render: row => row.contractCode || row.purchaseOrderCode || '-'
  },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 240,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () =>
            [
              row.status === 'NORMAL'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'primary',
                      ghost: true,
                      onClick: () => openEdit(row),
                      disabled: !has('fin:invoice:update')
                    },
                    { default: () => '编辑' }
                  )
                : null,
              row.status === 'NORMAL' && row.direction === 'SALES'
                ? h(
                    NButton,
                    { size: 'small', onClick: () => openMatching(row), disabled: !has('fin:invoice:update') },
                    { default: () => '核销' }
                  )
                : null,
              row.status === 'NORMAL'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runRed(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'error', ghost: true, disabled: !has('fin:invoice:delete') },
                          { default: () => '红冲' }
                        ),
                      default: () => '将生成一张负数红字发票，是否继续？'
                    }
                  )
                : null,
              row.status === 'NORMAL'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runVoid(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'warning', ghost: true, disabled: !has('fin:invoice:update') },
                          { default: () => '作废' }
                        ),
                      default: () => '确认作废该发票？'
                    }
                  )
                : null,
              h(
                NPopconfirm,
                { onPositiveClick: () => remove(row) },
                {
                  trigger: () =>
                    h(
                      NButton,
                      { size: 'small', type: 'error', ghost: true, disabled: !has('fin:invoice:delete') },
                      { default: () => '删除' }
                    ),
                  default: () => '确认删除该发票记录？'
                }
              )
            ].filter(Boolean)
        }
      )
  }
];

interface InvoiceForm {
  id: string;
  companyId: string | null;
  direction: string;
  invoiceType: string;
  currency: string;
  exchangeRate: number;
  invoiceCode: string;
  invoiceNo: string;
  partnerId: string | null;
  invoiceDate: number | null;
  totalAmount: number | null;
  taxRate: number;
  contractId: string | null;
  purchaseOrderId: string | null;
  remark: string;
}

function emptyForm(): InvoiceForm {
  return {
    id: '',
    companyId: null,
    direction: 'SALES',
    invoiceType: 'SPECIAL',
    currency: 'CNY',
    exchangeRate: 1,
    invoiceCode: '',
    invoiceNo: '',
    partnerId: null,
    invoiceDate: Date.now(),
    totalAmount: null,
    taxRate: 0.13,
    contractId: null,
    purchaseOrderId: null,
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<InvoiceForm>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const previewExcl = computed(() => Number(form.totalAmount || 0) / (1 + Number(form.taxRate || 0)));
const previewTax = computed(() => Number(form.totalAmount || 0) - previewExcl.value);

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    direction: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
    from?: string;
    to?: string;
  } = { current: query.current, size: query.size, direction: query.direction };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  if (query.range) {
    params.from = dayjs(query.range[0]).format('YYYY-MM-DD');
    params.to = dayjs(query.range[1]).format('YYYY-MM-DD');
  }
  const { data, error } = await fetchInvoicePage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadOptions() {
  const [customerRes, supplierRes, contractRes, orderRes, currencyRes] = await Promise.all([
    fetchCustomerOptions(),
    fetchSupplierOptions(),
    has('sal:contract:query')
      ? fetchContractPage({ current: 1, size: 200 })
      : Promise.resolve({ data: null, error: null }),
    has('pur:order:query')
      ? fetchOrderPage({ current: 1, size: 200 })
      : Promise.resolve({ data: null, error: null }),
    fetchCurrencyOptions()
  ]);
  if (!customerRes.error && customerRes.data) customers.value = customerRes.data;
  if (!supplierRes.error && supplierRes.data) suppliers.value = supplierRes.data;
  if (!contractRes.error && contractRes.data) contracts.value = contractRes.data.records;
  if (!orderRes.error && orderRes.data) orders.value = orderRes.data.records;
  if (!currencyRes.error && currencyRes.data) currencies.value = currencyRes.data;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.status = null;
  query.employeeId = null;
  query.deptId = null;
  query.range = null;
  query.current = 1;
  load();
}

function onDirectionChange(value: string) {
  query.direction = value;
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

function onFormDirectionChange() {
  form.partnerId = null;
  form.contractId = null;
  form.purchaseOrderId = null;
}

function openCreate() {
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  form.direction = query.direction;
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: InvoiceView) {
  Object.assign(form, {
    id: row.id,
    direction: row.direction,
    invoiceType: row.invoiceType,
    currency: row.currency || 'CNY',
    exchangeRate: row.exchangeRate || 1,
    invoiceCode: row.invoiceCode || '',
    invoiceNo: row.invoiceNo,
    partnerId: row.partnerId,
    invoiceDate: row.invoiceDate ? dayjs(row.invoiceDate).valueOf() : null,
    totalAmount: row.totalAmount,
    taxRate: row.taxRate,
    contractId: row.contractId,
    purchaseOrderId: row.purchaseOrderId,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.partnerId || !form.invoiceNo || !form.totalAmount) {
    message.error('请填写发票号码、往来单位与价税合计');
    return;
  }
  const payload: InvoicePayload = {
    companyId: form.companyId,
    direction: form.direction,
    invoiceType: form.invoiceType,
    currency: form.currency,
    exchangeRate: form.exchangeRate,
    invoiceCode: form.invoiceCode || null,
    invoiceNo: form.invoiceNo,
    partnerId: form.partnerId,
    invoiceDate: form.invoiceDate ? dayjs(form.invoiceDate).format('YYYY-MM-DD') : null,
    totalAmount: Number(form.totalAmount),
    taxRate: Number(form.taxRate || 0),
    contractId: form.direction === 'SALES' ? form.contractId : null,
    purchaseOrderId: form.direction === 'PURCHASE' ? form.purchaseOrderId : null,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateInvoice(form.id, payload) : await createInvoice(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runRed(row: InvoiceView) {
  const res = await redInvoice(row.id, '手工红冲');
  if (res.error) return;
  message.success('红字发票已生成');
  await load();
}

async function runVoid(row: InvoiceView) {
  const res = await voidInvoice(row.id);
  if (res.error) return;
  message.success('已作废');
  await load();
}

async function remove(row: InvoiceView) {
  const res = await deleteInvoice(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

const matchVisible = ref(false);
const matchLoading = ref(false);
const matchSaving = ref(false);
const matchInvoice = ref<InvoiceView | null>(null);
const matchData = ref<InvoiceMatchView | null>(null);
const receiptOptions = ref<
  { receiptId: string; receiveDate: string | null; amount: number; allocatedAmount: number; availableAmount: number }[]
>([]);
const manualReceiptId = ref<string | null>(null);
const manualAmount = ref<number | null>(null);

const matchColumns: DataTableColumns<InvoiceMatchAllocation> = [
  { title: '收款记录', key: 'receiptId', width: 180 },
  { title: '收款日期', key: 'receiveDate', width: 140, render: row => row.receiveDate || '-' },
  { title: '核销金额（本位币）', key: 'baseAmount', width: 160, render: row => money(row.baseAmount) }
];

async function openMatching(row: InvoiceView) {
  matchInvoice.value = row;
  matchVisible.value = true;
  await Promise.all([loadMatching(), loadReceiptOptions()]);
}

async function loadReceiptOptions() {
  if (!matchInvoice.value) return;
  const { data } = await fetchInvoiceReceiptOptions(matchInvoice.value.id);
  receiptOptions.value = data || [];
}

async function runManualMatch() {
  if (!matchInvoice.value || !manualReceiptId.value || !manualAmount.value || manualAmount.value <= 0) {
    message.warning('请选择收款记录并填写核销金额');
    return;
  }
  matchSaving.value = true;
  const res = await manualMatchInvoice(matchInvoice.value.id, manualReceiptId.value, manualAmount.value);
  matchSaving.value = false;
  if (res.error || !res.data) return;
  matchData.value = res.data;
  manualReceiptId.value = null;
  manualAmount.value = null;
  message.success('已手工核销');
  await Promise.all([loadReceiptOptions(), load()]);
}

async function loadMatching() {
  if (!matchInvoice.value) return;
  matchLoading.value = true;
  const res = await fetchInvoiceMatching(matchInvoice.value.id);
  matchLoading.value = false;
  if (!res.error && res.data) {
    matchData.value = res.data;
  }
}

async function runAutoMatch() {
  if (!matchInvoice.value) return;
  matchSaving.value = true;
  const res = await autoMatchInvoice(matchInvoice.value.id);
  matchSaving.value = false;
  if (res.error || !res.data) return;
  matchData.value = res.data;
  message.success(`已自动核销 ${money(res.data.matchedAmount)}`);
  await load();
}

async function clearMatch() {
  if (!matchInvoice.value) return;
  matchSaving.value = true;
  const res = await clearInvoiceMatching(matchInvoice.value.id);
  matchSaving.value = false;
  if (res.error) return;
  message.success('已清除核销');
  await loadMatching();
  await load();
}

onActivated(() => {
  void loadOptions();
});

onMounted(async () => {
  await Promise.all([load(), loadOptions(), loadCompanies()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NTabs :value="query.direction" type="line" animated @update:value="onDirectionChange">
        <NTab name="SALES" tab="销售发票" />
        <NTab name="PURCHASE" tab="采购发票" />
      </NTabs>

      <div class="mb-16px mt-12px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-260px"
          placeholder="发票号码 / 往来单位"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NDatePicker v-model:value="query.range" type="daterange" class="w-260px" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton v-if="has('fin:invoice:create')" type="primary" @click="openCreate">登记发票</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="2040"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑发票' : '登记发票'" style="width: 760px">
      <NForm label-placement="left" label-width="100">
        <NGrid :cols="2" :x-gap="16">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="发票方向" required>
              <NSelect
                v-model:value="form.direction"
                :options="[
                  { label: '销售发票', value: 'SALES' },
                  { label: '采购发票', value: 'PURCHASE' }
                ]"
                :disabled="editing"
                @update:value="onFormDirectionChange"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="发票类型">
              <NSelect v-model:value="form.invoiceType" :options="typeOptions" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="币种">
              <NSelect v-model:value="form.currency" :options="currencyOptions" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="汇率">
              <NInputNumber
                v-model:value="form.exchangeRate"
                class="w-full"
                :min="0.000001"
                :precision="6"
                :disabled="form.currency === 'CNY'"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="发票号码" required>
              <NInput v-model:value="form.invoiceNo" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="发票代码">
              <NInput v-model:value="form.invoiceCode" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem :label="form.direction === 'SALES' ? '客户' : '供应商'" required>
              <NSelect v-model:value="form.partnerId" :options="partnerOptions" filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="开票日期">
              <NDatePicker v-model:value="form.invoiceDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="价税合计" required>
              <NInputNumber v-model:value="form.totalAmount" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="税率">
              <NInputNumber v-model:value="form.taxRate" class="w-full" :min="0" :max="1" :precision="4" />
            </NFormItem>
          </NGi>
          <NGi v-if="form.direction === 'SALES'">
            <NFormItem label="关联合同">
              <NSelect v-model:value="form.contractId" :options="contractOptions" clearable filterable />
            </NFormItem>
          </NGi>
          <NGi v-else>
            <NFormItem label="关联采购单">
              <NSelect v-model:value="form.purchaseOrderId" :options="orderOptions" clearable filterable />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="备注">
          <NInput v-model:value="form.remark" />
        </NFormItem>
        <div class="flex gap-24px text-13px text-gray-500">
          <span>不含税：{{ money(previewExcl) }}</span>
          <span>税额：{{ money(previewTax) }}</span>
          <span>本位币合计：{{ money(Number(form.totalAmount || 0) * Number(form.exchangeRate || 1)) }}</span>
        </div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="matchVisible" preset="card" title="发票核销" style="width: 680px">
      <NSpin :show="matchLoading">
        <NDescriptions :column="2" label-placement="left" bordered class="mb-16px">
          <NDescriptionsItem label="发票号码">{{ matchData?.invoiceNo || matchInvoice?.invoiceNo }}</NDescriptionsItem>
          <NDescriptionsItem label="开票金额">{{ money(matchData?.invoiceAmount) }}</NDescriptionsItem>
          <NDescriptionsItem label="已核销">{{ money(matchData?.matchedAmount) }}</NDescriptionsItem>
          <NDescriptionsItem label="未核销">{{ money(matchData?.remainingAmount) }}</NDescriptionsItem>
        </NDescriptions>
        <NDataTable
          :columns="matchColumns"
          :data="matchData?.allocations || []"
          :row-key="row => row.receiptId"
          :pagination="false"
          size="small"
        />
        <p class="mt-12px text-12px text-#999">
          自动核销按合同内收款记录从早到晚分配；也可手工指定收款与金额（本位币）。
        </p>
        <div class="mt-12px flex items-end gap-8px">
          <NSelect
            v-model:value="manualReceiptId"
            class="flex-1"
            clearable
            placeholder="选择收款记录"
            :options="
              receiptOptions.map(item => ({
                label: `${item.receiveDate || '-'} · 可用 ${money(item.availableAmount)}`,
                value: item.receiptId
              }))
            "
          />
          <NInputNumber v-model:value="manualAmount" class="w-150px" :min="0" :precision="4" placeholder="核销金额" />
          <NButton :loading="matchSaving" @click="runManualMatch">手工核销</NButton>
        </div>
      </NSpin>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="matchVisible = false">关闭</NButton>
          <NButton :disabled="matchSaving || !matchData?.matchedAmount" @click="clearMatch">清除核销</NButton>
          <NButton type="primary" :loading="matchSaving" @click="runAutoMatch">自动核销</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
