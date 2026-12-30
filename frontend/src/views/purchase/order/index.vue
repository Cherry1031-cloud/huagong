<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  cancelOrder,
  confirmOrder,
  createOrder,
  deleteOrder,
  fetchOrder,
  fetchOrderPage,
  fetchProductPage,
  fetchSupplierPage,
  fetchWarehouseOptions,
  orderExportUrl,
  receiveOrder,
  updateOrder
,
  withdrawPurchaseOrder} from '@/service/api';
import type { OrderItemView, OrderPayload, OrderView, Product, Supplier, Warehouse } from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import { customFieldOptions, useCustomFields } from '@/composables/use-custom-fields';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';
import DocumentPrint from '@/components/custom/document-print.vue';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({
  name: 'PurchaseOrder'
});

const message = useMessage();
const { has } = usePermission();

const printVisible = ref(false);
const printId = ref('');

const templatePrintVisible = ref(false);
const templatePrintData = ref<Record<string, string>>({});
const customFields = useCustomFields('PURCHASE_ORDER');
const customDefinitions = customFields.definitions;
const customValues = customFields.values;
const customDetailValues = customFields.detailValues;

function openPrint(row: OrderView) {
  printId.value = row.id;
  printVisible.value = true;
}

async function openTemplatePrint(row: OrderView) {
  const { data, error } = await fetchOrder(row.id);
  if (error || !data) return;
  templatePrintData.value = {
    code: data.code,
    supplierName: data.supplierName || '',
    orderDate: data.orderDate || '',
    expectedDate: data.expectedDate || '',
    status: statusLabels[data.status] || data.status,
    totalQuantity: String(data.totalQuantity ?? ''),
    totalAmount: String(data.totalAmount ?? ''),
    remark: data.remark || '',
    createdAt: data.createdAt || ''
  };
  templatePrintVisible.value = true;
}

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  CONFIRMED: '已确认',
  PARTIALLY_RECEIVED: '部分入库',
  PENDING_APPROVAL: '待审批',
  RECEIVED: '已入库',
  CANCELLED: '已取消'
};

const statusTypes: Record<string, 'default' | 'warning' | 'success' | 'error'> = {
  DRAFT: 'default',
  CONFIRMED: 'warning',
  PARTIALLY_RECEIVED: 'warning',
  PENDING_APPROVAL: 'warning',
  RECEIVED: 'success',
  CANCELLED: 'error'
};

const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<OrderView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  supplierId: null as string | null,
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

const suppliers = ref<Supplier[]>([]);
const products = ref<Product[]>([]);
const warehouses = ref<Warehouse[]>([]);
const supplierOptions = computed<SelectOption[]>(() =>
  suppliers.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const productOptions = computed<SelectOption[]>(() =>
  products.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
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

const columns: DataTableColumns<OrderView> = [
  { title: '订单编号', key: 'code', width: 150 },
  { title: '供应商', key: 'supplierName', minWidth: 180 },
  {
    title: '经办员工',
    key: 'employeeName',
    width: 140,
    render: row => (row.employeeName ? `${row.employeeName}（${row.employeeNo || '-'}）` : '-')
  },
  { title: '下单日期', key: 'orderDate', width: 120, render: row => row.orderDate || '-' },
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
  { title: '数量合计', key: 'totalQuantity', width: 110, render: row => quantity(row.totalQuantity) },
  { title: '金额合计', key: 'totalAmount', width: 130, render: row => money(row.totalAmount) },
  { title: '入库单号', key: 'stockInCode', width: 140, render: row => row.stockInCode || '-' },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 450,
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
            row.status === 'DRAFT' && has('pur:order:update')
              ? h(
                  NButton,
                  {
                    size: 'small',
                    type: 'primary',
                    ghost: true,
                    onClick: () => openEdit(row),
                    disabled: !has('pur:order:update')
                  },
                  { default: () => '编辑' }
                )
              : null,
            row.status === 'DRAFT'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => runConfirm(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'warning', ghost: true, disabled: !has('pur:order:confirm') },
                        { default: () => '确认' }
                      ),
                    default: () => '确认采购订单？'
                  }
                )
              : null,
            row.status === 'CONFIRMED'
              ? h(
                  NButton,
                  {
                    size: 'small',
                    type: 'success',
                    ghost: true,
                    onClick: () => openReceive(row),
                    disabled: !has('pur:order:receive')
                  },
                  { default: () => '入库' }
                )
              : null,
            row.status === 'PENDING_APPROVAL'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => runWithdraw(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'warning', ghost: true, disabled: !has('pur:order:confirm') },
                        { default: () => '撤回审批' }
                      ),
                    default: () => '撤回后退回草稿状态，确认撤回审批？'
                  }
                )
              : null,
            row.status === 'DRAFT' || row.status === 'CONFIRMED'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => runCancel(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'default', ghost: true, disabled: !has('pur:order:cancel') },
                        { default: () => '取消' }
                      ),
                    default: () => '确认取消该采购订单？'
                  }
                )
              : null,
            row.status === 'DRAFT' && has('pur:order:delete')
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => remove(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'error', ghost: true, disabled: !has('pur:order:delete') },
                        { default: () => '删除' }
                      ),
                    default: () => '确认删除该采购订单？'
                  }
                )
              : null
          ]
        }
      )
  }
];

const detailItemColumns: DataTableColumns<OrderItemView> = [
  { title: '产品名称', key: 'productName', minWidth: 180 },
  { title: '单位', key: 'unit', width: 80 },
  { title: '数量', key: 'quantity', width: 110, render: row => quantity(row.quantity) },
  { title: '已入库', key: 'receivedQuantity', width: 110, render: row => quantity(row.receivedQuantity) },
  { title: '单价', key: 'unitPrice', width: 110, render: row => money(row.unitPrice) },
  { title: '金额', key: 'amount', width: 120, render: row => money(row.amount) },
  { title: '备注', key: 'remark', minWidth: 140, render: row => row.remark || '-' }
];

interface ItemForm {
  productId: string | null;
  quantity: number | null;
  unitPrice: number | null;
  remark: string;
}

interface OrderForm {
  id: string;
  companyId: string | null;
  supplierId: string | null;
  orderDate: number | null;
  expectedDate: number | null;
  remark: string;
  items: ItemForm[];
}

function emptyItem(): ItemForm {
  return { productId: null, quantity: 1, unitPrice: null, remark: '' };
}

function emptyForm(): OrderForm {
  return {
    id: '',
    companyId: null,
    supplierId: null,
    orderDate: Date.now(),
    expectedDate: null,
    remark: '',
    items: [emptyItem()]
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<OrderForm>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const previewQuantity = computed(() => form.items.reduce((sum, item) => sum + Number(item.quantity || 0), 0));
const previewAmount = computed(() =>
  form.items.reduce((sum, item) => sum + Number(item.quantity || 0) * Number(item.unitPrice || 0), 0)
);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<OrderView | null>(null);

const receiveVisible = ref(false);
const receiveSaving = ref(false);
const receiveOrderId = ref('');
const receiveItems = ref<
  { orderItemId: string; productName: string; unit: string | null; remaining: number; quantity: number }[]
>([]);
const receiveWarehouseId = ref<string | null>(null);

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    supplierId?: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.supplierId) params.supplierId = query.supplierId;
  if (query.status) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await fetchOrderPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadOptions() {
  const [supplierRes, productRes, warehouseRes] = await Promise.all([
    fetchSupplierPage({ current: 1, size: 200, status: 1 }),
    fetchProductPage({ current: 1, size: 200, status: 1 }),
    fetchWarehouseOptions()
  ]);
  if (!supplierRes.error && supplierRes.data) suppliers.value = supplierRes.data.records;
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.supplierId = null;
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

function onProductChange(item: ItemForm) {
  const product = item.productId ? productMap.value.get(item.productId) : null;
  if (product) item.unitPrice = product.purchasePrice;
}

function openCreate() {
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  customFields.clearValues();
  editing.value = false;
  showModal.value = true;
  void customFields.loadDefinitions();
}

async function openEdit(row: OrderView) {
  const { data, error } = await fetchOrder(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    supplierId: data.supplierId,
    orderDate: data.orderDate ? dayjs(data.orderDate).valueOf() : null,
    expectedDate: data.expectedDate ? dayjs(data.expectedDate).valueOf() : null,
    remark: data.remark || '',
    items: data.items.map(item => ({
      productId: item.productId,
      quantity: item.quantity,
      unitPrice: item.unitPrice,
      remark: item.remark || ''
    }))
  });
  if (!form.items.length) form.items.push(emptyItem());
  editing.value = true;
  await Promise.all([customFields.loadDefinitions(), customFields.fill(customValues, data.id)]);
  showModal.value = true;
}

async function submit() {
  if (!form.supplierId) {
    message.error('请选择供应商');
    return;
  }
  const items = form.items.filter(item => item.productId && Number(item.quantity) > 0);
  if (!items.length) {
    message.error('请至少填写一行有效明细');
    return;
  }
  const payload: OrderPayload = {
    companyId: form.companyId,
    supplierId: form.supplierId,
    orderDate: dateString(form.orderDate),
    expectedDate: dateString(form.expectedDate),
    remark: form.remark || null,
    items: items.map(item => ({
      productId: item.productId as string,
      quantity: Number(item.quantity),
      unitPrice: item.unitPrice,
      remark: item.remark || null
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateOrder(form.id, payload) : await createOrder(payload);
  if (res.error) {
    saving.value = false;
    return;
  }
  const orderId = editing.value ? form.id : String(res.data ?? '');
  if (orderId) {
    const fieldRes = await customFields.save(orderId);
    if (fieldRes?.error) {
      saving.value = false;
      message.error('采购订单已保存，但自定义字段保存失败，请修正后重新保存');
      return;
    }
  }
  saving.value = false;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runConfirm(row: OrderView) {
  const res = await confirmOrder(row.id);
  if (res.error) return;
  message.success('采购订单已确认');
  await load();
}

async function openReceive(row: OrderView) {
  const { data, error } = await fetchOrder(row.id);
  if (error || !data) return;
  receiveItems.value = data.items
    .map(item => {
      const remaining = Number(item.quantity || 0) - Number(item.receivedQuantity || 0);
      return {
        orderItemId: item.id,
        productName: item.productName,
        unit: item.unit,
        remaining,
        quantity: remaining
      };
    })
    .filter(item => item.remaining > 0);
  if (!receiveItems.value.length) {
    message.warning('该订单已全部入库');
    return;
  }
  receiveOrderId.value = row.id;
  receiveWarehouseId.value = warehouses.value.length === 1 ? warehouses.value[0].id : null;
  receiveVisible.value = true;
}

async function submitReceive() {
  if (!receiveWarehouseId.value) {
    message.error('请选择入库仓库');
    return;
  }
  if (
    receiveItems.value.some(item => {
      const value = Number(item.quantity || 0);
      return value < 0 || value > item.remaining;
    })
  ) {
    message.error('入库数量不能超过未入库数量');
    return;
  }
  const items = receiveItems.value
    .filter(item => Number(item.quantity || 0) > 0)
    .map(item => ({ orderItemId: item.orderItemId, quantity: Number(item.quantity) }));
  if (!items.length) {
    message.error('请至少填写一行入库数量');
    return;
  }
  receiveSaving.value = true;
  const res = await receiveOrder(receiveOrderId.value, receiveWarehouseId.value, items);
  receiveSaving.value = false;
  if (res.error) return;
  message.success(`已生成入库单 ${res.data}`);
  receiveVisible.value = false;
  detailVisible.value = false;
  await load();
}

async function runWithdraw(row: OrderView) {
  const res = await withdrawPurchaseOrder(row.id);
  if (res.error) return;
  message.success('已撤回审批并退回草稿');
  await load();
}

async function runCancel(row: OrderView) {
  const res = await cancelOrder(row.id);
  if (res.error) return;
  message.success('采购订单已取消');
  await load();
}

async function exportData() {
  try {
    await downloadFile(
      orderExportUrl({ keyword: query.keyword, supplierId: query.supplierId, status: query.status }),
      '采购订单.xlsx'
    );
  } catch {
    message.error('导出失败');
  }
}

async function remove(row: OrderView) {
  const res = await deleteOrder(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: OrderView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const [orderRes] = await Promise.all([
    fetchOrder(row.id),
    customFields.loadDefinitions(),
    customFields.fill(customDetailValues, row.id)
  ]);
  detailLoading.value = false;
  if (orderRes.error || !orderRes.data) return;
  detail.value = orderRes.data;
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
          placeholder="订单编号 / 备注"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.supplierId"
          class="w-220px"
          :options="supplierOptions"
          placeholder="供应商"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <NButton @click="exportData">导出</NButton>
        <div class="flex-1"></div>
        <NButton v-if="has('pur:order:create')" type="primary" @click="openCreate">新增采购订单</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1740"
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
      :title="editing ? '编辑采购订单' : '新增采购订单'"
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
            <NFormItem label="供应商" required>
              <NSelect v-model:value="form.supplierId" :options="supplierOptions" placeholder="选择供应商" filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="下单日期">
              <NDatePicker v-model:value="form.orderDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="预计到货">
              <NDatePicker v-model:value="form.expectedDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="备注"><NInput v-model:value="form.remark" placeholder="备注" /></NFormItem>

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

        <div class="mb-10px flex items-center justify-between">
          <span class="text-15px font-500">采购明细</span>
          <NButton size="small" type="primary" ghost @click="addItem">添加明细</NButton>
        </div>

        <div class="mb-4px flex items-center gap-8px text-12px text-#888">
          <div class="min-w-240px flex-1">产品</div>
          <div class="w-140px text-center">数量</div>
          <div class="w-150px text-center">采购价</div>
          <div class="w-180px">明细备注</div>
          <div class="w-40px"></div>
        </div>
        <div v-for="(item, index) in form.items" :key="index" class="mb-8px flex items-center gap-8px">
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
            placeholder="采购价（默认）"
          />
          <div class="w-180px flex-none">
            <NInput v-model:value="item.remark" class="w-full" placeholder="明细备注" />
          </div>
          <NButton text type="error" :disabled="form.items.length === 1" @click="removeItem(index)">删除</NButton>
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

    <NModal v-model:show="receiveVisible" preset="card" title="采购入库" style="width: 640px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="入库仓库" required>
          <NSelect v-model:value="receiveWarehouseId" :options="warehouseOptions" placeholder="选择仓库" />
        </NFormItem>
      </NForm>
      <div class="mb-8px text-14px font-500">入库明细（可分批入库）</div>
      <div v-for="item in receiveItems" :key="item.orderItemId" class="mb-8px flex items-center gap-8px">
        <span class="flex-1 text-14px">{{ item.productName }}</span>
        <span class="text-12px text-#888">未入库 {{ quantity(item.remaining) }}</span>
        <NInputNumber
          v-model:value="item.quantity"
          class="w-140px flex-none"
          :min="0"
          :max="item.remaining"
          :precision="4"
        />
      </div>
      <div class="text-13px text-#888">入库后将自动生成并确认一张入库单，库存随之增加。</div>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="receiveVisible = false">取消</NButton>
          <NButton type="primary" :loading="receiveSaving" @click="submitReceive">确认入库</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="760">
      <NDrawerContent :title="detail?.code || '采购订单详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="供应商">{{ detail.supplierName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="下单日期">{{ detail.orderDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="预计到货">{{ detail.expectedDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="数量合计">{{ quantity(detail.totalQuantity) }}</NDescriptionsItem>
              <NDescriptionsItem label="金额合计">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="入库单号">{{ detail.stockInCode || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="创建时间">{{ time(detail.createdAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>
            <NDescriptions v-if="customDefinitions.length" class="mt-12px" :column="2" label-placement="left" bordered>
              <NDescriptionsItem v-for="definition in customDefinitions" :key="definition.id" :label="definition.label">
                {{ customDetailValues[definition.fieldKey] || '-' }}
              </NDescriptionsItem>
            </NDescriptions>

            <div class="mb-12px mt-20px text-16px font-500">采购明细</div>
            <NDataTable
              :columns="detailItemColumns"
              :data="detail.items"
              :row-key="row => row.id"
              :pagination="false"
            />

            <div class="mt-20px flex justify-end gap-12px">
              <NButton v-if="detail.status === 'DRAFT' && has('pur:order:confirm')" type="primary" @click="runConfirm(detail)">确认订单</NButton>
              <NButton
                v-if="(detail.status === 'CONFIRMED' || detail.status === 'PARTIALLY_RECEIVED') && has('pur:order:receive')"
                type="success"
                @click="openReceive(detail)"
              >
                采购入库
              </NButton>
            </div>
          </template>
        </NSpin>
        <div v-if="detail" class="mt-20px">
          <AttachmentPanel biz-type="PURCHASE_ORDER" :biz-id="detail.id" />
        </div>
      </NDrawerContent>
    </NDrawer>

    <DocumentPrint v-model:show="printVisible" type="purchase" :id="printId" />
    <PrintTemplateModal
      v-model:show="templatePrintVisible"
      biz-type="PURCHASE_ORDER"
      title="模板打印采购订单"
      :data="templatePrintData"
    />
  </div>
</template>
