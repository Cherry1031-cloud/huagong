<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  fetchPayroll,
  fetchPayrollPage,
  generatePayroll,
  payPayroll,
  payrollExportUrl,
  updatePayroll
} from '@/service/api';
import type { PayrollView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import DocumentPrint from '@/components/custom/document-print.vue';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({
  name: 'PerformancePayroll'
});

const message = useMessage();
const { has } = usePermission();

const statusLabels: Record<string, string> = {
  DRAFT: '待发放',
  PAID: '已发放'
};

const statusOptions: SelectOption[] = [
  { label: '待发放', value: 'DRAFT' },
  { label: '已发放', value: 'PAID' }
];

const loading = ref(false);
const generating = ref(false);
const printVisible = ref(false);
const printId = ref('');
const rows = ref<PayrollView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  period: dayjs().format('YYYY-MM'),
  keyword: '',
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<PayrollView> = [
  { title: '月份', key: 'period', width: 110 },
  {
    title: '员工',
    key: 'employee',
    minWidth: 160,
    render: row =>
      `${row.realName || ''}${row.employeeNo ? `（${row.employeeNo}）` : ''}${row.realName ? ' / ' : ''}${row.username || '-'}`
  },
  { title: '基本工资', key: 'baseSalary', width: 110, render: row => money(row.baseSalary) },
  { title: '考勤扣款', key: 'attendanceDeduction', width: 110, render: row => money(row.attendanceDeduction) },
  { title: '迟到扣款', key: 'lateDeduction', width: 110, render: row => money(row.lateDeduction) },
  { title: '提成', key: 'commissionAmount', width: 100, render: row => money(row.commissionAmount) },
  { title: '绩效', key: 'performanceAmount', width: 100, render: row => money(row.performanceAmount) },
  { title: '社保', key: 'socialInsurance', width: 100, render: row => money(row.socialInsurance) },
  { title: '公积金', key: 'housingFund', width: 100, render: row => money(row.housingFund) },
  { title: '个税', key: 'incomeTax', width: 100, render: row => money(row.incomeTax) },
  { title: '应发合计', key: 'grossAmount', width: 110, render: row => money(row.grossAmount) },
  { title: '奖金', key: 'bonusAmount', width: 90, render: row => money(row.bonusAmount) },
  { title: '其他扣款', key: 'deductionAmount', width: 100, render: row => money(row.deductionAmount) },
  { title: '专项扣除', key: 'specialDeduction', width: 100, render: row => money(row.specialDeduction) },
  { title: '实发工资', key: 'netAmount', width: 120, render: row => money(row.netAmount) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'PAID' ? 'success' : 'warning' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '备注', key: 'remark', minWidth: 160, render: row => row.remark || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 300,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NButton,
              { size: 'small', type: 'info', ghost: true, onClick: () => openPrint(row) },
              { default: () => '打印' }
            ),
            h(
              NButton,
              { size: 'small', type: 'default', ghost: true, onClick: () => openTemplatePrint(row) },
              { default: () => '模板打印' }
            ),
            row.status === 'DRAFT'
              ? h(
                  NButton,
                  {
                    size: 'small',
                    type: 'primary',
                    ghost: true,
                    onClick: () => openEdit(row),
                    disabled: !has('hr:payroll:update')
                  },
                  { default: () => '调整' }
                )
              : null,
            row.status === 'DRAFT'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => runPay(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'success', ghost: true, disabled: !has('hr:payroll:update') },
                        { default: () => '发放' }
                      ),
                    default: () => '确认发放该工资单？'
                  }
                )
              : null
          ]
        }
      )
  }
];

interface PayrollForm {
  id: string;
  bonusAmount: number;
  deductionAmount: number;
  specialDeduction: number;
  remark: string;
}

const showModal = ref(false);
const saving = ref(false);
const form = reactive<PayrollForm>({
  id: '',
  bonusAmount: 0,
  deductionAmount: 0,
  specialDeduction: 0,
  remark: ''
});
const editTarget = ref<PayrollView | null>(null);

function calcTax(taxable: number) {
  if (taxable <= 0) return 0;
  const brackets = [
    [3000, 0.03, 0],
    [12000, 0.1, 210],
    [25000, 0.2, 1410],
    [35000, 0.25, 2660],
    [55000, 0.3, 4410],
    [80000, 0.35, 7160],
    [Infinity, 0.45, 15160]
  ] as const;
  const [, rate, quick] = brackets.find(([limit]) => taxable <= limit) || brackets[brackets.length - 1];
  return Math.max(0, taxable * rate - quick);
}

const previewTax = computed(() => {
  if (!editTarget.value) return 0;
  const gross =
    Number(editTarget.value.baseSalary || 0) +
    Number(editTarget.value.commissionAmount || 0) +
    Number(form.bonusAmount || 0);
  const taxable =
    gross -
    Number(editTarget.value.attendanceDeduction || 0) -
    Number(editTarget.value.lateDeduction || 0) -
    Number(editTarget.value.socialInsurance || 0) -
    Number(editTarget.value.housingFund || 0) -
    Number(form.specialDeduction || 0) -
    5000;
  return calcTax(taxable);
});

const previewNet = computed(() => {
  if (!editTarget.value) return 0;
  const gross =
    Number(editTarget.value.baseSalary || 0) +
    Number(editTarget.value.commissionAmount || 0) +
    Number(form.bonusAmount || 0);
  return (
    gross -
    Number(editTarget.value.attendanceDeduction || 0) -
    Number(editTarget.value.lateDeduction || 0) -
    Number(editTarget.value.socialInsurance || 0) -
    Number(editTarget.value.housingFund || 0) -
    previewTax.value -
    Number(form.deductionAmount || 0)
  );
});

function openPrint(row: PayrollView) {
  printId.value = row.id;
  printVisible.value = true;
}

const templatePrintVisible = ref(false);
const templatePrintData = ref<Record<string, string>>({});

function openTemplatePrint(row: PayrollView) {
  templatePrintData.value = {
    period: row.period,
    employee: `${row.realName || ''}${row.realName ? ' / ' : ''}${row.username || ''}`,
    baseSalary: money(row.baseSalary),
    attendanceDeduction: money(row.attendanceDeduction),
    lateDeduction: money(row.lateDeduction),
    commissionAmount: money(row.commissionAmount),
    socialInsurance: money(row.socialInsurance),
    housingFund: money(row.housingFund),
    incomeTax: money(row.incomeTax),
    grossAmount: money(row.grossAmount),
    bonusAmount: money(row.bonusAmount),
    deductionAmount: money(row.deductionAmount),
    netAmount: money(row.netAmount),
    status: statusLabels[row.status] || row.status
  };
  templatePrintVisible.value = true;
}

async function exportData() {
  try {
    await downloadFile(payrollExportUrl({ period: query.period, status: query.status }), `工资单-${query.period}.xlsx`);
  } catch {
    message.error('导出失败');
  }
}

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    period?: string;
    keyword?: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
  } = { current: query.current, size: query.size, period: query.period };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await fetchPayrollPage(params);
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

async function runGenerate() {
  if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(query.period)) {
    message.error('月份格式应为 YYYY-MM');
    return;
  }
  generating.value = true;
  const res = await generatePayroll(query.period);
  generating.value = false;
  if (res.error) return;
  message.success(`已生成/更新 ${res.data ?? 0} 条工资单`);
  await load();
}

async function openEdit(row: PayrollView) {
  // 列表行不带考勤变化标记，打开弹窗时取详情以拿到 attendanceChanged 与迟到统计。
  let target = row;
  const res = await fetchPayroll(row.id);
  if (res.data) target = res.data;
  editTarget.value = target;
  form.id = target.id;
  form.bonusAmount = Number(target.bonusAmount || 0);
  form.deductionAmount = Number(target.deductionAmount || 0);
  form.specialDeduction = Number(target.specialDeduction || 0);
  form.remark = target.remark || '';
  showModal.value = true;
}

async function submit() {
  saving.value = true;
  const res = await updatePayroll(form.id, {
    bonusAmount: form.bonusAmount,
    deductionAmount: form.deductionAmount,
    specialDeduction: form.specialDeduction,
    remark: form.remark || null
  });
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runPay(row: PayrollView) {
  const res = await payPayroll(row.id);
  if (res.error) return;
  message.success('工资单已发放');
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput v-model:value="query.period" class="w-150px" placeholder="月份 YYYY-MM" @keyup.enter="search" />
        <NInput
          v-model:value="query.keyword"
          class="w-220px"
          placeholder="员工姓名 / 用户名"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton @click="exportData">导出</NButton>
        <NButton type="primary" :loading="generating" @click="runGenerate">生成工资单</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="2220"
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

    <NModal v-model:show="showModal" preset="card" title="调整工资单" style="width: 460px">
      <NAlert v-if="editTarget?.attendanceChanged" type="warning" class="mb-12px">
        考勤数据在工资单生成后已发生变化，建议重新生成工资单后再核对。
      </NAlert>
      <NForm label-placement="left" label-width="110">
        <NFormItem label="员工">
          <span>{{ editTarget?.realName || editTarget?.username || '-' }}</span>
        </NFormItem>
        <NFormItem label="基本工资">
          <span>{{ money(editTarget?.baseSalary) }}</span>
        </NFormItem>
        <NFormItem label="考勤扣款">
          <span>-{{ money(editTarget?.attendanceDeduction) }}</span>
        </NFormItem>
        <NFormItem label="迟到扣款">
          <span>
            -{{ money(editTarget?.lateDeduction) }}
            <span v-if="(editTarget?.lateCount || 0) > 0 || (editTarget?.lateMinutes || 0) > 0" class="ml-6px text-12px text-#999">
              （迟到 {{ editTarget?.lateCount || 0 }} 次 / {{ editTarget?.lateMinutes || 0 }} 分钟）
            </span>
          </span>
        </NFormItem>
        <NFormItem label="提成">
          <span>{{ money(editTarget?.commissionAmount) }}</span>
        </NFormItem>
        <NFormItem label="社保/公积金">
          <span>-{{ money(editTarget?.socialInsurance) }} / -{{ money(editTarget?.housingFund) }}</span>
        </NFormItem>
        <NFormItem label="奖金">
          <NInputNumber v-model:value="form.bonusAmount" class="w-full" :min="0" :precision="2" />
        </NFormItem>
        <NFormItem label="其他扣款">
          <NInputNumber v-model:value="form.deductionAmount" class="w-full" :min="0" :precision="2" />
        </NFormItem>
        <NFormItem label="专项附加扣除">
          <NInputNumber v-model:value="form.specialDeduction" class="w-full" :min="0" :precision="2" />
        </NFormItem>
        <NFormItem label="个税（预估）">
          <span>-{{ money(previewTax) }}</span>
        </NFormItem>
        <NFormItem label="实发工资">
          <span class="font-500">{{ money(previewNet) }}</span>
        </NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <DocumentPrint v-model:show="printVisible" type="payslip" :id="printId" />
    <PrintTemplateModal
      v-model:show="templatePrintVisible"
      biz-type="PAYROLL"
      title="模板打印工资条"
      :data="templatePrintData"
    />
  </div>
</template>
