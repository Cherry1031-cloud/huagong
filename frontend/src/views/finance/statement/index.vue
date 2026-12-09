<script setup lang="ts">
import { computed, h, onActivated, onMounted, reactive, ref } from 'vue';
import { NButton, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { fetchCustomerPage, fetchCustomerStatement, fetchSupplierPage, fetchSupplierStatement } from '@/service/api';
import type { CustomerStatementView, StatementLine, SupplierStatementView } from '@/service/api';
import { useBrandingStore } from '@/store/modules/branding';
import printCss from '@/components/custom/document-print.css?inline';

defineOptions({
  name: 'FinanceStatement'
});

const message = useMessage();
const branding = useBrandingStore();
const brandName = computed(() => branding.name || '山东宇硕化工有限公司');

const type = ref<'customer' | 'supplier'>('customer');
const typeOptions: SelectOption[] = [
  { label: '客户应收对账单', value: 'customer' },
  { label: '供应商应付对账单', value: 'supplier' }
];

const partners = ref<{ id: string; name: string }[]>([]);
const partnerOptions = computed<SelectOption[]>(() =>
  partners.value.map(item => ({ label: item.name, value: item.id }))
);
const partnerId = ref<string | null>(null);
const dateRange = ref<[number, number] | null>(null);
const loading = ref(false);
const statement = ref<CustomerStatementView | SupplierStatementView | null>(null);
const query = reactive({ current: 1, size: 10 });

const partnerName = computed(() => {
  if (!statement.value) return '';
  return 'customerName' in statement.value ? statement.value.customerName : statement.value.supplierName;
});

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

const columns: DataTableColumns<StatementLine> = [
  { title: '单号', key: 'code', width: 150 },
  { title: '项目', key: 'title', minWidth: 180, render: row => row.title || '-' },
  { title: '日期', key: 'date', width: 120, render: row => row.date || '-' },
  {
    title: type.value === 'customer' ? '应收金额' : '应付金额',
    key: 'amount',
    width: 130,
    render: row => money(row.amount)
  },
  {
    title: type.value === 'customer' ? '已收' : '已付',
    key: 'received',
    width: 120,
    render: row => money(row.received)
  },
  { title: '未结', key: 'outstanding', width: 120, render: row => money(row.outstanding) },
  {
    title: '状态',
    key: 'status',
    width: 110,
    render: row =>
      h(
        NTag,
        {
          size: 'small',
          type: row.status.includes('逾期')
            ? 'error'
            : row.status.includes('部分')
              ? 'warning'
              : row.status.includes('已')
                ? 'success'
                : 'default'
        },
        { default: () => row.status }
      )
  }
];

async function loadPartners(reset = true) {
  if (type.value === 'customer') {
    const { data, error } = await fetchCustomerPage({ current: 1, size: 200 });
    if (!error && data) partners.value = data.records.map(item => ({ id: item.id, name: item.name }));
  } else {
    const { data, error } = await fetchSupplierPage({ current: 1, size: 200 });
    if (!error && data) partners.value = data.records.map(item => ({ id: item.id, name: item.name }));
  }
  if (reset || (partnerId.value && !partners.value.some(item => item.id === partnerId.value))) {
    partnerId.value = null;
    statement.value = null;
  }
}

function onTypeChange() {
  statement.value = null;
  loadPartners();
}

async function load() {
  if (!partnerId.value) {
    message.warning('请选择客户或供应商');
    return;
  }
  loading.value = true;
  const params: { from?: string; to?: string } = {};
  if (dateRange.value) {
    params.from = dayjs(dateRange.value[0]).format('YYYY-MM-DD');
    params.to = dayjs(dateRange.value[1]).format('YYYY-MM-DD');
  }
  const res =
    type.value === 'customer'
      ? await fetchCustomerStatement(partnerId.value, params)
      : await fetchSupplierStatement(partnerId.value, params);
  loading.value = false;
  if (res.error || !res.data) return;
  statement.value = res.data;
}

function escapeHtml(value: string | null | undefined) {
  return String(value ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;');
}

function printStatement() {
  if (!statement.value) {
    message.warning('请先查询对账单');
    return;
  }
  const data = statement.value;
  const isCustomer = type.value === 'customer';
  const title = isCustomer ? '客户应收对账单' : '供应商应付对账单';
  const period = dateRange.value
    ? `${dayjs(dateRange.value[0]).format('YYYY-MM-DD')} 至 ${dayjs(dateRange.value[1]).format('YYYY-MM-DD')}`
    : '全部';
  const amountLabel = isCustomer ? '应收金额' : '应付金额';
  const settledLabel = isCustomer ? '已收' : '已付';
  const totals = isCustomer
    ? { amount: (data as CustomerStatementView).totalAmount, settled: (data as CustomerStatementView).totalReceived }
    : { amount: (data as SupplierStatementView).totalAmount, settled: (data as SupplierStatementView).totalPaid };
  const rows = data.lines
    .map(
      (line, index) => `<tr>
        <td class="text-center">${index + 1}</td>
        <td>${escapeHtml(line.code)}</td>
        <td>${escapeHtml(line.title)}</td>
        <td class="text-center">${escapeHtml(line.date)}</td>
        <td class="text-right">${money(line.amount)}</td>
        <td class="text-right">${money(line.received)}</td>
        <td class="text-right">${money(line.outstanding)}</td>
        <td class="text-center">${escapeHtml(line.status)}</td>
      </tr>`
    )
    .join('');
  const html = `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8" />
    <title>${title}</title><style>${printCss}</style></head><body><div class="print-area">
    <div class="print-header"><div><div class="print-company">${brandName.value}</div><div class="print-sub">企业管理系统</div></div>
    <div class="text-right"><div class="print-title">${title}</div><div class="print-code">${escapeHtml(partnerName.value)}</div></div></div>
    <table class="print-meta"><tbody><tr><td>往来单位：${escapeHtml(partnerName.value)}</td><td>期间：${period}</td><td>打印时间：${dayjs().format('YYYY-MM-DD HH:mm')}</td></tr></tbody></table>
    <table class="print-table"><thead><tr><th style="width:40px">序号</th><th>单号</th><th>项目</th><th style="width:100px">日期</th><th style="width:110px">${amountLabel}</th><th style="width:100px">${settledLabel}</th><th style="width:100px">未结</th><th style="width:90px">状态</th></tr></thead><tbody>${rows}</tbody></table>
    <div class="print-totals"><div>${amountLabel}合计：${money(totals.amount)}</div><div>${settledLabel}合计：${money(totals.settled)}</div><div class="print-total">未结合计：${money(data.totalOutstanding)}</div></div>
    <div class="print-sign"><span>${isCustomer ? '客户' : '供应商'}确认：</span><span>日期：____年__月__日</span></div>
    <div class="print-footer">${brandName.value} · ${title}</div>
    </div></body></html>`;
  const win = window.open('', '_blank', 'width=900,height=1200');
  if (!win) {
    message.error('浏览器阻止了打印窗口，请允许弹窗');
    return;
  }
  win.document.write(html);
  win.document.close();
  win.focus();
  setTimeout(() => win.print(), 400);
}

onMounted(() => {
  void loadPartners();
});

onActivated(() => {
  void loadPartners(false);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NSelect v-model:value="type" class="w-180px" :options="typeOptions" @update:value="onTypeChange" />
        <NSelect
          v-model:value="partnerId"
          class="w-240px"
          :options="partnerOptions"
          :placeholder="type === 'customer' ? '选择客户' : '选择供应商'"
          filterable
          clearable
        />
        <NDatePicker v-model:value="dateRange" type="daterange" class="w-260px" clearable />
        <NButton type="primary" :loading="loading" @click="load">查询</NButton>
        <NButton :disabled="!statement" @click="printStatement">打印 / 另存 PDF</NButton>
      </div>

      <div v-if="statement" class="mb-16px flex flex-wrap gap-24px">
        <div class="rounded-8px bg-#f7f8fa px-20px py-12px">
          <div class="text-12px text-#888">{{ type === 'customer' ? '应收合计' : '应付合计' }}</div>
          <div class="mt-4px text-22px font-600">{{ money(statement.totalAmount) }}</div>
        </div>
        <div class="rounded-8px bg-#f7f8fa px-20px py-12px">
          <div class="text-12px text-#888">{{ type === 'customer' ? '已收合计' : '已付合计' }}</div>
          <div class="mt-4px text-22px font-600">
            {{
              money(
                type === 'customer'
                  ? (statement as CustomerStatementView).totalReceived
                  : (statement as SupplierStatementView).totalPaid
              )
            }}
          </div>
        </div>
        <div class="rounded-8px bg-#f7f8fa px-20px py-12px">
          <div class="text-12px text-#888">未结合计</div>
          <div class="mt-4px text-22px font-600">{{ money(statement.totalOutstanding) }}</div>
        </div>
      </div>

      <NDataTable
        :columns="columns"
        :data="statement?.lines || []"
        :loading="loading"
        :row-key="row => row.code + row.date"
        :pagination="false"
        :scroll-x="1100"
      />
    </NCard>
  </div>
</template>
