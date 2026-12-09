<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { fetchEinvoice, fetchEinvoicePage, fetchInvoicePage, issueEinvoice, voidEinvoice } from '@/service/api';
import type { EinvoicePayload, EinvoiceView, InvoiceView } from '@/service/api';
import { useBrandingStore } from '@/store/modules/branding';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';

defineOptions({
  name: 'FinanceEinvoices'
});

const message = useMessage();
const { has } = usePermission();
const branding = useBrandingStore();

const statusLabels: Record<string, string> = { ISSUED: '已开具', VOID: '已作废' };
const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<EinvoiceView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', status: null as string | null });

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<EinvoiceView> = [
  { title: '电子发票号', key: 'einvoiceNo', width: 150 },
  { title: '源发票号', key: 'invoiceNo', width: 150 },
  { title: '购方', key: 'buyerName', minWidth: 180 },
  { title: '销方', key: 'sellerName', minWidth: 160 },
  { title: '币种', key: 'currency', width: 80 },
  { title: '价税合计', key: 'totalAmount', width: 130, render: row => money(row.totalAmount) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'ISSUED' ? 'success' : 'error' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '开具时间', key: 'issuedAt', width: 160, render: row => time(row.issuedAt) },
  {
    title: '操作',
    key: 'actions',
    width: 160,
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
              row.status === 'ISSUED'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runVoid(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'warning', ghost: true, disabled: !has('fin:einvoice:update') },
                          { default: () => '作废' }
                        ),
                      default: () => '确认作废该电子发票？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

interface Form {
  invoiceId: string | null;
  buyerName: string;
  buyerTaxNo: string;
  sellerName: string;
  sellerTaxNo: string;
  remark: string;
}

function emptyForm(): Form {
  return {
    invoiceId: null,
    buyerName: '',
    buyerTaxNo: '',
    sellerName: branding.name || '山东宇硕化工有限公司',
    sellerTaxNo: '',
    remark: ''
  };
}

const showModal = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());
const invoices = ref<InvoiceView[]>([]);
const invoiceOptions = computed<SelectOption[]>(() =>
  invoices.value.map(item => ({
    label: `${item.invoiceNo}（${item.partnerName} / ${money(item.totalAmount)}）`,
    value: item.id
  }))
);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<EinvoiceView | null>(null);

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  const { data, error } = await fetchEinvoicePage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function loadInvoices() {
  const { data, error } = await fetchInvoicePage({ current: 1, size: 200, direction: 'SALES', status: 'NORMAL' });
  if (!error && data) invoices.value = data.records;
}

function search() {
  query.current = 1;
  load();
}

function openCreate() {
  Object.assign(form, emptyForm());
  showModal.value = true;
}

function onInvoiceChange(value: string) {
  const invoice = invoices.value.find(item => item.id === value);
  if (invoice?.partnerName) form.buyerName = invoice.partnerName;
}

async function submit() {
  if (!form.invoiceId || !form.buyerName || !form.sellerName) {
    message.error('请选择源发票并填写购方/销方名称');
    return;
  }
  const payload: EinvoicePayload = {
    invoiceId: form.invoiceId,
    buyerName: form.buyerName,
    buyerTaxNo: form.buyerTaxNo || null,
    sellerName: form.sellerName,
    sellerTaxNo: form.sellerTaxNo || null,
    remark: form.remark || null
  };
  saving.value = true;
  const res = await issueEinvoice(payload);
  saving.value = false;
  if (res.error) return;
  message.success('电子发票已开具');
  showModal.value = false;
  await load();
}

async function runVoid(row: EinvoiceView) {
  const res = await voidEinvoice(row.id);
  if (res.error) return;
  message.success('已作废');
  await load();
}

async function openDetail(row: EinvoiceView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchEinvoice(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
}

onMounted(async () => {
  await Promise.all([load(), loadInvoices()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-260px"
          placeholder="电子发票号 / 源发票号 / 购方"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">开具电子发票</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1310"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="
            query.current = $event;
            load();
          "
          @update:page-size="
            query.size = $event;
            query.current = 1;
            load();
          "
        />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" title="开具电子发票" style="width: 600px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="源销售发票" required>
          <NSelect
            v-model:value="form.invoiceId"
            :options="invoiceOptions"
            filterable
            placeholder="选择已登记的销售发票"
            @update:value="onInvoiceChange"
          />
        </NFormItem>
        <NFormItem label="购方名称" required><NInput v-model:value="form.buyerName" /></NFormItem>
        <NFormItem label="购方税号"><NInput v-model:value="form.buyerTaxNo" /></NFormItem>
        <NFormItem label="销方名称" required><NInput v-model:value="form.sellerName" /></NFormItem>
        <NFormItem label="销方税号"><NInput v-model:value="form.sellerTaxNo" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
        <div class="text-12px text-gray-500">当前为本地电子发票台账，按源发票金额生成电子发票号与开具记录。</div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">开具</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="620">
      <NDrawerContent :title="detail?.einvoiceNo || '电子发票详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="电子发票号">{{ detail.einvoiceNo }}</NDescriptionsItem>
              <NDescriptionsItem label="源发票号">{{ detail.invoiceNo }}</NDescriptionsItem>
              <NDescriptionsItem label="购方">{{ detail.buyerName }}</NDescriptionsItem>
              <NDescriptionsItem label="购方税号">{{ detail.buyerTaxNo || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="销方">{{ detail.sellerName }}</NDescriptionsItem>
              <NDescriptionsItem label="销方税号">{{ detail.sellerTaxNo || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="币种">{{ detail.currency }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="不含税">{{ money(detail.amountExclTax) }}</NDescriptionsItem>
              <NDescriptionsItem label="税额">{{ money(detail.taxAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="价税合计">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="本位币合计">{{ money(detail.baseTotalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="开具时间" :span="2">{{ time(detail.issuedAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>
          </template>
        </NSpin>
        <div class="mt-20px">
          <AttachmentPanel v-if="detail" biz-type="INVOICE" :biz-id="detail.id" />
        </div>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
