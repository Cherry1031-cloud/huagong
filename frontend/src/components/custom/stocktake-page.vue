<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  confirmStocktake,
  createStocktake,
  deleteStocktake,
  fetchInventoryPage,
  fetchStocktake,
  fetchStocktakePage,
  fetchLocationPage,
  fetchWarehousePage,
  stocktakeExportUrl,
  updateStocktake
} from '@/service/api';
import type { InventoryLocation, StocktakeItemView, StocktakePayload, StocktakeView, Warehouse } from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import DocumentPrint from '@/components/custom/document-print.vue';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({
  name: 'StocktakePage'
});

const message = useMessage();

const printVisible = ref(false);
const printId = ref('');
const templatePrintVisible = ref(false);
const templatePrintData = ref<Record<string, string>>({});

function openPrint(row: StocktakeView) {
  printId.value = row.id;
  printVisible.value = true;
}

function openTemplatePrint(row: StocktakeView) {
  templatePrintData.value = {
    code: row.code,
    warehouseName: row.warehouseName || '',
    bizDate: row.bizDate || '',
    status: statusLabels[row.status] || row.status,
    totalQuantity: quantity(row.totalQuantity),
    diffQuantity: diffText(row.diffQuantity),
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
const rows = ref<StocktakeView[]>([]);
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
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const locations = ref<InventoryLocation[]>([]);
const locationOptions = computed<SelectOption[]>(() =>
  locations.value
    .filter(item => item.warehouseId === form.warehouseId)
    .map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

function quantity(value: number | null | undefined) {
  return Number(value || 0)
    .toFixed(4)
    .replace(/\.?0+$/, '');
}

function diffText(value: number) {
  const number = Number(value || 0);
  if (number > 0) return `+${quantity(number)}`;
  return quantity(number);
}

function diffColor(value: number) {
  const number = Number(value || 0);
  if (number > 0) return 'text-#18a058 font-500';
  if (number < 0) return 'text-#d03050 font-500';
  return 'text-#888';
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

function dateString(value: number | null) {
  return value ? dayjs(value).format('YYYY-MM-DD') : null;
}

const columns: DataTableColumns<StocktakeView> = [
  { title: '单据编号', key: 'code', width: 150 },
  { title: '仓库', key: 'warehouseName', minWidth: 160 },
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
  { title: '实盘数量', key: 'totalQuantity', width: 120, render: row => quantity(row.totalQuantity) },
  {
    title: '差异数量',
    key: 'diffQuantity',
    width: 120,
    render: row => h('span', { class: diffColor(row.diffQuantity) }, diffText(row.diffQuantity))
  },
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
                    default: () => '确认盘点后将按差异调整库存，是否继续？'
                  }
                )
              : null,
            row.status === 'DRAFT'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => remove(row) },
                  {
                    trigger: () => h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
                    default: () => '确认删除该盘点单？'
                  }
                )
              : null
          ]
        }
      )
  }
];

const detailItemColumns: DataTableColumns<StocktakeItemView> = [
  { title: '产品名称', key: 'productName', minWidth: 180 },
  { title: '单位', key: 'unit', width: 80 },
  { title: '账面数量', key: 'bookQty', width: 120, render: row => quantity(row.bookQty) },
  { title: '实盘数量', key: 'actualQty', width: 120, render: row => quantity(row.actualQty) },
  { title: '序列号', key: 'serialNos', minWidth: 160, render: row => row.serialNos || '-' },
  {
    title: '差异',
    key: 'diffQty',
    width: 110,
    render: row => h('span', { class: diffColor(row.diffQty) }, diffText(row.diffQty))
  },
  { title: '备注', key: 'remark', minWidth: 140, render: row => row.remark || '-' }
];

interface ItemForm {
  productId: string;
  productName: string;
  unit: string | null;
  bookQty: number;
  actualQty: number | null;
  serialNosText: string;
  remark: string;
}

interface StocktakeForm {
  id: string;
  companyId: string | null;
  warehouseId: string | null;
  locationId: string | null;
  bizDate: number | null;
  remark: string;
  items: ItemForm[];
}

function emptyForm(): StocktakeForm {
  return { id: '', companyId: null, warehouseId: null, locationId: null, bizDate: Date.now(), remark: '', items: [] };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const inventoryLoading = ref(false);
const form = reactive<StocktakeForm>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const previewDiff = computed(() =>
  form.items.reduce((sum, item) => sum + Number(item.actualQty || 0) - Number(item.bookQty || 0), 0)
);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<StocktakeView | null>(null);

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
  const { data, error } = await fetchStocktakePage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadWarehouses() {
  const { data, error } = await fetchWarehousePage({ current: 1, size: 200 });
  if (!error && data) warehouses.value = data.records;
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

async function loadInventory() {
  if (!form.warehouseId) {
    message.warning('请先选择仓库');
    return;
  }
  inventoryLoading.value = true;
  const { data, error } = await fetchInventoryPage({
    current: 1,
    size: 200,
    warehouseId: form.warehouseId
  });
  inventoryLoading.value = false;
  if (error || !data) return;
  form.items = data.records.map(item => ({
    productId: item.productId,
    productName: item.productName || '',
    unit: item.unit,
    bookQty: Number(item.quantity || 0),
    actualQty: Number(item.quantity || 0),
    serialNosText: '',
    remark: ''
  }));
  if (!form.items.length) message.warning('该仓库暂无库存');
}

function onWarehouseChange() {
  form.items = [];
  loadInventory();
}

async function exportData() {
  try {
    await downloadFile(
      stocktakeExportUrl({ keyword: query.keyword, warehouseId: query.warehouseId, status: query.status }),
      '盘点单.xlsx'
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

async function openEdit(row: StocktakeView) {
  const { data, error } = await fetchStocktake(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    warehouseId: data.warehouseId,
    bizDate: data.bizDate ? dayjs(data.bizDate).valueOf() : null,
    remark: data.remark || '',
    items: data.items.map(item => ({
      productId: item.productId,
      productName: item.productName,
      unit: item.unit,
      bookQty: item.bookQty,
      actualQty: item.actualQty,
      serialNosText: item.serialNos || '',
      remark: item.remark || ''
    }))
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.warehouseId) {
    message.error('请选择仓库');
    return;
  }
  if (!form.items.length) {
    message.error('请先载入仓库库存');
    return;
  }
  if (form.items.some(item => item.actualQty === null || item.actualQty === undefined)) {
    message.error('请填写所有产品的实盘数量');
    return;
  }
  const payload: StocktakePayload = {
    companyId: form.companyId,
    locationId: form.locationId,
    warehouseId: form.warehouseId,
    bizDate: dateString(form.bizDate),
    remark: form.remark || null,
    items: form.items.map(item => ({
      productId: item.productId,
      actualQty: Number(item.actualQty),
      serialNos: item.serialNosText ? item.serialNosText.split(/[,，\s]+/).filter(Boolean) : null,
      remark: item.remark || null
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateStocktake(form.id, payload) : await createStocktake(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runConfirm(row: StocktakeView) {
  const res = await confirmStocktake(row.id);
  if (res.error) return;
  message.success('盘点已确认，库存已按差异调整');
  if (detail.value?.id === row.id) detailVisible.value = false;
  await load();
}

async function remove(row: StocktakeView) {
  const res = await deleteStocktake(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: StocktakeView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchStocktake(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
}

onMounted(async () => {
  await Promise.all([load(), loadWarehouses()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="盘点单编号 / 备注"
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
        <NButton type="primary" @click="openCreate">新增盘点单</NButton>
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑盘点单' : '新增盘点单'" style="width: 900px">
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
                :disabled="editing"
                @update:value="onWarehouseChange"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="库位">
              <NSelect v-model:value="form.locationId" :options="locationOptions" clearable placeholder="可选库位" />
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
          <span class="text-15px font-500">盘点明细</span>
          <NButton size="small" type="primary" ghost :loading="inventoryLoading" @click="loadInventory">
            载入库存
          </NButton>
        </div>

        <div class="max-h-360px overflow-y-auto">
          <div v-for="(item, index) in form.items" :key="item.productId" class="mb-8px flex items-center gap-8px">
            <div class="min-w-200px flex-1 truncate">{{ item.productName }}</div>
            <span class="w-90px text-13px text-#888">账面 {{ quantity(item.bookQty) }}</span>
            <NInputNumber
              v-model:value="item.actualQty"
              class="w-140px flex-none"
              :min="0"
              :precision="4"
              placeholder="实盘数量"
            />
            <span class="w-80px text-13px" :class="diffColor(Number(item.actualQty || 0) - item.bookQty)">
              {{ diffText(Number(item.actualQty || 0) - item.bookQty) }}
            </span>
            <NInput v-model:value="item.serialNosText" class="w-260px flex-none" placeholder="序列号（逗号分隔）" />
            <div class="w-180px flex-none">
              <NInput v-model:value="item.remark" class="w-full" placeholder="备注" />
            </div>
            <NButton text type="error" @click="form.items.splice(index, 1)">移除</NButton>
          </div>
          <div v-if="!form.items.length" class="py-24px text-center text-13px text-#888">
            选择仓库后点击“载入库存”，或切换仓库自动载入
          </div>
        </div>

        <div class="mt-12px flex justify-end gap-24px text-14px">
          <span>实盘合计：{{ quantity(form.items.reduce((sum, item) => sum + Number(item.actualQty || 0), 0)) }}</span>
          <span>
            差异合计：
            <span :class="diffColor(previewDiff)">{{ diffText(previewDiff) }}</span>
          </span>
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
      <NDrawerContent :title="detail?.code || '盘点单详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="仓库">{{ detail.warehouseName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="业务日期">{{ detail.bizDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="创建时间">{{ time(detail.createdAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="实盘合计">{{ quantity(detail.totalQuantity) }}</NDescriptionsItem>
              <NDescriptionsItem label="差异合计">
                <span :class="diffColor(detail.diffQuantity)">{{ diffText(detail.diffQuantity) }}</span>
              </NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>

            <div class="mb-12px mt-20px text-16px font-500">盘点明细</div>
            <NDataTable
              :columns="detailItemColumns"
              :data="detail.items"
              :row-key="row => row.id"
              :pagination="false"
            />

            <div v-if="detail.status === 'DRAFT'" class="mt-20px flex justify-end">
              <NButton type="success" @click="runConfirm(detail)">确认盘点</NButton>
            </div>
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>

    <DocumentPrint v-model:show="printVisible" type="stocktake" :id="printId" />
    <PrintTemplateModal
      v-model:show="templatePrintVisible"
      biz-type="STOCKTAKE"
      title="模板打印盘点单"
      :data="templatePrintData"
    />
  </div>
</template>
