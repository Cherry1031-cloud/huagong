<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { createPrintTemplate, deletePrintTemplate, fetchPrintTemplates, updatePrintTemplate } from '@/service/api';
import type { PrintTemplate } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'ManagePrintTemplate'
});

const message = useMessage();
const { has } = usePermission();

const bizLabels: Record<string, string> = {
  CONTRACT: '销售合同',
  QUOTATION: '销售报价',
  AFTER_SALE: '售后单',
  QUALITY: '质检单',
  SUPPLIER_STATEMENT: '供应商对账单',
  PURCHASE_ORDER: '采购订单',
  CUSTOMER: '客户资料',
  RECEIPT: '收款单',
  DELIVERY: '发货单'
};

const bizOptions: SelectOption[] = Object.entries(bizLabels).map(([value, label]) => ({
  label,
  value
}));

const sampleData: Record<string, Record<string, string>> = {
  CONTRACT: {
    contractNo: 'HT-2026-001',
    code: 'HT-2026-001',
    customerName: '示例客户',
    customerAddress: '示例地址',
    customerPhone: '13800000000',
    customerTaxNo: '91370000TEST',
    companyName: '山东宇硕化工有限公司',
    amount: '128000.00',
    signDate: '2026-12-07',
    ownerName: '张三',
    amountExclTax: '113274.34',
    taxRateText: '13%',
    taxAmount: '14725.66',
    totalAmount: '128000.00',
    totalUppercase: '壹拾贰万捌仟元整',
    remark: '示例备注',
    itemsHtml: '<tr><td>示例产品</td><td>国标</td><td>吨</td><td>10</td><td>1000</td><td>10000</td><td></td></tr>'
  },
  QUOTATION: {
    code: 'BJ-2026-001',
    customerName: '示例客户',
    quoteDate: '2026-12-07',
    validUntil: '2026-12-10',
    contactName: '张三',
    contactPhone: '13800000000',
    customerAddress: '示例地址',
    companyName: '山东宇硕化工有限公司',
    ownerName: '李四',
    quotePhone: '13500000000',
    totalAmount: '10000.00',
    totalUppercase: '壹万元整',
    amountExclTax: '8849.56',
    taxRateText: '13%',
    taxAmount: '1150.44',
    freightText: '含运费',
    paymentTerms: '款到发货',
    deliveryAddress: '示例交货地址',
    remark: '示例报价说明',
    itemsHtml: '<tr><td>1</td><td>示例产品（国标）</td><td>吨</td><td>10</td><td>1000</td><td>10000</td><td></td></tr>'
  },
  PURCHASE_ORDER: {
    orderNo: 'CG-2026-001',
    supplierName: '示例供应商',
    amount: '56000.00',
    orderDate: '2026-12-07',
    ownerName: '李四'
  },
  CUSTOMER: {
    code: 'KH-0001',
    name: '示例客户',
    phone: '13800000000',
    address: '示例地址',
    level: 'A'
  },
  RECEIPT: {
    receiptNo: 'SK-2026-001',
    customerName: '示例客户',
    amount: '10000.00',
    receiptDate: '2026-12-07'
  },
  DELIVERY: {
    deliveryNo: 'FH-2026-001',
    customerName: '示例客户',
    amount: '20000.00',
    deliveryDate: '2026-12-07'
  }
};

const statusOptions: SelectOption[] = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<PrintTemplate[]>([]);
const bizFilter = ref<string | null>(null);

const columns: DataTableColumns<PrintTemplate> = [
  { title: '业务类型', key: 'bizType', width: 130, render: row => bizLabels[row.bizType] || row.bizType },
  { title: '模板编码', key: 'code', minWidth: 140 },
  { title: '模板名称', key: 'name', minWidth: 160 },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'default' },
        { default: () => (row.status === 1 ? '启用' : '停用') }
      )
  },
  { title: '更新时间', key: 'updatedAt', width: 170, render: row => row.updatedAt || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 230,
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
                disabled: !has('system:print-template:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NButton,
              { size: 'small', type: 'info', ghost: true, onClick: () => printContent(row.content, row.bizType) },
              { default: () => '打印样例' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:print-template:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该打印模板？'
              }
            )
          ]
        }
      )
  }
];

interface TemplateForm {
  id: string;
  bizType: string;
  code: string;
  name: string;
  content: string;
  status: number;
}

function emptyForm(): TemplateForm {
  return {
    id: '',
    bizType: bizFilter.value || 'CONTRACT',
    code: '',
    name: '',
    content:
      '<div style="font-family: sans-serif; padding: 24px;">\n' +
      '  <h2 style="text-align: center;">销售合同</h2>\n' +
      '  <p>合同编号：{{contractNo}}</p>\n' +
      '  <p>客户名称：{{customerName}}</p>\n' +
      '  <p>合同金额：{{amount}}</p>\n' +
      '  <p>签订日期：{{signDate}}</p>\n' +
      '</div>',
    status: 1
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<TemplateForm>(emptyForm());
const previewHtml = ref('');

const placeholders = computed(() => Object.keys(sampleData[form.bizType] || sampleData.CONTRACT));

function escapeHtml(value: string) {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function renderContent(content: string, bizType: string) {
  const data = sampleData[bizType] || {};
  return content
    .replace(/\{\{\{\s*([A-Za-z0-9_.-]+)\s*\}\}\}/g, (_, key: string) => data[key] ?? '')
    .replace(/\{\{\s*([A-Za-z0-9_.-]+)\s*\}\}/g, (_, key: string) => escapeHtml(data[key] ?? ''));
}

function refreshPreview() {
  previewHtml.value = renderContent(form.content, form.bizType);
}

function insertPlaceholder(key: string) {
  form.content += `{{${key}}}`;
  refreshPreview();
}

function printContent(content: string, bizType: string) {
  const win = window.open('', '_blank');
  if (!win) {
    message.error('浏览器拦截了打印窗口，请允许弹窗后重试');
    return;
  }
  win.document.write(renderContent(content, bizType));
  win.document.close();
  win.focus();
  win.print();
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchPrintTemplates(bizFilter.value || undefined);
  loading.value = false;
  if (error) return;
  rows.value = data || [];
}

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  refreshPreview();
  showModal.value = true;
}

function openEdit(row: PrintTemplate) {
  Object.assign(form, {
    id: row.id,
    bizType: row.bizType,
    code: row.code,
    name: row.name,
    content: row.content,
    status: row.status
  });
  editing.value = true;
  refreshPreview();
  showModal.value = true;
}

async function submit() {
  if (!form.code || !form.name) {
    message.error('模板编码和名称必填');
    return;
  }
  saving.value = true;
  const payload = {
    bizType: form.bizType,
    code: form.code,
    name: form.name,
    content: form.content,
    status: form.status
  };
  const res = editing.value ? await updatePrintTemplate(form.id, payload) : await createPrintTemplate(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: PrintTemplate) {
  const res = await deletePrintTemplate(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NSelect
          v-model:value="bizFilter"
          :options="bizOptions"
          class="w-180px"
          placeholder="业务类型"
          clearable
          @update:value="load"
        />
        <span class="text-13px text-#888">模板使用 HTML，占位符写成双花括号中的字段名，打印时自动转义</span>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openCreate">新增模板</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1000"
      />
    </NCard>

    <NModal
      v-model:show="showModal"
      preset="card"
      :title="editing ? '编辑打印模板' : '新增打印模板'"
      style="width: 1100px"
    >
      <div class="grid grid-cols-2 gap-16px">
        <NForm label-placement="left" label-width="110">
          <NFormItem label="业务类型">
            <NSelect v-model:value="form.bizType" :options="bizOptions" @update:value="refreshPreview" />
          </NFormItem>
          <NFormItem label="模板编码" required>
            <NInput v-model:value="form.code" placeholder="如 CONTRACT-A4" />
          </NFormItem>
          <NFormItem label="模板名称" required>
            <NInput v-model:value="form.name" placeholder="如 标准销售合同" />
          </NFormItem>
          <NFormItem label="状态">
            <NSelect v-model:value="form.status" :options="statusOptions" />
          </NFormItem>
          <NFormItem label="可用占位符">
            <NSpace>
              <NTag
                v-for="key in placeholders"
                :key="key"
                size="small"
                class="cursor-pointer"
                @click="insertPlaceholder(key)"
              >
                {{ key }}
              </NTag>
            </NSpace>
          </NFormItem>
          <NFormItem label="模板内容">
            <NInput
              v-model:value="form.content"
              type="textarea"
              :rows="18"
              placeholder="填写 HTML，点击上方占位符标签插入字段"
              @update:value="refreshPreview"
            />
          </NFormItem>
        </NForm>
        <div>
          <div class="mb-8px flex items-center justify-between">
            <span class="text-15px font-500">样例预览</span>
            <NButton size="small" type="info" ghost @click="printContent(form.content, form.bizType)">打印</NButton>
          </div>
          <iframe
            :srcdoc="previewHtml"
            class="h-560px w-full rounded-4px border border-gray-200 bg-white"
            title="打印模板预览"
          />
        </div>
      </div>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
