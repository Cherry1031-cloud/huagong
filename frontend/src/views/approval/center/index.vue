<script setup lang="ts">
import { computed, h, onMounted, reactive, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import ApprovalAttachmentPanel from '@/components/custom/approval-attachment-panel.vue';
import { NButton, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  approveApproval,
  batchDecideApprovals,
  fetchApproval,
  fetchApprovalPage,
  rejectApproval,
  withdrawApprovalInstance
} from '@/service/api';
import type { ApprovalInstanceView, ApprovalTaskView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';

defineOptions({
  name: 'ApprovalCenter'
});

type ViewTab = 'TODO' | 'MINE' | 'ALL';

const route = useRoute();
const message = useMessage();
const { has } = usePermission();

function normalizeTab(value: unknown): ViewTab {
  return value === 'MINE' || value === 'ALL' || value === 'TODO' ? value : 'TODO';
}

const activeTab = ref<ViewTab>(normalizeTab(route.query.viewType));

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

const statusLabels: Record<string, string> = {
  PENDING: '审批中',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  CANCELLED: '已撤销'
};

const statusTypes: Record<string, 'warning' | 'success' | 'error' | 'default'> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'error',
  CANCELLED: 'default'
};

const bizOptions: SelectOption[] = Object.entries(bizLabels).map(([value, label]) => ({ label, value }));
const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<ApprovalInstanceView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  bizType: null as string | null,
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function isNonMoneyBiz(bizType: string | undefined) {
  return bizType === 'LEAVE_REQUEST' || bizType === 'ATTENDANCE_APPLY';
}

function payloadEntries(item: { payload?: string | null } | null | undefined) {
  if (!item?.payload) return [] as { label: string; value: string }[];
  try {
    const obj = JSON.parse(item.payload) as Record<string, unknown>;
    if (!obj || typeof obj !== 'object' || Array.isArray(obj)) return [];
    return Object.entries(obj)
      .filter(([, v]) => v !== null && v !== undefined && v !== '')
      .map(([label, v]) => ({
        label,
        value: typeof v === 'object' ? JSON.stringify(v) : String(v)
      }));
  } catch {
    return [];
  }
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns = computed<DataTableColumns<ApprovalInstanceView>>(() => {
  const list: DataTableColumns<ApprovalInstanceView> = [];
  if (activeTab.value !== 'MINE') {
    list.push({ type: 'selection', width: 44, disabled: row => !row.canApprove || !has('approval:act') });
  }
  list.push(
    { title: '审批标题', key: 'title', minWidth: 220 },
    {
      title: '业务类型',
      key: 'bizType',
      width: 110,
      render: row => bizLabels[row.bizType] || row.bizType
    },
    { title: '业务单号', key: 'bizNo', width: 150, render: row => row.bizNo || '-' },
    { title: '金额', key: 'amount', width: 120, render: row => (isNonMoneyBiz(row.bizType) ? '-' : money(row.amount)) },
    { title: '申请人', key: 'applicantName', width: 110, render: row => row.applicantName || '-' },
    { title: '工号', key: 'employeeNo', width: 100, render: row => row.employeeNo || '-' },
    {
      title: '进度',
      key: 'step',
      width: 100,
      render: row => `${row.currentStep}/${row.totalSteps}`
    },
    {
      title: '状态',
      key: 'status',
      width: 100,
      render: row =>
        h(
          NTag,
          { size: 'small', type: statusTypes[row.status] || 'default' },
          { default: () => statusLabels[row.status] || row.status }
        )
    },
    { title: '提交时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
    {
      title: '操作',
      key: 'actions',
      width: 260,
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
                  { default: () => '详情' }
                ),
                row.canApprove
                  ? h(
                      NButton,
                      {
                        size: 'small',
                        type: 'success',
                        ghost: true,
                        onClick: () => openDecide(row, true),
                        disabled: !has('approval:act')
                      },
                      { default: () => '通过' }
                    )
                  : null,
                row.canApprove
                  ? h(
                      NButton,
                      {
                        size: 'small',
                        type: 'error',
                        ghost: true,
                        onClick: () => openDecide(row, false),
                        disabled: !has('approval:act')
                      },
                      { default: () => '驳回' }
                    )
                  : null,
                row.canWithdraw
                  ? h(
                      NButton,
                      { size: 'small', type: 'warning', ghost: true, onClick: () => openWithdraw(row) },
                      { default: () => '撤回' }
                    )
                  : null
              ].filter(Boolean)
          }
        )
    }
  );
  return list;
});

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<ApprovalInstanceView | null>(null);
const taskColumns: DataTableColumns<ApprovalTaskView> = [
  { title: '步骤', key: 'stepNo', width: 70, render: row => `第 ${row.stepNo} 步` },
  { title: '审批角色', key: 'roleCode', width: 140 },
  {
    title: '结果',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        {
          size: 'small',
          type:
            row.status === 'APPROVED'
              ? 'success'
              : row.status === 'REJECTED'
                ? 'error'
                : row.status === 'CANCELLED'
                  ? 'default'
                  : 'warning'
        },
        {
          default: () =>
            row.status === 'APPROVED'
              ? '通过'
              : row.status === 'REJECTED'
                ? '驳回'
                : row.status === 'CANCELLED'
                  ? '已取消'
                  : '待审批'
        }
      )
  },
  { title: '审批人', key: 'approverName', width: 110, render: row => row.approverName || '-' },
  { title: '意见', key: 'comment', minWidth: 160, render: row => row.comment || '-' },
  { title: '时间', key: 'actedAt', width: 160, render: row => time(row.actedAt) }
];

const decideVisible = ref(false);
const deciding = ref(false);
const decideTarget = ref<ApprovalInstanceView | null>(null);
const decideApproved = ref(true);
const decideComment = ref('');
const batchMode = ref(false);
const checkedRowKeys = ref<string[]>([]);

const withdrawVisible = ref(false);
const withdrawing = ref(false);
const withdrawTarget = ref<ApprovalInstanceView | null>(null);

const batchCount = computed(() => checkedRowKeys.value.length);

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    bizType?: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
    viewType?: string;
  } = { current: query.current, size: query.size, viewType: activeTab.value };
  if (query.keyword) params.keyword = query.keyword;
  if (query.bizType) params.bizType = query.bizType;
  if (activeTab.value !== 'TODO' && query.status) params.status = query.status;
  if (activeTab.value !== 'MINE') {
    if (query.employeeId) params.employeeId = query.employeeId;
    if (query.deptId) params.deptId = query.deptId;
  }
  const { data, error } = await fetchApprovalPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

function handleTabChange(value: string) {
  const next = normalizeTab(value);
  if (next === activeTab.value) return;
  activeTab.value = next;
  query.current = 1;
  query.status = null;
  checkedRowKeys.value = [];
  if (next === 'MINE') {
    query.employeeId = null;
    query.deptId = null;
  }
  load();
}

watch(
  () => route.query.viewType,
  value => {
    const next = normalizeTab(value);
    if (next !== activeTab.value) handleTabChange(next);
  }
);

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.bizType = null;
  query.status = null;
  query.employeeId = null;
  query.deptId = null;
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

async function openDetail(row: ApprovalInstanceView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchApproval(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
}

function openDecide(row: ApprovalInstanceView, approved: boolean) {
  decideTarget.value = row;
  batchMode.value = false;
  decideApproved.value = approved;
  decideComment.value = '';
  decideVisible.value = true;
}

function openBatch(approved: boolean) {
  if (!checkedRowKeys.value.length) {
    message.warning('请先选择可审批的单据');
    return;
  }
  decideTarget.value = null;
  batchMode.value = true;
  decideApproved.value = approved;
  decideComment.value = '';
  decideVisible.value = true;
}

function openWithdraw(row: ApprovalInstanceView) {
  withdrawTarget.value = row;
  withdrawVisible.value = true;
}

async function submitWithdraw() {
  const target = withdrawTarget.value;
  if (!target) return;
  withdrawing.value = true;
  const { error } = await withdrawApprovalInstance(target.id);
  withdrawing.value = false;
  if (error) return;
  message.success('已撤回，单据已退回可修改状态');
  withdrawVisible.value = false;
  if (detail.value?.id === target.id) detailVisible.value = false;
  await load();
}

const decideTitle = computed(() => {
  const action = decideApproved.value ? '审批通过' : '审批驳回';
  return batchMode.value ? `批量${action}（${checkedRowKeys.value.length}）` : action;
});

async function submitDecide() {
  deciding.value = true;
  let failed = false;
  if (batchMode.value) {
    const res = await batchDecideApprovals(checkedRowKeys.value, decideApproved.value, decideComment.value || null);
    failed = Boolean(res.error);
    if (!failed) {
      message.success(`已处理 ${res.data || checkedRowKeys.value.length} 条`);
      checkedRowKeys.value = [];
    }
  } else if (decideTarget.value) {
    const res = decideApproved.value
      ? await approveApproval(decideTarget.value.id, decideComment.value || null)
      : await rejectApproval(decideTarget.value.id, decideComment.value || null);
    failed = Boolean(res.error);
    if (!failed) message.success(decideApproved.value ? '已通过' : '已驳回');
  }
  deciding.value = false;
  if (failed) return;
  decideVisible.value = false;
  detailVisible.value = false;
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NTabs :value="activeTab" type="line" class="mb-12px" @update:value="handleTabChange">
        <NTabPane name="TODO" tab="待我审批" />
        <NTabPane name="MINE" tab="我发起的" />
        <NTabPane name="ALL" tab="全部可见" />
      </NTabs>

      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-260px"
          placeholder="审批标题 / 业务单号"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.bizType" class="w-150px" :options="bizOptions" placeholder="业务类型" clearable />
        <NSelect
          v-if="activeTab !== 'TODO'"
          v-model:value="query.status"
          class="w-130px"
          :options="statusOptions"
          placeholder="状态"
          clearable
        />
        <template v-if="activeTab !== 'MINE'">
          <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        </template>
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div v-if="activeTab !== 'MINE'" class="ml-auto flex items-center gap-8px">
          <span class="text-12px text-#999">已选 {{ batchCount }} 条</span>
          <NButton type="success" ghost :disabled="!batchCount" @click="openBatch(true)">批量通过</NButton>
          <NButton type="error" ghost :disabled="!batchCount" @click="openBatch(false)">批量驳回</NButton>
        </div>
      </div>

      <NDataTable
        v-model:checked-row-keys="checkedRowKeys"
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1440"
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

    <NDrawer v-model:show="detailVisible" :width="760">
      <NDrawerContent :title="detail?.title || '审批详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="业务类型">{{ bizLabels[detail.bizType] || detail.bizType }}</NDescriptionsItem>
              <NDescriptionsItem label="业务单号">{{ detail.bizNo || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="申请人">{{ detail.applicantName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem v-if="!isNonMoneyBiz(detail.bizType)" label="金额">{{ money(detail.amount) }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="进度">{{ detail.currentStep }}/{{ detail.totalSteps }}</NDescriptionsItem>
              <NDescriptionsItem label="提交时间">{{ time(detail.createdAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="完成时间">{{ time(detail.completedAt) }}</NDescriptionsItem>
              <NDescriptionsItem
                v-for="entry in payloadEntries(detail)"
                :key="entry.label"
                :label="entry.label"
                :span="2"
              >
                {{ entry.value }}
              </NDescriptionsItem>
            </NDescriptions>

            <ApprovalAttachmentPanel :instance-id="detail.id" />

            <div class="mb-12px mt-20px text-16px font-500">审批记录</div>
            <NDataTable :columns="taskColumns" :data="detail.tasks" :row-key="row => row.id" :pagination="false" />

            <div v-if="detail.canApprove || detail.canWithdraw" class="mt-20px flex justify-end gap-12px">
              <template v-if="detail.canApprove">
                <NButton type="error" ghost :disabled="!has('approval:act')" @click="openDecide(detail, false)">驳回</NButton>
                <NButton type="success" :disabled="!has('approval:act')" @click="openDecide(detail, true)">通过</NButton>
              </template>
              <NButton v-if="detail.canWithdraw" type="warning" ghost @click="openWithdraw(detail)">撤回申请</NButton>
            </div>
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>

    <NModal v-model:show="decideVisible" preset="card" :title="decideTitle" style="width: 460px">
      <NForm label-placement="left" label-width="80">
        <NFormItem label="审批意见">
          <NInput v-model:value="decideComment" type="textarea" :rows="3" placeholder="可选" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="decideVisible = false">取消</NButton>
          <NButton :type="decideApproved ? 'success' : 'error'" :loading="deciding" @click="submitDecide">
            确认{{ decideApproved ? '通过' : '驳回' }}
          </NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="withdrawVisible" preset="card" title="撤回审批申请" style="width: 460px">
      <div class="text-14px leading-24px">
        <p>
          确定撤回「<span class="font-500">{{ withdrawTarget?.title }}</span
          >」吗？
        </p>
        <p class="mt-8px text-#666">
          撤回后该审批将关闭，原业务单据退回草稿/待修改状态（请假、考勤申请为已撤销），可修改后重新提交。
        </p>
      </div>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="withdrawVisible = false">取消</NButton>
          <NButton type="warning" :loading="withdrawing" @click="submitWithdraw">确认撤回</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
