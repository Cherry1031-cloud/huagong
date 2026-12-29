<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NAlert, NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  confirmStockIn,
  confirmStockOut,
  createStockIn,
  createStockOut,
  deleteStockIn,
  deleteStockOut,
  fetchBatchPage,
  fetchCustomerPage,
  fetchLocationPage,
  fetchProductPage,
  fetchStockIn,
  fetchStockInPage,
  fetchStockOut,
  fetchStockOutPage,
  fetchWarehousePage,
  stockInExportUrl,
  stockOutExportUrl,
  updateStockIn,
  updateStockOut
} from '@/service/api';
import type {
  CustomerView,
  InventoryLocation,
  Product,
  StockDocumentPayload,
  StockDocumentView,
  StockItemView,
  Warehouse
} from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import DocumentPrint from '@/components/custom/document-print.vue';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';
import ExcelImport from '@/components/custom/excel-import.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({
  name: 'StockDocumentPage'
});

const props = defineProps<{
  kind: 'in' | 'out';
}>();

const message = useMessage();

const isIn = computed(() => props.kind === 'in');
const title = computed(() => (isIn.value ? '其他入库单' : '其他出库单'));
const priceLabel = computed(() => (isIn.value ? '采购价' : '销售价'));

const api = computed(() =>
  isIn.value
    ? {
        page: fetchStockInPage,
        detail: fetchStockIn,
        create: createStockIn,
        update: updateStockIn,
        remove: deleteStockIn,
        confirm: confirmStockIn
      }
    : {
        page: fetchStockOutPage,
        detail: fetchStockOut,
        create: createStockOut,
        update: updateStockOut,
        remove: deleteStockOut,
        confirm: confirmStockOut
      }
);

const printVisible = ref(false);
const printId = ref('');
const printType = computed<'stock-in' | 'stock-out'>(() => (isIn.value ? 'stock-in' : 'stock-out'));
const templatePrintVisible = ref(false);
const templatePrintData = ref<Record<string, string>>({});
const templateBizType = computed(() => (isIn.value ? 'STOCK_IN' : 'STOCK_OUT'));

function openPrint(row: StockDocumentView) {
  printId.value = row.id;
  printVisible.value = true;
}

function openTemplatePrint(row: StockDocumentView) {
  templatePrintData.value = {
    code: row.code,
    kind: title.value,
    warehouseName: row.warehouseName || '',
    bizDate: row.bizDate || '',
    status: statusLabels[row.status] || row.status,
    totalQuantity: quantity(row.totalQuantity),
    totalAmount: money(row.totalAmount),
    remark: row.remark || ''
  };
  templatePrintVisible.value = true;
}

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  CONFIRMED: '已确认'
};

const statusTypes: Record<string, 'default' | 'success'> = {
  DRAFT: 'default',
  CONFIRMED: 'success'
};

const statusOptions: SelectOption[] = [
  { label: '草稿', value: 'DRAFT' },
  { label: '已确认', value: 'CONFIRMED' }
];

const loading = ref(false);
const rows = ref<StockDocumentView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  warehouseId: null as string | null,
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

const warehouses = ref<Warehouse[]>([]);
const products = ref<Product[]>([]);
const customers = ref<CustomerView[]>([]);
const locations = ref<InventoryLocation[]>([]);
const locationOptions = computed<SelectOption[]>(() =>
  locations.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const customerOptions = computed<SelectOption[]>(() =>
  customers.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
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

function parseSerials(text: string) {
  return text
    .split(/[\s,，]+/)
    .map(value => value.trim())
    .filter(Boolean);
}

function dateString(value: number | null) {
  return value ? dayjs(value).format('YYYY-MM-DD') : null;
}

const columns: DataTableColumns<StockDocumentView> = [
  { title: '单据编号', key: 'code', width: 150 },
  { title: '仓库', key: 'warehouseName', minWidth: 150 },
  {
    title: '经办员工',
    key: 'employeeName',
    width: 140,
    render: (row: StockDocumentView) => (row.employeeName ? `${row.employeeName}（${row.employeeNo || '-'}）` : '-')
  },
  ...(!isIn.value
    ? [
        {
          title: '客户',
          key: 'customerName',
          minWidth: 150,
          render: (row: StockDocumentView) => row.customerName || '-'
        }
      ]
    : []),
  { title: '业务日期', key: 'bizDate', width: 120, render: row => row.bizDate || '-' },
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
  { title: '数量合计', key: 'totalQuantity', width: 120, render: row => quantity(row.totalQuantity) },
  { title: '金额合计', key: 'totalAmount', width: 130, render: row => money(row.totalAmount) },
  { title: '备注', key: 'remark', minWidth: 160, render: row => row.remark || '-' },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 310,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NButton,
              { size: 'small', type: 'info', ghost: true, onClick: () => openDetail(row) },
              { default: () => '详情' }
            ),
            h(
              NButton,
              { size: 'small', type: 'default', ghost: true, onClick: () => openPrint(row) },
              { default: () => '打印' }
            ),
            h(
              NButton,
              { size: 'small', type: 'default', ghost: true, onClick: () => openTemplatePrint(row) },
              { default: () => '模板打印' }
            ),
            row.status === 'DRAFT'
              ? h(
                  NButton,
                  { size: 'small', type: 'primary', ghost: true, onClick: () => openEdit(row) },
                  { default: () => '编辑' }
                )
              : null,
            row.status === 'DRAFT'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => runConfirm(row) },
                  {
                    trigger: () =>
                      h(NButton, { size: 'small', type: 'success', ghost: true }, { default: () => '确认' }),
                    default: () => `确认${title.value}后将更新库存，是否继续？`
                  }
                )
              : null,
            row.status === 'DRAFT'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => remove(row) },
                  {
                    trigger: () => h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
                    default: () => `确认删除该${title.value}？`
                  }
                )
              : null
          ]
        }
      )
  }
];

const detailItemColumns: DataTableColumns<StockItemView> = [
  { title: '产品名称', key: 'productName', minWidth: 180 },
  { title: '批号', key: 'batchNo', width: 120, render: row => row.batchNo || '-' },
  {
    title: '序列号',
    key: 'serialNos',
    minWidth: 160,
    render: row => (row.serialNos?.length ? row.serialNos.join(', ') : '-')
  },
  { title: '到期日期', key: 'expiryDate', width: 120, render: row => row.expiryDate || '-' },
  { title: '单位', key: 'unit', width: 80 },
  { title: '数量', key: 'quantity', width: 110, render: row => quantity(row.quantity) },
  { title: '单价', key: 'unitPrice', width: 110, render: row => money(row.unitPrice) },
  { title: '金额', key: 'amount', width: 120, render: row => money(row.amount) },
  { title: '备注', key: 'remark', minWidth: 140, render: row => row.remark || '-' }
];

interface ItemForm {
  productId: string | null;
  quantity: number | null;
  unitPrice: number | null;
  batchNo: string;
  serialNosText: string;
  productionDate: number | null;
  expiryDate: number | null;
  batchOptions: { label: string; value: string }[];
  batchHint: string;
  remark: string;
}

interface DocForm {
  id: string;
  companyId: string | null;
  warehouseId: string | null;
  locationId: string | null;
  customerId: string | null;
  bizDate: number | null;
  remark: string;
  items: ItemForm[];
}

function emptyItem(): ItemForm {
  return {
    productId: null,
    quantity: 1,
    unitPrice: null,
    batchNo: '',
    serialNosText: '',
    productionDate: null,
    expiryDate: null,
    batchOptions: [],
    batchHint: '',
    remark: ''
  };
}

function emptyForm(): DocForm {
  return {
    id: '',
    companyId: null,
    warehouseId: null,
    locationId: null,
    customerId: null,
    bizDate: Date.now(),
    remark: '',
    items: [emptyItem()]
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<DocForm>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const previewQuantity = computed(() => form.items.reduce((sum, item) => sum + Number(item.quantity || 0), 0));
const previewAmount = computed(() =>
  form.items.reduce((sum, item) => sum + Number(item.quantity || 0) * Number(item.unitPrice || 0), 0)
);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<StockDocumentView | null>(null);

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    warehouseId?: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.warehouseId) params.warehouseId = query.warehouseId;
  if (query.status) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await api.value.page(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadOptions() {
  const [warehouseRes, productRes, customerRes] = await Promise.all([
    fetchWarehousePage({ current: 1, size: 200 }),
    fetchProductPage({ current: 1, size: 200, status: 1 }),
    isIn.value ? Promise.resolve({ data: null, error: null }) : fetchCustomerPage({ current: 1, size: 200 })
  ]);
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data.records;
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
  if (!customerRes.error && customerRes.data) customers.value = customerRes.data.records;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.warehouseId = null;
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
  item.unitPrice = isIn.value ? product.purchasePrice : product.salePrice;
  await loadBatches(item);
}

async function loadBatches(item: ItemForm) {
  item.batchOptions = [];
  item.batchHint = '';
  if (isIn.value || !form.warehouseId || !item.productId) return;
  const { data, error } = await fetchBatchPage({
    current: 1,
    size: 200,
    productId: item.productId,
    warehouseId: form.warehouseId
  });
  if (error || !data) return;
  const available = data.records.filter(batch => Number(batch.quantity) > 0);
  item.batchOptions = available.map(batch => ({
    label: `${batch.batchNo}（到期 ${batch.expiryDate || '无'}，可用 ${quantity(batch.quantity)}）`,
    value: batch.batchNo
  }));
  item.batchHint = available.length ? `建议按到期日优先：${available[0].batchNo}` : '该产品在仓库无批次库存';
  if (!item.batchNo && item.batchOptions.length) item.batchNo = item.batchOptions[0].value;
}

async function reloadBatches() {
  if (isIn.value) return;
  await Promise.all(form.items.map(item => loadBatches(item)));
}

async function exportData() {
  try {
    const url = isIn.value
      ? stockInExportUrl({ keyword: query.keyword, warehouseId: query.warehouseId, status: query.status })
      : stockOutExportUrl({ keyword: query.keyword, warehouseId: query.warehouseId, status: query.status });
    await downloadFile(url, isIn.value ? '入库单明细.xlsx' : '出库单明细.xlsx');
  } catch {
    message.error('导出失败');
  }
}

async function loadLocations(warehouseId: string | null) {
  if (!warehouseId) {
    locations.value = [];
    return;
  }
  const { data } = await fetchLocationPage({ current: 1, size: 200, warehouseId });
  locations.value = data?.records || [];
}

function openCreate() {
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  if (warehouses.value.length === 1) form.warehouseId = warehouses.value[0].id;
  editing.value = false;
  showModal.value = true;
}

async function openEdit(row: StockDocumentView) {
  const { data, error } = await api.value.detail(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    warehouseId: data.warehouseId,
    locationId: data.locationId,
    customerId: data.customerId,
    bizDate: data.bizDate ? dayjs(data.bizDate).valueOf() : null,
    remark: data.remark || '',
    items: data.items.map(item => ({
      productId: item.productId,
      quantity: item.quantity,
      unitPrice: item.unitPrice,
      batchNo: item.batchNo || '',
      serialNosText: (item.serialNos || []).join(', '),
      productionDate: item.productionDate ? dayjs(item.productionDate).valueOf() : null,
      expiryDate: item.expiryDate ? dayjs(item.expiryDate).valueOf() : null,
      batchOptions: [],
      batchHint: '',
      remark: item.remark || ''
    }))
  });
  if (!form.items.length) form.items.push(emptyItem());
  if (!isIn.value) await Promise.all(form.items.map(item => loadBatches(item)));
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.warehouseId) {
    message.error('请选择仓库');
    return;
  }
  const items = form.items.filter(item => item.productId && Number(item.quantity) > 0);
  if (!items.length) {
    message.error('请至少填写一行有效明细');
    return;
  }
  const payload: StockDocumentPayload = {
    companyId: form.companyId,
    warehouseId: form.warehouseId,
    locationId: form.locationId,
    customerId: isIn.value ? null : form.customerId,
    bizDate: dateString(form.bizDate),
    remark: form.remark || null,
    items: items.map(item => ({
      productId: item.productId as string,
      quantity: Number(item.quantity),
      unitPrice: item.unitPrice,
      batchNo: item.batchNo || null,
      serialNos: parseSerials(item.serialNosText),
      productionDate: isIn.value ? dateString(item.productionDate) : null,
      expiryDate: isIn.value ? dateString(item.expiryDate) : null,
      remark: item.remark || null
    }))
  };
  saving.value = true;
  const res = editing.value ? await api.value.update(form.id, payload) : await api.value.create(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runConfirm(row: StockDocumentView) {
  const res = await api.value.confirm(row.id);
  if (res.error) return;
  message.success(`${title.value}已确认，库存已更新`);
  if (detail.value?.id === row.id) detailVisible.value = false;
  await load();
}

async function remove(row: StockDocumentView) {
  const res = await api.value.remove(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: StockDocumentView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await api.value.detail(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
}

onMounted(async () => {
  await Promise.all([load(), loadOptions(), loadCompanies()]);
});
</script>

<template>
  <div class="p-16px">
    <NAlert type="info" :bordered="false" class="mb-12px">
      {{ isIn ? '此处用于非采购订单的其他入库（期初库存、赠品、盘盈等），不会更新采购订单收货进度或生成采购暂估应付；采购收货请到「采购管理 → 采购订单 → 收货」。' : '此处用于非销售合同的其他出库（内部领用、样品赠送、损耗等），不会更新合同已发货数量；销售发货请到「销售管理 → 销售出库」，以免重复发货或漏算合同进度。' }}
    </NAlert>
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          :placeholder="`${title}编号 / 备注`"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.warehouseId"
          class="w-200px"
          :options="warehouseOptions"
          placeholder="仓库"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <NButton @click="exportData">导出</NButton>
        <div class="flex-1"></div>
        <ExcelImport v-if="isIn" type="opening-stocks" title="期初库存" @success="load" />
        <NButton type="primary" @click="openCreate">新增{{ title }}</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1420"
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
      :title="editing ? `编辑${title}` : `新增${title}`"
      style="width: 960px"
    >
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="3" :x-gap="16">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="仓库" required>
              <NSelect
                v-model:value="form.warehouseId"
                :options="warehouseOptions"
                placeholder="选择仓库"
                @update:value="
                  value => {
                    reloadBatches();
                    loadLocations(value);
                  }
                "
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="库位">
              <NSelect v-model:value="form.locationId" :options="locationOptions" clearable placeholder="可选库位" />
            </NFormItem>
          </NGi>
          <NGi v-if="!isIn">
            <NFormItem label="客户">
              <NSelect
                v-model:value="form.customerId"
                :options="customerOptions"
                placeholder="可选，用于信用校验"
                clearable
                filterable
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="业务日期">
              <NDatePicker v-model:value="form.bizDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="备注">
              <NInput v-model:value="form.remark" placeholder="备注" />
            </NFormItem>
          </NGi>
        </NGrid>

        <div class="mb-10px flex items-center justify-between">
          <span class="text-15px font-500">{{ title }}明细</span>
          <NButton size="small" type="primary" ghost @click="addItem">添加明细</NButton>
        </div>

        <div class="mb-4px flex items-center gap-8px text-12px text-#888">
          <div class="min-w-240px flex-1">产品</div>
          <div class="w-140px text-center">数量</div>
          <div class="w-150px text-center">{{ priceLabel }}</div>
          <div class="w-180px">明细备注</div>
          <div class="w-40px"></div>
        </div>
        <div v-for="(item, index) in form.items" :key="index" class="mb-10px rounded-6px border border-#eee p-10px">
          <div class="flex items-center gap-8px">
            <div class="min-w-240px flex-1">
              <NSelect
                v-model:value="item.productId"
                class="w-full"
                :options="productOptions"
                placeholder="选择产品"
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
            />
            <NInputNumber
              v-model:value="item.unitPrice"
              class="w-150px flex-none"
              :min="0"
              :precision="4"
              :placeholder="`${priceLabel}（默认）`"
            />
            <div class="w-180px flex-none">
              <NInput v-model:value="item.remark" class="w-full" placeholder="明细备注" />
            </div>
            <NButton text type="error" :disabled="form.items.length === 1" @click="removeItem(index)">删除</NButton>
          </div>
          <div class="mt-8px flex items-center gap-8px">
            <NInput
              v-model:value="item.serialNosText"
              class="flex-1"
              placeholder="序列号（可选，多个用逗号或空格分隔，数量需一致）"
            />
          </div>
          <div v-if="isIn" class="mt-8px flex items-center gap-8px">
            <NInput v-model:value="item.batchNo" class="w-200px" placeholder="批号（可选）" />
            <NDatePicker v-model:value="item.productionDate" type="date" class="w-150px" placeholder="生产日期" />
            <NDatePicker v-model:value="item.expiryDate" type="date" class="w-150px" placeholder="到期日期" />
            <span class="text-12px text-#888">填写批号后按批次核算库存</span>
          </div>
          <div v-else class="mt-8px flex items-center gap-8px">
            <div class="w-400px">
              <NSelect
                v-model:value="item.batchNo"
                :options="item.batchOptions"
                placeholder="批次（按到期日优先）"
                clearable
              />
            </div>
            <span class="text-12px text-#888">{{ item.batchHint }}</span>
          </div>
        </div>

        <div class="mt-12px flex justify-end gap-24px text-14px">
          <span>数量合计：{{ quantity(previewQuantity) }}</span>
          <span>金额合计：{{ money(previewAmount) }}</span>
        </div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="720">
      <NDrawerContent :title="detail?.code || `${title}详情`" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="仓库">{{ detail.warehouseName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem v-if="!isIn" label="客户">{{ detail.customerName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="业务日期">{{ detail.bizDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="创建时间">{{ time(detail.createdAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="数量合计">{{ quantity(detail.totalQuantity) }}</NDescriptionsItem>
              <NDescriptionsItem label="金额合计">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>

            <div class="mb-12px mt-20px text-16px font-500">{{ title }}明细</div>
            <NDataTable
              :columns="detailItemColumns"
              :data="detail.items"
              :row-key="row => row.id"
              :pagination="false"
            />

            <div v-if="detail.status === 'DRAFT'" class="mt-20px flex justify-end">
              <NButton type="success" @click="runConfirm(detail)">确认{{ title }}</NButton>
            </div>
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>

    <DocumentPrint v-model:show="printVisible" :type="printType" :id="printId" />
    <PrintTemplateModal
      v-model:show="templatePrintVisible"
      :biz-type="templateBizType"
      :title="`模板打印${title}`"
      :data="templatePrintData"
    />
  </div>
</template>
