<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { moneyToChinese, quotationItemsHtml } from '@/utils/print-format';
import {
  acceptQuotation,
  convertQuotation,
  createQuotation,
  deleteQuotation,
  fetchCustomer,
  fetchCustomerPage,
  fetchProductPage,
  fetchProfile,
  fetchQuotation,
  fetchQuotationPage,
  matchPricePolicy,
  rejectQuotation,
  sendQuotation,
  submitQuotation,
  updateQuotation
} from '@/service/api';
import type { CustomerView, Product, QuotationItemView, QuotationPayload, QuotationView } from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import { usePermission } from '@/composables/use-permission';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({
  name: 'SalesQuotation'
});

const message = useMessage();
const { has } = usePermission();

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  PENDING_APPROVAL: '审批中',
  SENT: '已发送',
  ACCEPTED: '已接受',
  REJECTED: '已拒绝',
  CONVERTED: '已转合同'
};

const statusTypes: Record<string, 'default' | 'info' | 'success' | 'error' | 'warning'> = {
  DRAFT: 'default',
  PENDING_APPROVAL: 'warning',
  SENT: 'info',
  ACCEPTED: 'success',
  REJECTED: 'error',
  CONVERTED: 'warning'
};

const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<QuotationView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  customerId: null as string | null,
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

const customers = ref<CustomerView[]>([]);
const products = ref<Product[]>([]);
const customerOptions = computed<SelectOption[]>(() =>
  customers.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const productOptions = computed<SelectOption[]>(() =>
  products.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const productMap = computed(() => new Map(products.value.map(item => [item.id, item])));

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function quantity(value: number | null | undefined) {
  return Number(value || 0)
    .toFixed(4)
    .replace(/\.?0+$/, '');
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

function dateString(value: number | null) {
  return value ? dayjs(value).format('YYYY-MM-DD') : null;
}

const columns: DataTableColumns<QuotationView> = [
  { title: '报价单号', key: 'code', width: 150 },
  { title: '报价主题', key: 'title', minWidth: 180 },
  { title: '客户', key: 'customerName', minWidth: 160, render: row => row.customerName || '-' },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '有效期至', key: 'validUntil', width: 120, render: row => row.validUntil || '-' },
  { title: '报价总额', key: 'totalAmount', width: 130, render: row => money(row.totalAmount) },
  { title: '负责人', key: 'ownerName', width: 110, render: row => row.ownerName || '-' },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 300,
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
                      disabled: !has('sal:quotation:update')
                    },
                    { default: () => '编辑' }
                  )
                : null,
              row.status === 'DRAFT'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'info',
                      ghost: true,
                      onClick: () => runAction(row, 'submit'),
                      disabled: !has('sal:quotation:update')
                    },
                    { default: () => '提交审批' }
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
                          { size: 'small', type: 'error', ghost: true, disabled: !has('sal:quotation:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该报价单？'
                    }
                  )
                : null,
              row.status === 'SENT'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'success',
                      ghost: true,
                      onClick: () => runAction(row, 'accept'),
                      disabled: !has('sal:quotation:update')
                    },
                    { default: () => '接受' }
                  )
                : null,
              row.status === 'SENT'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'error',
                      ghost: true,
                      onClick: () => runAction(row, 'reject'),
                      disabled: !has('sal:quotation:update')
                    },
                    { default: () => '拒绝' }
                  )
                : null,
              row.status === 'ACCEPTED'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runAction(row, 'convert') },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'warning', ghost: true, disabled: !has('sal:quotation:update') },
                          { default: () => '转合同' }
                        ),
                      default: () => '将生成一张草稿销售合同，是否继续？'
                    }
                  )
                : null,
              row.status === 'CONVERTED'
                ? h('span', { class: 'text-12px text-gray-500' }, { default: () => row.contractCode || '-' })
                : null
            ].filter(Boolean)
        }
      )
  }
];

const detailItemColumns: DataTableColumns<QuotationItemView> = [
  { title: '产品名称', key: 'productName', minWidth: 160 },
  { title: '规格', key: 'spec', width: 110, render: row => row.spec || '-' },
  { title: '数量', key: 'quantity', width: 100, render: row => quantity(row.quantity) },
  { title: '单价', key: 'unitPrice', width: 100, render: row => money(row.unitPrice) },
  {
    title: '折扣',
    key: 'discountRate',
    width: 90,
    render: row => `${(Number(row.discountRate || 0) * 100).toFixed(1)}%`
  },
  { title: '金额', key: 'amountInclTax', width: 110, render: row => money(row.amountInclTax) }
];

interface ItemForm {
  productId: string | null;
  productName: string;
  spec: string;
  unit: string;
  quantity: number | null;
  unitPrice: number | null;
  discountRate: number;
  costPrice: number;
  remark: string;
}

interface QuotationForm {
  id: string;
  companyId: string | null;
  customerId: string | null;
  title: string;
  validUntil: number | null;
  taxRate: number;
  discountAmount: number;
  freightAmount: number;
  paymentTerms: string;
  deliveryAddress: string;
  remark: string;
  items: ItemForm[];
}

function emptyItem(): ItemForm {
  return {
    productId: null,
    productName: '',
    spec: '',
    unit: '',
    quantity: 1,
    unitPrice: null,
    discountRate: 0,
    costPrice: 0,
    remark: ''
  };
}

function emptyForm(): QuotationForm {
  return {
    id: '',
    companyId: null,
    customerId: null,
    title: '',
    validUntil: dayjs().add(30, 'day').valueOf(),
    taxRate: 0,
    discountAmount: 0,
    freightAmount: 0,
    paymentTerms: '',
    deliveryAddress: '',
    remark: '',
    items: [emptyItem()]
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<QuotationForm>(emptyForm());
const { companies, companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const previewAmount = computed(() => {
  const items = form.items.reduce(
    (sum, item) =>
      sum + Number(item.quantity || 0) * Number(item.unitPrice || 0) * (1 - Number(item.discountRate || 0)),
    0
  );
  return items - Number(form.discountAmount || 0) + Number(form.freightAmount || 0);
});

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<QuotationView | null>(null);
const printVisible = ref(false);

const printData = ref<Record<string, string>>({});

async function openPrint() {
  const row = detail.value;
  if (!row) return;
  const [customerRes, profileRes] = await Promise.all([
    row.customerId ? fetchCustomer(row.customerId) : Promise.resolve({ data: null, error: null }),
    fetchProfile()
  ]);
  const customer = customerRes.data;
  const profile = profileRes.data;
  const companyName =
    companies.value.find(item => item.id === defaultCompanyId.value)?.name ||
    companies.value[0]?.name ||
    '山东宇硕化工有限公司';
  const taxRateText = `${Number((Number(row.taxRate || 0) * 100).toFixed(2))}%`;
  printData.value = {
    code: row.code,
    customerName: row.customerName || '',
    quoteDate: row.createdAt ? row.createdAt.slice(0, 10) : '',
    validUntil: row.validUntil || '',
    title: row.title || '',
    totalAmount: money(row.totalAmount),
    totalUppercase: moneyToChinese(row.totalAmount),
    amountExclTax: money(row.amountExclTax),
    taxRateText,
    taxAmount: money(row.taxAmount),
    freightText: Number(row.freightAmount || 0) > 0 ? '含运费' : '运费另计',
    status: statusLabels[row.status] || row.status || '',
    remark: row.remark || '',
    customerAddress: customer?.address || '',
    contactName: '',
    contactPhone: customer?.phone || '',
    companyName,
    quoteCompany: companyName,
    ownerName: row.ownerName || profile?.realName || profile?.username || '',
    quotePhone: profile?.phone || '',
    deliveryAddress: row.deliveryAddress || '',
    paymentTerms: row.paymentTerms || '',
    itemsHtml: quotationItemsHtml(
      (row.items || []).map(item => ({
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
  printVisible.value = true;
}

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    customerId?: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.customerId) params.customerId = query.customerId;
  if (query.status) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await fetchQuotationPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadOptions() {
  const [customerRes, productRes] = await Promise.all([
    fetchCustomerPage({ current: 1, size: 200, status: 1 }),
    fetchProductPage({ current: 1, size: 200, status: 1 })
  ]);
  if (!customerRes.error && customerRes.data) customers.value = customerRes.data.records;
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.customerId = null;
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

function addItem() {
  form.items.push(emptyItem());
}

function removeItem(index: number) {
  form.items.splice(index, 1);
}

async function onProductChange(item: ItemForm) {
  const product = item.productId ? productMap.value.get(item.productId) : null;
  if (!product) return;
  item.productName = product.name;
  item.spec = product.spec || '';
  item.unit = product.unit || '';
  item.unitPrice = product.salePrice;
  item.costPrice = product.purchasePrice;
  item.discountRate = 0;
  await applyPrice(item);
}

async function applyPrice(item: ItemForm) {
  if (!item.productId) return;
  const { data, error } = await matchPricePolicy({
    customerId: form.customerId || undefined,
    productId: item.productId,
    quantity: Number(item.quantity || 0)
  });
  if (error || !data) return;
  item.unitPrice = data.finalPrice;
  item.discountRate = 0;
}

function openCreate() {
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  editing.value = false;
  showModal.value = true;
}

async function openEdit(row: QuotationView) {
  const { data, error } = await fetchQuotation(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    customerId: data.customerId,
    title: data.title,
    validUntil: data.validUntil ? dayjs(data.validUntil).valueOf() : null,
    taxRate: data.taxRate,
    discountAmount: data.discountAmount,
    freightAmount: data.freightAmount,
    paymentTerms: data.paymentTerms || '',
    deliveryAddress: data.deliveryAddress || '',
    remark: data.remark || '',
    items: data.items.map(item => ({
      productId: item.productId,
      productName: item.productName,
      spec: item.spec || '',
      unit: item.unit || '',
      quantity: item.quantity,
      unitPrice: item.unitPrice,
      discountRate: item.discountRate,
      costPrice: item.costPrice,
      remark: item.remark || ''
    }))
  });
  if (!form.items.length) form.items.push(emptyItem());
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.customerId || !form.title) {
    message.error('请选择客户并填写报价主题');
    return;
  }
  const items = form.items.filter(item => item.productName && Number(item.quantity) > 0);
  if (!items.length) {
    message.error('请至少填写一行有效明细');
    return;
  }
  const payload: QuotationPayload = {
    companyId: form.companyId,
    customerId: form.customerId,
    title: form.title,
    validUntil: dateString(form.validUntil),
    taxRate: Number(form.taxRate || 0),
    discountAmount: Number(form.discountAmount || 0),
    freightAmount: Number(form.freightAmount || 0),
    paymentTerms: form.paymentTerms || null,
    deliveryAddress: form.deliveryAddress || null,
    remark: form.remark || null,
    items: items.map(item => ({
      productId: item.productId,
      productName: item.productName,
      spec: item.spec || null,
      unit: item.unit || null,
      quantity: Number(item.quantity),
      unitPrice: Number(item.unitPrice || 0),
      discountRate: Number(item.discountRate || 0),
      costPrice: Number(item.costPrice || 0),
      remark: item.remark || null
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateQuotation(form.id, payload) : await createQuotation(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runAction(row: QuotationView, action: 'submit' | 'send' | 'accept' | 'reject' | 'convert') {
  const map = {
    submit: submitQuotation,
    send: sendQuotation,
    accept: acceptQuotation,
    reject: rejectQuotation,
    convert: convertQuotation
  };
  const res = await map[action](row.id);
  if (res.error) return;
  message.success(action === 'convert' ? '已生成草稿合同，请到合同列表提交生效' : `操作成功`);
  await load();
}

async function remove(row: QuotationView) {
  const res = await deleteQuotation(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: QuotationView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchQuotation(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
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
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="报价单号 / 主题"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.customerId"
          class="w-220px"
          :options="customerOptions"
          placeholder="客户"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增报价单</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1500"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑报价单' : '新增报价单'" style="width: 1000px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="3" :x-gap="16">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="客户" required>
              <NSelect v-model:value="form.customerId" :options="customerOptions" placeholder="选择客户" filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="报价主题" required>
              <NInput v-model:value="form.title" placeholder="如：2026 年度采购报价" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="有效期至">
              <NDatePicker v-model:value="form.validUntil" type="date" class="w-full" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NGrid :cols="3" :x-gap="16">
          <NGi>
            <NFormItem label="税率">
              <NInputNumber v-model:value="form.taxRate" class="w-full" :min="0" :max="1" :precision="4" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="优惠金额">
              <NInputNumber v-model:value="form.discountAmount" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="运费">
              <NInputNumber v-model:value="form.freightAmount" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="付款条件"><NInput v-model:value="form.paymentTerms" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="交货地址"><NInput v-model:value="form.deliveryAddress" /></NFormItem>
          </NGi>
        </NGrid>

        <div class="mb-10px flex items-center justify-between">
          <span class="text-15px font-500">报价明细</span>
          <NButton size="small" type="primary" ghost @click="addItem">添加明细</NButton>
        </div>
        <div class="mb-4px flex items-center gap-8px text-12px text-#888">
          <div class="min-w-220px flex-1">产品</div>
          <div class="w-140px text-center">数量</div>
          <div class="w-150px text-center">单价</div>
          <div class="w-130px text-center">折扣率</div>
          <div class="w-140px text-center">成本价</div>
          <div class="w-28px"></div>
        </div>
        <div v-for="(item, index) in form.items" :key="index" class="mb-8px flex flex-wrap items-center gap-8px">
          <div class="min-w-220px flex-1">
            <NSelect
              v-model:value="item.productId"
              class="w-full"
              :options="productOptions"
              placeholder="选择产品（自动匹配价格策略）"
              filterable
              @update:value="onProductChange(item)"
            />
          </div>
          <NInputNumber
            v-model:value="item.quantity"
            class="w-140px flex-none"
            :min="0"
            :precision="4"
            placeholder="数量"
            @update:value="applyPrice(item)"
          />
          <NInputNumber
            v-model:value="item.unitPrice"
            class="w-150px flex-none"
            :min="0"
            :precision="4"
            placeholder="单价"
          />
          <NInputNumber
            v-model:value="item.discountRate"
            class="w-130px flex-none"
            :min="0"
            :max="1"
            :precision="4"
            placeholder="折扣率"
          />
          <NInputNumber
            v-model:value="item.costPrice"
            class="w-140px flex-none"
            :min="0"
            :precision="4"
            placeholder="成本价"
          />
          <NButton text type="error" :disabled="form.items.length === 1" @click="removeItem(index)">删除</NButton>
        </div>
        <div class="mt-12px flex justify-end gap-24px text-14px">
          <span>报价合计：{{ money(previewAmount) }}</span>
        </div>
        <NFormItem label="备注" class="mt-12px">
          <NInput v-model:value="form.remark" type="textarea" :rows="2" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="820">
      <NDrawerContent :title="detail?.code || '报价单详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <div class="mb-12px flex justify-end">
              <NButton size="small" @click="openPrint">打印 / PDF</NButton>
            </div>
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="客户">{{ detail.customerName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="主题">{{ detail.title }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="有效期至">{{ detail.validUntil || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="报价总额">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="预估毛利">{{ money(detail.grossProfit) }}</NDescriptionsItem>
              <NDescriptionsItem label="关联合同">{{ detail.contractCode || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="负责人">{{ detail.ownerName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="付款条件">{{ detail.paymentTerms || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="交货地址">{{ detail.deliveryAddress || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>
            <div class="mb-12px mt-20px text-16px font-500">报价明细</div>
            <NDataTable
              :columns="detailItemColumns"
              :data="detail.items"
              :row-key="row => row.id"
              :pagination="false"
            />
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>

    <PrintTemplateModal v-model:show="printVisible" biz-type="QUOTATION" title="打印报价单" :data="printData" />
  </div>
</template>
