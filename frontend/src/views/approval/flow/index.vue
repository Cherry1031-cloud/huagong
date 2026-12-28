<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { createFlow, deleteFlow, fetchAllRoles, fetchFlowPage, testApprovalCondition, updateFlow } from '@/service/api';
import type { FlowPayload, FlowView, Role } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'ApprovalFlow'
});

const message = useMessage();
const { has } = usePermission();
const testPayload = ref('');

const bizLabels: Record<string, string> = {
  PURCHASE_ORDER: '采购订单',
  PURCHASE_RETURN: '采购退货审批',
  PAYABLE_PAYMENT: '付款审批',
  RECEIVABLE_RECEIVE: '收款审批',
  CONTRACT: '合同提交审批',
  CONTRACT_DISCOUNT: '合同折扣审批',
  QUOTATION: '报价审批',
  SALES_RETURN: '销售退货审批',
  EXPENSE_REIMBURSEMENT: '费用报销审批',
  LEAVE_REQUEST: '请假申请',
  ATTENDANCE_APPLY: '考勤申请',
  PERFORMANCE: '绩效审批',
  STOCKTAKE: '盘点审批'
};

const bizOptions: SelectOption[] = Object.entries(bizLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<FlowView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10 });
const roles = ref<Role[]>([]);
const roleOptions = computed<SelectOption[]>(() =>
  roles.value.map(role => ({ label: `${role.name}（${role.code}）`, value: role.code }))
);

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const modeOptions: SelectOption[] = [
  { label: '或签（任一人）', value: 'ANY' },
  { label: '会签（全部人）', value: 'ALL' },
  { label: '会签（按比例）', value: 'RATIO' },
  { label: '会签（指定人数）', value: 'COUNT' }
];

const modeLabel: Record<string, string> = {
  ANY: '或签',
  ALL: '会签',
  RATIO: '比例会签',
  COUNT: '人数会签'
};

const conditionOptions: SelectOption[] = [
  { label: '总是执行', value: 'ALWAYS' },
  { label: '金额 ≥', value: 'GTE' },
  { label: '金额 >', value: 'GT' },
  { label: '金额 ≤', value: 'LTE' },
  { label: '金额 <', value: 'LT' },
  { label: '金额 =', value: 'EQ' },
  { label: '金额 ≠', value: 'NE' }
];

function conditionLabel(operator: string | null, amount: number | null, expression: string | null) {
  if (expression) return `（${expression}）`;
  if (!operator || operator === 'ALWAYS') return '';
  const label = conditionOptions.find(item => item.value === operator)?.label || operator;
  return `（${label} ${money(amount)}）`;
}

const columns: DataTableColumns<FlowView> = [
  { title: '流程名称', key: 'name', minWidth: 180 },
  {
    title: '业务类型',
    key: 'bizType',
    width: 120,
    render: row => bizLabels[row.bizType] || row.bizType
  },
  { title: '金额阈值', key: 'minAmount', width: 120, render: row => money(row.minAmount) },
  {
    title: '审批步骤',
    key: 'steps',
    minWidth: 220,
    render: row =>
      row.steps
        .map(
          step =>
            `${step.stepNo}. ${step.roleName || step.roleCode}［${modeLabel[step.approvalMode || 'ANY'] || '或签'}］${conditionLabel(
              step.conditionOperator,
              step.conditionAmount,
              step.conditionExpression
            )}`
        )
        .join(' → ') || '-'
  },
  {
    title: '状态',
    key: 'enabled',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.enabled === 1 ? 'success' : 'default' },
        { default: () => (row.enabled === 1 ? '启用' : '停用') }
      )
  },
  { title: '备注', key: 'remark', minWidth: 160, render: row => row.remark || '-' },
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
                disabled: !has('approval:flow:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('approval:flow:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该审批流程？'
              }
            )
          ]
        }
      )
  }
];

interface StepForm {
  roleCode: string | null;
  approvalMode: string;
  approvalRatio: number | null;
  approvalCount: number | null;
  conditionOperator: string;
  conditionAmount: number | null;
  conditionExpression: string;
}

interface FlowForm {
  id: string;
  bizType: string;
  name: string;
  minAmount: number;
  enabled: number;
  remark: string;
  steps: StepForm[];
}

function emptyForm(): FlowForm {
  return {
    id: '',
    bizType: 'PURCHASE_ORDER',
    name: '',
    minAmount: 0,
    enabled: 1,
    remark: '',
    steps: [
      {
        roleCode: null,
        approvalMode: 'ANY',
        approvalRatio: null,
        approvalCount: null,
        conditionOperator: 'ALWAYS',
        conditionAmount: null,
        conditionExpression: ''
      }
    ]
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<FlowForm>(emptyForm());

const statusOptions: SelectOption[] = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

async function load() {
  loading.value = true;
  const { data, error } = await fetchFlowPage({ current: query.current, size: query.size });
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadRoles() {
  const { data, error } = await fetchAllRoles();
  if (!error && data) roles.value = data;
}

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: FlowView) {
  Object.assign(form, {
    id: row.id,
    bizType: row.bizType,
    name: row.name,
    minAmount: Number(row.minAmount || 0),
    enabled: row.enabled,
    remark: row.remark || '',
    steps: row.steps.map(step => ({
      roleCode: step.roleCode,
      approvalMode: step.approvalMode || 'ANY',
      approvalRatio: step.approvalRatio == null ? null : Number(step.approvalRatio),
      approvalCount: step.approvalCount == null ? null : Number(step.approvalCount),
      conditionOperator: step.conditionOperator || 'ALWAYS',
      conditionAmount: step.conditionAmount == null ? null : Number(step.conditionAmount),
      conditionExpression: step.conditionExpression || ''
    }))
  });
  if (!form.steps.length) {
    form.steps.push({
      roleCode: null,
      approvalMode: 'ANY',
      approvalRatio: null,
      approvalCount: null,
      conditionOperator: 'ALWAYS',
      conditionAmount: null,
      conditionExpression: ''
    });
  }
  editing.value = true;
  showModal.value = true;
}

function addStep() {
  form.steps.push({
    roleCode: null,
    approvalMode: 'ANY',
    approvalRatio: null,
    approvalCount: null,
    conditionOperator: 'ALWAYS',
    conditionAmount: null,
    conditionExpression: ''
  });
}

function removeStep(index: number) {
  form.steps.splice(index, 1);
}

async function testStep(step: StepForm) {
  if (!step.conditionExpression.trim()) {
    message.warning('请先填写条件表达式');
    return;
  }
  let payload: Record<string, string> | null = null;
  if (testPayload.value.trim()) {
    try {
      payload = JSON.parse(testPayload.value);
    } catch {
      message.error('测试 payload 不是合法 JSON');
      return;
    }
  }
  const { data, error } = await testApprovalCondition({
    expression: step.conditionExpression.trim(),
    bizType: form.bizType,
    amount: step.conditionAmount,
    payload
  });
  if (error) return;
  message.success(data ? '条件匹配' : '条件不匹配');
}

async function submit() {
  if (!form.name) {
    message.error('流程名称必填');
    return;
  }
  const steps = form.steps.filter(step => step.roleCode);
  if (!steps.length) {
    message.error('请至少配置一个审批步骤');
    return;
  }
  const payload: FlowPayload = {
    bizType: form.bizType,
    name: form.name,
    minAmount: form.minAmount,
    enabled: form.enabled,
    remark: form.remark || null,
    steps: steps.map(step => ({
      roleCode: step.roleCode as string,
      approvalMode: step.approvalMode || 'ANY',
      approvalRatio: step.approvalRatio == null ? null : Number(step.approvalRatio),
      approvalCount: step.approvalCount == null ? null : Number(step.approvalCount),
      conditionOperator: step.conditionOperator || 'ALWAYS',
      conditionAmount: step.conditionOperator && step.conditionOperator !== 'ALWAYS' ? step.conditionAmount : null,
      conditionExpression: step.conditionExpression.trim() || null
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateFlow(form.id, payload) : await createFlow(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: FlowView) {
  const res = await deleteFlow(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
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

onMounted(async () => {
  await Promise.all([load(), loadRoles()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <span class="text-13px text-#888">按业务类型与金额阈值匹配启用流程；未匹配时业务直接执行</span>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增流程</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1100"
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
      :title="editing ? '编辑审批流程' : '新增审批流程'"
      style="width: 920px"
    >
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="流程名称" required><NInput v-model:value="form.name" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="业务类型">
              <NSelect v-model:value="form.bizType" :options="bizOptions" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="金额阈值">
              <NInputNumber v-model:value="form.minAmount" class="w-full" :min="0" :precision="2" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.enabled" :options="statusOptions" /></NFormItem>
          </NGi>
        </NGrid>

        <div class="mb-10px flex items-center justify-between">
          <span class="text-15px font-500">审批步骤</span>
          <NButton size="small" type="primary" ghost @click="addStep">添加步骤</NButton>
        </div>
        <div v-for="(step, index) in form.steps" :key="index" class="mb-10px rounded-6px border border-#eee p-10px">
          <div class="mb-8px flex items-center justify-between">
            <span class="text-13px text-#888">第 {{ index + 1 }} 步</span>
            <div class="flex items-center gap-8px">
              <NButton size="small" ghost @click="testStep(step)">测试</NButton>
              <NButton text type="error" :disabled="form.steps.length === 1" @click="removeStep(index)">删除</NButton>
            </div>
          </div>
          <div class="flex flex-wrap items-center gap-8px">
            <NSelect
              v-model:value="step.roleCode"
              class="step-role w-220px"
              :options="roleOptions"
              placeholder="选择审批角色"
              filterable
            />
            <NSelect v-model:value="step.approvalMode" class="step-approval-mode w-150px" :options="modeOptions" />
            <NInputNumber
              v-if="step.approvalMode === 'RATIO'"
              v-model:value="step.approvalRatio"
              class="w-120px"
              :min="1"
              :max="100"
              :precision="2"
              placeholder="比例 %"
            />
            <NInputNumber
              v-if="step.approvalMode === 'COUNT'"
              v-model:value="step.approvalCount"
              class="w-120px"
              :min="1"
              :precision="0"
              placeholder="通过人数"
            />
            <NSelect
              v-model:value="step.conditionOperator"
              class="step-condition w-140px"
              :options="conditionOptions"
            />
            <NInputNumber
              v-if="step.conditionOperator !== 'ALWAYS'"
              v-model:value="step.conditionAmount"
              class="step-condition-amount w-140px"
              :min="0"
              :precision="2"
              placeholder="条件金额"
            />
            <NInput
              v-model:value="step.conditionExpression"
              class="min-w-240px flex-1"
              placeholder="表达式，如 payload.method = BANK"
              clearable
            />
          </div>
        </div>

        <NFormItem label="测试 payload（JSON，可选）" label-placement="top">
          <NInput
            v-model:value="testPayload"
            type="textarea"
            :rows="2"
            placeholder='{"method":"BANK","urgent":"true"}'
          />
        </NFormItem>
        <NFormItem class="mt-12px" label="备注">
          <NInput v-model:value="form.remark" type="textarea" :rows="2" />
        </NFormItem>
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
