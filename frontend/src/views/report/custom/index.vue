<script setup lang="ts">
import { computed, h, onMounted, ref } from 'vue';
import {
  NButton,
  NCard,
  NCheckbox,
  NCheckboxGroup,
  NDataTable,
  NDrawer,
  NDrawerContent,
  NForm,
  NFormItem,
  NInput,
  NModal,
  NPagination,
  NPopconfirm,
  NSelect,
  NSpace,
  NSwitch,
  NTag,
  useMessage
} from 'naive-ui';
import type { DataTableColumns } from 'naive-ui';
import { downloadFile } from '@/utils/download';
import {
  createCustomReport,
  customReportExportUrl,
  deleteCustomReport,
  fetchCustomReportSources,
  fetchCustomReports,
  queryCustomReport,
  updateCustomReport
} from '@/service/api';
import type {
  CustomReportDefinition,
  CustomReportFilter,
  CustomReportSavePayload,
  CustomReportSource,
  CustomReportSourceColumn
} from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'ReportCustom'
});

interface FilterForm {
  field: string | null;
  operator: string | null;
  value: string;
}

interface ComputedForm {
  key: string;
  label: string;
  expression: string;
}

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const saving = ref(false);
const definitions = ref<CustomReportDefinition[]>([]);
const sources = ref<CustomReportSource[]>([]);

const drawerVisible = ref(false);
const editingId = ref<string | null>(null);
const form = ref({
  name: '',
  sourceKey: null as string | null,
  joinKey: null as string | null,
  fields: [] as string[],
  shared: false,
  filters: [] as FilterForm[],
  computedFields: [] as ComputedForm[]
});

const runVisible = ref(false);
const running = ref(false);
const runningDefinition = ref<CustomReportDefinition | null>(null);
const runColumns = ref<{ key: string; label: string }[]>([]);
const runRows = ref<unknown[][]>([]);
const runTotal = ref(0);
const runPage = ref(1);
const runSize = ref(20);

const sourceOptions = computed(() => sources.value.map(source => ({ label: source.label, value: source.key })));

const selectedSource = computed(() => sources.value.find(source => source.key === form.value.sourceKey));

const joinOptions = computed(() =>
  (selectedSource.value?.joins || []).map(join => ({ label: join.label, value: join.key }))
);

const joinKeys = computed<string[]>({
  get: () => (form.value.joinKey ? form.value.joinKey.split(',').filter(Boolean) : ['']),
  set: value => {
    form.value.joinKey = value && value.length ? value.join(',') : null;
  }
});

const selectedJoins = computed(() => {
  const keys = joinKeys.value.filter(Boolean);
  return (selectedSource.value?.joins || []).filter(join => keys.includes(join.key));
});

const availableColumns = computed(() => [
  ...(selectedSource.value?.columns || []),
  ...selectedJoins.value.flatMap(join => join.columns || [])
]);

const fieldOptions = computed(() => availableColumns.value.map(column => ({ label: column.label, value: column.key })));

const filterFieldOptions = computed(() =>
  availableColumns.value.map(column => ({ label: column.label, value: column.key }))
);

const numericFieldKeys = computed(() =>
  form.value.fields.filter(key => availableColumns.value.find(column => column.key === key)?.type === 'NUMBER')
);

function operatorsOf(field: string | null) {
  const column = availableColumns.value.find(item => item.key === field);
  return (column?.operators || []).map(operator => ({ label: operatorLabel(operator), value: operator }));
}

function operatorLabel(operator: string) {
  return { EQ: '等于', CONTAINS: '包含', GTE: '大于等于', LTE: '小于等于' }[operator] || operator;
}

const listColumns: DataTableColumns<CustomReportDefinition> = [
  { title: '报表名称', key: 'name', minWidth: 180 },
  {
    title: '数据源',
    key: 'sourceLabel',
    width: 160,
    render: row => (row.joinLabel ? `${row.sourceLabel} + ${row.joinLabel}` : row.sourceLabel)
  },
  {
    title: '字段',
    key: 'fields',
    minWidth: 220,
    render: row =>
      [
        ...row.fields.map(field => field.label),
        ...(row.computedFields || []).map(field => `${field.label}(计算)`)
      ].join(' / ')
  },
  {
    title: '筛选条件',
    key: 'filters',
    minWidth: 200,
    render: row =>
      row.filters.length
        ? row.filters
            .map(filter => `${fieldLabel(row, filter.field)} ${operatorLabel(filter.operator)} ${filter.value}`)
            .join('；')
        : '-'
  },
  {
    title: '共享',
    key: 'shared',
    width: 80,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.shared ? 'success' : 'default' },
        {
          default: () => (row.shared ? '共享' : '私有')
        }
      )
  },
  {
    title: '状态',
    key: 'status',
    width: 80,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'warning' },
        {
          default: () => (row.status === 1 ? '启用' : '停用')
        }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 180,
    render: row =>
      h(
        NSpace,
        { size: 8 },
        {
          default: () => [
            h(NButton, { size: 'small', type: 'primary', onClick: () => openRun(row) }, { default: () => '运行' }),
            h(
              NButton,
              { size: 'small', onClick: () => openEdit(row), disabled: !has('report:custom:update') },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () => h(NButton, { size: 'small', type: 'error' }, { default: () => '删除' }),
                default: () => '确定删除该自定义报表？'
              }
            )
          ]
        }
      )
  }
];

const runTableColumns = computed<DataTableColumns<Record<string, unknown>>>(() =>
  runColumns.value.map(column => ({
    title: column.label,
    key: column.key,
    minWidth: 130,
    ellipsis: { tooltip: true },
    render: row => formatCell(row[column.key])
  }))
);

const runTableData = computed(() =>
  runRows.value.map((values, rowIndex) => {
    const record: Record<string, unknown> = { __index: rowIndex };
    runColumns.value.forEach((column, index) => {
      record[column.key] = values[index];
    });
    return record;
  })
);

const runPagination = computed(() => ({
  page: runPage.value,
  pageSize: runSize.value,
  itemCount: runTotal.value,
  showSizePicker: true,
  pageSizes: [10, 20, 50, 100],
  onChange: (value: number) => {
    runPage.value = value;
    loadRun();
  },
  onUpdatePageSize: (value: number) => {
    runSize.value = value;
    runPage.value = 1;
    loadRun();
  }
}));

function formatCell(value: unknown) {
  if (value === null || value === undefined || value === '') return '-';
  if (typeof value === 'number') return Number.isInteger(value) ? String(value) : Number(value).toFixed(2);
  return String(value);
}

function fieldLabel(definition: CustomReportDefinition, key: string) {
  return definition.fields.find(field => field.key === key)?.label || key;
}

function rowKey(row: Record<string, unknown>) {
  return Number(row.__index);
}

async function load() {
  loading.value = true;
  const { data, error } = await fetchCustomReports();
  loading.value = false;
  if (error) {
    message.error('自定义报表加载失败');
    return;
  }
  definitions.value = data || [];
}

async function loadSources() {
  const { data, error } = await fetchCustomReportSources();
  if (error) {
    message.error('报表数据源加载失败');
    return;
  }
  sources.value = data || [];
}

function resetForm() {
  form.value = {
    name: '',
    sourceKey: null,
    joinKey: null,
    fields: [],
    shared: false,
    filters: [],
    computedFields: []
  };
}

function openCreate() {
  editingId.value = null;
  resetForm();
  drawerVisible.value = true;
}

function openEdit(definition: CustomReportDefinition) {
  editingId.value = definition.id;
  form.value = {
    name: definition.name,
    sourceKey: definition.sourceKey,
    joinKey: definition.joinKey,
    fields: definition.fields.map(field => field.key),
    shared: definition.shared,
    filters: definition.filters.map(filter => ({ ...filter })),
    computedFields: (definition.computedFields || []).map(field => ({ ...field }))
  };
  drawerVisible.value = true;
}

function onSourceChange() {
  form.value.joinKey = null;
  resetRelationFields();
}

function onJoinChange() {
  resetRelationFields();
}

function resetRelationFields() {
  form.value.fields = [];
  form.value.filters = [];
  form.value.computedFields = [];
}

function addComputed() {
  form.value.computedFields.push({ key: '', label: '', expression: '' });
}

function addFilter() {
  const first = selectedSource.value?.columns[0];
  form.value.filters.push({
    field: first?.key || null,
    operator: first?.operators[0] || null,
    value: ''
  });
}

function onFilterFieldChange(filter: FilterForm) {
  const column = selectedSource.value?.columns.find(item => item.key === filter.field);
  filter.operator = column?.operators[0] || null;
  filter.value = '';
}

function validateForm(): string | null {
  if (!form.value.name.trim()) return '请填写报表名称';
  if (!form.value.sourceKey) return '请选择数据源';
  if (!form.value.fields.length) return '请至少选择一个字段';
  for (const filter of form.value.filters) {
    if (!filter.field || !filter.operator) return '请完整选择筛选字段和运算符';
    if (!filter.value.trim()) return '请填写筛选值';
  }
  const usedKeys = new Set(form.value.fields);
  for (const field of form.value.computedFields) {
    if (!field.key.trim() || !field.label.trim() || !field.expression.trim()) {
      return '请完整填写计算字段标识、名称和表达式';
    }
    if (!/^[A-Za-z][A-Za-z0-9_]{0,30}$/.test(field.key.trim())) {
      return '计算字段标识需以字母开头，只能包含字母、数字和下划线';
    }
    if (usedKeys.has(field.key.trim())) return `计算字段标识重复：${field.key}`;
    usedKeys.add(field.key.trim());
  }
  return null;
}

async function save() {
  const invalid = validateForm();
  if (invalid) {
    message.warning(invalid);
    return;
  }
  const payload: CustomReportSavePayload = {
    name: form.value.name.trim(),
    sourceKey: form.value.sourceKey!,
    joinKey: form.value.joinKey,
    fields: form.value.fields,
    filters: form.value.filters.map<CustomReportFilter>(filter => ({
      field: filter.field!,
      operator: filter.operator!,
      value: filter.value.trim()
    })),
    computedFields: form.value.computedFields.map(field => ({
      key: field.key.trim(),
      label: field.label.trim(),
      expression: field.expression.trim()
    })),
    shared: form.value.shared
  };
  saving.value = true;
  const result = editingId.value
    ? await updateCustomReport(editingId.value, payload)
    : await createCustomReport(payload);
  saving.value = false;
  if (result.error) {
    message.error('自定义报表保存失败');
    return;
  }
  message.success('保存成功');
  drawerVisible.value = false;
  load();
}

async function remove(definition: CustomReportDefinition) {
  const { error } = await deleteCustomReport(definition.id);
  if (error) {
    message.error('删除失败');
    return;
  }
  message.success('已删除');
  load();
}

function openRun(definition: CustomReportDefinition) {
  runningDefinition.value = definition;
  runColumns.value = [];
  runRows.value = [];
  runTotal.value = 0;
  runPage.value = 1;
  runVisible.value = true;
  loadRun();
}

async function loadRun() {
  if (!runningDefinition.value) return;
  running.value = true;
  const { data, error } = await queryCustomReport(runningDefinition.value.id, runPage.value, runSize.value);
  running.value = false;
  if (error) {
    message.error('报表查询失败');
    return;
  }
  runColumns.value = data.columns || [];
  runRows.value = data.rows || [];
  runTotal.value = data.total || 0;
}

async function exportRun() {
  if (!runningDefinition.value) return;
  try {
    await downloadFile(customReportExportUrl(runningDefinition.value.id), `${runningDefinition.value.name}.xlsx`);
  } catch {
    message.error('报表导出失败');
  }
}

onMounted(() => {
  loadSources();
  load();
});
</script>

<template>
  <div class="report-custom p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex items-center justify-between">
        <div>
          <div class="text-16px font-600">自定义报表</div>
          <div class="mt-4px text-12px text-gray-500">选择数据源、字段和固定筛选条件，保存后可重复运行与导出</div>
        </div>
        <NButton type="primary" @click="openCreate">新建自定义报表</NButton>
      </div>

      <NDataTable
        :columns="listColumns"
        :data="definitions"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1100"
        size="small"
      />
    </NCard>

    <NDrawer v-model:show="drawerVisible" :width="520">
      <NDrawerContent :title="editingId ? '编辑自定义报表' : '新建自定义报表'" closable>
        <NForm label-placement="top">
          <NFormItem label="报表名称" required>
            <NInput v-model:value="form.name" maxlength="100" placeholder="例如：本月草稿合同" />
          </NFormItem>
          <NFormItem label="数据源" required>
            <NSelect
              v-model:value="form.sourceKey"
              :options="sourceOptions"
              placeholder="请选择数据源"
              :disabled="!!editingId"
              @update:value="onSourceChange"
            />
          </NFormItem>
          <NFormItem v-if="selectedSource?.joins.length" label="关联数据源">
            <div class="w-full">
              <NSelect
                v-model:value="joinKeys"
                :options="joinOptions"
                multiple
                clearable
                placeholder="不关联"
                :disabled="!!editingId"
                @update:value="onJoinChange"
              />
              <div class="mt-4px text-12px text-gray-500">可选受控关联；一对多关联会让主表数据按关联行展开</div>
            </div>
          </NFormItem>
          <NFormItem v-if="selectedSource" label="字段" required>
            <NCheckboxGroup v-model:value="form.fields">
              <NSpace>
                <NCheckbox
                  v-for="column in fieldOptions"
                  :key="column.value"
                  :value="column.value"
                  :label="column.label"
                />
              </NSpace>
            </NCheckboxGroup>
          </NFormItem>
          <NFormItem v-if="selectedSource" label="固定筛选条件">
            <div class="w-full">
              <div v-for="(filter, index) in form.filters" :key="index" class="mb-8px flex items-center gap-8px">
                <NSelect
                  v-model:value="filter.field"
                  :options="filterFieldOptions"
                  class="filter-field w-130px"
                  placeholder="字段"
                  @update:value="onFilterFieldChange(filter)"
                />
                <NSelect
                  v-model:value="filter.operator"
                  :options="operatorsOf(filter.field)"
                  class="filter-operator w-110px"
                  placeholder="运算符"
                />
                <NInput
                  v-model:value="filter.value"
                  class="filter-value flex-1"
                  placeholder="筛选值（日期 YYYY-MM-DD）"
                />
                <NButton size="small" quaternary type="error" @click="form.filters.splice(index, 1)">删除</NButton>
              </div>
              <NButton size="small" dashed @click="addFilter">添加筛选条件</NButton>
            </div>
          </NFormItem>
          <NFormItem v-if="selectedSource" label="计算字段">
            <div class="w-full">
              <div v-for="(field, index) in form.computedFields" :key="index" class="mb-8px flex items-center gap-8px">
                <NInput v-model:value="field.key" class="computed-key w-110px" placeholder="标识，如 amount2" />
                <NInput v-model:value="field.label" class="computed-label w-110px" placeholder="显示名称" />
                <NInput
                  v-model:value="field.expression"
                  class="computed-expression flex-1"
                  placeholder="表达式，如 totalAmount / 2"
                />
                <NButton size="small" quaternary type="error" @click="form.computedFields.splice(index, 1)">
                  删除
                </NButton>
              </div>
              <NButton size="small" dashed @click="addComputed">添加计算字段</NButton>
              <div class="mt-6px text-12px text-gray-500">
                仅支持 + - * / 和括号；可引用已选数值字段及上方已定义的计算字段：
                {{ numericFieldKeys.length ? numericFieldKeys.join('、') : '请先选择数值字段' }}
              </div>
            </div>
          </NFormItem>
          <NFormItem label="共享给同租户其他用户">
            <NSwitch v-model:value="form.shared" />
          </NFormItem>
        </NForm>
        <template #footer>
          <NSpace>
            <NButton @click="drawerVisible = false">取消</NButton>
            <NButton type="primary" :loading="saving" @click="save">保存</NButton>
          </NSpace>
        </template>
      </NDrawerContent>
    </NDrawer>

    <NModal
      v-model:show="runVisible"
      preset="card"
      :title="runningDefinition?.name || '运行报表'"
      class="w-90vw"
      :bordered="false"
    >
      <div class="mb-12px flex items-center justify-between">
        <span class="text-12px text-gray-500">共 {{ runTotal }} 条</span>
        <NButton type="primary" @click="exportRun">导出 Excel</NButton>
      </div>
      <NDataTable
        remote
        :columns="runTableColumns"
        :data="runTableData"
        :loading="running"
        :row-key="rowKey"
        :pagination="false"
        :scroll-x="900"
        size="small"
      />
      <div class="mt-12px flex justify-end">
        <NPagination v-bind="runPagination" />
      </div>
    </NModal>
  </div>
</template>
