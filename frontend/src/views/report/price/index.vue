<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NCard, NDataTable, NSelect, NStatistic, NTag } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { fetchProductPage, fetchProductPriceLedger } from '@/service/api';
import type { Product, ProductPriceEntry, ProductPriceLedger } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'ReportProductPrice'
});

const { has } = usePermission();
const canViewPurchaseCost = computed(() => has('pur:order:query'));
const loading = ref(false);
const ledger = ref<ProductPriceLedger | null>(null);
const products = ref<SelectOption[]>([]);

const query = reactive({
  productId: null as string | null,
  year: dayjs().year()
});

const yearOptions: SelectOption[] = Array.from({ length: 4 }, (_, index) => {
  const year = dayjs().year() - 2 + index;
  return { label: `${year} 年`, value: year };
});

const columns = computed<DataTableColumns<ProductPriceEntry>>(() => [
  { title: '日期', key: 'date', width: 110, render: row => row.date || '-' },
  ...(canViewPurchaseCost.value
    ? [
        {
          title: '类型',
          key: 'type',
          width: 90,
          render: (row: ProductPriceEntry) =>
            h(
              NTag,
              { size: 'small', type: row.type === 'PURCHASE' ? 'warning' : 'success' },
              { default: () => (row.type === 'PURCHASE' ? '采购' : '销售') }
            )
        }
      ]
    : []),
  { title: '单号', key: 'code', width: 150 },
  { title: '批次', key: 'batchNo', width: 120, render: row => row.batchNo || '-' },
  { title: '产品', key: 'productName', minWidth: 180, render: row => row.productName || '-' },
  {
    title: '数量',
    key: 'quantity',
    width: 110,
    render: row => Number(row.quantity || 0).toFixed(2)
  },
  {
    title: '单价',
    key: 'unitPrice',
    width: 120,
    render: row => Number(row.unitPrice || 0).toFixed(2)
  },
  {
    title: '金额',
    key: 'amount',
    width: 140,
    render: row => Number(row.amount || 0).toFixed(2)
  }
]);

const summary = computed(() => ledger.value?.summary);

async function load() {
  loading.value = true;
  const params: { productId?: string; year?: number } = { year: query.year };
  if (query.productId) params.productId = query.productId;
  const { data, error } = await fetchProductPriceLedger(params);
  loading.value = false;
  if (error || !data) return;
  ledger.value = data;
}

async function loadProducts() {
  const { data, error } = await fetchProductPage({ current: 1, size: 200, status: 1 });
  if (error || !data) return;
  products.value = (data.records || []).map((product: Product) => ({
    label: `${product.name || product.code || product.id}`,
    value: product.id
  }));
}

onActivated(() => {
  void loadProducts();
});

onMounted(async () => {
  await Promise.all([loadProducts(), load()]);
});
</script>

<template>
  <div class="flex-col-stretch gap-16px">
    <NCard :bordered="false" size="small" class="card-wrapper">
      <div class="flex flex-wrap items-center gap-12px">
        <NSelect
          v-model:value="query.productId"
          class="w-260px"
          :options="products"
          placeholder="全部产品"
          filterable
          clearable
          @update:value="load"
        />
        <NSelect v-model:value="query.year" class="w-130px" :options="yearOptions" @update:value="load" />
        <span class="text-12px text-gray-500">
          {{ canViewPurchaseCost ? '按入库/出库单据的批次与单价统计，均价为金额÷数量' : '展示产品销售成交价格台账（不含采购进价成本）' }}
        </span>
      </div>
    </NCard>

    <div class="grid grid-cols-2 gap-12px md:grid-cols-3" :class="canViewPurchaseCost ? 'xl:grid-cols-6' : ''">
      <template v-if="canViewPurchaseCost">
        <NCard :bordered="false" size="small" class="card-wrapper">
          <NStatistic label="采购数量" :value="`${Number(summary?.purchaseQuantity || 0).toFixed(2)}`" />
        </NCard>
        <NCard :bordered="false" size="small" class="card-wrapper">
          <NStatistic label="采购金额" :value="`¥${Number(summary?.purchaseAmount || 0).toFixed(2)}`" />
        </NCard>
        <NCard :bordered="false" size="small" class="card-wrapper">
          <NStatistic label="采购均价" :value="`¥${Number(summary?.purchaseAverage || 0).toFixed(2)}`" />
        </NCard>
      </template>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="销售数量" :value="`${Number(summary?.saleQuantity || 0).toFixed(2)}`" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="销售金额" :value="`¥${Number(summary?.saleAmount || 0).toFixed(2)}`" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="销售均价" :value="`¥${Number(summary?.saleAverage || 0).toFixed(2)}`" />
      </NCard>
    </div>

    <NDataTable
      :columns="columns"

      :data="ledger?.entries || []"
      :loading="loading"
      :row-key="(row: ProductPriceEntry) => `${row.type}-${row.id}`"
      :pagination="{ pageSize: 20 }"
    />
  </div>
</template>
