<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import { createCurrency, deleteCurrency, fetchCurrencyPage, updateCurrency } from '@/service/api';
import type { CurrencyPayload, CurrencyView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'FinanceCurrencies'
});

const message = useMessage();
const { has } = usePermission();
const statusOptions = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<CurrencyView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 20, keyword: '' });

function rate(value: number | null | undefined) {
  return Number(value || 0).toFixed(6);
}

const columns: DataTableColumns<CurrencyView> = [
  { title: '币种编码', key: 'code', width: 110 },
  { title: '币种名称', key: 'name', width: 140 },
  { title: '符号', key: 'symbol', width: 80, render: row => row.symbol || '-' },
  { title: '对本位币汇率', key: 'rateToBase', width: 150, render: row => rate(row.rateToBase) },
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
  { title: '备注', key: 'remark', minWidth: 180, render: row => row.remark || '-' },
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
                disabled: !has('fin:currency:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('fin:currency:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '本位币不能删除，确认删除该币种？'
              }
            )
          ]
        }
      )
  }
];

interface Form {
  id: string;
  code: string;
  name: string;
  symbol: string;
  rateToBase: number;
  status: number;
  remark: string;
}

function emptyForm(): Form {
  return { id: '', code: '', name: '', symbol: '', rateToBase: 1, status: 1, remark: '' };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  const { data, error } = await fetchCurrencyPage(params);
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

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: CurrencyView) {
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    symbol: row.symbol || '',
    rateToBase: row.rateToBase,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.code || !form.name) {
    message.error('请填写币种编码与名称');
    return;
  }
  const payload: CurrencyPayload = {
    code: form.code,
    name: form.name,
    symbol: form.symbol || null,
    rateToBase: Number(form.rateToBase || 1),
    status: form.status,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateCurrency(form.id, payload) : await createCurrency(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: CurrencyView) {
  const res = await deleteCurrency(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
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
          placeholder="币种编码 / 名称"
          clearable
          @keyup.enter="search"
        />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增币种</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="900"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          :page-sizes="[20, 50, 100]"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑币种' : '新增币种'" style="width: 520px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="币种编码" required><NInput v-model:value="form.code" placeholder="如 USD" /></NFormItem>
        <NFormItem label="币种名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NFormItem label="符号"><NInput v-model:value="form.symbol" /></NFormItem>
        <NFormItem label="对本位币汇率">
          <NInputNumber v-model:value="form.rateToBase" class="w-full" :min="0.000001" :precision="6" />
        </NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
        <div class="text-12px text-gray-500">本位币 CNY 汇率固定为 1；合同/发票按币种与汇率折算本位币金额。</div>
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
