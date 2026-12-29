<script setup lang="ts">
import { computed, h, onActivated, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { NAutoComplete, NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { contractChangeLabel } from '@/utils/biz-label';
import { downloadFile } from '@/utils/download';
import { contractItemsHtml, moneyToChinese } from '@/utils/print-format';
import {
  activateContract,
  closeContract,
  completeContract,
  contractExportUrl,
  createContract,
  deleteContract,
  fetchContract,
  fetchContractChanges,
  fetchContractPage,
  fetchCustomer,
  fetchCurrencyOptions,
  fetchCustomerPage,
  fetchMyCompanies,
  fetchPaymentPlans,
  fetchProductPage,
  receivePaymentPlan,
  reopenContract,
  submitContract,
  updateContract
} from '@/service/api';
import type {
  Company,
  ContractItemView,
  ContractPayload,
  ContractView,
  CurrencyView,
  CustomerView,
  PaymentPlanView,
  Product
} from '@/service/api';
import { customFieldOptions, useCustomFields } from '@/composables/use-custom-fields';
import { useDeptOptions } from '@/composables/use-dept-options';
import { useEmployeeOptions } from '@/composables/use-employee-options';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';
import DocumentPrint from '@/components/custom/document-print.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({
  name: 'SalesContract'
});

const message = useMessage();
const { has } = usePermission();
const { employeeOptions, loadEmployeeOptions } = useEmployeeOptions();
const { deptOptions, loadDeptOptions } = useDeptOptions();

const printVisible = ref(false);
const printId = ref('');

const templatePrintVisible = ref(false);
const templatePrintData = ref<Record<string, string>>({});
const customFields = useCustomFields('CONTRACT');
const customDefinitions = customFields.definitions;
const customValues = customFields.values;
const customDetailValues = customFields.detailValues;

function openPrint(row: ContractView) {
  printId.value = row.id;
  printVisible.value = true;
}

async function openTemplatePrint(row: ContractView) {
  const { data, error } = await fetchContract(row.id);
  if (error || !data) return;
  const customerRes = await fetchCustomer(data.customerId);
  const customer = customerRes.data;
  const companyName =
    companies.value.find(item => item.id === data.companyId)?.name ||
    companies.value.find(item => item.isDefault)?.name ||
    companies.value[0]?.name ||
    '山东宇硕化工有限公司';
  const taxRateText = `${Number((Number(data.taxRate || 0) * 100).toFixed(2))}%`;
  templatePrintData.value = {
    code: data.code,
    customerName: data.customerName || '',
    title: data.title,
    type: data.type === 'SERVICE' ? '服务' : '产品销售',
    status: statusLabels[data.status] || data.status,
    signDate: data.signDate || '',
    startDate: data.startDate || '',
    endDate: data.endDate || '',
    ownerName: data.ownerName || '',
    deptName: data.deptName || '',
    currency: data.currency || '',
    amountExclTax: String(data.amountExclTax ?? ''),
    taxAmount: String(data.taxAmount ?? ''),
    amountInclTax: String(data.amountInclTax ?? ''),
    discountAmount: String(data.discountAmount ?? ''),
    freightAmount: String(data.freightAmount ?? ''),
    totalAmount: String(data.totalAmount ?? ''),
    paymentTerms: data.paymentTerms || '',
    deliveryAddress: data.deliveryAddress || '',
    deliveryDate: data.deliveryDate || '',
    remark: data.remark || '',
    createdAt: data.createdAt || '',
    companyName,
    supplierName: companyName,
    customerAddress: customer?.address || '',
    customerPhone: customer?.phone || '',
    customerTaxNo: customer?.taxNo || '',
    taxRateText,
    totalUppercase: moneyToChinese(data.totalAmount),
    itemsHtml: contractItemsHtml(
      (data.items || []).map(item => ({
        productName: item.productName,
        spec: item.spec,
        unit: item.unit,
        quantity: item.quantity,
        unitPrice: item.unitPrice,
        amount: item.amountInclTax,
        remark: item.remark
      }))
    )
  };
  templatePrintVisible.value = true;
}

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  PENDING: '审批中',
  PENDING_APPROVAL: '折扣审批中',
  ACTIVE: '生效执行',
  COMPLETED: '已完成',
  CLOSED: '已关闭'
};

const statusTypes: Record<string, 'default' | 'warning' | 'success' | 'info' | 'error'> = {
  DRAFT: 'default',
  PENDING: 'warning',
  PENDING_APPROVAL: 'warning',
  ACTIVE: 'success',
  COMPLETED: 'info',
  CLOSED: 'error'
};

const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));
const typeOptions: SelectOption[] = [
  { label: '产品销售', value: 'PRODUCT' },
  { label: '服务', value: 'SERVICE' }
];

const loading = ref(false);
const rows = ref<ContractView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

const customers = ref<{ id: string; name: string }[]>([]);
const customerOptions = computed<SelectOption[]>(() =>
  customers.value.map(item => ({ label: item.name, value: item.id }))
);

const products = ref<Product[]>([]);
const productNameOptions = computed(() =>
  products.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.name }))
);

function onProductNameChange(item: ItemForm, value: string) {
  item.productName = value;
  const product = products.value.find(row => row.name === value);
  if (!product) {
    item.productId = null;
    return;
  }
  if (item.productId === product.id) return;
  item.productId = product.id;
  item.spec = product.spec || '';
  item.unit = product.unit || '';
  item.unitPrice = product.salePrice;
  item.discountRate = 0;
  item.costPrice = product.purchasePrice;
}

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<ContractView> = [
  { title: '合同编号', key: 'code', width: 140 },
  { title: '合同主题', key: 'title', minWidth: 180 },
  { title: '客户', key: 'customerName', minWidth: 150 },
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
  { title: '合同总额', key: 'totalAmount', width: 110, render: row => money(row.totalAmount) },
  { title: '币种', key: 'currency', width: 70, render: row => row.currency || 'CNY' },
  {
    title: '本位币总额',
    key: 'baseTotalAmount',
    width: 110,
    render: row => money(row.baseTotalAmount || row.totalAmount)
  },
  { title: '毛利', key: 'grossProfit', width: 100, render: row => money(row.grossProfit) },
  { title: '负责人', key: 'ownerName', width: 90 },
  { title: '员工工号', key: 'employeeNo', width: 100, render: row => row.employeeNo || '-' },
  { title: '签订日期', key: 'signDate', width: 110, render: row => row.signDate || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 350,
    render: row =>
      h(
        NSpace,
        { size: 4, wrap: false },
        {
          default: () =>
            [
              h(
                NButton,
                { size: 'small', type: 'info', ghost: true, onClick: () => openDetail(row) },
                { default: () => '详情' }
              ),
              h(
                NButton,
                { size: 'small', type: 'default', ghost: true, onClick: () => openTemplatePrint(row) },
                { default: () => '打印' }
              ),
              h(
                NButton,
                { size: 'small', type: 'default', ghost: true, onClick: () => openPrint(row) },
                { default: () => '简版打印' }
              ),
              row.status === 'DRAFT'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'primary',
                      ghost: true,
                      onClick: () => openEdit(row),
                      disabled: !has('sal:contract:update')
                    },
                    { default: () => '编辑' }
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
                          { size: 'small', type: 'error', ghost: true, disabled: !has('sal:contract:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该合同？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

interface ItemForm {
  key: number;
  productId: string | null;
  productName: string;
  spec: string;
  unit: string;
  quantity: number;
  unitPrice: number;
  taxRate: number;
  discountRate: number;
  costPrice: number;
}

interface ContractForm {
  id: string;
  customerId: string | null;
  title: string;
  type: string;
  signDate: number | null;
  startDate: number | null;
  endDate: number | null;
  currency: string;
  exchangeRate: number;
  taxRate: number;
  discountAmount: number;
  freightAmount: number;
  paymentTerms: string;
  deliveryAddress: string;
  deliveryDate: number | null;
  remark: string;
  companyId: string | null;
  items: ItemForm[];
}

let itemKey = 1;

function newItem(): ItemForm {
  return {
    key: itemKey++,
    productId: null,
    productName: '',
    spec: '',
    unit: '',
    quantity: 1,
    unitPrice: 0,
    taxRate: 0.13,
    discountRate: 0,
    costPrice: 0
  };
}

function emptyForm(): ContractForm {
  return {
    id: '',
    customerId: null,
    title: '',
    type: 'PRODUCT',
    signDate: Date.now(),
    startDate: null,
    endDate: null,
    currency: 'CNY',
    exchangeRate: 1,
    taxRate: 0.13,
    discountAmount: 0,
    freightAmount: 0,
    paymentTerms: '',
    deliveryAddress: '',
    deliveryDate: null,
    remark: '',
    companyId: null,
    items: [newItem()]
  };
}

const companies = ref<Company[]>([]);
const companyOptions = computed<SelectOption[]>(() =>
  companies.value.map(item => ({ label: item.name, value: item.id }))
);

const currencies = ref<CurrencyView[]>([]);
const currencyOptions = computed<SelectOption[]>(() =>
  currencies.value.map(item => ({ label: `${item.code} ${item.name}`, value: item.code }))
);

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<ContractForm>(emptyForm());

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<ContractView | null>(null);
const router = useRouter();
const hasRemainingDelivery = computed(
  () => detail.value?.items.some(item => Number(item.quantity || 0) - Number(item.deliveredQuantity || 0) > 0) ?? false
);

function goCreateDelivery() {
  if (!detail.value) return;
  router.push({ path: '/sales/delivery', query: { contractId: detail.value.id } });
}
const changes = ref<
  { id: string; changeType: string; summary: string | null; operatorName: string | null; createdAt: string }[]
>([]);
const changeColumns: DataTableColumns<{
  id: string;
  changeType: string;
  summary: string | null;
  operatorName: string | null;
  createdAt: string;
}> = [
  { title: '类型', key: 'changeType', width: 130, render: row => contractChangeLabel(row.changeType) },
  { title: '说明', key: 'summary', minWidth: 300, render: row => row.summary || '-' },
  { title: '操作人', key: 'operatorName', width: 110, render: row => row.operatorName || '-' },
  {
    title: '时间',
    key: 'createdAt',
    width: 170,
    render: row => (row.createdAt ? row.createdAt.replace('T', ' ').slice(0, 19) : '-')
  }
];
const customerDetail = ref<CustomerView | null>(null);

const plans = ref<PaymentPlanView[]>([]);
const planLoading = ref(false);
const receiveModal = ref(false);
const receiveSaving = ref(false);
const receivingPlan = ref<PaymentPlanView | null>(null);
const receiveForm = reactive({ amount: 0, remark: '' });

const planStatusLabels: Record<string, string> = {
  PENDING: '待收款',
  PARTIAL: '部分收款',
  PAID: '已收款',
  OVERDUE: '已逾期'
};
const planStatusTypes: Record<string, 'default' | 'warning' | 'success' | 'error'> = {
  PENDING: 'default',
  PARTIAL: 'warning',
  PAID: 'success',
  OVERDUE: 'error'
};

const previewTotals = computed(() => {
  let incl = 0;
  let cost = 0;
  for (const item of form.items) {
    const amount = Number(item.quantity || 0) * Number(item.unitPrice || 0) * (1 - Number(item.discountRate || 0));
    incl += amount;
    cost += Number(item.quantity || 0) * Number(item.costPrice || 0);
  }
  const totalAmount = incl - Number(form.discountAmount || 0) + Number(form.freightAmount || 0);
  const excl = totalAmount / (1 + Number(form.taxRate || 0));
  return { totalAmount, excl, tax: totalAmount - excl, cost, gross: excl - cost };
});

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
  } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await fetchContractPage(params);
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

function resetQuery() {
  query.keyword = '';
  query.status = null;
  query.employeeId = null;
  query.deptId = null;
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
  void loadOptions();
  Object.assign(form, emptyForm());
  customFields.clearValues();
  editing.value = false;
  showModal.value = true;
  void customFields.loadDefinitions();
}

async function openEdit(row: ContractView) {
  void loadOptions();
  const { data, error } = await fetchContract(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    customerId: data.customerId,
    title: data.title,
    type: data.type,
    signDate: data.signDate ? dayjs(data.signDate).valueOf() : null,
    startDate: data.startDate ? dayjs(data.startDate).valueOf() : null,
    endDate: data.endDate ? dayjs(data.endDate).valueOf() : null,
    currency: data.currency || 'CNY',
    exchangeRate: data.exchangeRate || 1,
    taxRate: data.taxRate,
    discountAmount: data.discountAmount,
    freightAmount: data.freightAmount,
    paymentTerms: data.paymentTerms || '',
    deliveryAddress: data.deliveryAddress || '',
    deliveryDate: data.deliveryDate ? dayjs(data.deliveryDate).valueOf() : null,
    remark: data.remark || '',
    companyId: data.companyId || null,
    items: data.items.map(item => ({
      key: itemKey++,
      productId: item.productId,
      productName: item.productName,
      spec: item.spec || '',
      unit: item.unit || '',
      quantity: item.quantity,
      unitPrice: item.unitPrice,
      taxRate: item.taxRate,
      discountRate: item.discountRate,
      costPrice: item.costPrice
    }))
  });
  editing.value = true;
  await Promise.all([customFields.loadDefinitions(), customFields.fill(customValues, data.id)]);
  showModal.value = true;
}

function addItem() {
  form.items.push(newItem());
}

function removeItem(index: number) {
  form.items.splice(index, 1);
  if (!form.items.length) form.items.push(newItem());
}

function dateString(value: number | null) {
  return value ? dayjs(value).format('YYYY-MM-DD') : null;
}

async function submit() {
  if (!form.customerId || !form.title) {
    message.error('客户和合同主题必填');
    return;
  }
  if (!form.items.length || form.items.some(item => !item.productName)) {
    message.error('请填写合同明细的产品名称');
    return;
  }
  saving.value = true;
  const payload: ContractPayload = {
    customerId: form.customerId,
    title: form.title,
    type: form.type,
    signDate: dateString(form.signDate),
    startDate: dateString(form.startDate),
    endDate: dateString(form.endDate),
    currency: form.currency,
    exchangeRate: form.exchangeRate,
    taxRate: form.taxRate,
    discountAmount: form.discountAmount,
    freightAmount: form.freightAmount,
    paymentTerms: form.paymentTerms || null,
    deliveryAddress: form.deliveryAddress || null,
    deliveryDate: dateString(form.deliveryDate),
    remark: form.remark || null,
    companyId: form.companyId || null,
    items: form.items.map(item => ({
      productId: item.productId || products.value.find(row => row.name === item.productName)?.id || null,
      productName: item.productName,
      spec: item.spec || null,
      unit: item.unit || null,
      quantity: item.quantity,
      unitPrice: item.unitPrice,
      taxRate: item.taxRate,
      discountRate: item.discountRate,
      costPrice: item.costPrice
    }))
  };
  const res = editing.value ? await updateContract(form.id, payload) : await createContract(payload);
  if (res.error) {
    saving.value = false;
    return;
  }
  const contractId = editing.value ? form.id : String(res.data ?? '');
  if (contractId) {
    const fieldRes = await customFields.save(contractId);
    if (fieldRes?.error) {
      saving.value = false;
      message.error('合同已保存，但自定义字段保存失败，请修正后重新保存');
      return;
    }
  }
  saving.value = false;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: ContractView) {
  const res = await deleteContract(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

async function openDetail(row: ContractView) {
  detailVisible.value = true;
  detailLoading.value = true;
  planLoading.value = true;
  const [contractRes, planRes, customerRes] = await Promise.all([
    fetchContract(row.id),
    fetchPaymentPlans(row.id),
    fetchCustomer(row.customerId),
    customFields.loadDefinitions(),
    customFields.fill(customDetailValues, row.id)
  ]);
  if (!contractRes.error && contractRes.data) {
    detail.value = contractRes.data;
    const changeRes = await fetchContractChanges(row.id);
    changes.value = changeRes.data || [];
  }
  if (!planRes.error && planRes.data) {
    plans.value = planRes.data;
  }
  customerDetail.value = customerRes.error ? null : customerRes.data || null;
  planLoading.value = false;
  detailLoading.value = false;
}

async function exportContracts() {
  try {
    const url = contractExportUrl({
      keyword: query.keyword || undefined,
      status: query.status || undefined
    });
    await downloadFile(url, '合同列表.xlsx');
    message.success('导出已开始');
  } catch {
    message.error('导出失败');
  }
}

function openReceive(plan: PaymentPlanView) {
  receivingPlan.value = plan;
  receiveForm.amount = Number(plan.amount) - Number(plan.receivedAmount);
  receiveForm.remark = '';
  receiveModal.value = true;
}

async function submitReceive() {
  if (!receivingPlan.value || !receiveForm.amount || receiveForm.amount <= 0) {
    message.error('请输入收款金额');
    return;
  }
  receiveSaving.value = true;
  const res = await receivePaymentPlan(receivingPlan.value.id, receiveForm.amount, receiveForm.remark || null);
  receiveSaving.value = false;
  if (res.error) return;
  message.success('收款已登记');
  receiveModal.value = false;
  if (detail.value) {
    const { data } = await fetchPaymentPlans(detail.value.id);
    if (data) plans.value = data;
  }
}

async function runStatus(action: 'submit' | 'activate' | 'complete' | 'close' | 'reopen') {
  if (!detail.value) return;
  const api = {
    submit: submitContract,
    activate: activateContract,
    complete: completeContract,
    close: closeContract,
    reopen: reopenContract
  }[action];
  const res = await api(detail.value.id);
  if (res.error) return;
  message.success(action === 'submit' ? '已提交审批，老板审批通过后自动生效' : '状态已更新');
  await openDetail(detail.value);
  await load();
}

const detailItemColumns: DataTableColumns<ContractItemView> = [
  { title: '产品', key: 'productName', minWidth: 160 },
  { title: '规格', key: 'spec', width: 100 },
  { title: '单位', key: 'unit', width: 80 },
  { title: '数量', key: 'quantity', width: 100, render: row => money(row.quantity) },
  { title: '已出库', key: 'deliveredQuantity', width: 100, render: row => money(row.deliveredQuantity) },
  { title: '含税单价', key: 'unitPrice', width: 120, render: row => money(row.unitPrice) },
  { title: '税率', key: 'taxRate', width: 90, render: row => `${(Number(row.taxRate) * 100).toFixed(0)}%` },
  { title: '含税金额', key: 'amountInclTax', width: 130, render: row => money(row.amountInclTax) },
  { title: '成本金额', key: 'costAmount', width: 130, render: row => money(row.costAmount) }
];

const planColumns: DataTableColumns<PaymentPlanView> = [
  { title: '期次', key: 'seq', width: 70 },
  { title: '计划日期', key: 'planDate', width: 120 },
  { title: '比例', key: 'ratio', width: 90, render: row => `${Number(row.ratio).toFixed(0)}%` },
  { title: '计划金额', key: 'amount', width: 120, render: row => money(row.amount) },
  { title: '已收金额', key: 'receivedAmount', width: 120, render: row => money(row.receivedAmount) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: planStatusTypes[row.status] || 'default' },
        {
          default: () => planStatusLabels[row.status] || row.status
        }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 100,
    render: row =>
      row.status === 'PAID'
        ? '-'
        : h(
            NButton,
            {
              size: 'small',
              type: 'primary',
              ghost: true,
              onClick: () => openReceive(row),
              disabled: !has('sal:payment:receive')
            },
            { default: () => '收款' }
          )
  }
];

async function loadOptions() {
  const [companyRes, customerRes, currencyRes, productRes] = await Promise.all([
    fetchMyCompanies(),
    fetchCustomerPage({ current: 1, size: 200 }),
    fetchCurrencyOptions(),
    fetchProductPage({ current: 1, size: 200, status: 1 })
  ]);
  if (!companyRes.error && companyRes.data) {
    companies.value = companyRes.data;
    if (!form.companyId && companies.value.length) {
      form.companyId = companies.value.find(item => item.isDefault)?.id || companies.value[0].id;
    }
  }
  if (!customerRes.error && customerRes.data) {
    customers.value = customerRes.data.records.map(item => ({ id: item.id, name: item.name }));
  }
  if (!currencyRes.error && currencyRes.data) currencies.value = currencyRes.data;
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
}

onMounted(async () => {
  void loadEmployeeOptions();
  void loadDeptOptions();
  await loadOptions();
  await load();
});

onActivated(() => {
  void loadOptions();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="合同编号 / 主题"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-140px" :options="statusOptions" placeholder="状态" clearable />
        <NSelect
          v-model:value="query.employeeId"
          class="w-180px"
          :options="employeeOptions"
          placeholder="员工"
          filterable
          clearable
        />
        <NSelect
          v-model:value="query.deptId"
          class="w-160px"
          :options="deptOptions"
          placeholder="部门"
          filterable
          clearable
        />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton @click="exportContracts">导出</NButton>
        <NButton v-if="has('sal:contract:create')" type="primary" @click="openCreate">新增合同</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1640"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑合同' : '新增合同'" style="width: 980px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="3" :x-gap="16">
          <NGi>
            <NFormItem label="客户" required>
              <NSelect v-model:value="form.customerId" :options="customerOptions" filterable placeholder="选择客户" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="合同主题" required><NInput v-model:value="form.title" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="合同类型"><NSelect v-model:value="form.type" :options="typeOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="签订日期">
              <NDatePicker v-model:value="form.signDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="开始日期">
              <NDatePicker v-model:value="form.startDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="结束日期">
              <NDatePicker v-model:value="form.endDate" type="date" class="w-full" />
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
                :min="0.000001"
                :precision="6"
                class="w-full"
                :disabled="form.currency === 'CNY'"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="税率">
              <NInputNumber v-model:value="form.taxRate" :min="0" :max="1" :step="0.01" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="优惠金额">
              <NInputNumber v-model:value="form.discountAmount" :min="0" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="运费">
              <NInputNumber v-model:value="form.freightAmount" :min="0" class="w-full" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="付款条款"><NInput v-model:value="form.paymentTerms" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="交货地址"><NInput v-model:value="form.deliveryAddress" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>

        <template v-if="customDefinitions.length">
          <NDivider>自定义字段</NDivider>
          <NGrid :cols="2" :x-gap="16">
            <NGi v-for="definition in customDefinitions" :key="definition.id">
              <NFormItem :label="definition.label" :required="definition.required">
                <NSelect
                  v-if="definition.fieldType === 'SELECT' || definition.fieldType === 'BOOLEAN'"
                  v-model:value="customValues[definition.fieldKey]"
                  :options="customFieldOptions(definition)"
                  clearable
                />
                <NInput
                  v-else
                  v-model:value="customValues[definition.fieldKey]"
                  :placeholder="definition.fieldType === 'DATE' ? 'yyyy-MM-dd' : ''"
                />
              </NFormItem>
            </NGi>
          </NGrid>
        </template>

        <div class="mb-12px flex items-center justify-between">
          <div class="text-15px font-500">合同明细</div>
          <NButton size="small" type="primary" @click="addItem">添加明细</NButton>
        </div>

        <div v-for="(item, index) in form.items" :key="item.key" class="mb-12px rounded-6px bg-#f7f8fa p-12px">
          <div class="mb-4px flex flex-wrap items-center gap-8px text-12px text-#888">
            <div class="min-w-200px flex-1">产品名称</div>
            <div class="w-110px">规格</div>
            <div class="w-80px">单位</div>
            <div class="w-140px text-center">数量</div>
            <div class="w-150px text-center">含税单价</div>
            <div class="w-120px text-center">税率</div>
            <div class="w-130px text-center">折扣率</div>
            <div class="w-140px text-center">成本价</div>
            <div class="w-40px"></div>
          </div>
          <div class="flex flex-wrap items-center gap-8px">
            <div class="min-w-200px flex-1">
              <NAutoComplete
                :value="item.productName"
                :options="productNameOptions"
                class="w-full"
                placeholder="输入或选择产品"
                @update:value="value => onProductNameChange(item, value)"
              />
            </div>
            <div class="w-110px">
              <NInput v-model:value="item.spec" class="w-full" placeholder="规格" />
            </div>
            <div class="w-80px">
              <NInput v-model:value="item.unit" class="w-full" placeholder="单位" />
            </div>
            <div class="w-140px">
              <NInputNumber v-model:value="item.quantity" class="w-full" :min="0" placeholder="数量" />
            </div>
            <div class="w-150px">
              <NInputNumber v-model:value="item.unitPrice" class="w-full" :min="0" placeholder="含税单价" />
            </div>
            <div class="w-120px">
              <NInputNumber
                v-model:value="item.taxRate"
                class="w-full"
                :min="0"
                :max="1"
                :step="0.01"
                placeholder="税率"
              />
            </div>
            <div class="w-130px">
              <NInputNumber
                v-model:value="item.discountRate"
                class="w-full"
                :min="0"
                :max="1"
                :step="0.01"
                placeholder="折扣率"
              />
            </div>
            <div class="w-140px">
              <NInputNumber v-model:value="item.costPrice" class="w-full" :min="0" placeholder="成本价" />
            </div>
            <div class="w-40px">
              <NButton text type="error" @click="removeItem(index)">删除</NButton>
            </div>
          </div>
        </div>

        <div class="mt-12px flex justify-end gap-24px text-14px">
          <span>含税总额：{{ money(previewTotals.totalAmount) }}</span>
          <span>未税：{{ money(previewTotals.excl) }}</span>
          <span>税额：{{ money(previewTotals.tax) }}</span>
          <span>成本：{{ money(previewTotals.cost) }}</span>
          <span>毛利：{{ money(previewTotals.gross) }}</span>
          <span>本位币合计：{{ money(Number(previewTotals.totalAmount || 0) * Number(form.exchangeRate || 1)) }}</span>
        </div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="800">
      <NDrawerContent :title="detail?.code || '合同详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="合同主题">{{ detail.title }}</NDescriptionsItem>
              <NDescriptionsItem label="客户">{{ detail.customerName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="客户电话">{{ customerDetail?.phone || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="客户地址">{{ customerDetail?.address || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="负责人">{{ detail.ownerName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="签订日期">{{ detail.signDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="合同总额">
                {{ detail.currency || 'CNY' }} {{ money(detail.totalAmount) }}
              </NDescriptionsItem>
              <NDescriptionsItem label="汇率">{{ Number(detail.exchangeRate || 1).toFixed(6) }}</NDescriptionsItem>
              <NDescriptionsItem label="本位币总额">
                {{ money(detail.baseTotalAmount || detail.totalAmount) }}
              </NDescriptionsItem>
              <NDescriptionsItem label="未税金额">{{ money(detail.amountExclTax) }}</NDescriptionsItem>
              <NDescriptionsItem label="税额">{{ money(detail.taxAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="成本">{{ money(detail.costAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="毛利">{{ money(detail.grossProfit) }}</NDescriptionsItem>
              <NDescriptionsItem label="已出库成本">{{ money(detail.deliveredCostAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="实际毛利">{{ money(detail.actualGrossProfit) }}</NDescriptionsItem>
              <NDescriptionsItem label="交货地址" :span="2">{{ detail.deliveryAddress || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>
            <NDescriptions v-if="customDefinitions.length" class="mt-12px" :column="2" label-placement="left" bordered>
              <NDescriptionsItem v-for="definition in customDefinitions" :key="definition.id" :label="definition.label">
                {{ customDetailValues[definition.fieldKey] || '-' }}
              </NDescriptionsItem>
            </NDescriptions>

            <div class="mb-12px mt-20px text-16px font-500">合同明细</div>
            <NDataTable
              :columns="detailItemColumns"
              :data="detail.items"
              :row-key="row => row.id"
              :pagination="false"
            />

            <div class="mb-12px mt-20px flex items-center justify-between">
              <div class="text-16px font-500">收款计划</div>
              <div class="text-13px text-#888">
                计划合计：{{ money(plans.reduce((sum, plan) => sum + Number(plan.amount || 0), 0)) }}
              </div>
            </div>
            <NDataTable
              :columns="planColumns"
              :data="plans"
              :loading="planLoading"
              :row-key="row => row.id"
              :pagination="false"
            />

            <div v-if="changes.length" class="mb-12px mt-20px text-16px font-500">变更记录</div>
            <NDataTable
              v-if="changes.length"
              :columns="changeColumns"
              :data="changes"
              :row-key="row => row.id"
              :pagination="false"
            />

            <div class="mt-20px">
              <AttachmentPanel biz-type="CONTRACT" :biz-id="detail.id" />
            </div>

            <div class="mt-20px flex justify-end gap-12px">
              <NButton
                v-if="detail.status === 'DRAFT' && has('sal:contract:status')"
                type="primary"
                @click="runStatus('submit')"
              >
                提交审批
              </NButton>
              <NButton
                v-if="detail.status === 'PENDING' && has('sal:contract:approve')"
                type="primary"
                @click="runStatus('activate')"
              >
                生效
              </NButton>
              <NButton
                v-if="detail.status === 'ACTIVE' && hasRemainingDelivery"
                type="success"
                ghost
                @click="goCreateDelivery"
              >
                生成出库单
              </NButton>
              <span v-else-if="detail.status === 'ACTIVE'" class="text-12px text-gray-400">已全部出库</span>
              <NPopconfirm
                v-if="detail.status === 'ACTIVE' && has('sal:contract:approve')"
                @positive-click="runStatus('complete')"
              >
                <template #trigger>
                  <NButton type="primary">完成</NButton>
                </template>
                完成后合同将不能继续出库，确认完成？
              </NPopconfirm>
              <NButton
                v-if="(detail.status === 'COMPLETED' || detail.status === 'CLOSED') && has('sal:contract:approve')"
                type="warning"
                ghost
                @click="runStatus('reopen')"
              >
                重新打开
              </NButton>
              <NPopconfirm
                v-if="detail.status !== 'CLOSED' && detail.status !== 'COMPLETED' && has('sal:contract:approve')"
                @positive-click="runStatus('close')"
              >
                <template #trigger>
                  <NButton type="error" ghost>关闭</NButton>
                </template>
                关闭后不能继续出库，确认关闭？
              </NPopconfirm>
            </div>
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>

    <NModal
      v-model:show="receiveModal"
      preset="card"
      :title="`收款登记 - 第 ${receivingPlan?.seq || ''} 期`"
      style="width: 420px"
    >
      <NForm label-placement="left" label-width="110">
        <NFormItem label="收款金额">
          <NInputNumber v-model:value="receiveForm.amount" :min="0" class="w-full" />
        </NFormItem>
        <NFormItem label="备注">
          <NInput v-model:value="receiveForm.remark" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="receiveModal = false">取消</NButton>
          <NButton type="primary" :loading="receiveSaving" @click="submitReceive">保存</NButton>
        </div>
      </template>
    </NModal>

    <DocumentPrint v-model:show="printVisible" type="contract" :id="printId" />
    <PrintTemplateModal
      v-model:show="templatePrintVisible"
      biz-type="CONTRACT"
      title="打印销售合同"
      :data="templatePrintData"
    />
  </div>
</template>
