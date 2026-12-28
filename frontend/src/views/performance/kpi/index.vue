<script setup lang="ts">
import { h, onMounted, ref } from 'vue';
import {
  NButton,
  NCard,
  NDataTable,
  NDrawer,
  NDrawerContent,
  NInput,
  NInputNumber,
  NModal,
  NSpace,
  NTag,
  useMessage
} from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import dayjs from 'dayjs';
import {
  confirmKpiSummary,
  fetchKpiMetrics,
  fetchKpiSummaries,
  fetchKpiSummary,
  fetchKpiTargets,
  generateKpi,
  lockKpiSummary,
  saveKpiTarget,
  submitKpiApproval,
  updateKpiMetric
} from '@/service/api';
import type { PerformanceMetric, PerformanceScore, PerformanceSummary } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({ name: 'PerformanceKpi' });

const message = useMessage();
const { has } = usePermission();
const period = ref(dayjs().format('YYYY-MM'));
const metrics = ref<PerformanceMetric[]>([]);
const summaries = ref<PerformanceSummary[]>([]);
const loading = ref(false);
const generating = ref(false);
const detailVisible = ref(false);
const detail = ref<PerformanceSummary | null>(null);
const targetVisible = ref(false);
const targetEmployee = ref<PerformanceSummary | null>(null);
const targetValues = ref<Record<string, number>>({});
const targetSaving = ref(false);

const metricColumns: DataTableColumns<PerformanceMetric> = [
  { title: '指标', key: 'name', minWidth: 130 },
  { title: '来源', key: 'dataSource', width: 150 },
  {
    title: '权重',
    key: 'weight',
    width: 110,
    render: row =>
      h(NInputNumber, {
        value: row.weight,
        min: 0,
        max: 1,
        step: 0.01,
        precision: 4,
        onUpdateValue: value => {
          row.weight = Number(value || 0);
        }
      })
  },
  {
    title: '目标值',
    key: 'defaultTarget',
    width: 130,
    render: row =>
      h(NInputNumber, {
        value: row.defaultTarget,
        min: 0,
        precision: 2,
        onUpdateValue: value => {
          row.defaultTarget = Number(value || 0);
        }
      })
  },
  {
    title: '方向',
    key: 'direction',
    width: 110,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.direction === 'LOWER_BETTER' ? 'warning' : 'success' },
        { default: () => (row.direction === 'LOWER_BETTER' ? '越低越好' : '越高越好') }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 100,
    render: row =>
      h(
        NButton,
        {
          size: 'small',
          type: 'primary',
          ghost: true,
          disabled: !has('hr:performance:update'),
          onClick: () => saveMetric(row)
        },
        { default: () => '保存' }
      )
  }
];

const summaryColumns: DataTableColumns<PerformanceSummary> = [
  { title: '员工', key: 'employeeName', width: 130 },
  { title: '工号', key: 'employeeNo', width: 100, render: row => row.employeeNo || '-' },
  { title: '部门', key: 'deptName', width: 120, render: row => row.deptName || '-' },
  { title: '总分', key: 'totalScore', width: 90, render: row => Number(row.totalScore || 0).toFixed(2) },
  {
    title: '等级',
    key: 'grade',
    width: 80,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.grade === 'A' ? 'success' : row.grade === 'D' ? 'error' : 'warning' },
        { default: () => row.grade }
      )
  },
  { title: '系数', key: 'coefficient', width: 90, render: row => Number(row.coefficient || 0).toFixed(2) },
  { title: '绩效基数', key: 'performanceBase', width: 120, render: row => money(row.performanceBase) },
  { title: '绩效工资', key: 'performanceAmount', width: 120, render: row => money(row.performanceAmount) },
  {
    title: '操作',
    key: 'actions',
    width: 90,
    render: row => h(NButton, { size: 'small', onClick: () => openDetail(row) }, { default: () => '明细' })
  }
];

const scoreColumns: DataTableColumns<PerformanceScore> = [
  { title: '指标', key: 'metricName', minWidth: 120 },
  { title: '实际值', key: 'actualValue', width: 110, render: row => Number(row.actualValue || 0).toFixed(2) },
  { title: '目标值', key: 'targetValue', width: 110, render: row => Number(row.targetValue || 0).toFixed(2) },
  { title: '得分', key: 'score', width: 90, render: row => Number(row.score || 0).toFixed(2) },
  { title: '权重', key: 'weight', width: 90, render: row => Number(row.weight || 0).toFixed(2) },
  {
    title: '加权得分',
    key: 'weightedScore',
    width: 110,
    render: row => Number(row.weightedScore || 0).toFixed(2)
  }
];

function money(value: number | null | undefined) {
  return `¥${Number(value || 0).toFixed(2)}`;
}

async function loadMetrics() {
  const { data, error } = await fetchKpiMetrics();
  if (error) return;
  metrics.value = data || [];
}

async function loadSummaries() {
  loading.value = true;
  const { data, error } = await fetchKpiSummaries(period.value);
  loading.value = false;
  if (error) return;
  summaries.value = data || [];
}

async function saveMetric(row: PerformanceMetric) {
  const res = await updateKpiMetric(row.id, {
    weight: row.weight,
    defaultTarget: row.defaultTarget,
    direction: row.direction,
    status: row.status,
    remark: row.remark
  });
  if (!res.error) {
    message.success('指标已保存');
    await loadMetrics();
  }
}

async function generate() {
  generating.value = true;
  const res = await generateKpi(period.value);
  generating.value = false;
  if (res.error) return;
  message.success(`已生成 ${res.data ?? 0} 名员工的绩效`);
  await loadSummaries();
}

async function openDetail(row: PerformanceSummary) {
  const { data, error } = await fetchKpiSummary(row.employeeId, period.value);
  if (error || !data) return;
  detail.value = data;
  detailVisible.value = true;
}

function statusText(status: string) {
  return status === 'LOCKED'
    ? '已锁定'
    : status === 'CONFIRMED'
      ? '已确认'
      : status === 'PENDING_APPROVAL'
        ? '审批中'
        : '已计算';
}

async function submitRow(row: PerformanceSummary) {
  const res = await submitKpiApproval(row.employeeId, period.value);
  if (res.error) return;
  message.success('绩效已提交审批');
  await loadSummaries();
}

async function confirmRow(row: PerformanceSummary) {
  const res = await confirmKpiSummary(row.employeeId, period.value);
  if (res.error) return;
  message.success('绩效已确认');
  await loadSummaries();
}

async function lockRow(row: PerformanceSummary) {
  const res = await lockKpiSummary(row.employeeId, period.value);
  if (res.error) return;
  message.success('绩效已锁定，工资单可计入绩效工资');
  await loadSummaries();
}

async function openTargets(row: PerformanceSummary) {
  targetEmployee.value = row;
  const { data, error } = await fetchKpiTargets(row.employeeId, period.value);
  if (error) return;
  const values: Record<string, number> = {};
  metrics.value.forEach(metric => {
    const found = (data || []).find(item => item.metricCode === metric.code);
    values[metric.code] = found ? Number(found.targetValue) : Number(metric.defaultTarget || 0);
  });
  targetValues.value = values;
  targetVisible.value = true;
}

async function saveTargets() {
  if (!targetEmployee.value) return;
  targetSaving.value = true;
  const results = await Promise.all(
    metrics.value.map(metric =>
      saveKpiTarget({
        employeeId: targetEmployee.value!.employeeId,
        period: period.value,
        metricCode: metric.code,
        targetValue: Number(targetValues.value[metric.code] || 0)
      })
    )
  );
  targetSaving.value = false;
  if (results.some(result => result.error)) {
    message.error('部分目标保存失败');
    return;
  }
  message.success('员工目标已保存');
  targetVisible.value = false;
  await loadSummaries();
}

onMounted(async () => {
  await Promise.all([loadMetrics(), loadSummaries()]);
});
</script>

<template>
  <div class="flex-col-stretch gap-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="flex flex-wrap items-center gap-12px">
        <div class="text-16px font-500">绩效考核</div>
        <div class="flex-1"></div>
        <NInput v-model:value="period" class="w-140px" placeholder="yyyy-MM" />
        <NButton :loading="loading" @click="loadSummaries">查询</NButton>
        <NButton v-if="has('hr:performance:generate')" type="primary" :loading="generating" @click="generate">
          生成绩效
        </NButton>
      </div>
      <div class="mt-8px text-12px text-#888">
        评分规则：达成率 × 100，封顶 120；按权重汇总；系数 0.5–1.5，绩效工资 = 绩效基数 × 系数。
        已启用迟到扣款的考勤组员工，迟到次数/迟到分钟指标记 0，避免与工资扣款重复惩罚。
      </div>
    </NCard>

    <NCard :bordered="false" title="指标与权重" class="card-wrapper">
      <NDataTable
        :columns="metricColumns"
        :data="metrics"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="850"
      />
    </NCard>

    <NCard :bordered="false" title="考核结果" class="card-wrapper">
      <NDataTable
        :columns="summaryColumns"
        :data="summaries"
        :loading="loading"
        :row-key="row => row.employeeId"
        :pagination="false"
        :scroll-x="1000"
      />
    </NCard>

    <NModal
      v-model:show="targetVisible"
      preset="card"
      :title="`员工目标 - ${targetEmployee?.employeeName || ''} ${period}`"
      style="width: 620px"
    >
      <div v-for="metric in metrics" :key="metric.code" class="mb-10px flex items-center gap-12px">
        <div class="w-200px text-13px">{{ metric.name }}</div>
        <NInputNumber v-model:value="targetValues[metric.code]" class="flex-1" :min="0" :precision="2" />
      </div>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="targetVisible = false">取消</NButton>
          <NButton type="primary" :loading="targetSaving" @click="saveTargets">保存目标</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="720">
      <NDrawerContent :title="`绩效明细 - ${detail?.employeeName || ''} ${period}`" closable>
        <template v-if="detail">
          <NSpace class="mb-12px">
            <NTag type="info">总分 {{ Number(detail.totalScore || 0).toFixed(2) }}</NTag>
            <NTag :type="detail.grade === 'A' ? 'success' : detail.grade === 'D' ? 'error' : 'warning'">
              {{ detail.grade }}
            </NTag>
            <NTag>系数 {{ Number(detail.coefficient || 0).toFixed(2) }}</NTag>
            <NTag>绩效工资 {{ money(detail.performanceAmount) }}</NTag>
          </NSpace>
          <NDataTable
            :columns="scoreColumns"
            :data="detail.scores"
            :row-key="row => row.metricCode"
            :pagination="false"
          />
        </template>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
