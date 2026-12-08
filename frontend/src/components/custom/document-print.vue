<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useMessage } from 'naive-ui';
import dayjs from 'dayjs';
import {
  fetchContract,
  fetchOrder,
  fetchPayroll,
  fetchStockIn,
  fetchStockOut,
  fetchStocktake,
  fetchTransfer
} from '@/service/api';
import type {
  ContractView,
  OrderView,
  PayrollView,
  StockDocumentView,
  StocktakeView,
  TransferView
} from '@/service/api';
import { useBrandingStore } from '@/store/modules/branding';
import printCss from './document-print.css?inline';

defineOptions({
  name: 'DocumentPrint'
});

type PrintType = 'contract' | 'purchase' | 'stock-in' | 'stock-out' | 'transfer' | 'stocktake' | 'payslip';

const props = defineProps<{
  show: boolean;
  type: PrintType;
  id: string;
}>();

const emit = defineEmits<{
  'update:show': [value: boolean];
}>();

const message = useMessage();
const branding = useBrandingStore();
const brandName = computed(() => branding.name || '山东宇硕化工有限公司');
const loading = ref(false);

const contract = ref<ContractView | null>(null);
const order = ref<OrderView | null>(null);
const stockDoc = ref<StockDocumentView | null>(null);
const transfer = ref<TransferView | null>(null);
const stocktake = ref<StocktakeView | null>(null);
const payroll = ref<PayrollView | null>(null);

const titles: Record<PrintType, string> = {
  contract: '销售合同',
  purchase: '采购订单',
  'stock-in': '入库单',
  'stock-out': '出库单',
  transfer: '调拨单',
  stocktake: '盘点单',
  payslip: '工资条'
};

const title = computed(() => titles[props.type]);

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  PENDING: '待生效',
  CONFIRMED: '已确认',
  ACTIVE: '生效执行',
  RECEIVED: '已入库',
  COMPLETED: '已完成',
  CLOSED: '已关闭',
  CANCELLED: '已取消'
};

function statusText(value: string | null | undefined) {
  return value ? statusLabels[value] || value : '-';
}

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function quantity(value: number | null | undefined) {
  return Number(value || 0)
    .toFixed(4)
    .replace(/\.?0+$/, '');
}

function date(value: string | null | undefined) {
  return value || '-';
}

async function load() {
  if (!props.id) return;
  loading.value = true;
  contract.value = null;
  order.value = null;
  stockDoc.value = null;
  transfer.value = null;
  stocktake.value = null;
  payroll.value = null;
  if (props.type === 'contract') {
    const { data, error } = await fetchContract(props.id);
    if (!error && data) contract.value = data;
  } else if (props.type === 'purchase') {
    const { data, error } = await fetchOrder(props.id);
    if (!error && data) order.value = data;
  } else if (props.type === 'stock-in') {
    const { data, error } = await fetchStockIn(props.id);
    if (!error && data) stockDoc.value = data;
  } else if (props.type === 'stock-out') {
    const { data, error } = await fetchStockOut(props.id);
    if (!error && data) stockDoc.value = data;
  } else if (props.type === 'transfer') {
    const { data, error } = await fetchTransfer(props.id);
    if (!error && data) transfer.value = data;
  } else if (props.type === 'stocktake') {
    const { data, error } = await fetchStocktake(props.id);
    if (!error && data) stocktake.value = data;
  } else if (props.type === 'payslip') {
    const { data, error } = await fetchPayroll(props.id);
    if (!error && data) payroll.value = data;
  }
  loading.value = false;
}

watch(
  () => [props.show, props.id, props.type] as const,
  ([show]) => {
    if (show) load();
  }
);

function close() {
  emit('update:show', false);
}

function print() {
  if (loading.value) {
    message.warning('单据加载中，请稍候');
    return;
  }
  const area = document.querySelector('.print-area');
  if (!area) return;
  const win = window.open('', '_blank', 'width=900,height=1200');
  if (!win) {
    message.error('浏览器阻止了打印窗口，请允许弹窗后重试');
    return;
  }
  win.document.write(`<!doctype html><html lang="zh-CN"><head><meta charset="utf-8" />
    <title>${title.value}</title><style>${printCss}</style></head>
    <body><div class="print-area">${area.innerHTML}</div></body></html>`);
  win.document.close();
  win.focus();
  setTimeout(() => win.print(), 400);
}
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :title="`打印${title}`"
    style="width: 920px"
    @update:show="value => emit('update:show', value)"
  >
    <NSpin :show="loading">
      <div class="print-area">
        <div class="print-header">
          <div>
            <div class="print-company">{{ brandName }}</div>
            <div class="print-sub">企业管理系统</div>
          </div>
          <div class="text-right">
            <div class="print-title">{{ title }}</div>
            <div class="print-code">
              {{ contract?.code || order?.code || stockDoc?.code || transfer?.code || stocktake?.code || '' }}
            </div>
          </div>
        </div>

        <!-- 销售合同 -->
        <template v-if="contract">
          <table class="print-meta">
            <tbody>
              <tr>
                <td>客户名称：{{ contract.customerName || '-' }}</td>
                <td>签订日期：{{ date(contract.signDate) }}</td>
                <td>负责人：{{ contract.ownerName || '-' }}</td>
              </tr>
              <tr>
                <td>合同主题：{{ contract.title }}</td>
                <td>合同类型：{{ contract.type === 'SERVICE' ? '服务' : '产品销售' }}</td>
                <td>状态：{{ statusText(contract.status) }}</td>
              </tr>
              <tr>
                <td colspan="3">付款条件：{{ contract.paymentTerms || '-' }}</td>
              </tr>
            </tbody>
          </table>
          <table class="print-table">
            <thead>
              <tr>
                <th style="width: 40px">序号</th>
                <th>产品/服务</th>
                <th>规格</th>
                <th style="width: 60px">单位</th>
                <th style="width: 90px">数量</th>
                <th style="width: 100px">单价</th>
                <th style="width: 80px">税率</th>
                <th style="width: 110px">含税金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in contract.items" :key="item.id">
                <td class="text-center">{{ item.lineNo }}</td>
                <td>{{ item.productName }}</td>
                <td>{{ item.spec || '-' }}</td>
                <td class="text-center">{{ item.unit || '-' }}</td>
                <td class="text-right">{{ quantity(item.quantity) }}</td>
                <td class="text-right">{{ money(item.unitPrice) }}</td>
                <td class="text-center">{{ (Number(item.taxRate || 0) * 100).toFixed(2) }}%</td>
                <td class="text-right">{{ money(item.amountInclTax) }}</td>
              </tr>
            </tbody>
          </table>
          <div class="print-totals">
            <div>未税金额：{{ money(contract.amountExclTax) }}</div>
            <div>税额：{{ money(contract.taxAmount) }}</div>
            <div>优惠：{{ money(contract.discountAmount) }}</div>
            <div>运费：{{ money(contract.freightAmount) }}</div>
            <div class="print-total">合同总额：{{ money(contract.totalAmount) }}</div>
          </div>
          <div class="print-remark">备注：{{ contract.remark || '-' }}</div>
          <div class="print-sign">
            <span>甲方（盖章）：</span>
            <span>乙方（盖章）：</span>
            <span>日期：____年__月__日</span>
          </div>
        </template>

        <!-- 采购订单 -->
        <template v-if="order">
          <table class="print-meta">
            <tbody>
              <tr>
                <td>供应商：{{ order.supplierName || '-' }}</td>
                <td>下单日期：{{ date(order.orderDate) }}</td>
                <td>预计到货：{{ date(order.expectedDate) }}</td>
              </tr>
              <tr>
                <td>订单编号：{{ order.code }}</td>
                <td>状态：{{ statusText(order.status) }}</td>
                <td>入库单号：{{ order.stockInCode || '-' }}</td>
              </tr>
            </tbody>
          </table>
          <table class="print-table">
            <thead>
              <tr>
                <th style="width: 40px">序号</th>
                <th>产品名称</th>
                <th style="width: 70px">单位</th>
                <th style="width: 100px">数量</th>
                <th style="width: 110px">单价</th>
                <th style="width: 120px">金额</th>
                <th>备注</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in order.items" :key="item.id">
                <td class="text-center">{{ index + 1 }}</td>
                <td>{{ item.productName }}</td>
                <td class="text-center">{{ item.unit || '-' }}</td>
                <td class="text-right">{{ quantity(item.quantity) }}</td>
                <td class="text-right">{{ money(item.unitPrice) }}</td>
                <td class="text-right">{{ money(item.amount) }}</td>
                <td>{{ item.remark || '-' }}</td>
              </tr>
            </tbody>
          </table>
          <div class="print-totals">
            <div>数量合计：{{ quantity(order.totalQuantity) }}</div>
            <div class="print-total">金额合计：{{ money(order.totalAmount) }}</div>
          </div>
          <div class="print-remark">备注：{{ order.remark || '-' }}</div>
          <div class="print-sign">
            <span>采购负责人：</span>
            <span>供应商确认：</span>
            <span>日期：____年__月__日</span>
          </div>
        </template>

        <!-- 入库/出库 -->
        <template v-if="stockDoc">
          <table class="print-meta">
            <tbody>
              <tr>
                <td>仓库：{{ stockDoc.warehouseName || '-' }}</td>
                <td>业务日期：{{ date(stockDoc.bizDate) }}</td>
                <td>状态：{{ statusText(stockDoc.status) }}</td>
              </tr>
            </tbody>
          </table>
          <table class="print-table">
            <thead>
              <tr>
                <th style="width: 40px">序号</th>
                <th>产品名称</th>
                <th style="width: 120px">批号</th>
                <th style="width: 70px">单位</th>
                <th style="width: 100px">数量</th>
                <th style="width: 110px">单价</th>
                <th style="width: 120px">金额</th>
                <th>备注</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in stockDoc.items" :key="item.id">
                <td class="text-center">{{ index + 1 }}</td>
                <td>{{ item.productName }}</td>
                <td>{{ item.batchNo || '-' }}</td>
                <td class="text-center">{{ item.unit || '-' }}</td>
                <td class="text-right">{{ quantity(item.quantity) }}</td>
                <td class="text-right">{{ money(item.unitPrice) }}</td>
                <td class="text-right">{{ money(item.amount) }}</td>
                <td>{{ item.remark || '-' }}</td>
              </tr>
            </tbody>
          </table>
          <div class="print-totals">
            <div>数量合计：{{ quantity(stockDoc.totalQuantity) }}</div>
            <div class="print-total">金额合计：{{ money(stockDoc.totalAmount) }}</div>
          </div>
          <div class="print-remark">备注：{{ stockDoc.remark || '-' }}</div>
          <div class="print-sign">
            <span>制单：</span>
            <span>仓库：</span>
            <span>审核：</span>
            <span>日期：____年__月__日</span>
          </div>
        </template>

        <!-- 调拨单 -->
        <template v-if="transfer">
          <table class="print-meta">
            <tbody>
              <tr>
                <td>调出仓库：{{ transfer.fromWarehouseName || '-' }}</td>
                <td>调入仓库：{{ transfer.toWarehouseName || '-' }}</td>
                <td>业务日期：{{ date(transfer.bizDate) }}</td>
              </tr>
              <tr>
                <td>单据编号：{{ transfer.code }}</td>
                <td>状态：{{ statusText(transfer.status) }}</td>
                <td></td>
              </tr>
            </tbody>
          </table>
          <table class="print-table">
            <thead>
              <tr>
                <th style="width: 40px">序号</th>
                <th>产品名称</th>
                <th style="width: 120px">批号</th>
                <th style="width: 70px">单位</th>
                <th style="width: 110px">数量</th>
                <th style="width: 110px">单价</th>
                <th style="width: 120px">金额</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in transfer.items" :key="item.id">
                <td class="text-center">{{ index + 1 }}</td>
                <td>{{ item.productName }}</td>
                <td>{{ item.batchNo || '-' }}</td>
                <td class="text-center">{{ item.unit || '-' }}</td>
                <td class="text-right">{{ quantity(item.quantity) }}</td>
                <td class="text-right">{{ money(item.unitPrice) }}</td>
                <td class="text-right">{{ money(item.amount) }}</td>
              </tr>
            </tbody>
          </table>
          <div class="print-totals">
            <div>数量合计：{{ quantity(transfer.totalQuantity) }}</div>
            <div class="print-total">金额合计：{{ money(transfer.totalAmount) }}</div>
          </div>
          <div class="print-remark">备注：{{ transfer.remark || '-' }}</div>
          <div class="print-sign">
            <span>调出仓：</span>
            <span>调入仓：</span>
            <span>审核：</span>
            <span>日期：____年__月__日</span>
          </div>
        </template>

        <!-- 盘点单 -->
        <template v-if="stocktake">
          <table class="print-meta">
            <tbody>
              <tr>
                <td>仓库：{{ stocktake.warehouseName || '-' }}</td>
                <td>业务日期：{{ date(stocktake.bizDate) }}</td>
                <td>状态：{{ statusText(stocktake.status) }}</td>
              </tr>
            </tbody>
          </table>
          <table class="print-table">
            <thead>
              <tr>
                <th style="width: 40px">序号</th>
                <th>产品名称</th>
                <th style="width: 70px">单位</th>
                <th style="width: 110px">账面数量</th>
                <th style="width: 110px">实盘数量</th>
                <th style="width: 110px">差异</th>
                <th>备注</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(item, index) in stocktake.items" :key="item.id">
                <td class="text-center">{{ index + 1 }}</td>
                <td>{{ item.productName }}</td>
                <td class="text-center">{{ item.unit || '-' }}</td>
                <td class="text-right">{{ quantity(item.bookQty) }}</td>
                <td class="text-right">{{ quantity(item.actualQty) }}</td>
                <td class="text-right">{{ quantity(item.diffQty) }}</td>
                <td>{{ item.remark || '-' }}</td>
              </tr>
            </tbody>
          </table>
          <div class="print-totals">
            <div>实盘合计：{{ quantity(stocktake.totalQuantity) }}</div>
            <div class="print-total">差异合计：{{ quantity(stocktake.diffQuantity) }}</div>
          </div>
          <div class="print-remark">备注：{{ stocktake.remark || '-' }}</div>
          <div class="print-sign">
            <span>盘点人：</span>
            <span>复核人：</span>
            <span>日期：____年__月__日</span>
          </div>
        </template>

        <!-- 工资条 -->
        <template v-if="payroll">
          <table class="print-meta">
            <tbody>
              <tr>
                <td>工资月份：{{ payroll.period }}</td>
                <td>员工：{{ payroll.realName || payroll.username || '-' }}</td>
                <td>状态：{{ payroll.status === 'PAID' ? '已发放' : '待发放' }}</td>
              </tr>
            </tbody>
          </table>
          <table class="print-table">
            <thead>
              <tr>
                <th style="width: 40px">序号</th>
                <th>项目</th>
                <th style="width: 200px">金额</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td class="text-center">1</td>
                <td>基本工资</td>
                <td class="text-right">{{ money(payroll.baseSalary) }}</td>
              </tr>
              <tr>
                <td class="text-center">2</td>
                <td>考勤扣款（{{ payroll.attendanceDays }}/{{ payroll.standardDays }} 天）</td>
                <td class="text-right">-{{ money(payroll.attendanceDeduction) }}</td>
              </tr>
              <tr>
                <td class="text-center">3</td>
                <td>绩效提成</td>
                <td class="text-right">{{ money(payroll.commissionAmount) }}</td>
              </tr>
              <tr>
                <td class="text-center">4</td>
                <td>奖金</td>
                <td class="text-right">{{ money(payroll.bonusAmount) }}</td>
              </tr>
              <tr>
                <td class="text-center">5</td>
                <td>社保个人部分</td>
                <td class="text-right">-{{ money(payroll.socialInsurance) }}</td>
              </tr>
              <tr>
                <td class="text-center">6</td>
                <td>公积金个人部分</td>
                <td class="text-right">-{{ money(payroll.housingFund) }}</td>
              </tr>
              <tr>
                <td class="text-center">7</td>
                <td>个人所得税</td>
                <td class="text-right">-{{ money(payroll.incomeTax) }}</td>
              </tr>
              <tr>
                <td class="text-center">8</td>
                <td>其他扣款</td>
                <td class="text-right">-{{ money(payroll.deductionAmount) }}</td>
              </tr>
              <tr>
                <td class="text-center">9</td>
                <td>应发合计</td>
                <td class="text-right">{{ money(payroll.grossAmount) }}</td>
              </tr>
              <tr>
                <td class="text-center"></td>
                <td class="print-total">实发工资</td>
                <td class="text-right print-total">{{ money(payroll.netAmount) }}</td>
              </tr>
            </tbody>
          </table>
          <div class="print-remark">备注：{{ payroll.remark || '-' }}</div>
          <div class="print-sign">
            <span>员工签收：</span>
            <span>日期：____年__月__日</span>
          </div>
        </template>

        <div class="print-footer">打印时间：{{ dayjs().format('YYYY-MM-DD HH:mm') }}　{{ brandName }}</div>
      </div>
    </NSpin>

    <template #footer>
      <div class="flex justify-end gap-12px">
        <NButton @click="close">关闭</NButton>
        <NButton type="primary" @click="print">打印 / 另存 PDF</NButton>
      </div>
    </template>
  </NModal>
</template>

<style src="./document-print.css"></style>
