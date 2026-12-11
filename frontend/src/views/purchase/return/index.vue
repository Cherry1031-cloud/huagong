<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  confirmReturn,
  createReturn,
  deleteReturn,
  fetchOrderPage,
  fetchProductPage,
  fetchReturn,
  fetchReturnPage,
  fetchSupplierPage,
  fetchWarehousePage,
  updateReturn
} from '@/service/api';
import type { OrderView, Product, ReturnItemView, ReturnPayload, ReturnView, Supplier, Warehouse } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';

defineOptions({
  name: 'PurchaseReturn'
});

const message = useMessage();
const { has } = usePermission();

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  CONFIRMED: '已确认'
};

const statusTypes: Record<string, 'default' | 'success'> = {
  DRAFT: 'default',
  CONFIRMED: 'success'
};

const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<ReturnView[]>([]);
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
const orders = ref<OrderView[]>([]);
const supplierOptions = computed<SelectOption[]>(() =>
  suppliers.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const productOptions = computed<SelectOption[]>(() =>
  products.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const orderOptions = computed<SelectOption[]>(() =>
  orders.value
    .filter(item => !form.supplierId || item.supplierId === form.supplierId)
    .map(item => ({ label: `${item.code}（${item.supplierName || ''}）`, value: item.id }))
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

const columns: DataTableColumns<ReturnView> = [
  { title: '退货单号', key: 'code', width: 150 },
  { title: '供应商', key: 'supplierName', minWidth: 180, render: row => row.supplierName || '-' },
  {
    title: '经办员工',
    key: 'employeeName',
    width: 140,
    render: row => (row.employeeName ? `${row.employeeName}（${row.employeeNo || '-'}）` : '-')
  },
  { title: '采购订单', key: 'purchaseOrderCode', width: 150, render: row => row.purchaseOrderCode || '-' },
  { title: '仓库', key: 'warehouseName', width: 140, render: row => row.warehouseName || '-' },
  { title: '退货日期', key: 'returnDate', width: 120, render: row => row.returnDate || '-' },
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
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 260,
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
                      disabled: !has('pur:return:update')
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
                          { size: 'small', type: 'success', ghost: true, disabled: !has('pur:return:update') },
                          { default: () => '确认' }
                        ),
                      default: () => '确认退货后将扣减库存并冲减应付，是否继续？'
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
                          { size: 'small', type: 'error', ghost: true, disabled: !has('pur:return:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该退货单？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

const detailItemColumns: DataTableColumns<ReturnItemView> = [
  { title: '产品名称', key: 'productName', minWidth: 180 },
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
  remark: string;
}

interface ReturnForm {
  id: string;
  supplierId: string | null;
  purchaseOrderId: string | null;
  warehouseId: string | null;
  returnDate: number | null;
  remark: string;
  items: ItemForm[];
}

function emptyItem(): ItemForm {
  return { productId: null, quantity: 1, unitPrice: null, remark: '' };
}

function emptyForm(): ReturnForm {
  return {
    id: '',
    supplierId: null,
    purchaseOrderId: null,
    warehouseId: null,
    returnDate: Date.now(),
    remark: '',
    items: [emptyItem()]
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<ReturnForm>(emptyForm());

const previewQuantity = computed(() => form.items.reduce((sum, item) => sum + Number(item.quantity || 0), 0));
const previewAmount = computed(() =>
  form.items.reduce((sum, item) => sum + Number(item.quantity || 0) * Number(item.unitPrice || 0), 0)
);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<ReturnView | null>(null);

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
  const { data, error } = await fetchReturnPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadOptions() {
  const [supplierRes, productRes, warehouseRes, orderRes] = await Promise.all([
    fetchSupplierPage({ current: 1, size: 200, status: 1 }),
    fetchProductPage({ current: 1, size: 200, status: 1 }),
    fetchWarehousePage({ current: 1, size: 200 }),
    fetchOrderPage({ current: 1, size: 200 })
  ]);
  if (!supplierRes.error && supplierRes.data) suppliers.value = supplierRes.data.records;
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data.records;
  if (!orderRes.error && orderRes.data) orders.value = orderRes.data.records;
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
  editing.value = false;
  showModal.value = true;
}

async function openEdit(row: ReturnView) {
  const { data, error } = await fetchReturn(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    supplierId: data.supplierId,
    purchaseOrderId: data.purchaseOrderId,
    warehouseId: data.warehouseId,
    returnDate: data.returnDate ? dayjs(data.returnDate).valueOf() : null,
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
  showModal.value = true;
}

async function submit() {
  if (!form.supplierId || !form.warehouseId) {
    message.error('请选择供应商与退货仓库');
    return;
  }
  const items = form.items.filter(item => item.productId && Number(item.quantity) > 0);
  if (!items.length) {
    message.error('请至少填写一行有效明细');
    return;
  }
  const payload: ReturnPayload = {
    supplierId: form.supplierId,
    purchaseOrderId: form.purchaseOrderId,
    warehouseId: form.warehouseId,
    returnDate: dateString(form.returnDate),
    remark: form.remark || null,
    items: items.map(item => ({
      productId: item.productId as string,
      quantity: Number(item.quantity),
      unitPrice: item.unitPrice,
      remark: item.remark || null
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateReturn(form.id, payload) : await createReturn(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runConfirm(row: ReturnView) {
  const res = await confirmReturn(row.id);
  if (res.error) return;
  message.success('退货已确认，库存与应付已更新');
  await load();
}

async function remove(row: ReturnView) {
  const res = await deleteReturn(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: ReturnView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchReturn(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
}

onActivated(() => {
  void loadOptions();
});

onMounted(async () => {
  await Promise.all([load(), loadOptions()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="退货单号 / 备注"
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
        <div class="flex-1"></div>
        <NButton v-if="has('pur:return:create')" type="primary" @click="openCreate">新增退货单</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1700"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑退货单' : '新增退货单'" style="width: 960px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="3" :x-gap="16">
          <NGi>
            <NFormItem label="供应商" required>
              <NSelect v-model:value="form.supplierId" :options="supplierOptions" placeholder="选择供应商" filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="采购订单">
              <NSelect
                v-model:value="form.purchaseOrderId"
                :options="orderOptions"
                placeholder="可选，关联后冲减应付"
                clearable
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="退货仓库" required>
              <NSelect v-model:value="form.warehouseId" :options="warehouseOptions" placeholder="选择仓库" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="退货日期">
              <NDatePicker v-model:value="form.returnDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
          </NGi>
        </NGrid>

        <div class="mb-10px flex items-center justify-between">
          <span class="text-15px font-500">退货明细</span>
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

    <NDrawer v-model:show="detailVisible" :width="760">
      <NDrawerContent :title="detail?.code || '退货单详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="供应商">{{ detail.supplierName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="采购订单">{{ detail.purchaseOrderCode || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="仓库">{{ detail.warehouseName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="退货日期">{{ detail.returnDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="金额合计">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>
            <div class="mb-12px mt-20px text-16px font-500">退货明细</div>
            <NDataTable
              :columns="detailItemColumns"
              :data="detail.items"
              :row-key="row => row.id"
              :pagination="false"
            />
            <div class="mt-20px">
              <AttachmentPanel biz-type="PURCHASE_RETURN" :biz-id="detail.id" />
            </div>
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
