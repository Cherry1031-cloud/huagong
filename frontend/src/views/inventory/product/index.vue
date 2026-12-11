<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { createProduct, deleteProduct, fetchProductPage, updateProduct } from '@/service/api';
import type { Product, ProductPayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import ExcelImport from '@/components/custom/excel-import.vue';

defineOptions({
  name: 'InvProduct'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const rows = ref<Product[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', status: null as number | null });

const statusOptions: SelectOption[] = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<Product> = [
  { title: '产品编号', key: 'code', width: 120 },
  { title: '产品名称', key: 'name', minWidth: 180 },
  { title: '规格', key: 'spec', width: 120 },
  { title: '分类', key: 'category', width: 110 },
  { title: '单位', key: 'unit', width: 80 },
  { title: '温区', key: 'storageZone', width: 90, render: row => row.storageZone || '不限' },
  { title: '危化', key: 'hazardFlag', width: 80, render: row => (row.hazardFlag === 1 ? '是' : '否') },
  { title: '采购价', key: 'purchasePrice', width: 110, render: row => money(row.purchasePrice) },
  { title: '销售价', key: 'salePrice', width: 110, render: row => money(row.salePrice) },
  { title: '安全库存', key: 'safetyStock', width: 110, render: row => money(row.safetyStock) },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'error' },
        { default: () => (row.status === 1 ? '正常' : '停用') }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 150,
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
                disabled: !has('inv:product:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('inv:product:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该产品？'
              }
            )
          ]
        }
      )
  }
];

interface ProductForm {
  id: string;
  name: string;
  spec: string;
  category: string;
  unit: string;
  barcode: string;
  storageZone: string;
  hazardFlag: number;
  purchasePrice: number;
  salePrice: number;
  safetyStock: number;
  status: number;
  remark: string;
}

function emptyForm(): ProductForm {
  return {
    id: '',
    name: '',
    spec: '',
    category: '',
    unit: '',
    barcode: '',
    storageZone: '',
    hazardFlag: 0,
    purchasePrice: 0,
    salePrice: 0,
    safetyStock: 0,
    status: 1,
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<ProductForm>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: number } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status !== null) params.status = query.status;
  const { data, error } = await fetchProductPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.status = null;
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

function openEdit(row: Product) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    spec: row.spec || '',
    category: row.category || '',
    unit: row.unit || '',
    barcode: row.barcode || '',
    storageZone: row.storageZone || '',
    hazardFlag: row.hazardFlag || 0,
    purchasePrice: row.purchasePrice || 0,
    salePrice: row.salePrice || 0,
    safetyStock: row.safetyStock || 0,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name) {
    message.error('产品名称必填');
    return;
  }
  saving.value = true;
  const payload: ProductPayload = {
    name: form.name,
    spec: form.spec || null,
    category: form.category || null,
    unit: form.unit || null,
    barcode: form.barcode || null,
    storageZone: form.storageZone || null,
    hazardFlag: form.hazardFlag,
    purchasePrice: form.purchasePrice,
    salePrice: form.salePrice,
    safetyStock: form.safetyStock,
    status: form.status,
    remark: form.remark || null
  };
  const res = editing.value ? await updateProduct(form.id, payload) : await createProduct(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: Product) {
  const res = await deleteProduct(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="产品名称 / 编号 / 规格 / 条码"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <ExcelImport type="products" title="产品" @success="load" />
        <NButton v-if="has('inv:product:create')" type="primary" @click="openCreate">新增产品</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1390"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑产品' : '新增产品'" style="width: 680px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="产品名称" required><NInput v-model:value="form.name" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="规格"><NInput v-model:value="form.spec" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="分类"><NInput v-model:value="form.category" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="单位"><NInput v-model:value="form.unit" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="条码"><NInput v-model:value="form.barcode" /></NFormItem>
            <NFormItem label="温区要求">
              <NSelect
                v-model:value="form.storageZone"
                clearable
                placeholder="不限"
                :options="[
                  { label: '常温', value: 'NORMAL' },
                  { label: '冷藏', value: 'COLD' },
                  { label: '冷冻', value: 'FROZEN' },
                  { label: '控温', value: 'CONTROLLED' }
                ]"
              />
            </NFormItem>
            <NFormItem label="危化品">
              <NSelect
                v-model:value="form.hazardFlag"
                :options="[
                  { label: '否', value: 0 },
                  { label: '是', value: 1 }
                ]"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="采购价">
              <NInputNumber v-model:value="form.purchasePrice" :min="0" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="销售价">
              <NInputNumber v-model:value="form.salePrice" :min="0" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="安全库存">
              <NInputNumber v-model:value="form.safetyStock" :min="0" class="w-full" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>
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
