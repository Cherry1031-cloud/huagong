<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  createCommissionRule,
  deleteCommissionRule,
  fetchCommissionRulePage,
  updateCommissionRule
} from '@/service/api';
import type { CommissionRule, CommissionRulePayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'PerformanceCommissionRule'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const rows = ref<CommissionRule[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '' });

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

const columns: DataTableColumns<CommissionRule> = [
  { title: '规则名称', key: 'name', minWidth: 180 },
  {
    title: '毛利区间',
    key: 'range',
    minWidth: 200,
    render: row =>
      `${money(row.minProfit)} ~ ${row.maxProfit === null || row.maxProfit === undefined ? '以上' : money(row.maxProfit)}`
  },
  { title: '提成比例', key: 'rate', width: 130, render: row => percent(row.rate) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'error' },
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
                disabled: !has('hr:salary:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('hr:salary:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该提成规则？'
              }
            )
          ]
        }
      )
  }
];

interface RuleForm {
  id: string;
  name: string;
  minProfit: number;
  maxProfit: number | null;
  ratePercent: number;
  status: number;
  remark: string;
}

function emptyForm(): RuleForm {
  return { id: '', name: '', minProfit: 0, maxProfit: null, ratePercent: 3, status: 1, remark: '' };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<RuleForm>(emptyForm());

async function load() {
  loading.value = true;
  const { data, error } = await fetchCommissionRulePage({
    current: query.current,
    size: query.size,
    keyword: query.keyword || undefined
  });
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

function openEdit(row: CommissionRule) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    minProfit: Number(row.minProfit || 0),
    maxProfit: row.maxProfit === null || row.maxProfit === undefined ? null : Number(row.maxProfit),
    ratePercent: Number(row.rate || 0) * 100,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name) {
    message.error('规则名称必填');
    return;
  }
  if (form.ratePercent < 0 || form.ratePercent > 100) {
    message.error('提成比例应在 0-100% 之间');
    return;
  }
  const payload: CommissionRulePayload = {
    name: form.name,
    minProfit: form.minProfit,
    maxProfit: form.maxProfit,
    rate: form.ratePercent / 100,
    status: form.status,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateCommissionRule(form.id, payload) : await createCommissionRule(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: CommissionRule) {
  const res = await deleteCommissionRule(row.id);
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
        <NInput v-model:value="query.keyword" class="w-240px" placeholder="规则名称" clearable @keyup.enter="search" />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增规则</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1000"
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
      :title="editing ? '编辑提成规则' : '新增提成规则'"
      style="width: 560px"
    >
      <NForm label-placement="left" label-width="100">
        <NFormItem label="规则名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="毛利下限">
              <NInputNumber v-model:value="form.minProfit" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="毛利上限">
              <NInputNumber v-model:value="form.maxProfit" class="w-full" :min="0" :precision="2" clearable />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="提成比例">
          <NInputNumber v-model:value="form.ratePercent" class="w-full" :min="0" :max="100" :precision="2">
            <template #suffix>%</template>
          </NInputNumber>
        </NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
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
