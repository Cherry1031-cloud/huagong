<script setup lang="ts">
import { h, onActivated, onMounted, reactive, ref, watch } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  confirmAfterSaleExchange,
  createAfterSale,
  deleteAfterSale,
  fetchAfterSalePage,
  fetchContractPage,
  fetchCustomerPage,
  fetchProductPage,
  fetchWarehousePage,
  updateAfterSale
} from '@/service/api';
import type { AfterSale, AfterSaleItemPayload, AfterSalePayload, ContractView, CustomerView } from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({ name: 'SalesAfterSale' });

const message = useMessage();
const { has } = usePermission();
const loading = ref(false);
const rows = ref<AfterSale[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null,
  type: null as string | null
});

const customers = ref<CustomerView[]>([]);
const contracts = ref<ContractView[]>([]);
const customerOptions = ref<SelectOption[]>([]);
const contractOptions = ref<SelectOption[]>([]);
const productOptions = ref<SelectOption[]>([]);
const warehouseOptions = ref<SelectOption[]>([]);

const typeOptions: SelectOption[] = [
  { label: '维修', value: 'REPAIR' },
  { label: '换货', value: 'EXCHANGE' },
  { label: '退货', value: 'RETURN' },
  { label: '投诉', value: 'COMPLAINT' }
];
const statusOptions: SelectOption[] = [
  { label: '待处理', value: 'OPEN' },
  { label: '处理中', value: 'PROCESSING' },
  { label: '已解决', value: 'RESOLVED' },
  { label: '已关闭', value: 'CLOSED' }
];
function labelOf(options: SelectOption[], value: string): string {
  const label = options.find(item => item.value === value)?.label;
  return typeof label === 'string' ? label : value;
}

const printVisible = ref(false);
const printData = ref<Record<string, string>>({});

function openPrint(row: AfterSale) {
  printData.value = {
    ticketNo: row.ticketNo,
    type: labelOf(typeOptions, row.type),
    customerName: row.customerName || '',
    status: labelOf(statusOptions, row.status),
    description: row.description || '',
    resolution: row.resolution || '',
    createdAt: row.createdAt ? row.createdAt.replace('T', ' ').slice(0, 19) : ''
  };
  printVisible.value = true;
}

const columns: DataTableColumns<AfterSale> = [
  { title: '售后单号', key: 'ticketNo', width: 140 },
  { title: '客户', key: 'customerName', width: 140, render: row => row.customerName || '-' },
  { title: '合同', key: 'contractCode', width: 140, render: row => row.contractCode || '-' },
  { title: '类型', key: 'type', width: 90, render: row => labelOf(typeOptions, row.type) },
  { title: '维修成本', key: 'repairCost', width: 110, render: row => Number(row.repairCost || 0).toFixed(2) },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'RESOLVED' || row.status === 'CLOSED' ? 'success' : 'warning' },
        { default: () => labelOf(statusOptions, row.status) }
      )
  },
  {
    title: '库存处理',
    key: 'inventoryStatus',
    width: 100,
    render: row => (row.type === 'EXCHANGE' ? (row.inventoryStatus === 'DONE' ? '已完成' : '待处理') : '-')
  },
  {
    title: '库存单据',
    key: 'stockDocs',
    width: 110,
    render: row => {
      if (row.type !== 'EXCHANGE' || !row.items?.length) return '-';
      const inbound = new Set(row.items.map(item => item.stockInCode).filter(Boolean));
      const outbound = new Set(row.items.map(item => item.stockOutCode).filter(Boolean));
      if (!inbound.size && !outbound.size) return '-';
      return [...inbound, ...outbound].join(' / ');
    }
  },
  {
    title: '换货明细',
    key: 'items',
    width: 100,
    render: row => (row.items?.length ? `${row.items.length} 行` : '-')
  },
  { title: '问题描述', key: 'description', minWidth: 200, render: row => row.description || '-' },
  { title: '处理结果', key: 'resolution', minWidth: 180, render: row => row.resolution || '-' },
  { title: '负责人', key: 'ownerName', width: 100, render: row => row.ownerName || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 220,
    fixed: 'right',
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            row.type === 'EXCHANGE' && row.inventoryStatus !== 'DONE'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => confirmExchange(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'success', ghost: true, disabled: !has('sal:contract:update') },
                        { default: () => '确认换货' }
                      ),
                    default: () => '确认生成退回入库和换出出库单？'
                  }
                )
              : null,
            h(
              NButton,
              { size: 'small', type: 'default', ghost: true, onClick: () => openPrint(row) },
              { default: () => '打印' }
            ),
            h(
              NButton,
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('sal:contract:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('sal:contract:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该售后单？'
              }
            )
          ]
        }
      )
  }
];

interface ItemRow {
  productId: string | null;
  quantity: number | null;
  warehouseId: string | null;
  replacementProductId: string | null;
  replacementQuantity: number | null;
  batchNo: string;
}
function emptyItem(): ItemRow {
  return {
    productId: null,
    quantity: null,
    warehouseId: null,
    replacementProductId: null,
    replacementQuantity: null,
    batchNo: ''
  };
}
function isBlankItem(item: ItemRow): boolean {
  return (
    !item.productId &&
    !item.warehouseId &&
    !item.replacementProductId &&
    !item.batchNo.trim() &&
    item.quantity === null &&
    item.replacementQuantity === null
  );
}

interface Form {
  id: string;
  companyId: string | null;
  ticketNo: string;
  customerId: string | null;
  contractId: string | null;
  type: string;
  status: string;
  description: string;
  resolution: string;
  laborHours: number;
  laborRate: number;
  partsCost: number;
  otherCost: number;
  items: ItemRow[];
}
function emptyForm(): Form {
  return {
    id: '',
    companyId: null,
    ticketNo: '',
    customerId: null,
    contractId: null,
    type: 'REPAIR',
    status: 'OPEN',
    description: '',
    resolution: '',
    laborHours: 0,
    laborRate: 0,
    partsCost: 0,
    otherCost: 0,
    items: []
  };
}
const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId } = useCompanyOptions();

watch(
  () => form.type,
  value => {
    if (value === 'EXCHANGE' && form.items.length === 0) form.items.push(emptyItem());
  }
);

function addItem() {
  form.items.push(emptyItem());
}
function removeItem(index: number) {
  form.items.splice(index, 1);
}

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
    type?: string;
  } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  if (query.type) params.type = query.type;
  const { data, error } = await fetchAfterSalePage(params);
  loading.value = false;
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
}
function openCreate() {
  void loadOptions();
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  editing.value = false;
  showModal.value = true;
}
function openEdit(row: AfterSale) {
  const items: ItemRow[] = (row.items ?? []).map(item => ({
    productId: item.productId,
    quantity: item.quantity,
    warehouseId: item.warehouseId,
    replacementProductId: item.replacementProductId,
    replacementQuantity: item.replacementQuantity,
    batchNo: item.batchNo || ''
  }));
  if (row.type === 'EXCHANGE' && items.length === 0) items.push(emptyItem());
  Object.assign(form, {
    id: row.id,
    ticketNo: row.ticketNo,
    customerId: row.customerId,
    contractId: row.contractId,
    type: row.type,
    status: row.status,
    description: row.description || '',
    resolution: row.resolution || '',
    items
  });
  editing.value = true;
  showModal.value = true;
}
async function submit() {
  if (!form.ticketNo.trim()) {
    message.error('售后单号必填');
    return;
  }
  let items: AfterSaleItemPayload[] | null = null;
  if (form.type === 'EXCHANGE') {
    items = [];
    for (const row of form.items) {
      if (isBlankItem(row)) continue;
      if (!row.productId || !row.warehouseId || row.quantity === null || row.quantity <= 0) {
        message.error('换货明细需填写产品、数量（大于 0）和仓库');
        return;
      }
      items.push({
        productId: row.productId,
        quantity: row.quantity,
        warehouseId: row.warehouseId,
        batchNo: row.batchNo.trim() || null,
        replacementProductId: row.replacementProductId || null,
        replacementQuantity: row.replacementQuantity
      });
    }
  }
  saving.value = true;
  const payload: AfterSalePayload = { ...form, items };
  const res = editing.value ? await updateAfterSale(form.id, payload) : await createAfterSale(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}
async function confirmExchange(row: AfterSale) {
  const res = await confirmAfterSaleExchange(row.id);
  if (res.error) return;
  message.success('换货库存已处理');
  await load();
}

async function remove(row: AfterSale) {
  const res = await deleteAfterSale(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

async function loadOptions() {
  const [customerRes, contractRes, productRes, warehouseRes] = await Promise.all([
    fetchCustomerPage({ current: 1, size: 200 }),
    fetchContractPage({ current: 1, size: 200 }),
    fetchProductPage({ current: 1, size: 200, status: 1 }),
    fetchWarehousePage({ current: 1, size: 200 })
  ]);
  if (!customerRes.error && customerRes.data) {
    customers.value = customerRes.data.records;
    customerOptions.value = customerRes.data.records.map(item => ({ label: item.name, value: item.id }));
  }
  if (!contractRes.error && contractRes.data) {
    contracts.value = contractRes.data.records;
    contractOptions.value = contractRes.data.records.map(item => ({
      label: `${item.code} / ${item.title}`,
      value: item.id
    }));
  }
  if (!productRes.error && productRes.data) {
    productOptions.value = productRes.data.records.map(item => ({
      label: `${item.name}（${item.code}）`,
      value: item.id
    }));
  }
  if (!warehouseRes.error && warehouseRes.data) {
    warehouseOptions.value = warehouseRes.data.records.map(item => ({
      label: `${item.name}（${item.code}）`,
      value: item.id
    }));
  }
}

onMounted(async () => {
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
          class="w-220px"
          placeholder="售后单号 / 描述"
          clearable
          @keyup.enter="
            query.current = 1;
            load();
          "
        />
        <NSelect v-model:value="query.type" class="w-120px" :options="typeOptions" placeholder="类型" clearable />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NButton
          type="primary"
          @click="
            query.current = 1;
            load();
          "
        >
          查询
        </NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增售后</NButton>
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1760"
      />
      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          @update:page="
            page => {
              query.current = page;
              load();
            }
          "
        />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑售后' : '新增售后'" style="width: 680px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="12">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="售后单号" required><NInput v-model:value="form.ticketNo" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="类型"><NSelect v-model:value="form.type" :options="typeOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="客户">
              <NSelect v-model:value="form.customerId" :options="customerOptions" clearable filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="合同">
              <NSelect v-model:value="form.contractId" :options="contractOptions" clearable filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="问题描述"><NInput v-model:value="form.description" type="textarea" :rows="3" /></NFormItem>
        <NFormItem label="处理结果"><NInput v-model:value="form.resolution" type="textarea" :rows="3" /></NFormItem>
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="工时"><NInputNumber v-model:value="form.laborHours" class="w-full" :min="0" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="工时单价">
              <NInputNumber v-model:value="form.laborRate" class="w-full" :min="0" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="备件费用">
              <NInputNumber v-model:value="form.partsCost" class="w-full" :min="0" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="其他费用">
              <NInputNumber v-model:value="form.otherCost" class="w-full" :min="0" />
            </NFormItem>
          </NGi>
        </NGrid>
        <template v-if="form.type === 'EXCHANGE'">
          <div class="mb-10px flex items-center justify-between">
            <span class="text-15px font-500">换货明细</span>
            <NButton size="small" type="primary" ghost @click="addItem">添加明细</NButton>
          </div>
          <div
            v-for="(item, index) in form.items"
            :key="index"
            class="mb-12px rounded-6px border border-gray-200 p-10px"
          >
            <div class="mb-8px flex items-center justify-between">
              <span class="text-13px text-gray-500">明细 {{ index + 1 }}</span>
              <NButton text type="error" @click="removeItem(index)">删除</NButton>
            </div>
            <div class="mb-8px flex items-center gap-8px">
              <div class="min-w-200px flex-1">
                <NSelect v-model:value="item.productId" :options="productOptions" placeholder="退回产品" filterable />
              </div>
              <NInputNumber
                v-model:value="item.quantity"
                class="w-120px flex-none"
                :min="0"
                :precision="4"
                placeholder="退回数量"
              />
              <div class="w-180px flex-none">
                <NSelect v-model:value="item.warehouseId" :options="warehouseOptions" placeholder="仓库" filterable />
              </div>
            </div>
            <div class="flex items-center gap-8px">
              <div class="min-w-200px flex-1">
                <NSelect
                  v-model:value="item.replacementProductId"
                  :options="productOptions"
                  placeholder="换出产品（可选）"
                  filterable
                  clearable
                />
              </div>
              <NInputNumber
                v-model:value="item.replacementQuantity"
                class="w-120px flex-none"
                :min="0"
                :precision="4"
                placeholder="换出数量（可选）"
              />
              <div class="w-180px flex-none">
                <NInput v-model:value="item.batchNo" placeholder="批次号（可选）" />
              </div>
            </div>
          </div>
        </template>
        <div v-if="editing && form.id" class="mt-16px">
          <AttachmentPanel biz-type="AFTER_SALE" :biz-id="form.id" />
        </div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <PrintTemplateModal v-model:show="printVisible" biz-type="AFTER_SALE" title="打印售后单" :data="printData" />
  </div>
</template>
