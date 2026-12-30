<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  activateManufacturingBom,
  completeWorkOrder,
  createManufacturingBom,
  createWorkOrder,
  fetchManufacturingBoms,
  fetchWarehousePage,
  fetchWorkOrders,
  scheduleWorkOrder,
  workOrderAction,
  workOrderCosts
} from '@/service/api';
import type { ManufacturingRecord, Warehouse } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({ name: 'ManufacturingWorkOrder' });

const message = useMessage();
const { has } = usePermission();
const tab = ref<'orders' | 'boms'>('orders');
const loading = ref(false);
const orders = ref<ManufacturingRecord[]>([]);
const boms = ref<ManufacturingRecord[]>([]);
const warehouses = ref<Warehouse[]>([]);

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  RELEASED: '已下达',
  IN_PROGRESS: '生产中',
  COMPLETED: '已完工',
  CANCELLED: '已取消'
};

function text(row: ManufacturingRecord, key: string) {
  const value = row[key];
  return value === null || value === undefined ? '-' : String(value);
}

function money(value: unknown) {
  return Number(value || 0).toFixed(2);
}

const orderColumns: DataTableColumns<ManufacturingRecord> = [
  { title: '工单号', key: 'code', width: 150 },
  { title: '产品', key: 'product_name', minWidth: 160 },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        {
          size: 'small',
          type: row.status === 'COMPLETED' ? 'success' : row.status === 'CANCELLED' ? 'default' : 'info'
        },
        { default: () => statusLabels[String(row.status)] || String(row.status) }
      )
  },
  { title: '计划数', key: 'planned_quantity', width: 100, render: row => money(row.planned_quantity) },
  { title: '完工数', key: 'completed_quantity', width: 100, render: row => money(row.completed_quantity) },
  { title: '优先级', key: 'priority', width: 90 },
  { title: '计划开始', key: 'planned_start', width: 120, render: row => text(row, 'planned_start') },
  { title: '计划结束', key: 'planned_end', width: 120, render: row => text(row, 'planned_end') },
  { title: '总成本', key: 'total_cost', width: 110, render: row => money(row.total_cost) },
  {
    title: '操作',
    key: 'actions',
    width: 330,
    fixed: 'right',
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () =>
            [
              has('mfg:workorder:update') && row.status === 'DRAFT'
                ? h(
                    NButton,
                    { size: 'small', type: 'primary', ghost: true, onClick: () => runAction(row, 'release') },
                    { default: () => '下达' }
                  )
                : null,
              has('mfg:workorder:update') && row.status === 'RELEASED'
                ? h(
                    NButton,
                    { size: 'small', type: 'success', ghost: true, onClick: () => runAction(row, 'start') },
                    { default: () => '开始' }
                  )
                : null,
              has('mfg:workorder:update') && row.status === 'IN_PROGRESS'
                ? h(
                    NButton,
                    { size: 'small', type: 'success', ghost: true, onClick: () => openComplete(row) },
                    { default: () => '完工' }
                  )
                : null,
              has('mfg:workorder:update') && ['DRAFT', 'RELEASED'].includes(String(row.status))
                ? h(NButton, { size: 'small', onClick: () => openSchedule(row) }, { default: () => '排产' })
                : null,
              has('mfg:workorder:update') && row.status === 'IN_PROGRESS'
                ? h(NButton, { size: 'small', onClick: () => openCost(row) }, { default: () => '成本' })
                : null,
              has('mfg:workorder:update') && ['DRAFT', 'RELEASED'].includes(String(row.status))
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runAction(row, 'cancel') },
                    {
                      trigger: () =>
                        h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '取消' }),
                      default: () => '确认取消该工单？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

const bomColumns: DataTableColumns<ManufacturingRecord> = [
  { title: 'BOM 编号', key: 'code', width: 160 },
  { title: '产品', key: 'product_name', minWidth: 160 },
  { title: '版本', key: 'version', width: 90 },
  { title: '状态', key: 'status', width: 100 },
  {
    title: '操作',
    key: 'actions',
    width: 120,
    render: row =>
      row.status === 'DRAFT'
        ? h(
            NButton,
            { size: 'small', type: 'primary', ghost: true, onClick: () => activateBom(row) },
            { default: () => '启用' }
          )
        : null
  }
];

async function load() {
  loading.value = true;
  const [orderRes, bomRes, warehouseRes] = await Promise.all([
    fetchWorkOrders({}),
    fetchManufacturingBoms(),
    fetchWarehousePage({ current: 1, size: 200, status: 1 })
  ]);
  loading.value = false;
  if (!orderRes.error) orders.value = orderRes.data || [];
  if (!bomRes.error) boms.value = bomRes.data || [];
  if (!warehouseRes.error) warehouses.value = warehouseRes.data?.records || [];
}

async function runAction(row: ManufacturingRecord, action: 'release' | 'start' | 'cancel') {
  const res = await workOrderAction(String(row.id), action);
  if (res.error) return;
  message.success('操作成功');
  await load();
}

const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.code} · ${item.name}`, value: String(item.id) }))
);

const activeBomOptions = computed<SelectOption[]>(() =>
  boms.value
    .filter(bom => bom.status === 'ACTIVE')
    .map(bom => ({ label: `${bom.code} · ${bom.product_name}`, value: String(bom.id) }))
);

const showOrderModal = ref(false);
const orderSaving = ref(false);
const orderForm = reactive({
  bomId: null as string | null,
  warehouseId: null as string | null,
  plannedQuantity: 1,
  plannedStart: null as number | null,
  plannedEnd: null as number | null,
  priority: 5,
  remark: ''
});

function openCreateOrder() {
  orderForm.bomId = null;
  orderForm.warehouseId = warehouses.value[0]?.id || null;
  orderForm.plannedQuantity = 1;
  orderForm.plannedStart = null;
  orderForm.plannedEnd = null;
  orderForm.priority = 5;
  orderForm.remark = '';
  showOrderModal.value = true;
}

function dateString(value: number | null) {
  if (!value) return null;
  const date = new Date(value);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

async function saveOrder() {
  if (!orderForm.bomId || !orderForm.warehouseId || orderForm.plannedQuantity <= 0) {
    message.warning('请选择 BOM、生产仓库并填写计划数量');
    return;
  }
  orderSaving.value = true;
  const res = await createWorkOrder({
    bomId: orderForm.bomId,
    warehouseId: orderForm.warehouseId,
    plannedQuantity: orderForm.plannedQuantity,
    plannedStart: dateString(orderForm.plannedStart),
    plannedEnd: dateString(orderForm.plannedEnd),
    priority: orderForm.priority,
    remark: orderForm.remark || null
  });
  orderSaving.value = false;
  if (res.error) return;
  message.success('工单已创建');
  showOrderModal.value = false;
  await load();
}

const completeVisible = ref(false);
const completeTarget = ref<ManufacturingRecord | null>(null);
const completeForm = reactive({ completedQuantity: 0, sourceBatchNo: '', finishedBatchNo: '' });

function openComplete(row: ManufacturingRecord) {
  completeTarget.value = row;
  completeForm.completedQuantity = Number(row.planned_quantity || 0);
  completeForm.sourceBatchNo = String(row.source_batch_no || '');
  completeForm.finishedBatchNo = String(row.finished_batch_no || '');
  completeVisible.value = true;
}

async function submitComplete() {
  if (!completeTarget.value || completeForm.completedQuantity <= 0) return;
  const res = await completeWorkOrder(String(completeTarget.value.id), {
    completedQuantity: completeForm.completedQuantity,
    sourceBatchNo: completeForm.sourceBatchNo || null,
    finishedBatchNo: completeForm.finishedBatchNo || null
  });
  if (res.error) return;
  message.success('工单已完工');
  completeVisible.value = false;
  await load();
}

const scheduleVisible = ref(false);
const scheduleTarget = ref<ManufacturingRecord | null>(null);
const scheduleForm = reactive({ plannedStart: null as number | null, plannedEnd: null as number | null, priority: 5 });

function openSchedule(row: ManufacturingRecord) {
  scheduleTarget.value = row;
  scheduleForm.plannedStart = null;
  scheduleForm.plannedEnd = null;
  scheduleForm.priority = Number(row.priority || 5);
  scheduleVisible.value = true;
}

async function submitSchedule() {
  if (!scheduleTarget.value) return;
  const res = await scheduleWorkOrder(String(scheduleTarget.value.id), {
    plannedStart: dateString(scheduleForm.plannedStart),
    plannedEnd: dateString(scheduleForm.plannedEnd),
    priority: scheduleForm.priority
  });
  if (res.error) return;
  message.success('排产已更新');
  scheduleVisible.value = false;
  await load();
}

const costVisible = ref(false);
const costTarget = ref<ManufacturingRecord | null>(null);
const costForm = reactive({ materialCost: 0, laborCost: 0, overheadCost: 0 });

function openCost(row: ManufacturingRecord) {
  costTarget.value = row;
  costForm.materialCost = Number(row.material_cost || 0);
  costForm.laborCost = Number(row.labor_cost || 0);
  costForm.overheadCost = Number(row.overhead_cost || 0);
  costVisible.value = true;
}

async function submitCost() {
  if (!costTarget.value) return;
  const res = await workOrderCosts(String(costTarget.value.id), costForm);
  if (res.error) return;
  message.success('成本已保存');
  costVisible.value = false;
  await load();
}

const showBomModal = ref(false);
const bomSaving = ref(false);
const bomForm = reactive({
  code: '',
  productName: '',
  version: 'V1',
  componentName: '',
  quantity: 1
});

function openCreateBom() {
  bomForm.code = '';
  bomForm.productName = '';
  bomForm.version = 'V1';
  bomForm.componentName = '';
  bomForm.quantity = 1;
  showBomModal.value = true;
}

async function saveBom() {
  if (!bomForm.code || !bomForm.productName || !bomForm.componentName) {
    message.warning('BOM 编号、产品、物料必填');
    return;
  }
  bomSaving.value = true;
  const res = await createManufacturingBom({
    code: bomForm.code,
    productName: bomForm.productName,
    version: bomForm.version,
    items: [{ componentName: bomForm.componentName, quantity: bomForm.quantity }]
  });
  bomSaving.value = false;
  if (res.error) return;
  message.success('BOM 已创建');
  showBomModal.value = false;
  await load();
}

async function activateBom(row: ManufacturingRecord) {
  const res = await activateManufacturingBom(String(row.id));
  if (!res.error) {
    message.success('BOM 已启用');
    await load();
  }
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NTabs v-model:value="tab" type="line">
        <NTabPane name="orders" tab="生产工单">
          <div class="mb-12px flex justify-end">
            <NButton v-if="has('mfg:workorder:create')" type="primary" @click="openCreateOrder">新增工单</NButton>
          </div>
          <NDataTable
            :columns="orderColumns"
            :data="orders"
            :loading="loading"
            :row-key="row => row.id"
            :pagination="false"
            :scroll-x="1500"
          />
        </NTabPane>
        <NTabPane name="boms" tab="BOM">
          <div class="mb-12px flex justify-end">
            <NButton v-if="has('mfg:bom:manage')" type="primary" @click="openCreateBom">新增 BOM</NButton>
          </div>
          <NDataTable
            :columns="bomColumns"
            :data="boms"
            :loading="loading"
            :row-key="row => row.id"
            :pagination="false"
          />
        </NTabPane>
      </NTabs>
    </NCard>

    <NModal v-model:show="showOrderModal" preset="card" title="新增生产工单" style="width: 560px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="BOM" required>
          <NSelect
            v-model:value="orderForm.bomId"
            :options="activeBomOptions"
            filterable
            placeholder="选择已启用 BOM"
          />
        </NFormItem>
        <NFormItem label="生产仓库" required>
          <NSelect
            v-model:value="orderForm.warehouseId"
            :options="warehouseOptions"
            filterable
            placeholder="选择生产仓库"
          />
        </NFormItem>
        <NFormItem label="计划数量" required>
          <NInputNumber v-model:value="orderForm.plannedQuantity" class="w-full" :min="0.0001" />
        </NFormItem>
        <NFormItem label="计划开始">
          <NDatePicker v-model:value="orderForm.plannedStart" type="date" class="w-full" />
        </NFormItem>
        <NFormItem label="计划结束">
          <NDatePicker v-model:value="orderForm.plannedEnd" type="date" class="w-full" />
        </NFormItem>
        <NFormItem label="优先级">
          <NInputNumber v-model:value="orderForm.priority" class="w-full" :min="1" :max="9" />
        </NFormItem>
        <NFormItem label="备注"><NInput v-model:value="orderForm.remark" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="showOrderModal = false">取消</NButton>
          <NButton type="primary" :loading="orderSaving" @click="saveOrder">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="completeVisible" preset="card" title="工单完工" style="width: 480px">
      <NForm label-placement="left" label-width="100">
        <NFormItem label="完工数量">
          <NInputNumber v-model:value="completeForm.completedQuantity" class="w-full" :min="0.0001" />
        </NFormItem>
        <NFormItem label="来源批次"><NInput v-model:value="completeForm.sourceBatchNo" /></NFormItem>
        <NFormItem label="成品批次"><NInput v-model:value="completeForm.finishedBatchNo" /></NFormItem>
        <NAlert type="info" :bordered="false">填写来源与成品批次后，完工自动写入工单批次关联与库存批次关联。</NAlert>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="completeVisible = false">取消</NButton>
          <NButton type="primary" @click="submitComplete">确认完工</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="scheduleVisible" preset="card" title="排产" style="width: 480px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="计划开始">
          <NDatePicker v-model:value="scheduleForm.plannedStart" type="date" class="w-full" />
        </NFormItem>
        <NFormItem label="计划结束">
          <NDatePicker v-model:value="scheduleForm.plannedEnd" type="date" class="w-full" />
        </NFormItem>
        <NFormItem label="优先级">
          <NInputNumber v-model:value="scheduleForm.priority" class="w-full" :min="1" :max="9" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="scheduleVisible = false">取消</NButton>
          <NButton type="primary" @click="submitSchedule">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="costVisible" preset="card" title="成本归集" style="width: 480px">
      <NForm label-placement="left" label-width="100">
        <NFormItem label="材料成本">
          <NInputNumber v-model:value="costForm.materialCost" class="w-full" :min="0" />
        </NFormItem>
        <NFormItem label="人工成本">
          <NInputNumber v-model:value="costForm.laborCost" class="w-full" :min="0" />
        </NFormItem>
        <NFormItem label="制造费用">
          <NInputNumber v-model:value="costForm.overheadCost" class="w-full" :min="0" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="costVisible = false">取消</NButton>
          <NButton type="primary" @click="submitCost">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="showBomModal" preset="card" title="新增 BOM" style="width: 520px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="BOM 编号" required><NInput v-model:value="bomForm.code" /></NFormItem>
        <NFormItem label="产品名称" required><NInput v-model:value="bomForm.productName" /></NFormItem>
        <NFormItem label="版本"><NInput v-model:value="bomForm.version" /></NFormItem>
        <NFormItem label="物料名称" required><NInput v-model:value="bomForm.componentName" /></NFormItem>
        <NFormItem label="用量">
          <NInputNumber v-model:value="bomForm.quantity" class="w-full" :min="0.0001" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="showBomModal = false">取消</NButton>
          <NButton type="primary" :loading="bomSaving" @click="saveBom">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
