<script setup lang="ts">
import { computed, h, onMounted, ref, onActivated } from 'vue';
import {
  NButton,
  NCard,
  NDataTable,
  NInput,
  NInputNumber,
  NModal,
  NSelect,
  NTab,
  NTabs,
  NTag,
  useMessage
} from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { inventoryBizLabel } from '@/utils/biz-label';
import {
  createBatchLink,
  fetchBatchTrace,
  fetchProductPage,
  fetchSerialTrace,
  fetchWarehousePage
} from '@/service/api';
import type {
  BatchTraceBatch,
  BatchTraceEvent,
  BatchTraceLink,
  Product,
  SerialTraceView,
  Warehouse
} from '@/service/api';

defineOptions({
  name: 'InventoryTrace'
});

const message = useMessage();
const mode = ref<'batch' | 'serial'>('batch');
const loading = ref(false);
const batchNo = ref('');
const productId = ref<string | null>(null);
const warehouseId = ref<string | null>(null);
const batches = ref<BatchTraceBatch[]>([]);
const events = ref<BatchTraceEvent[]>([]);
const links = ref<BatchTraceLink[]>([]);
const linkVisible = ref(false);
const linkSaving = ref(false);
const linkForm = ref({
  sourceProductId: null as string | null,
  sourceBatchNo: '',
  targetProductId: null as string | null,
  targetBatchNo: '',
  quantity: 1 as number | null,
  remark: ''
});
const eventRows = computed(() => events.value.map((event, index) => ({ ...event, __index: index })));
const products = ref<Product[]>([]);
const warehouses = ref<Warehouse[]>([]);

const serialNo = ref('');
const serialLoading = ref(false);
const serial = ref<SerialTraceView | null>(null);

const productOptions = computed<SelectOption[]>(() =>
  products.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

const batchColumns: DataTableColumns<BatchTraceBatch> = [
  { title: '产品', key: 'productName', minWidth: 160 },
  { title: '仓库', key: 'warehouseName', minWidth: 140 },
  { title: '批号', key: 'batchNo', width: 120 },
  { title: '生产日期', key: 'productionDate', width: 120, render: row => row.productionDate || '-' },
  { title: '到期日期', key: 'expiryDate', width: 120, render: row => row.expiryDate || '-' },
  {
    title: '当前数量',
    key: 'quantity',
    width: 120,
    render: row =>
      Number(row.quantity || 0)
        .toFixed(4)
        .replace(/\.?0+$/, '')
  }
];

const eventColumns: DataTableColumns<BatchTraceEvent> = [
  {
    title: '方向',
    key: 'direction',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.direction === 'IN' ? 'success' : 'warning' },
        {
          default: () => (row.direction === 'IN' ? '入库' : '出库')
        }
      )
  },
  { title: '数量', key: 'quantity', width: 110 },
  { title: '业务类型', key: 'bizType', width: 150, render: row => inventoryBizLabel(row.bizType) },
  { title: '业务单号', key: 'bizNo', width: 150, render: row => row.bizNo || '-' },
  { title: '往来单位', key: 'party', minWidth: 150, render: row => row.party || '-' },
  { title: '仓库', key: 'warehouseName', width: 130 },
  {
    title: '时间',
    key: 'occurredAt',
    width: 180,
    render: row => (row.occurredAt ? dayjs(row.occurredAt).format('YYYY-MM-DD HH:mm:ss') : '-')
  }
];

interface SerialEventRow {
  type: string;
  code: string | null;
  date: string | null;
  party: string | null;
  time: string | null;
}

const serialEvents = computed<SerialEventRow[]>(() => {
  if (!serial.value) return [];
  const rows: SerialEventRow[] = [
    {
      type: '入库',
      code: serial.value.stockInCode,
      date: serial.value.stockInDate,
      party: null,
      time: serial.value.inboundAt
    }
  ];
  if (serial.value.stockOutCode || serial.value.outboundAt) {
    rows.push({
      type: '出库',
      code: serial.value.stockOutCode,
      date: serial.value.stockOutDate,
      party: serial.value.customerName,
      time: serial.value.outboundAt
    });
  }
  return rows;
});

const linkColumns: DataTableColumns<BatchTraceLink> = [
  {
    title: '源批次',
    key: 'source',
    minWidth: 220,
    render: row => `${row.sourceProductName}（${row.sourceProductCode}） / ${row.sourceBatchNo}`
  },
  {
    title: '成品批次',
    key: 'target',
    minWidth: 220,
    render: row => `${row.targetProductName}（${row.targetProductCode}） / ${row.targetBatchNo}`
  },
  { title: '数量', key: 'quantity', width: 110 },
  { title: '备注', key: 'remark', minWidth: 140, render: row => row.remark || '-' }
];

const serialEventColumns: DataTableColumns<SerialEventRow> = [
  { title: '环节', key: 'type', width: 100 },
  { title: '业务单号', key: 'code', width: 160, render: row => row.code || '-' },
  { title: '业务日期', key: 'date', width: 120, render: row => row.date || '-' },
  { title: '往来单位', key: 'party', minWidth: 160, render: row => row.party || '-' },
  {
    title: '时间',
    key: 'time',
    width: 180,
    render: row => (row.time ? dayjs(row.time).format('YYYY-MM-DD HH:mm:ss') : '-')
  }
];

async function loadOptions() {
  const [productRes, warehouseRes] = await Promise.all([
    fetchProductPage({ current: 1, size: 200, status: 1 }),
    fetchWarehousePage({ current: 1, size: 200 })
  ]);
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data.records;
}

async function search() {
  if (!batchNo.value.trim()) {
    message.warning('请输入批号');
    return;
  }
  loading.value = true;
  const { data, error } = await fetchBatchTrace({
    batchNo: batchNo.value.trim(),
    productId: productId.value || undefined,
    warehouseId: warehouseId.value || undefined
  });
  loading.value = false;
  if (error) {
    batches.value = [];
    events.value = [];
    links.value = [];
    message.error('未找到该批号的追溯记录');
    return;
  }
  batches.value = data.batches || [];
  events.value = data.events || [];
  links.value = data.links || [];
}

function openLink() {
  linkForm.value = {
    sourceProductId: null,
    sourceBatchNo: '',
    targetProductId: null,
    targetBatchNo: batchNo.value.trim(),
    quantity: 1,
    remark: ''
  };
  linkVisible.value = true;
}

async function submitLink() {
  const form = linkForm.value;
  if (!form.sourceProductId || !form.targetProductId || !form.sourceBatchNo.trim() || !form.targetBatchNo.trim()) {
    message.error('请填写源产品、源批号、成品产品和成品批号');
    return;
  }
  linkSaving.value = true;
  const { error } = await createBatchLink({
    sourceProductId: form.sourceProductId,
    sourceBatchNo: form.sourceBatchNo.trim(),
    targetProductId: form.targetProductId,
    targetBatchNo: form.targetBatchNo.trim(),
    quantity: Number(form.quantity || 0),
    remark: form.remark || null
  });
  linkSaving.value = false;
  if (error) return;
  message.success('批次关联已登记');
  linkVisible.value = false;
  if (batchNo.value.trim()) await search();
}

async function searchSerial() {
  if (!serialNo.value.trim()) {
    message.warning('请输入序列号');
    return;
  }
  serialLoading.value = true;
  const { data, error } = await fetchSerialTrace({ serialNo: serialNo.value.trim() });
  serialLoading.value = false;
  if (error) {
    serial.value = null;
    message.error('未找到该序列号的追溯记录');
    return;
  }
  serial.value = data;
}

onActivated(() => {
  void loadOptions();
});

onMounted(loadOptions);
</script>

<template>
  <div class="inventory-trace p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px">
        <div class="text-16px font-600">库存追溯</div>
        <div class="mt-4px text-12px text-gray-500">
          批号追溯库存分布与出入库流水；序列号追溯单件入库、出库及客户流向
        </div>
      </div>

      <NTabs v-model:value="mode" type="line" animated>
        <NTab name="batch" tab="批次追溯" />
        <NTab name="serial" tab="序列号追溯" />
      </NTabs>

      <div v-if="mode === 'batch'" class="mt-16px">
        <div class="mb-16px flex flex-wrap items-end gap-12px">
          <div class="w-220px">
            <div class="mb-4px text-12px text-gray-500">批号</div>
            <NInput v-model:value="batchNo" placeholder="输入批号" @keyup.enter="search" />
          </div>
          <div class="w-220px">
            <div class="mb-4px text-12px text-gray-500">产品（可选）</div>
            <NSelect v-model:value="productId" :options="productOptions" clearable filterable />
          </div>
          <div class="w-220px">
            <div class="mb-4px text-12px text-gray-500">仓库（可选）</div>
            <NSelect v-model:value="warehouseId" :options="warehouseOptions" clearable filterable />
          </div>
          <NButton type="primary" :loading="loading" @click="search">查询</NButton>
          <NButton secondary @click="openLink">登记批次关联</NButton>
        </div>

        <div v-if="batches.length" class="mb-16px">
          <div class="mb-8px text-14px font-500">当前库存</div>
          <NDataTable
            :columns="batchColumns"
            :data="batches"
            :row-key="row => `${row.productId}-${row.warehouseId}`"
            :pagination="false"
          />
        </div>

        <div v-if="events.length">
          <div class="mb-8px text-14px font-500">出入库流水</div>
          <NDataTable :columns="eventColumns" :data="eventRows" :row-key="row => row.__index" :pagination="false" />
        </div>

        <div v-if="links.length" class="mt-16px">
          <div class="mb-8px text-14px font-500">生产关联（源批次 → 成品批次）</div>
          <NDataTable
            :columns="linkColumns"
            :data="links"
            :row-key="row => `${row.sourceBatchNo}-${row.targetBatchNo}`"
            :pagination="false"
          />
        </div>
        <div v-if="!batches.length && !loading" class="py-48px text-center text-13px text-gray-400">
          输入批号后查询追溯记录
        </div>
      </div>

      <div v-else class="mt-16px">
        <div class="mb-16px flex flex-wrap items-end gap-12px">
          <div class="w-260px">
            <div class="mb-4px text-12px text-gray-500">序列号</div>
            <NInput v-model:value="serialNo" placeholder="输入序列号" @keyup.enter="searchSerial" />
          </div>
          <NButton type="primary" :loading="serialLoading" @click="searchSerial">查询</NButton>
        </div>

        <template v-if="serial">
          <div class="mb-16px grid grid-cols-4 gap-12px">
            <div class="rounded-8px bg-gray-50 p-12px">
              <div class="text-12px text-gray-500">产品</div>
              <div class="mt-4px text-14px font-500">{{ serial.productName }}（{{ serial.productCode }}）</div>
            </div>
            <div class="rounded-8px bg-gray-50 p-12px">
              <div class="text-12px text-gray-500">仓库</div>
              <div class="mt-4px text-14px font-500">{{ serial.warehouseName }}（{{ serial.warehouseCode }}）</div>
            </div>
            <div class="rounded-8px bg-gray-50 p-12px">
              <div class="text-12px text-gray-500">批号</div>
              <div class="mt-4px text-14px font-500">{{ serial.batchNo || '-' }}</div>
            </div>
            <div class="rounded-8px bg-gray-50 p-12px">
              <div class="text-12px text-gray-500">状态</div>
              <div class="mt-4px">
                <NTag :type="serial.status === 'IN_STOCK' ? 'success' : 'warning'">
                  {{ serial.status === 'IN_STOCK' ? '在库' : '已出库' }}
                </NTag>
              </div>
            </div>
          </div>
          <div class="mb-8px text-14px font-500">流转记录</div>
          <NDataTable
            :columns="serialEventColumns"
            :data="serialEvents"
            :row-key="row => row.type"
            :pagination="false"
          />
        </template>
        <div v-else-if="!serialLoading" class="py-48px text-center text-13px text-gray-400">
          输入序列号后查询追溯记录
        </div>
      </div>
    </NCard>

    <NModal v-model:show="linkVisible" preset="card" title="登记批次关联" class="w-520px">
      <div class="grid gap-12px">
        <div>
          <div class="mb-4px text-12px text-gray-500">源产品（原料/半成品）</div>
          <NSelect
            v-model:value="linkForm.sourceProductId"
            :options="productOptions"
            filterable
            placeholder="选择源产品"
          />
        </div>
        <div>
          <div class="mb-4px text-12px text-gray-500">源批号</div>
          <NInput v-model:value="linkForm.sourceBatchNo" placeholder="输入源批号" />
        </div>
        <div>
          <div class="mb-4px text-12px text-gray-500">成品产品</div>
          <NSelect
            v-model:value="linkForm.targetProductId"
            :options="productOptions"
            filterable
            placeholder="选择成品"
          />
        </div>
        <div>
          <div class="mb-4px text-12px text-gray-500">成品批号</div>
          <NInput v-model:value="linkForm.targetBatchNo" placeholder="输入成品批号" />
        </div>
        <div>
          <div class="mb-4px text-12px text-gray-500">产出数量</div>
          <NInputNumber v-model:value="linkForm.quantity" class="w-full" :min="0.0001" :precision="4" />
        </div>
        <div>
          <div class="mb-4px text-12px text-gray-500">备注</div>
          <NInput v-model:value="linkForm.remark" placeholder="备注（可选）" />
        </div>
      </div>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="linkVisible = false">取消</NButton>
          <NButton type="primary" :loading="linkSaving" @click="submitLink">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
