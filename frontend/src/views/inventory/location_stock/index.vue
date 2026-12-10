<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NButton, NCard, NDataTable, NFormItem, NInputNumber, NModal, NSelect, NSpace, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  fetchLocationPage,
  fetchLocationStock,
  fetchProductPage,
  fetchWarehousePage,
  moveLocationStock,
  pickLocationStock,
  upbinLocationStock
} from '@/service/api';
import type { InventoryLocation, LocationStockRow, Product, Warehouse } from '@/service/api';

defineOptions({
  name: 'InventoryLocationStock'
});

const message = useMessage();
const loading = ref(false);
const warehouseId = ref<string | null>(null);
const locationId = ref<string | null>(null);
const rows = ref<LocationStockRow[]>([]);
const warehouses = ref<Warehouse[]>([]);
const locations = ref<InventoryLocation[]>([]);
const products = ref<Product[]>([]);

type ActionMode = 'upbin' | 'pick' | 'move';
const actionVisible = ref(false);
const actionSaving = ref(false);
const actionMode = ref<ActionMode>('upbin');
const actionForm = reactive({
  productId: null as string | null,
  warehouseId: null as string | null,
  fromLocationId: null as string | null,
  toLocationId: null as string | null,
  quantity: 1 as number | null,
  remark: ''
});

const actionTitle = computed(() => {
  if (actionMode.value === 'upbin') return '上架';
  if (actionMode.value === 'pick') return '拣货';
  return '移库';
});

const warehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const locationOptions = computed<SelectOption[]>(() =>
  locations.value
    .filter(item => !warehouseId.value || item.warehouseId === warehouseId.value)
    .map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const formWarehouseOptions = computed<SelectOption[]>(() =>
  warehouses.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const formLocationOptions = computed<SelectOption[]>(() =>
  locations.value
    .filter(item => !actionForm.warehouseId || item.warehouseId === actionForm.warehouseId)
    .map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const productOptions = computed<SelectOption[]>(() =>
  products.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);

const columns = computed<DataTableColumns<LocationStockRow>>(() => [
  { title: '仓库', key: 'warehouseName', minWidth: 150 },
  { title: '库位', key: 'locationName', minWidth: 150 },
  { title: '产品编码', key: 'productCode', width: 130 },
  { title: '产品', key: 'productName', minWidth: 180 },
  {
    title: '数量',
    key: 'quantity',
    width: 130,
    render: row =>
      Number(row.quantity || 0)
        .toFixed(4)
        .replace(/\.?0+$/, '')
  },
  {
    title: '操作',
    key: 'actions',
    width: 160,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NButton,
              { size: 'small', text: true, type: 'primary', onClick: () => openPick(row) },
              { default: () => '拣货' }
            ),
            h(
              NButton,
              { size: 'small', text: true, type: 'primary', onClick: () => openMove(row) },
              { default: () => '移库' }
            )
          ]
        }
      )
  }
]);

async function loadOptions() {
  const [warehouseRes, locationRes, productRes] = await Promise.all([
    fetchWarehousePage({ current: 1, size: 200 }),
    fetchLocationPage({ current: 1, size: 200 }),
    fetchProductPage({ current: 1, size: 200, status: 1 })
  ]);
  if (!warehouseRes.error && warehouseRes.data) warehouses.value = warehouseRes.data.records;
  if (!locationRes.error && locationRes.data) locations.value = locationRes.data.records;
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchLocationStock({
    warehouseId: warehouseId.value || undefined,
    locationId: locationId.value || undefined
  });
  loading.value = false;
  if (error) {
    message.error('库位库存加载失败');
    return;
  }
  rows.value = data || [];
}

function onWarehouseChange() {
  if (!locationOptions.value.some(item => item.value === locationId.value)) {
    locationId.value = null;
  }
  load();
}

function resetAction() {
  actionForm.productId = null;
  actionForm.warehouseId = warehouseId.value;
  actionForm.fromLocationId = null;
  actionForm.toLocationId = null;
  actionForm.quantity = 1;
  actionForm.remark = '';
}

function openUpbin() {
  actionMode.value = 'upbin';
  resetAction();
  actionVisible.value = true;
}

function openPick(row: LocationStockRow) {
  actionMode.value = 'pick';
  resetAction();
  actionForm.productId = row.productId;
  actionForm.warehouseId = row.warehouseId;
  actionForm.fromLocationId = row.locationId;
  actionForm.quantity = Number(row.quantity) || 1;
  actionVisible.value = true;
}

function openMove(row: LocationStockRow) {
  actionMode.value = 'move';
  resetAction();
  actionForm.productId = row.productId;
  actionForm.warehouseId = row.warehouseId;
  actionForm.fromLocationId = row.locationId;
  actionForm.quantity = 1;
  actionVisible.value = true;
}

async function submitAction() {
  if (!actionForm.productId || !actionForm.warehouseId || !actionForm.quantity) {
    message.error('请填写产品和数量');
    return;
  }
  if (actionMode.value !== 'upbin' && !actionForm.fromLocationId) {
    message.error('请选择源库位');
    return;
  }
  if (actionMode.value !== 'pick' && !actionForm.toLocationId) {
    message.error('请选择目标库位');
    return;
  }
  const payload = {
    productId: actionForm.productId,
    warehouseId: actionForm.warehouseId,
    fromLocationId: actionForm.fromLocationId,
    toLocationId: actionForm.toLocationId,
    quantity: Number(actionForm.quantity),
    remark: actionForm.remark || null
  };
  actionSaving.value = true;
  const api =
    actionMode.value === 'upbin'
      ? upbinLocationStock
      : actionMode.value === 'pick'
        ? pickLocationStock
        : moveLocationStock;
  const { error } = await api(payload);
  actionSaving.value = false;
  if (error) return;
  message.success(`${actionTitle.value}成功`);
  actionVisible.value = false;
  await load();
}

onActivated(() => {
  void loadOptions();
});

onMounted(async () => {
  await loadOptions();
  load();
});
</script>

<template>
  <div class="location-stock p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px">
        <div class="text-16px font-600">库位库存</div>
        <div class="mt-4px text-12px text-gray-500">
          入库、出库、调拨、盘点确认后同步库位余额；支持上架、拣货与库位间移库
        </div>
      </div>
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NSelect
          v-model:value="warehouseId"
          :options="warehouseOptions"
          clearable
          filterable
          placeholder="全部仓库"
          class="w-220px"
          @update:value="onWarehouseChange"
        />
        <NSelect
          v-model:value="locationId"
          :options="locationOptions"
          clearable
          filterable
          placeholder="全部库位"
          class="w-220px"
          @update:value="load"
        />
        <NButton type="primary" @click="openUpbin">上架</NButton>
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => `${row.productId}-${row.warehouseId}-${row.locationId}`"
        :pagination="false"
        :scroll-x="980"
      />
    </NCard>

    <NModal v-model:show="actionVisible" preset="card" :title="actionTitle" class="w-480px">
      <div class="grid gap-12px">
        <NFormItem label="产品" required>
          <NSelect
            v-model:value="actionForm.productId"
            :options="productOptions"
            filterable
            :disabled="actionMode !== 'upbin'"
            placeholder="选择产品"
          />
        </NFormItem>
        <NFormItem label="仓库" required>
          <NSelect
            v-model:value="actionForm.warehouseId"
            :options="formWarehouseOptions"
            :disabled="actionMode !== 'upbin'"
            @update:value="actionForm.toLocationId = null"
          />
        </NFormItem>
        <NFormItem v-if="actionMode !== 'upbin'" label="源库位" required>
          <NSelect v-model:value="actionForm.fromLocationId" :options="formLocationOptions" disabled />
        </NFormItem>
        <NFormItem v-if="actionMode !== 'pick'" label="目标库位" required>
          <NSelect
            v-model:value="actionForm.toLocationId"
            :options="formLocationOptions.filter(item => item.value !== actionForm.fromLocationId)"
            placeholder="选择目标库位"
          />
        </NFormItem>
        <NFormItem label="数量" required>
          <NInputNumber v-model:value="actionForm.quantity" class="w-full" :min="0.0001" :precision="4" />
        </NFormItem>
      </div>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="actionVisible = false">取消</NButton>
          <NButton type="primary" :loading="actionSaving" @click="submitAction">确定</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
