<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, onActivated } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  createPricePolicy,
  deletePricePolicy,
  fetchCustomerPage,
  fetchPricePolicyPage,
  fetchProductPage,
  updatePricePolicy
} from '@/service/api';
import type { CustomerView, PricePolicyPayload, PricePolicyView, Product } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SalesPricePolicy'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const rows = ref<PricePolicyView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: 1 as number | null,
  customerId: null as string | null,
  productId: null as string | null
});

const customers = ref<CustomerView[]>([]);
const products = ref<Product[]>([]);
const customerOptions = computed<SelectOption[]>(() =>
  customers.value.map(item => ({ label: item.name, value: item.id }))
);
const productOptions = computed<SelectOption[]>(() =>
  products.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))
);
const statusOptions: SelectOption[] = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function percent(value: number | null | undefined) {
  return `${(Number(value || 0) * 100).toFixed(2)}%`;
}

function date(value: string | null) {
  return value || '-';
}

const columns: DataTableColumns<PricePolicyView> = [
  { title: '策略名称', key: 'name', minWidth: 160 },
  { title: '客户', key: 'customerName', width: 160, render: row => row.customerName || '全部客户' },
  { title: '产品', key: 'productName', width: 160, render: row => row.productName || '全部产品' },
  { title: '折扣率', key: 'discountRate', width: 100, render: row => percent(row.discountRate) },
  { title: '最小数量', key: 'minQuantity', width: 110, render: row => money(row.minQuantity) },
  { title: '优先级', key: 'priority', width: 90, render: row => row.priority ?? 0 },
  { title: '有效期', key: 'startDate', width: 200, render: row => `${date(row.startDate)} ~ ${date(row.endDate)}` },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'default' },
        { default: () => (row.status === 1 ? '启用' : '停用') }
      )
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
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('sal:price:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('sal:price:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该价格策略？'
              }
            )
          ]
        }
      )
  }
];

interface PolicyForm {
  id: string;
  name: string;
  customerId: string | null;
  productId: string | null;
  discountPercent: number;
  minQuantity: number;
  priority: number;
  dateRange: [number, number] | null;
  status: number;
  remark: string;
}

function emptyForm(): PolicyForm {
  return {
    id: '',
    name: '',
    customerId: null,
    productId: null,
    discountPercent: 0,
    minQuantity: 0,
    priority: 0,
    dateRange: null,
    status: 1,
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<PolicyForm>(emptyForm());

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    status?: number;
    customerId?: string;
    productId?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status !== null) params.status = query.status;
  if (query.customerId) params.customerId = query.customerId;
  if (query.productId) params.productId = query.productId;
  const { data, error } = await fetchPricePolicyPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadOptions() {
  const [customerRes, productRes] = await Promise.all([
    fetchCustomerPage({ current: 1, size: 200, status: 1 }),
    fetchProductPage({ current: 1, size: 200, status: 1 })
  ]);
  if (!customerRes.error && customerRes.data) customers.value = customerRes.data.records;
  if (!productRes.error && productRes.data) products.value = productRes.data.records;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.status = 1;
  query.customerId = null;
  query.productId = null;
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

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: PricePolicyView) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    customerId: row.customerId,
    productId: row.productId,
    discountPercent: Number(row.discountRate || 0) * 100,
    minQuantity: row.minQuantity,
    priority: row.priority,
    dateRange: row.startDate && row.endDate ? [dayjs(row.startDate).valueOf(), dayjs(row.endDate).valueOf()] : null,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name) {
    message.error('请填写策略名称');
    return;
  }
  const payload: PricePolicyPayload = {
    name: form.name,
    customerId: form.customerId,
    productId: form.productId,
    discountRate: Number(form.discountPercent || 0) / 100,
    minQuantity: Number(form.minQuantity || 0),
    priority: Number(form.priority || 0),
    startDate: form.dateRange ? dayjs(form.dateRange[0]).format('YYYY-MM-DD') : null,
    endDate: form.dateRange ? dayjs(form.dateRange[1]).format('YYYY-MM-DD') : null,
    status: form.status,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updatePricePolicy(form.id, payload) : await createPricePolicy(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: PricePolicyView) {
  const res = await deletePricePolicy(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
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
        <NInput v-model:value="query.keyword" class="w-240px" placeholder="策略名称" clearable @keyup.enter="search" />
        <NSelect
          v-model:value="query.customerId"
          class="w-200px"
          :options="customerOptions"
          placeholder="客户"
          clearable
        />
        <NSelect
          v-model:value="query.productId"
          class="w-220px"
          :options="productOptions"
          placeholder="产品"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton v-if="has('sal:price:create')" type="primary" @click="openCreate">新增策略</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1300"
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
      :title="editing ? '编辑价格策略' : '新增价格策略'"
      style="width: 680px"
    >
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="策略名称" required>
              <NInput v-model:value="form.name" placeholder="如：大客户八折" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="折扣率（%）">
              <NInputNumber v-model:value="form.discountPercent" class="w-full" :min="0" :max="100" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="客户">
              <NSelect
                v-model:value="form.customerId"
                :options="customerOptions"
                placeholder="留空为全部客户"
                clearable
                filterable
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="产品">
              <NSelect
                v-model:value="form.productId"
                :options="productOptions"
                placeholder="留空为全部产品"
                clearable
                filterable
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="最小数量">
              <NInputNumber v-model:value="form.minQuantity" class="w-full" :min="0" :precision="4" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="优先级">
              <NInputNumber v-model:value="form.priority" class="w-full" :min="0" :precision="0" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="有效期">
          <NDatePicker v-model:value="form.dateRange" type="daterange" class="w-full" clearable />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect v-model:value="form.status" :options="statusOptions" />
        </NFormItem>
        <NFormItem label="备注">
          <NInput v-model:value="form.remark" type="textarea" :rows="2" />
        </NFormItem>
        <div class="text-12px text-gray-500">
          匹配顺序：客户专属 → 优先级 → 最小数量；报价单选择产品后自动按有效策略取价。
        </div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
