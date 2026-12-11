<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  confirmTransfer,
  createTransfer,
  deleteTransfer,
  fetchBatchPage,
  fetchProductPage,
  fetchTransfer,
  fetchTransferPage,
  fetchLocationPage,
  fetchWarehousePage,
  transferExportUrl,
  updateTransfer
} from '@/service/api';
import type {
  InventoryLocation,
  Product,
  TransferItemView,
  TransferPayload,
  TransferView,
  Warehouse
} from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import DocumentPrint from '@/components/custom/document-print.vue';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({
  name: 'StockTransferPage'
});

const message = useMessage();

const printVisible = ref(false);
const printId = ref('');
const templatePrintVisible = ref(false);
const templatePrintData = ref<Record<string, string>>({});

function openPrint(row: TransferView) {
  printId.value = row.id;
  printVisible.value = true;
}

function openTemplatePrint(row: TransferView) {
  templatePrintData.value = {
    code: row.code,
    fromWarehouseName: row.fromWarehouseName || '',
    toWarehouseName: row.toWarehouseName || '',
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
const rows = ref<TransferView[]>([]);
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
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const locations = ref<InventoryLocation[]>([]);
const fromLocationOptions = computed<SelectOption[]>(() =>
  locations.value
    .filter(item => item.warehouseId === form.fromWarehouseId)
    .map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const toLocationOptions = computed<SelectOption[]>(() =>
  locations.value
    .filter(item => item.warehouseId === form.toWarehouseId)
    .map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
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

const columns: DataTableColumns<TransferView> = [
  { title: '单据编号', key: 'code', width: 150 },
  {
    title: '调拨方向',
    key: 'direction',
    minWidth: 220,
    render: row => `${row.fromWarehouseName || '-'} → ${row.toWarehouseName || '-'}`
  },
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
                    default: () => '确认调拨后将同时扣减调出仓、增加调入仓库存，是否继续？'
                  }
                )
              : null,
            row.status === 'DRAFT'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => remove(row) },
                  {
                    trigger: () => h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
                    default: () => '确认删除该调拨单？'
                  }
                )
              : null
          ]
        }
      )
  }
];

const detailItemColumns: DataTableColumns<TransferItemView> = [
  { title: '产品名称', key: 'productName', minWidth: 180 },
  { title: '批号', key: 'batchNo', width: 120, render: row => row.batchNo || '-' },
  { title: '序列号', key: 'serialNos', minWidth: 160, render: row => row.serialNos || '-' },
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
  batchOptions: { label: string; value: string }[];
  batchHint: string;
  remark: string;
}

interface TransferForm {
  id: string;
  companyId: string | null;
  fromWarehouseId: string | null;
  toWarehouseId: string | null;
  fromLocationId: string | null;
  toLocationId: string | null;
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
    batchOptions: [],
    batchHint: '',
    remark: ''
  };
}

function emptyForm(): TransferForm {
  return {
    id: '',
    companyId: null,
    fromWarehouseId: null,
    toWarehouseId: null,
    fromLocationId: null,
    toLocationId: null,
    bizDate: Date.now(),
    remark: '',
    items: [emptyItem()]
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<TransferForm>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const previewQuantity = computed(() => form.items.reduce((sum, item) => sum + Number(item.quantity || 0), 0));
const previewAmount = computed(() =>
  form.items.reduce((sum, item) => sum + Number(item.quantity || 0) * Number(item.unitPrice || 0), 0)
);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<TransferView | null>(null);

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
  const { data, error } = await fetchTransferPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadOptions() {
  const [warehouseRes, productRes, locationRes] = await Promise.all([
    fetchWarehousePage({ current: 1, size: 200 }),
    fetchProductPage({ current: 1, size: 200, status: 1 }),
    fetchLocationPage({ current: 1, size: 200 })
  ]);
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data.records;
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
  if (!locationRes.error && locationRes.data) locations.value = locationRes.data.records;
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
  if (product) item.unitPrice = product.purchasePrice;
  await loadBatches(item);
}

async function loadBatches(item: ItemForm) {
  item.batchOptions = [];
  item.batchHint = '';
  if (!form.fromWarehouseId || !item.productId) return;
  const { data, error } = await fetchBatchPage({
    current: 1,
    size: 200,
    productId: item.productId,
    warehouseId: form.fromWarehouseId
  });
  if (error || !data) return;
  const available = data.records.filter(batch => Number(batch.quantity) > 0);
  item.batchOptions = available.map(batch => ({
    label: `${batch.batchNo}（到期 ${batch.expiryDate || '无'}，可用 ${quantity(batch.quantity)}）`,
    value: batch.batchNo
  }));
  item.batchHint = available.length ? `建议按到期日优先：${available[0].batchNo}` : '调出仓无批次库存';
  if (!item.batchNo && item.batchOptions.length) item.batchNo = item.batchOptions[0].value;
}

async function reloadBatches() {
  await Promise.all(form.items.map(item => loadBatches(item)));
}

async function exportData() {
  try {
    await downloadFile(
      transferExportUrl({ keyword: query.keyword, warehouseId: query.warehouseId, status: query.status }),
      '调拨单.xlsx'
    );
  } catch {
    message.error('导出失败');
  }
}

function openCreate() {
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  editing.value = false;
  showModal.value = true;
}

async function openEdit(row: TransferView) {
  const { data, error } = await fetchTransfer(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    fromWarehouseId: data.fromWarehouseId,
    toWarehouseId: data.toWarehouseId,
    bizDate: data.bizDate ? dayjs(data.bizDate).valueOf() : null,
    remark: data.remark || '',
    items: data.items.map(item => ({
      productId: item.productId,
      quantity: item.quantity,
      unitPrice: item.unitPrice,
      batchNo: item.batchNo || '',
      serialNosText: item.serialNos || '',
      batchOptions: [],
      batchHint: '',
      remark: item.remark || ''
    }))
  });
  if (!form.items.length) form.items.push(emptyItem());
  await Promise.all(form.items.map(item => loadBatches(item)));
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.fromWarehouseId || !form.toWarehouseId) {
    message.error('请选择调出与调入仓库');
    return;
  }
  if (form.fromWarehouseId === form.toWarehouseId) {
    message.error('调出仓库与调入仓库不能相同');
    return;
  }
  const items = form.items.filter(item => item.productId && Number(item.quantity) > 0);
  if (!items.length) {
    message.error('请至少填写一行有效明细');
    return;
  }
  const payload: TransferPayload = {
    companyId: form.companyId,
    fromLocationId: form.fromLocationId,
    toLocationId: form.toLocationId,
    fromWarehouseId: form.fromWarehouseId,
    toWarehouseId: form.toWarehouseId,
    bizDate: dateString(form.bizDate),
    remark: form.remark || null,
    items: items.map(item => ({
      productId: item.productId as string,
      quantity: Number(item.quantity),
      unitPrice: item.unitPrice,
      batchNo: item.batchNo || null,
      serialNos: item.serialNosText ? item.serialNosText.split(/[,，\s]+/).filter(Boolean) : null,
      remark: item.remark || null
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateTransfer(form.id, payload) : await createTransfer(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runConfirm(row: TransferView) {
  const res = await confirmTransfer(row.id);
  if (res.error) return;
  message.success('调拨已确认，库存已更新');
  if (detail.value?.id === row.id) detailVisible.value = false;
  await load();
}

async function remove(row: TransferView) {
  const res = await deleteTransfer(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: TransferView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchTransfer(row.id);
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
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="调拨单编号 / 备注"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.warehouseId"
          class="w-200px"
          :options="warehouseOptions"
          placeholder="调出仓库"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <NButton @click="exportData">导出</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增调拨单</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1460"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑调拨单' : '新增调拨单'" style="width: 960px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="3" :x-gap="16">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="调出仓库" required>
              <NSelect
                v-model:value="form.fromWarehouseId"
                :options="warehouseOptions"
                placeholder="选择仓库"
                @update:value="reloadBatches"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="调出库位">
              <NSelect
                v-model:value="form.fromLocationId"
                :options="fromLocationOptions"
                clearable
                placeholder="可选库位"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="调入仓库" required>
              <NSelect v-model:value="form.toWarehouseId" :options="warehouseOptions" placeholder="选择仓库" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="调入库位">
              <NSelect
                v-model:value="form.toLocationId"
                :options="toLocationOptions"
                clearable
                placeholder="可选库位"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="业务日期">
              <NDatePicker v-model:value="form.bizDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="备注">
          <NInput v-model:value="form.remark" placeholder="备注" />
        </NFormItem>

        <div class="mb-10px flex items-center justify-between">
          <span class="text-15px font-500">调拨明细</span>
          <NButton size="small" type="primary" ghost @click="addItem">添加明细</NButton>
        </div>

        <div class="mb-4px flex items-center gap-8px text-12px text-#888">
          <div class="min-w-240px flex-1">产品</div>
          <div class="w-140px text-center">数量</div>
          <div class="w-150px text-center">成本价</div>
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
              placeholder="成本价（默认）"
            />
            <div class="w-180px flex-none">
              <NInput v-model:value="item.remark" class="w-full" placeholder="明细备注" />
            </div>
            <NButton text type="error" :disabled="form.items.length === 1" @click="removeItem(index)">删除</NButton>
          </div>
          <div class="mt-8px flex items-center gap-8px">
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
          <div class="mt-8px">
            <NInput
              v-model:value="item.serialNosText"
              class="w-400px"
              placeholder="序列号（逗号分隔，需与数量一致；非序列号产品可留空）"
            />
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

    <NDrawer v-model:show="detailVisible" :width="760">
      <NDrawerContent :title="detail?.code || '调拨单详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="调出仓库">{{ detail.fromWarehouseName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="调入仓库">{{ detail.toWarehouseName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="业务日期">{{ detail.bizDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="数量合计">{{ quantity(detail.totalQuantity) }}</NDescriptionsItem>
              <NDescriptionsItem label="金额合计">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>

            <div class="mb-12px mt-20px text-16px font-500">调拨明细</div>
            <NDataTable
              :columns="detailItemColumns"
              :data="detail.items"
              :row-key="row => row.id"
              :pagination="false"
            />

            <div v-if="detail.status === 'DRAFT'" class="mt-20px flex justify-end">
              <NButton type="success" @click="runConfirm(detail)">确认调拨</NButton>
            </div>
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>

    <DocumentPrint v-model:show="printVisible" type="transfer" :id="printId" />
    <PrintTemplateModal
      v-model:show="templatePrintVisible"
      biz-type="TRANSFER"
      title="模板打印调拨单"
      :data="templatePrintData"
    />
  </div>
</template>
