<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { fetchDashboardInsights, fetchDashboardSummary } from '@/service/api';
import type { DashboardInsights, DashboardSummary } from '@/service/api';
import { useAuthStore } from '@/store/modules/auth';
import { useBrandingStore } from '@/store/modules/branding';
import { useEcharts } from '@/hooks/common/echarts';
import type { ECOption } from '@/hooks/common/echarts';

const router = useRouter();
const authStore = useAuthStore();
const brandingStore = useBrandingStore();

const brandName = computed(() => brandingStore.name || '山东宇硕化工有限公司');
const userName = computed(() => authStore.userInfo.userName || '用户');
const isPlatformWorkspace = computed(() => authStore.userInfo.tenantId === '1');
const summary = ref<DashboardSummary | null>(null);
const insights = ref<DashboardInsights | null>(null);

function money(value: number | null | undefined) {
  return value === null || value === undefined ? '--' : Number(value).toFixed(2);
}

const stats = computed(() => [
  {
    label: '客户总数',
    value: summary.value ? String(summary.value.customerCount) : '--',
    hint: `本月新增 ${summary.value?.newCustomerCount ?? 0}`
  },
  {
    label: '合同总额',
    value: money(summary.value?.contractAmount),
    hint: `合同数 ${summary.value?.contractCount ?? 0}`
  },
  {
    label: '本月销售额',
    value: money(insights.value?.monthSalesAmount),
    hint: '按合同签订日期'
  },
  {
    label: '本月毛利',
    value: money(insights.value?.monthGrossProfit),
    hint: '合同毛利合计'
  },
  {
    label: '本月采购额',
    value: money(insights.value?.monthPurchaseAmount),
    hint: '采购订单（不含取消）'
  },
  {
    label: '本月提成',
    value: money(insights.value?.monthCommissionAmount),
    hint: '合同完成自动计提'
  },
  {
    label: '库存金额',
    value: money(insights.value?.inventoryValue),
    hint: '按产品采购价估算'
  },
  {
    label: '待收款',
    value: money(summary.value?.receivableAmount),
    hint: `逾期 ${money(summary.value?.overdueAmount)}`
  }
]);

function emptyTrendOption(): ECOption {
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: ['销售额', '采购额'], top: 0 },
    grid: { left: 56, right: 20, top: 40, bottom: 32 },
    xAxis: { type: 'category', data: [] },
    yAxis: { type: 'value' },
    series: [
      { name: '销售额', type: 'line', smooth: true, areaStyle: { opacity: 0.12 }, data: [] },
      { name: '采购额', type: 'line', smooth: true, data: [] }
    ]
  };
}

function emptyAgingOption(): ECOption {
  return {
    tooltip: { trigger: 'item' },
    legend: { bottom: 0 },
    series: [
      {
        name: '应收账龄',
        type: 'pie',
        radius: ['45%', '70%'],
        data: [],
        label: { formatter: '{b}\n{d}%' }
      }
    ]
  };
}

const { domRef: trendRef, setOptions: setTrendOptions } = useEcharts(() => emptyTrendOption(), {
  onRender() {},
  onUpdated(instance) {
    instance.hideLoading();
  }
});
const { domRef: agingRef, setOptions: setAgingOptions } = useEcharts(() => emptyAgingOption(), {
  onRender() {},
  onUpdated(instance) {
    instance.hideLoading();
  }
});

const shortcuts = [
  { label: '客户列表', desc: '客户档案与联系人', path: '/crm/customer' },
  { label: '合同列表', desc: '合同/明细/收款计划', path: '/sales/contract' },
  { label: '库存查询', desc: '库存余额与流水', path: '/inventory/stock' },
  { label: '采购订单', desc: '采购下单与入库', path: '/purchase/order' },
  { label: '应收管理', desc: '合同应收与收款', path: '/finance/receivable' },
  { label: '工资单', desc: '提成与月度工资', path: '/performance/payroll' }
];

function go(path: string) {
  router.push(path);
}

onMounted(async () => {
  const [summaryRes, insightsRes] = await Promise.all([fetchDashboardSummary(), fetchDashboardInsights()]);
  if (!summaryRes.error && summaryRes.data) summary.value = summaryRes.data;
  if (!insightsRes.error && insightsRes.data) {
    insights.value = insightsRes.data;
    const sales = insightsRes.data.salesTrend;
    const purchase = insightsRes.data.purchaseTrend;
    setTrendOptions({
      tooltip: { trigger: 'axis' },
      legend: { data: ['销售额', '采购额'], top: 0 },
      grid: { left: 56, right: 20, top: 40, bottom: 32 },
      xAxis: { type: 'category', data: sales.map(point => point.month) },
      yAxis: { type: 'value' },
      series: [
        {
          name: '销售额',
          type: 'line',
          smooth: true,
          areaStyle: { opacity: 0.12 },
          data: sales.map(point => point.amount)
        },
        { name: '采购额', type: 'line', smooth: true, data: purchase.map(point => point.amount) }
      ]
    });
    setAgingOptions({
      tooltip: { trigger: 'item' },
      legend: { bottom: 0 },
      series: [
        {
          name: '应收账龄',
          type: 'pie',
          radius: ['45%', '70%'],
          data: insightsRes.data.receivableAging.map(bucket => ({ name: bucket.label, value: bucket.amount })),
          label: { formatter: '{b}\n{d}%' }
        }
      ]
    });
  }
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="flex flex-wrap items-center justify-between gap-16px">
        <div>
          <h2 class="m-0 text-22px">{{ brandName }} 工作台</h2>
          <p class="mt-8px mb-0 text-14px text-#888">
            你好，{{ userName }}。客户、合同、库存、采购、财务与绩效已打通，数据实时来自后端。
          </p>
        </div>
        <NTag type="success" round>系统运行正常</NTag>
      </div>
    </NCard>

    <NGrid class="mt-16px" :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi v-for="item in stats" :key="item.label" span="12 m:6">
        <NCard :bordered="false" class="card-wrapper">
          <div class="text-13px text-#888">{{ item.label }}</div>
          <div class="mt-8px text-24px font-600">{{ item.value }}</div>
          <div class="mt-4px text-12px text-#aaa">{{ item.hint }}</div>
        </NCard>
      </NGi>
    </NGrid>

    <NGrid class="mt-16px" :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi span="24 m:16">
        <NCard title="近 6 个月销售 / 采购趋势" :bordered="false" class="card-wrapper">
          <div ref="trendRef" class="h-300px w-full"></div>
        </NCard>
      </NGi>
      <NGi span="24 m:8">
        <NCard title="应收账龄" :bordered="false" class="card-wrapper">
          <div ref="agingRef" class="h-300px w-full"></div>
        </NCard>
      </NGi>
    </NGrid>

    <NGrid class="mt-16px" :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi span="24 m:12">
        <NCard title="库存预警" :bordered="false" class="card-wrapper">
          <div v-if="!insights?.lowStock?.length" class="py-24px text-center text-13px text-#888">
            暂无低于安全库存的产品
          </div>
          <div v-else class="flex flex-col gap-10px">
            <div
              v-for="item in insights.lowStock"
              :key="item.id"
              class="flex items-center justify-between border-b border-#f0f0f0 pb-8px"
            >
              <div>
                <div class="text-14px">{{ item.name }}</div>
                <div class="text-12px text-#888">{{ item.code }}</div>
              </div>
              <div class="text-right">
                <div class="text-#d03050 font-500">库存 {{ Number(item.quantity || 0) }}</div>
                <div class="text-12px text-#888">安全库存 {{ Number(item.safetyStock || 0) }}</div>
              </div>
            </div>
          </div>
        </NCard>
      </NGi>
      <NGi span="24 m:12">
        <NCard title="快捷入口" :bordered="false" class="card-wrapper">
          <div class="flex flex-wrap gap-12px">
            <NButton v-for="item in shortcuts" :key="item.path" secondary @click="go(item.path)">
              {{ item.label }}
            </NButton>
          </div>
          <div class="mt-16px flex flex-col gap-8px">
            <div v-for="item in shortcuts" :key="item.path" class="flex items-center justify-between text-14px">
              <span>{{ item.label }}</span>
              <span class="text-#888">{{ item.desc }}</span>
            </div>
          </div>
        </NCard>
      </NGi>
    </NGrid>

    <NGrid class="mt-16px" :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi v-if="isPlatformWorkspace" span="24">
        <NCard title="当前进度" :bordered="false" class="card-wrapper">
          <NSteps :current="7">
            <NStep title="M0 平台基座" status="finish" />
            <NStep title="M1 CRM 与销售" status="finish" />
            <NStep title="M2 库存与批次" status="finish" />
            <NStep title="M3 采购" status="finish" />
            <NStep title="M4 财务" status="finish" />
            <NStep title="M5 绩效工资" status="finish" />
            <NStep title="M6 可视化工作台" status="process" />
          </NSteps>
        </NCard>
      </NGi>
    </NGrid>
  </div>
</template>
