<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NCard, NDataTable, NDatePicker, NSelect, NStatistic, NTag } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import { fetchUserPage, fetchWorkLogs, workLogExportUrl } from '@/service/api';
import type { EmployeeActivity, LeadFollowView, UserView, WorkLogSummary, WorkLogView } from '@/service/api';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';

defineOptions({
  name: 'CrmWorkLog'
});

const loading = ref(false);
const rows = ref<WorkLogView[]>([]);
const total = ref(0);
const summary = ref<WorkLogSummary | null>(null);
const employees = ref<EmployeeActivity[]>([]);
const leadFollowUps = ref<LeadFollowView[]>([]);

const query = reactive({
  current: 1,
  size: 20,
  date: dayjs().startOf('day').valueOf(),
  mode: 'day' as 'day' | 'week' | 'month',
  ownerId: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null,
  type: null as string | null
});

const typeLabels: Record<string, string> = {
  PHONE: '电话',
  VISIT: '拜访',
  WECHAT: '微信',
  EMAIL: '邮件',
  OTHER: '其他'
};
const typeOptions: SelectOption[] = Object.entries(typeLabels).map(([value, label]) => ({ label, value }));
const levelLabels: Record<string, string> = { A: '重点', B: '普通', C: '潜在' };
const intentLabels: Record<string, string> = {
  HIGH: '高意向',
  MEDIUM: '中意向',
  LOW: '低意向',
  DEAL: '已成交',
  LOST: '已流失'
};

const userOptions = ref<SelectOption[]>([]);

const columns: DataTableColumns<WorkLogView> = [
  {
    title: '时间',
    key: 'createdAt',
    width: 90,
    render: row => (row.createdAt ? row.createdAt.slice(11, 16) : '-')
  },
  { title: '员工', key: 'ownerName', width: 100, render: row => row.ownerName || '-' },
  { title: '客户', key: 'customerName', minWidth: 180, render: row => row.customerName || '-' },
  {
    title: '等级',
    key: 'customerLevel',
    width: 80,
    render: row => levelLabels[row.customerLevel || ''] || '-'
  },
  {
    title: '意向',
    key: 'customerIntent',
    width: 100,
    render: row => {
      const intent = row.customerIntent;
      if (!intent) return '-';
      return h(
        NTag,
        {
          size: 'small',
          type:
            intent === 'HIGH' ? 'error' : intent === 'MEDIUM' ? 'warning' : intent === 'DEAL' ? 'success' : 'default'
        },
        { default: () => intentLabels[intent] || intent }
      );
    }
  },
  {
    title: '方式',
    key: 'type',
    width: 80,
    render: row => (row.type ? typeLabels[row.type] || row.type : '-')
  },
  { title: '跟进内容', key: 'content', minWidth: 320 },
  {
    title: '下次跟进',
    key: 'nextTime',
    width: 150,
    render: row => (row.nextTime ? row.nextTime.replace('T', ' ').slice(0, 16) : '-')
  }
];

const activityColumns: DataTableColumns<EmployeeActivity> = [
  { title: '员工', key: 'ownerName', width: 110, render: row => row.ownerName || '未分配' },
  { title: '工号', key: 'employeeNo', width: 100, render: row => row.employeeNo || '-' },
  { title: '跟进', key: 'followUpCount', width: 80 },
  { title: '拜访', key: 'visitCount', width: 80 },
  { title: '客户', key: 'customerCount', width: 80 },
  { title: '新增客户', key: 'newCustomerCount', width: 100 },
  { title: '新签合同', key: 'contractCount', width: 100 },
  {
    title: '合同金额',
    key: 'contractAmount',
    width: 140,
    render: row => `¥${Number(row.contractAmount || 0).toFixed(2)}`
  },
  { title: '线索跟进', key: 'leadFollowUpCount', width: 90 },
  { title: '新增线索', key: 'newLeadCount', width: 90 },
  { title: '提交审批', key: 'approvalCount', width: 90 },
  { title: '收款笔数', key: 'receiptCount', width: 90 },
  {
    title: '收款金额',
    key: 'receiptAmount',
    width: 130,
    render: row => `¥${Number(row.receiptAmount || 0).toFixed(2)}`
  },
  {
    title: '上下班',
    key: 'clock',
    width: 130,
    render: row => (row.clockIn || row.clockOut ? `${row.clockIn || '--:--'} ~ ${row.clockOut || '--:--'}` : '-')
  },
  { title: '考勤异常', key: 'attendanceIssueCount', width: 90 }
];

const leadFollowColumns: DataTableColumns<LeadFollowView> = [
  { title: '时间', key: 'createdAt', width: 150, render: row => (row.createdAt ? row.createdAt.replace('T', ' ').slice(0, 16) : '-') },
  { title: '员工', key: 'ownerName', width: 100, render: row => row.ownerName || '-' },
  { title: '线索', key: 'leadName', minWidth: 160, render: row => row.leadName || '-' },
  { title: '跟进内容', key: 'content', minWidth: 320 },
  {
    title: '下次跟进',
    key: 'nextFollowTime',
    width: 150,
    render: row => (row.nextFollowTime ? row.nextFollowTime.replace('T', ' ').slice(0, 16) : '-')
  }
];

const dateText = computed(() => (query.date ? dayjs(query.date).format('YYYY-MM-DD') : ''));

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    date?: string;
    dateFrom?: string;
    dateTo?: string;
    ownerId?: string;
    employeeId?: string;
    deptId?: string;
    type?: string;
  } = {
    current: query.current,
    size: query.size
  };
  if (query.mode === 'day') {
    if (query.date) params.date = dayjs(query.date).format('YYYY-MM-DD');
  } else if (query.mode === 'week') {
    params.dateFrom = dayjs(query.date).startOf('week').format('YYYY-MM-DD');
    params.dateTo = dayjs(query.date).endOf('week').format('YYYY-MM-DD');
  } else {
    params.dateFrom = dayjs(query.date).startOf('month').format('YYYY-MM-DD');
    params.dateTo = dayjs(query.date).endOf('month').format('YYYY-MM-DD');
  }
  if (query.ownerId) params.ownerId = query.ownerId;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  if (query.type) params.type = query.type;
  const { data, error } = await fetchWorkLogs(params);
  loading.value = false;
  if (error || !data) return;
  summary.value = data.summary;
  employees.value = data.employees || [];
  leadFollowUps.value = data.leadFollowUps || [];
  rows.value = data.records.records;
  total.value = data.records.total;
}

async function loadUsers() {
  const { data, error } = await fetchUserPage({ current: 1, size: 200, status: 1 });
  if (error || !data) return;
  userOptions.value = (data.records || []).map((user: UserView) => ({
    label: user.realName || user.username,
    value: user.id
  }));
}

function search() {
  query.current = 1;
  load();
}

function reset() {
  query.date = dayjs().startOf('day').valueOf();
  query.ownerId = null;
  query.employeeId = null;
  query.deptId = null;
  query.type = null;
  query.current = 1;
  load();
}

async function exportRows() {
  const params: { date?: string; ownerId?: string; type?: string } = {};
  if (query.date) params.date = dayjs(query.date).format('YYYY-MM-DD');
  if (query.ownerId) params.ownerId = query.ownerId;
  if (query.type) params.type = query.type;
  try {
    await downloadFile(workLogExportUrl(params), `工作日志-${params.date || ''}.xlsx`);
  } catch {
    // downloadFile throws on non-2xx; the detail is already visible in the console.
  }
}

function onPageChange(page: number) {
  query.current = page;
  load();
}

onMounted(() => {
  void load();
  void loadUsers();
});
</script>

<template>
  <div class="flex-col-stretch gap-16px">
    <NCard :bordered="false" size="small" class="card-wrapper">
      <div class="flex flex-wrap items-center gap-12px">
        <NSelect
          v-model:value="query.mode"
          class="w-110px"
          :options="[
            { label: '日报', value: 'day' },
            { label: '周报', value: 'week' },
            { label: '月报', value: 'month' }
          ]"
          @update:value="search"
        />
        <NDatePicker v-model:value="query.date" type="date" class="w-150px" :clearable="false" />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NSelect
          v-model:value="query.ownerId"
          class="w-160px"
          :options="userOptions"
          placeholder="全部员工"
          clearable
        />
        <NSelect v-model:value="query.type" class="w-130px" :options="typeOptions" placeholder="全部方式" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="reset">重置</NButton>
        <NButton @click="exportRows">导出 Excel</NButton>
        <span class="text-12px text-gray-500">{{ dateText }} 的工作日志</span>
      </div>
    </NCard>

    <div class="grid grid-cols-2 gap-12px md:grid-cols-3 xl:grid-cols-5">
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="跟进次数" :value="summary?.followUpCount ?? 0" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="拜访次数" :value="summary?.visitCount ?? 0" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="覆盖客户" :value="summary?.customerCount ?? 0" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="高意向客户" :value="summary?.highIntentCustomerCount ?? 0" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="新增客户" :value="summary?.newCustomerCount ?? 0" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="新签合同" :value="summary?.contractCount ?? 0" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="合同金额" :value="`¥${Number(summary?.contractAmount || 0).toFixed(2)}`" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="收款笔数" :value="summary?.receiptCount ?? 0" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="收款金额" :value="`¥${Number(summary?.receiptAmount || 0).toFixed(2)}`" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="线索跟进" :value="summary?.leadFollowUpCount ?? 0" />
      </NCard>
      <NCard :bordered="false" size="small" class="card-wrapper">
        <NStatistic label="新增线索" :value="summary?.newLeadCount ?? 0" />
      </NCard>
    </div>

    <NCard :bordered="false" size="small" class="card-wrapper">
      <div class="mb-8px text-14px font-500">员工动态</div>
      <NDataTable
        :columns="activityColumns"
        :data="employees"
        :row-key="(row: EmployeeActivity) => row.ownerId || 'none'"
        :row-props="
          (row: EmployeeActivity) => ({
            style: 'cursor: pointer',
            onClick: () => {
              query.ownerId = row.ownerId || null;
              search();
            }
          })
        "
      />
    </NCard>

    <NCard v-if="leadFollowUps.length" :bordered="false" size="small" class="card-wrapper">
      <div class="mb-8px text-14px font-500">线索跟进记录</div>
      <NDataTable :columns="leadFollowColumns" :data="leadFollowUps" :row-key="(row: LeadFollowView) => row.id" />
    </NCard>

    <NDataTable
      :columns="columns"
      :data="rows"
      :loading="loading"
      :pagination="{ page: query.current, pageSize: query.size, itemCount: total, showSizePicker: false }"
      :row-key="(row: WorkLogView) => row.id"
      remote
      @update:page="onPageChange"
    />
  </div>
</template>
