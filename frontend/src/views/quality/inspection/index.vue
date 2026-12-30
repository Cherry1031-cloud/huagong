<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  createCoa,
  createMsds,
  createQualityInspection,
  deleteMsds,
  deleteQualityInspection,
  fetchCoaPage,
  fetchMsdsList,
  fetchQualityInspectionPage,
  issueCoa,
  updateQualityInspection
} from '@/service/api';
import type { CoaDocument, MsdsDocument, QualityInspection, QualityInspectionPayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';
import PrintTemplateModal from '@/components/custom/print-template-modal.vue';

defineOptions({ name: 'QualityInspection' });

const message = useMessage();
const { has } = usePermission();
const loading = ref(false);
const rows = ref<QualityInspection[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  inspectionType: null as string | null,
  status: null as string | null
});

const typeLabels: Record<string, string> = {
  INCOMING: '来料检',
  PROCESS: '过程检',
  OUTGOING: '出货检'
};
const statusLabels: Record<string, string> = {
  PENDING: '待检验',
  PASSED: '合格',
  FAILED: '不合格'
};
const typeOptions: SelectOption[] = Object.entries(typeLabels).map(([value, label]) => ({ label, value }));
const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-';
}

const columns: DataTableColumns<QualityInspection> = [
  { title: '质检单号', key: 'code', width: 170 },
  {
    title: '类型',
    key: 'inspectionType',
    width: 100,
    render: row => typeLabels[row.inspectionType] || row.inspectionType
  },
  { title: '产品', key: 'productName', minWidth: 160 },
  { title: '批次', key: 'batchNo', width: 130, render: row => row.batchNo || '-' },
  { title: '数量', key: 'quantity', width: 100, render: row => money(row.quantity) },
  { title: '抽样', key: 'sampleSize', width: 90, render: row => money(row.sampleSize) },
  { title: 'AQL', key: 'aql', width: 80, render: row => money(row.aql) },
  { title: '允收数', key: 'acceptanceNumber', width: 90, render: row => money(row.acceptanceNumber) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        {
          size: 'small',
          type: row.status === 'PASSED' ? 'success' : row.status === 'FAILED' ? 'error' : 'warning'
        },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '检验员', key: 'inspectorName', width: 110, render: row => row.inspectorName || '-' },
  { title: '检验时间', key: 'inspectedAt', width: 170, render: row => time(row.inspectedAt) },
  {
    title: '操作',
    key: 'actions',
    width: 220,
    fixed: 'right',
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () =>
            [
              h(
                NButton,
                { size: 'small', type: 'default', ghost: true, onClick: () => openPrint(row) },
                { default: () => '打印' }
              ),
              has('qua:inspection:update')
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'primary',
                      ghost: true,
                      onClick: () => openEdit(row),
                      disabled: !has('qua:inspection:update')
                    },
                    { default: () => '编辑' }
                  )
                : null,
              has('qua:inspection:delete')
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => remove(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'error', ghost: true, disabled: !has('qua:inspection:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该质检单？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

interface Form {
  id: string;
  inspectionType: string;
  productName: string;
  batchNo: string;
  quantity: number;
  sampleSize: number | null;
  aql: number;
  status: string;
  conclusion: string;
  remark: string;
}

function emptyForm(): Form {
  return {
    id: '',
    inspectionType: 'INCOMING',
    productName: '',
    batchNo: '',
    quantity: 1,
    sampleSize: null,
    aql: 1.5,
    status: 'PENDING',
    conclusion: '',
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());
const printVisible = ref(false);
const printData = ref<Record<string, string>>({});

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    inspectionType?: string;
    status?: string;
  } = { current: query.current, size: query.size };
  if (query.keyword) params.keyword = query.keyword;
  if (query.inspectionType) params.inspectionType = query.inspectionType;
  if (query.status) params.status = query.status;
  const { data, error } = await fetchQualityInspectionPage(params);
  loading.value = false;
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.inspectionType = null;
  query.status = null;
  query.current = 1;
  load();
}

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: QualityInspection) {
  Object.assign(form, {
    id: row.id,
    inspectionType: row.inspectionType,
    productName: row.productName,
    batchNo: row.batchNo || '',
    quantity: Number(row.quantity || 1),
    sampleSize: row.sampleSize === null || row.sampleSize === undefined ? null : Number(row.sampleSize),
    aql: Number(row.aql || 1.5),
    status: row.status,
    conclusion: row.conclusion || '',
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.productName) {
    message.error('产品名称必填');
    return;
  }
  if (!form.quantity || form.quantity <= 0) {
    message.error('检验数量必须大于 0');
    return;
  }
  saving.value = true;
  const payload: QualityInspectionPayload = {
    inspectionType: form.inspectionType,
    productName: form.productName,
    batchNo: form.batchNo || null,
    quantity: form.quantity,
    sampleSize: form.sampleSize,
    aql: form.aql,
    status: form.status,
    conclusion: form.conclusion || null,
    remark: form.remark || null
  };
  const res = editing.value ? await updateQualityInspection(form.id, payload) : await createQualityInspection(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: QualityInspection) {
  const res = await deleteQualityInspection(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

function openPrint(row: QualityInspection) {
  printData.value = {
    code: row.code,
    inspectionType: typeLabels[row.inspectionType] || row.inspectionType,
    productName: row.productName,
    batchNo: row.batchNo || '',
    quantity: money(row.quantity),
    sampleSize: money(row.sampleSize),
    result: statusLabels[row.status] || row.status,
    inspector: row.inspectorName || '',
    inspectedAt: time(row.inspectedAt),
    aql: money(row.aql),
    remark: row.remark || ''
  };
  printVisible.value = true;
}

function onPageChange(page: number) {
  query.current = page;
  load();
}

const coaVisible = ref(false);
const coaLoading = ref(false);
const coaRows = ref<CoaDocument[]>([]);
const coaLotId = ref<string | null>(null);
const coaColumns: DataTableColumns<CoaDocument> = [
  { title: 'COA 编号', key: 'code', width: 170 },
  { title: '产品', key: 'product_name', minWidth: 160 },
  { title: '批次', key: 'batch_no', width: 120, render: row => row.batch_no || '-' },
  { title: '状态', key: 'status', width: 90 },
  {
    title: '操作',
    key: 'actions',
    width: 140,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () =>
            [
              row.status === 'DRAFT'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'primary',
                      ghost: true,
                      onClick: () => runIssueCoa(row),
                      disabled: !has('qua:coa:manage')
                    },
                    { default: () => '签发' }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

async function openCoa() {
  coaVisible.value = true;
  await loadCoa();
}

async function loadCoa() {
  coaLoading.value = true;
  const { data } = await fetchCoaPage({ current: 1, size: 50 });
  coaLoading.value = false;
  coaRows.value = data?.records || [];
}

async function generateCoa() {
  if (!coaLotId.value) {
    message.warning('请选择质检单');
    return;
  }
  const res = await createCoa({ lotId: coaLotId.value });
  if (res.error) return;
  message.success('COA 已生成');
  await loadCoa();
}

async function runIssueCoa(row: CoaDocument) {
  const res = await issueCoa(row.id);
  if (!res.error) {
    message.success('已签发');
    await loadCoa();
  }
}

const msdsVisible = ref(false);
const msdsLoading = ref(false);
const msdsRows = ref<MsdsDocument[]>([]);
const msdsForm = reactive({ productName: '', docVersion: 'V1.0', content: '', status: 'ACTIVE' });
const msdsColumns: DataTableColumns<MsdsDocument> = [
  { title: '产品', key: 'product_name', minWidth: 160 },
  { title: '版本', key: 'doc_version', width: 100 },
  { title: '状态', key: 'status', width: 90 },
  { title: '更新时间', key: 'created_at', width: 170 },
  {
    title: '操作',
    key: 'actions',
    width: 100,
    render: row =>
      h(
        NButton,
        {
          size: 'small',
          type: 'error',
          ghost: true,
          onClick: () => runDeleteMsds(row),
          disabled: !has('qua:inspection:update')
        },
        { default: () => '删除' }
      )
  }
];

async function openMsds() {
  msdsVisible.value = true;
  await loadMsds();
}

async function loadMsds() {
  msdsLoading.value = true;
  const { data } = await fetchMsdsList({});
  msdsLoading.value = false;
  msdsRows.value = data || [];
}

async function saveMsds() {
  if (!msdsForm.productName || !msdsForm.docVersion || !msdsForm.content) {
    message.warning('产品、版本、内容必填');
    return;
  }
  const res = await createMsds({
    productName: msdsForm.productName,
    docVersion: msdsForm.docVersion,
    content: msdsForm.content,
    status: msdsForm.status
  });
  if (res.error) return;
  message.success('MSDS 已保存');
  msdsForm.productName = '';
  msdsForm.content = '';
  await loadMsds();
}

async function runDeleteMsds(row: MsdsDocument) {
  const res = await deleteMsds(row.id);
  if (!res.error) await loadMsds();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="质检单号 / 产品 / 批次"
          clearable
          @keyup.enter="search"
        />
        <NSelect
          v-model:value="query.inspectionType"
          class="w-130px"
          :options="typeOptions"
          placeholder="检验类型"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton v-if="has('qua:coa:query')" @click="openCoa">COA</NButton>
        <NButton v-if="has('qua:msds:query')" @click="openMsds">MSDS</NButton>
        <NButton v-if="has('qua:inspection:create')" type="primary" @click="openCreate">新增质检单</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1560"
      />

      <div class="mt-16px flex justify-end">
        <NPagination :page="query.current" :page-size="query.size" :item-count="total" @update:page="onPageChange" />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑质检单' : '新增质检单'" style="width: 720px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="检验类型">
              <NSelect v-model:value="form.inspectionType" :options="typeOptions" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="产品名称" required><NInput v-model:value="form.productName" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="批次号"><NInput v-model:value="form.batchNo" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="检验数量" required>
              <NInputNumber v-model:value="form.quantity" :min="0.0001" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="抽样数量">
              <NInputNumber v-model:value="form.sampleSize" :min="0" class="w-full" placeholder="留空自动建议" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="AQL">
              <NInputNumber v-model:value="form.aql" :min="0" :max="100" :step="0.1" class="w-full" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="检验结论"><NInput v-model:value="form.conclusion" type="textarea" :rows="2" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>
        <div v-if="editing && form.id">
          <AttachmentPanel biz-type="QUALITY" :biz-id="form.id" />
        </div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="coaVisible" preset="card" title="COA 管理" style="width: 900px">
      <div class="mb-12px flex items-end gap-8px">
        <NSelect
          v-model:value="coaLotId"
          class="w-320px"
          :options="rows.map(row => ({ label: `${row.code} · ${row.productName}`, value: row.id }))"
          filterable
          placeholder="选择质检单生成 COA"
        />
        <NButton type="primary" :disabled="!has('qua:coa:manage')" @click="generateCoa">生成 COA</NButton>
      </div>
      <NDataTable
        :columns="coaColumns"
        :data="coaRows"
        :loading="coaLoading"
        :row-key="row => row.id"
        :pagination="false"
      />
    </NModal>

    <NModal v-model:show="msdsVisible" preset="card" title="MSDS 管理" style="width: 900px">
      <NForm label-placement="left" label-width="80" class="mb-12px">
        <NGrid :cols="3" :x-gap="12">
          <NGi>
            <NFormItem label="产品"><NInput v-model:value="msdsForm.productName" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="版本"><NInput v-model:value="msdsForm.docVersion" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NInput v-model:value="msdsForm.status" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="内容"><NInput v-model:value="msdsForm.content" type="textarea" :rows="3" /></NFormItem>
        <div class="flex justify-end">
          <NButton type="primary" :disabled="!has('qua:msds:manage')" @click="saveMsds">新增/保存</NButton>
        </div>
      </NForm>
      <NDataTable
        :columns="msdsColumns"
        :data="msdsRows"
        :loading="msdsLoading"
        :row-key="row => row.id"
        :pagination="false"
      />
    </NModal>

    <PrintTemplateModal v-model:show="printVisible" biz-type="QUALITY" title="打印质检单" :data="printData" />
  </div>
</template>
