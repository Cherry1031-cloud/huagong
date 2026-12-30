<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { NAlert, NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  confirmDelivery,
  createDelivery,
  deleteDelivery,
  fetchContract,
  fetchContractPage,
  fetchDelivery,
  fetchDeliveryPage,
  fetchWarehouseOptions,
  receiveDelivery,
  shipDelivery,
  updateDelivery
} from '@/service/api';
import type { ContractView, DeliveryItemView, DeliveryPayload, DeliveryView, Warehouse } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';

defineOptions({
  name: 'SalesDelivery'
});

const message = useMessage();
const { has } = usePermission();
const route = useRoute();
const router = useRouter();
const statusLabels: Record<string, string> = { DRAFT: '草稿', CONFIRMED: '已出库' };
const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));
const logisticsOptions: SelectOption[] = [
  { label: '待发货', value: 'PENDING' },
  { label: '已发货', value: 'SHIPPED' },
  { label: '已签收', value: 'RECEIVED' }
];

const loading = ref(false);
const rows = ref<DeliveryView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as string | null,
  logisticsStatus: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

const contracts = ref<ContractView[]>([]);
const warehouses = ref<Warehouse[]>([]);
const contractOptions = computed<SelectOption[]>(() =>
  contracts.value.map(item => ({
    label: `${item.code}（${item.customerName || ''} / ${item.totalAmount}）`,
    value: item.id
  }))
);
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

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

const columns: DataTableColumns<DeliveryView> = [
  { title: '出库单号', key: 'code', width: 150 },
  { title: '合同', key: 'contractCode', width: 160, render: row => row.contractCode || '-' },
  {
    title: '经办员工',
    key: 'employeeName',
    width: 140,
    render: row => (row.employeeName ? `${row.employeeName}（${row.employeeNo || '-'}）` : '-')
  },
  { title: '仓库', key: 'warehouseName', width: 140, render: row => row.warehouseName || '-' },
  { title: '出库日期', key: 'deliveryDate', width: 120, render: row => row.deliveryDate || '-' },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'CONFIRMED' ? 'success' : 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  {
    title: '物流',
    key: 'logisticsStatus',
    width: 160,
    render: row =>
      row.logisticsStatus === 'RECEIVED'
        ? `已签收 ${row.receiver || ''}`
        : row.logisticsStatus === 'SHIPPED'
          ? `${row.logisticsCompany || '已发货'} ${row.trackingNo || ''}`
          : '待发货'
  },
  { title: '数量', key: 'totalQuantity', width: 100, render: row => quantity(row.totalQuantity) },
  { title: '金额', key: 'totalAmount', width: 120, render: row => money(row.totalAmount) },
  { title: '成本', key: 'totalCost', width: 120, render: row => money(row.totalCost) },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 250,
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
                {
                  default: () => '详情'
                }
              ),
              row.status === 'DRAFT'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'primary',
                      ghost: true,
                      onClick: () => openEdit(row),
                      disabled: !has('sal:delivery:update')
                    },
                    {
                      default: () => '编辑'
                    }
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
                          { size: 'small', type: 'success', ghost: true, disabled: !has('sal:delivery:confirm') },
                          { default: () => '确认出库' }
                        ),
                      default: () => '确认后将扣减库存、确认销售收入与应收并归集实际成本，是否继续？'
                    }
                  )
                : null,
              row.status === 'CONFIRMED' && row.logisticsStatus === 'PENDING'
                ? h(
                    NButton,
                    { size: 'small', type: 'warning', ghost: true, onClick: () => shipRow(row) },
                    { default: () => '发货' }
                  )
                : null,
              row.status === 'CONFIRMED' && row.logisticsStatus === 'SHIPPED'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'success',
                      ghost: true,
                      onClick: () => receiveRow(row),
                      disabled: !has('sal:delivery:update')
                    },
                    { default: () => '签收' }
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
                          { size: 'small', type: 'error', ghost: true, disabled: !has('sal:delivery:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该出库单？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

const detailItemColumns: DataTableColumns<DeliveryItemView> = [
  { title: '产品', key: 'productName', minWidth: 180 },
  { title: '单位', key: 'unit', width: 80, render: row => row.unit || '-' },
  { title: '数量', key: 'quantity', width: 100, render: row => quantity(row.quantity) },
  { title: '单价', key: 'unitPrice', width: 110, render: row => money(row.unitPrice) },
  { title: '金额', key: 'amount', width: 120, render: row => money(row.amount) },
  { title: '单位成本', key: 'unitCost', width: 110, render: row => money(row.unitCost) },
  { title: '成本金额', key: 'costAmount', width: 120, render: row => money(row.costAmount) }
];

interface ItemForm {
  contractItemId: string;
  productName: string;
  remaining: number;
  quantity: number | null;
}

interface Form {
  id: string;
  contractId: string | null;
  warehouseId: string | null;
  deliveryDate: number | null;
  remark: string;
  items: ItemForm[];
}

function emptyForm(): Form {
  return {
    id: '',
    contractId: null,
    warehouseId: null,
    deliveryDate: Date.now(),
    remark: '',
    items: []
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());
const contractItemCount = ref(0);
const skippedItemCount = computed(() => Math.max(contractItemCount.value - form.items.length, 0));
const allRemainingZero = computed(
  () => form.items.length > 0 && form.items.every(item => Number(item.remaining || 0) <= 0)
);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<DeliveryView | null>(null);

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    status?: string;
    logisticsStatus?: string;
    employeeId?: string;
    deptId?: string;
  } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  if (query.logisticsStatus) params.logisticsStatus = query.logisticsStatus;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await fetchDeliveryPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadOptions() {
  const [contractRes, warehouseRes] = await Promise.all([
    fetchContractPage({ current: 1, size: 200, status: 'ACTIVE' }),
    fetchWarehouseOptions()
  ]);
  if (!contractRes.error && contractRes.data) contracts.value = contractRes.data.records;
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data;
}

function search() {
  query.current = 1;
  load();
}

async function onContractChange(contractId: string | null) {
  form.contractId = contractId;
  form.items = [];
  contractItemCount.value = 0;
  if (!contractId) return;
  const { data, error } = await fetchContract(contractId);
  if (error || !data) {
    message.error('加载合同明细失败，请稍后重试');
    return;
  }
  contractItemCount.value = data.items.length;
  form.items = data.items
    .filter(item => item.productId)
    .map(item => ({
      contractItemId: item.id,
      productName: item.productName,
      remaining: Number(item.quantity || 0) - Number(item.deliveredQuantity || 0),
      quantity: 0
    }));
}

function openCreate() {
  Object.assign(form, emptyForm());
  contractItemCount.value = 0;
  editing.value = false;
  showModal.value = true;
}

async function openEdit(row: DeliveryView) {
  const { data, error } = await fetchDelivery(row.id);
  if (error || !data) return;
  const contractRes = await fetchContract(data.contractId);
  const contract = contractRes.data;
  Object.assign(form, {
    id: data.id,
    contractId: data.contractId,
    warehouseId: data.warehouseId,
    deliveryDate: data.deliveryDate ? dayjs(data.deliveryDate).valueOf() : null,
    remark: data.remark || '',
    items: data.items.map(item => {
      const contractItem = contract?.items.find(ci => ci.id === item.contractItemId);
      return {
        contractItemId: item.contractItemId,
        productName: item.productName,
        remaining: contractItem
          ? Number(contractItem.quantity || 0) - Number(contractItem.deliveredQuantity || 0) + Number(item.quantity)
          : Number(item.quantity),
        quantity: item.quantity
      };
    })
  });
  contractItemCount.value = data.items.length;
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.contractId || !form.warehouseId) {
    message.error('请选择合同与出库仓库');
    return;
  }
  if (allRemainingZero.value) {
    message.warning('该合同已全部出库，没有可出库数量');
    return;
  }
  const items = form.items.filter(item => Number(item.quantity) > 0);
  if (!items.length) {
    message.error('请填写出库数量');
    return;
  }
  const payload: DeliveryPayload = {
    contractId: form.contractId,
    warehouseId: form.warehouseId,
    deliveryDate: form.deliveryDate ? dayjs(form.deliveryDate).format('YYYY-MM-DD') : null,
    remark: form.remark || null,
    items: items.map(item => ({
      contractItemId: item.contractItemId,
      quantity: Number(item.quantity)
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateDelivery(form.id, payload) : await createDelivery(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function shipRow(row: DeliveryView) {
  const company = window.prompt('物流公司', row.logisticsCompany || '');
  if (company === null) return;
  const trackingNo = window.prompt('运单号', row.trackingNo || '');
  if (trackingNo === null) return;
  const res = await shipDelivery(row.id, company, trackingNo);
  if (!res.error) {
    message.success('已登记发货');
    await load();
  }
}

async function receiveRow(row: DeliveryView) {
  const receiver = window.prompt('签收人', row.receiver || '');
  if (receiver === null) return;
  const res = await receiveDelivery(row.id, receiver);
  if (!res.error) {
    message.success('已登记签收');
    await load();
  }
}

async function runConfirm(row: DeliveryView) {
  const res = await confirmDelivery(row.id);
  if (res.error) return;
  message.success('已确认出库，库存与实际成本已更新');
  await load();
}

async function remove(row: DeliveryView) {
  const res = await deleteDelivery(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: DeliveryView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchDelivery(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
}

async function prefillFromContractQuery() {
  const contractId = typeof route.query.contractId === 'string' ? route.query.contractId : '';
  if (!contractId || showModal.value) return;
  openCreate();
  await onContractChange(contractId);
  router.replace({ path: route.path, query: {} });
}

onActivated(() => {
  void loadOptions();
  void prefillFromContractQuery();
});

onMounted(async () => {
  await Promise.all([load(), loadOptions()]);
  await prefillFromContractQuery();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput v-model:value="query.keyword" class="w-240px" placeholder="出库单号" clearable @keyup.enter="search" />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="单据状态" clearable />
        <NSelect
          v-model:value="query.logisticsStatus"
          class="w-130px"
          :options="logisticsOptions"
          placeholder="物流状态"
          clearable
        />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton v-if="has('sal:delivery:create')" type="primary" @click="openCreate">新增出库单</NButton>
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
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="
            query.current = $event;
            load();
          "
          @update:page-size="
            query.size = $event;
            query.current = 1;
            load();
          "
        />
      </div>
    </NCard>

    <NModal
      v-model:show="showModal"
      preset="card"
      :title="editing ? '编辑销售出库单' : '新增销售出库单'"
      style="width: 760px"
    >
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="销售合同" required>
              <NSelect
                :value="form.contractId"
                :options="contractOptions"
                filterable
                placeholder="选择生效执行中的合同"
                @update:value="onContractChange"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="出库仓库" required>
              <NSelect v-model:value="form.warehouseId" :options="warehouseOptions" placeholder="选择仓库" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="出库日期">
              <NDatePicker v-model:value="form.deliveryDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
          </NGi>
        </NGrid>

        <div class="mb-8px text-15px font-500">出库明细</div>
        <NAlert v-if="skippedItemCount" type="warning" :bordered="false" class="mb-8px">
          {{ skippedItemCount }} 行合同明细未关联产品档案，无法出库。请编辑合同，在产品名称中选择产品后保存。
        </NAlert>
        <NAlert v-if="allRemainingZero" type="info" :bordered="false" class="mb-8px">
          该合同已全部出库，没有可出库数量。如需退回，请使用销售退货。
        </NAlert>
        <div v-if="form.items.length" class="flex flex-col gap-8px">
          <div class="flex items-center gap-12px text-12px text-#888">
            <div class="min-w-200px flex-1">产品</div>
            <div class="w-120px">未出库</div>
            <div class="w-140px text-center">出库数量</div>
          </div>
          <div v-for="(item, index) in form.items" :key="index" class="flex items-center gap-12px">
            <span class="min-w-200px flex-1">{{ item.productName }}</span>
            <span class="w-120px text-12px text-gray-500">未出库 {{ quantity(item.remaining) }}</span>
            <NInputNumber
              v-model:value="item.quantity"
              class="w-140px flex-none"
              :min="0"
              :max="item.remaining"
              :precision="4"
              :disabled="Number(item.remaining || 0) <= 0"
              :placeholder="Number(item.remaining || 0) <= 0 ? '已全部出库' : '出库数量'"
            />
          </div>
        </div>
        <div v-else-if="form.contractId" class="py-12px text-13px text-gray-400">
          {{
            contractItemCount
              ? '该合同明细未关联产品档案，无法出库；请编辑合同，在产品名称中选择产品后保存。'
              : '该合同没有明细，请先编辑合同添加明细。'
          }}
        </div>
        <div v-else class="py-12px text-13px text-gray-400">请选择合同后填写出库数量</div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" :disabled="allRemainingZero" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="760">
      <NDrawerContent :title="detail?.code || '出库单详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="合同">{{ detail.contractCode || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="仓库">{{ detail.warehouseName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="出库日期">{{ detail.deliveryDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="数量合计">{{ quantity(detail.totalQuantity) }}</NDescriptionsItem>
              <NDescriptionsItem label="金额合计">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="成本合计">{{ money(detail.totalCost) }}</NDescriptionsItem>
              <NDescriptionsItem label="备注">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>
            <div class="mb-12px mt-20px text-16px font-500">出库明细</div>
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
  </div>
</template>
