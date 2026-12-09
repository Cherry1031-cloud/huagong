<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  createQualityInspection,
  deleteQualityInspection,
  fetchQualityInspectionPage,
  updateQualityInspection
} from '@/service/api';
import type { QualityInspection, QualityInspectionPayload } from '@/service/api';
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
                    { size: 'small', type: 'primary', ghost: true, onClick: () => openEdit(row) },
                    { default: () => '编辑' }
                  )
                : null,
              has('qua:inspection:delete')
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => remove(row) },
                    {
                      trigger: () =>
                        h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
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
        <NButton v-if="has('qua:inspection:create')" type="primary" @click="openCreate">新增质检单</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1500"
      />

      <div class="mt-16px flex justify-end">
        <NPagination :page="query.current" :page-size="query.size" :item-count="total" @update:page="onPageChange" />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑质检单' : '新增质检单'" style="width: 720px">
      <NForm label-placement="left" label-width="90">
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

    <PrintTemplateModal v-model:show="printVisible" biz-type="QUALITY" title="打印质检单" :data="printData" />
  </div>
</template>
