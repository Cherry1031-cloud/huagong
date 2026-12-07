<script setup lang="ts">
import { computed, nextTick, watch } from 'vue';
import type { ReportColumn } from '@/service/api';
import { useEcharts } from '@/hooks/common/echarts';
import type { ECOption } from '@/hooks/common/echarts';

defineOptions({
  name: 'ReportChart'
});

const props = defineProps<{
  columns: ReportColumn[];
  rows: unknown[][];
  dimensionKey: string | null;
  metricKey: string | null;
  chartType: string;
}>();

function formatCell(value: unknown) {
  if (value === null || value === undefined || value === '') return '-';
  if (typeof value === 'number') return Number.isInteger(value) ? String(value) : Number(value).toFixed(2);
  return String(value);
}

const points = computed(() => {
  const dimensionIndex = props.columns.findIndex(column => column.key === props.dimensionKey);
  const metricIndex = props.columns.findIndex(column => column.key === props.metricKey);
  if (dimensionIndex < 0 || metricIndex < 0) return [];

  const grouped = new Map<string, number>();
  props.rows.forEach(row => {
    const name = String(formatCell(row[dimensionIndex]));
    const value = Number(row[metricIndex]);
    if (!Number.isFinite(value)) return;
    grouped.set(name, (grouped.get(name) || 0) + value);
  });
  const result = Array.from(grouped, ([name, value]) => ({ name, value }));
  return props.chartType === 'pie' ? result.sort((a, b) => b.value - a.value) : result;
});

const option = computed<ECOption>(() => {
  const metricLabel = props.columns.find(column => column.key === props.metricKey)?.label || '数值';

  if (props.chartType === 'pie') {
    return {
      tooltip: { trigger: 'item' },
      legend: { type: 'scroll', bottom: 0 },
      series: [
        {
          name: metricLabel,
          type: 'pie',
          radius: ['40%', '68%'],
          center: ['50%', '45%'],
          data: points.value.slice(0, 30).map(point => ({ name: point.name, value: point.value })),
          label: { formatter: '{b}\n{d}%' }
        }
      ]
    };
  }

  const shown = points.value.slice(0, 50);
  return {
    tooltip: { trigger: 'axis' },
    grid: { left: 64, right: 24, top: 32, bottom: shown.length > 8 ? 72 : 40 },
    xAxis: {
      type: 'category',
      data: shown.map(point => point.name),
      axisLabel: { interval: 0, rotate: shown.length > 8 ? 30 : 0 }
    },
    yAxis: { type: 'value' },
    series: [
      {
        name: metricLabel,
        type: props.chartType === 'bar' ? 'bar' : 'line',
        smooth: props.chartType === 'line',
        barMaxWidth: 42,
        areaStyle: props.chartType === 'line' ? { opacity: 0.12 } : undefined,
        data: shown.map(point => point.value)
      }
    ]
  };
});

const { domRef, chart } = useEcharts(() => option.value, {
  onRender(instance) {
    instance.hideLoading();
    instance.setOption(option.value, true);
  },
  onUpdated(instance) {
    instance.hideLoading();
  }
});

watch(
  option,
  async () => {
    await nextTick();
    chart.value?.setOption(option.value, true);
  },
  { deep: true }
);
</script>

<template>
  <div ref="domRef" class="h-420px w-full" />
</template>
