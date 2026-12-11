<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  assignPoolCustomer,
  claimCustomer,
  createContact,
  createCustomer,
  createFollowUp,
  customerExportUrl,
  deleteContact,
  deleteCustomer,
  fetchContacts,
  fetchCustomFieldDefinitions,
  fetchCustomFieldValues,
  fetchCustomerCredit,
  fetchCustomerDuplicates,
  fetchCustomerFollowUps,
  fetchCustomerPage,
  fetchCustomerPool,
  fetchMergePreview,
  fetchPoolLogs,
  fetchPrintTemplates,
  fetchUserPage,
  mergeCustomer,
  recycleCustomer,
  releaseCustomerToPool,
  renderPrintTemplate,
  saveCustomFieldValues,
  transferCustomer,
  updateContact,
  updateCustomer
} from '@/service/api';
import type {
  Contact,
  ContactPayload,
  CreditView,
  CustomFieldDefinition,
  CustomerPayload,
  CustomerView,
  FollowUpPayload,
  FollowUpView,
  MergePreview,
  PoolLogView,
  PrintTemplate,
  UserView
} from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import { useDeptOptions } from '@/composables/use-dept-options';
import { useEmployeeOptions } from '@/composables/use-employee-options';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';
import ExcelImport from '@/components/custom/excel-import.vue';

defineOptions({
  name: 'CrmCustomer'
});

const message = useMessage();
const { has } = usePermission();
const { employeeOptions, loadEmployeeOptions } = useEmployeeOptions();
const { deptOptions, loadDeptOptions } = useDeptOptions();

const loading = ref(false);
const rows = ref<CustomerView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  level: null as string | null,
  intentLevel: null as string | null,
  status: null as number | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

const typeLabels: Record<string, string> = { COMPANY: '单位', PERSON: '个人' };
const levelLabels: Record<string, string> = { A: '重点', B: '普通', C: '潜在' };
const intentLabels: Record<string, string> = {
  HIGH: '高意向',
  MEDIUM: '中意向',
  LOW: '低意向',
  DEAL: '已成交',
  LOST: '已流失'
};
const sourceLabels: Record<string, string> = {
  PHONE: '电话',
  VISIT: '拜访',
  REFERRAL: '转介绍',
  WEB: '网络',
  OTHER: '其他'
};

const typeOptions: SelectOption[] = Object.entries(typeLabels).map(([value, label]) => ({ label, value }));
const levelOptions: SelectOption[] = Object.entries(levelLabels).map(([value, label]) => ({ label, value }));
const intentOptions: SelectOption[] = Object.entries(intentLabels).map(([value, label]) => ({ label, value }));
const sourceOptions: SelectOption[] = Object.entries(sourceLabels).map(([value, label]) => ({ label, value }));
const statusOptions: SelectOption[] = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];
const genderOptions: SelectOption[] = [
  { label: '男', value: 'M' },
  { label: '女', value: 'F' },
  { label: '未知', value: 'U' }
];
const primaryOptions: SelectOption[] = [
  { label: '是', value: 1 },
  { label: '否', value: 0 }
];

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-';
}

const columns: DataTableColumns<CustomerView> = [
  { title: '客户编号', key: 'code', width: 150 },
  { title: '客户名称', key: 'name', minWidth: 200 },
  {
    title: '等级',
    key: 'level',
    width: 90,
    render: row => {
      const level = row.level;
      if (!level) return '-';
      return h(
        NTag,
        { size: 'small', type: level === 'A' ? 'error' : level === 'B' ? 'warning' : 'default' },
        { default: () => levelLabels[level] || level }
      );
    }
  },
  {
    title: '意向',
    key: 'intentLevel',
    width: 100,
    render: row => {
      const intent = row.intentLevel;
      if (!intent) return '-';
      return h(
        NTag,
        {
          size: 'small',
          type:
            intent === 'HIGH' ? 'error' : intent === 'MEDIUM' ? 'warning' : intent === 'DEAL' ? 'success' : 'default'
        },
        { default: () => intentLabels[intent] || intent }
      );
    }
  },
  {
    title: '来源',
    key: 'source',
    width: 100,
    render: row => (row.source ? sourceLabels[row.source] || row.source : '-')
  },
  { title: '负责人', key: 'ownerName', width: 110 },
  { title: '员工工号', key: 'employeeNo', width: 100, render: row => row.employeeNo || '-' },
  {
    title: '最后跟进',
    key: 'lastFollowUpTime',
    width: 190,
    render: row => {
      if (!row.lastFollowUpTime) return '未跟进';
      return `${row.lastFollowUpOwnerName || '未分配'} · ${formatTime(row.lastFollowUpTime).slice(5, 16)}`;
    }
  },
  { title: '部门', key: 'deptName', width: 110 },
  { title: '电话', key: 'phone', width: 130 },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'error' },
        { default: () => (row.status === 1 ? '正常' : '停用') }
      )
  },
  {
    title: '信用额度',
    key: 'creditLimit',
    width: 120,
    render: row => (Number(row.creditLimit || 0) > 0 ? Number(row.creditLimit).toFixed(2) : '不限')
  },
  { title: '创建时间', key: 'createdAt', width: 170, render: row => formatTime(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 460,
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
              h(
                NButton,
                { size: 'small', type: 'default', ghost: true, onClick: () => openPrint(row) },
                { default: () => '打印' }
              ),
              h(
                NButton,
                { size: 'small', type: 'warning', ghost: true, onClick: () => openCredit(row) },
                { default: () => '信用' }
              ),
              has('crm:customer:update')
                ? h(
                    NButton,
                    { size: 'small', type: 'warning', ghost: true, onClick: () => openTransfer(row) },
                    { default: () => '转移' }
                  )
                : null,
              has('crm:customer:update')
                ? h(
                    NButton,
                    { size: 'small', type: 'default', ghost: true, onClick: () => openMerge(row) },
                    { default: () => '合并' }
                  )
                : null,
              has('crm:customer:update')
                ? h(
                    NButton,
                    { size: 'small', type: 'default', ghost: true, onClick: () => openRelease(row, 'pool') },
                    { default: () => '放公海' }
                  )
                : null,
              has('crm:customer:update')
                ? h(
                    NButton,
                    { size: 'small', type: 'primary', ghost: true, onClick: () => openEdit(row) },
                    { default: () => '编辑' }
                  )
                : null,
              has('crm:customer:delete')
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => remove(row) },
                    {
                      trigger: () =>
                        h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
                      default: () => '确认删除该客户？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

interface CustomerForm {
  id: string;
  companyId: string | null;
  name: string;
  shortName: string;
  type: string;
  level: string;
  intentLevel: string;
  source: string;
  industry: string;
  region: string;
  phone: string;
  email: string;
  taxNo: string;
  address: string;
  creditLimit: number;
  status: number;
  remark: string;
}

function emptyForm(): CustomerForm {
  return {
    id: '',
    companyId: null,
    name: '',
    shortName: '',
    type: 'COMPANY',
    level: 'B',
    intentLevel: '',
    source: 'PHONE',
    industry: '',
    region: '',
    phone: '',
    email: '',
    taxNo: '',
    address: '',
    creditLimit: 0,
    status: 1,
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<CustomerForm>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const customDefinitions = ref<CustomFieldDefinition[]>([]);
const customValues = reactive<Record<string, string>>({});
const detailCustomValues = reactive<Record<string, string>>({});

const printVisible = ref(false);
const printLoading = ref(false);
const printTarget = ref<CustomerView | null>(null);
const printTemplates = ref<PrintTemplate[]>([]);
const printTemplateId = ref<string | null>(null);

async function openPrint(row: CustomerView) {
  printTarget.value = row;
  printLoading.value = true;
  const { data, error } = await fetchPrintTemplates('CUSTOMER');
  printLoading.value = false;
  if (error) return;
  printTemplates.value = data || [];
  if (!printTemplates.value.length) {
    message.warning('请先在“打印模板”中配置客户模板');
    return;
  }
  printTemplateId.value = printTemplates.value[0].id;
  printVisible.value = true;
}

async function executePrint() {
  if (!printTarget.value || !printTemplateId.value) return;
  const row = printTarget.value;
  const { data, error } = await renderPrintTemplate(printTemplateId.value, {
    code: row.code,
    name: row.name,
    shortName: row.shortName || '',
    level: row.level || '',
    intentLevel: row.intentLevel || '',
    source: row.source || '',
    phone: row.phone || '',
    email: row.email || '',
    address: row.address || '',
    ownerName: row.ownerName || '',
    deptName: row.deptName || '',
    createdAt: row.createdAt || '',
    remark: row.remark || ''
  });
  if (error || !data) return;
  if (data.missing.length) {
    message.warning(`模板缺少字段：${data.missing.join('、')}`);
  }
  const win = window.open('', '_blank');
  if (!win) {
    message.error('浏览器拦截了打印窗口，请允许弹窗后重试');
    return;
  }
  win.document.write(data.html);
  win.document.close();
  win.focus();
  win.print();
  printVisible.value = false;
}

function fieldOptions(definition: CustomFieldDefinition): SelectOption[] {
  if (definition.fieldType === 'BOOLEAN') {
    return [
      { label: '是', value: 'true' },
      { label: '否', value: 'false' }
    ];
  }
  return definition.options.map(option => ({ label: option, value: option }));
}

function clearMap(target: Record<string, string>) {
  Object.keys(target).forEach(key => delete target[key]);
}

async function loadCustomDefinitions() {
  const { data, error } = await fetchCustomFieldDefinitions('CUSTOMER');
  if (!error && data) {
    customDefinitions.value = data;
  }
}

async function loadCustomValues(target: Record<string, string>, customerId: string) {
  clearMap(target);
  const { data, error } = await fetchCustomFieldValues('CUSTOMER', customerId);
  if (!error && data) {
    Object.assign(target, data.values || {});
  }
}

const drawerVisible = ref(false);
const currentCustomer = ref<CustomerView | null>(null);
const contacts = ref<Contact[]>([]);
const contactLoading = ref(false);

const followUps = ref<FollowUpView[]>([]);
const followUpLoading = ref(false);
const followUpModal = ref(false);
const followUpSaving = ref(false);
const followUpForm = reactive({
  type: 'PHONE',
  content: '',
  nextTime: null as number | null
});

const followUpTypeLabels: Record<string, string> = {
  PHONE: '电话',
  VISIT: '拜访',
  WECHAT: '微信',
  EMAIL: '邮件',
  OTHER: '其他'
};
const followUpTypeOptions: SelectOption[] = Object.entries(followUpTypeLabels).map(([value, label]) => ({
  label,
  value
}));

const contactModal = ref(false);
const editingContact = ref(false);
const contactSaving = ref(false);
const contactForm = reactive({
  id: '',
  name: '',
  gender: 'M',
  title: '',
  phone: '',
  mobile: '',
  email: '',
  wechat: '',
  isPrimary: 0,
  remark: ''
});

const customerTitle = computed(() => currentCustomer.value?.name || '客户详情');

const transferVisible = ref(false);
const transferSaving = ref(false);
const transferRow = ref<CustomerView | null>(null);
const transferOwnerId = ref<string | null>(null);
const userOptions = ref<SelectOption[]>([]);

async function openTransfer(row: CustomerView) {
  transferRow.value = row;
  transferOwnerId.value = row.ownerId || null;
  if (!userOptions.value.length) {
    const { data } = await fetchUserPage({ current: 1, size: 200, status: 1 });
    if (data) {
      userOptions.value = data.records.map((user: UserView) => ({
        label: user.realName || user.username,
        value: user.id
      }));
    }
  }
  transferVisible.value = true;
}

async function submitTransfer() {
  if (!transferRow.value || !transferOwnerId.value) return;
  transferSaving.value = true;
  const res = await transferCustomer(transferRow.value.id, transferOwnerId.value);
  transferSaving.value = false;
  if (res.error) return;
  message.success('客户已转移');
  transferVisible.value = false;
  void load();
}

const duplicateVisible = ref(false);
const duplicateRows = ref<CustomerView[]>([]);
const mergeAfterSave = ref(false);
const pendingDuplicateTarget = ref<CustomerView | null>(null);

async function checkDuplicates(): Promise<boolean> {
  if (!form.name.trim()) return false;
  const { data, error } = await fetchCustomerDuplicates(form.name.trim());
  if (error || !data) return false;
  const others = data.filter(item => item.id !== form.id);
  if (!others.length) return false;
  duplicateRows.value = others;
  duplicateVisible.value = true;
  return true;
}

async function continueSave() {
  duplicateVisible.value = false;
  await submit(true);
}

async function mergeFromDuplicate() {
  duplicateVisible.value = false;
  const target = duplicateRows.value[0];
  if (!target) return;
  if (editing.value) {
    const source = rows.value.find(item => item.id === form.id) || null;
    await openMerge(source, target);
    return;
  }
  pendingDuplicateTarget.value = target;
  mergeAfterSave.value = true;
  await submit(true);
}

const duplicateColumns: DataTableColumns<CustomerView> = [
  { title: '编号', key: 'code', width: 150 },
  { title: '名称', key: 'name', minWidth: 160 },
  { title: '负责人', key: 'ownerName', width: 110, render: row => row.ownerName || '-' },
  { title: '电话', key: 'phone', width: 130 }
];

const mergeVisible = ref(false);
const mergeLoading = ref(false);
const mergeSaving = ref(false);
const mergeSource = ref<CustomerView | null>(null);
const mergeTargetId = ref<string | null>(null);
const mergeTargetOptions = ref<SelectOption[]>([]);
const mergePreview = ref<MergePreview | null>(null);

async function searchMergeTargets(keyword: string) {
  const { data } = await fetchCustomerPage({ current: 1, size: 30, keyword: keyword || undefined });
  if (!data) return;
  mergeTargetOptions.value = data.records
    .filter(item => item.id !== mergeSource.value?.id)
    .map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }));
}

async function openMerge(row: CustomerView | null, preselect?: CustomerView) {
  if (!row) {
    message.warning('请先从客户列表选择要合并的客户');
    return;
  }
  mergeSource.value = row;
  mergeTargetId.value = preselect && preselect.id !== row.id ? preselect.id : null;
  mergePreview.value = null;
  mergeVisible.value = true;
  await searchMergeTargets('');
  if (mergeTargetId.value) {
    await loadMergePreview();
  }
}

function onMergeTargetChange() {
  void loadMergePreview();
}

async function loadMergePreview() {
  if (!mergeSource.value || !mergeTargetId.value) {
    mergePreview.value = null;
    return;
  }
  mergeLoading.value = true;
  const { data, error } = await fetchMergePreview(mergeSource.value.id, mergeTargetId.value);
  mergeLoading.value = false;
  if (!error && data) mergePreview.value = data;
}

async function submitMerge() {
  if (!mergeSource.value || !mergeTargetId.value) {
    message.warning('请选择目标客户');
    return;
  }
  if (mergePreview.value && !mergePreview.value.mergeable) {
    message.error(mergePreview.value.blockedReason || '当前客户不可合并');
    return;
  }
  mergeSaving.value = true;
  const res = await mergeCustomer(mergeSource.value.id, mergeTargetId.value);
  mergeSaving.value = false;
  if (res.error) return;
  message.success('客户已合并');
  mergeVisible.value = false;
  await load();
}

const releaseVisible = ref(false);
const releaseRow = ref<CustomerView | null>(null);
const releaseReason = ref('');
const releaseMode = ref<'pool' | 'recycle'>('pool');

function openRelease(row: CustomerView, mode: 'pool' | 'recycle') {
  releaseRow.value = row;
  releaseMode.value = mode;
  releaseReason.value = '';
  releaseVisible.value = true;
}

async function submitRelease() {
  if (!releaseRow.value) return;
  const res =
    releaseMode.value === 'recycle'
      ? await recycleCustomer(releaseRow.value.id, releaseReason.value || undefined)
      : await releaseCustomerToPool(releaseRow.value.id, releaseReason.value || undefined);
  if (res.error) return;
  message.success(releaseMode.value === 'recycle' ? '客户已回收到公海' : '客户已放入公海');
  releaseVisible.value = false;
  await load();
  if (poolVisible.value) await loadPool();
}

const poolVisible = ref(false);
const poolLoading = ref(false);
const poolRows = ref<CustomerView[]>([]);
const poolTotal = ref(0);
const poolCurrent = ref(1);
const poolKeyword = ref('');
const assignVisible = ref(false);
const assignRow = ref<CustomerView | null>(null);
const assignOwnerId = ref<string | null>(null);
const poolLogVisible = ref(false);
const poolLogLoading = ref(false);
const poolLogs = ref<PoolLogView[]>([]);

async function openPool() {
  poolVisible.value = true;
  poolCurrent.value = 1;
  await loadPool();
}

async function loadPool() {
  poolLoading.value = true;
  const { data, error } = await fetchCustomerPool({
    current: poolCurrent.value,
    size: 10,
    keyword: poolKeyword.value || undefined
  });
  poolLoading.value = false;
  if (!error && data) {
    poolRows.value = data.records;
    poolTotal.value = data.total;
  }
}

async function claim(row: CustomerView) {
  const res = await claimCustomer(row.id);
  if (res.error) return;
  message.success('领取成功');
  await Promise.all([loadPool(), load()]);
}

function openAssign(row: CustomerView) {
  assignRow.value = row;
  assignOwnerId.value = null;
  if (!userOptions.value.length) {
    void loadUsers();
  }
  assignVisible.value = true;
}

async function loadUsers() {
  const { data } = await fetchUserPage({ current: 1, size: 200, status: 1 });
  if (data) {
    userOptions.value = data.records.map((user: UserView) => ({
      label: user.realName || user.username,
      value: user.id
    }));
  }
}

async function submitAssign() {
  if (!assignRow.value || !assignOwnerId.value) {
    message.warning('请选择接收人');
    return;
  }
  const res = await assignPoolCustomer(assignRow.value.id, assignOwnerId.value);
  if (res.error) return;
  message.success('分配成功');
  assignVisible.value = false;
  await Promise.all([loadPool(), load()]);
}

async function openPoolLogs(row: CustomerView) {
  poolLogVisible.value = true;
  poolLogLoading.value = true;
  const { data, error } = await fetchPoolLogs(row.id);
  poolLogLoading.value = false;
  if (!error && data) poolLogs.value = data;
}

function onPoolPageChange(page: number) {
  poolCurrent.value = page;
  loadPool();
}

const poolColumns: DataTableColumns<CustomerView> = [
  { title: '客户编号', key: 'code', width: 150 },
  { title: '客户名称', key: 'name', minWidth: 180 },
  { title: '等级', key: 'level', width: 80, render: row => levelLabels[row.level || ''] || row.level || '-' },
  { title: '电话', key: 'phone', width: 130 },
  { title: '原负责人', key: 'ownerName', width: 110, render: row => row.ownerName || '-' },
  {
    title: '入池时间',
    key: 'poolAt',
    width: 170,
    render: row => formatTime(row.poolAt || null)
  },
  { title: '入池原因', key: 'poolReason', minWidth: 140, render: row => row.poolReason || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 220,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NButton,
              { size: 'small', type: 'primary', ghost: true, onClick: () => claim(row) },
              { default: () => '领取' }
            ),
            h(
              NButton,
              { size: 'small', type: 'warning', ghost: true, onClick: () => openAssign(row) },
              { default: () => '分配' }
            ),
            h(
              NButton,
              { size: 'small', type: 'default', ghost: true, onClick: () => openPoolLogs(row) },
              { default: () => '记录' }
            )
          ]
        }
      )
  }
];

const poolLogColumns: DataTableColumns<PoolLogView> = [
  {
    title: '动作',
    key: 'action',
    width: 90,
    render: row => ({ RELEASE: '放入', CLAIM: '领取', ASSIGN: '分配', RECYCLE: '回收' })[row.action] || row.action
  },
  { title: '原负责人', key: 'fromOwnerName', width: 110, render: row => row.fromOwnerName || '-' },
  { title: '新负责人', key: 'toOwnerName', width: 110, render: row => row.toOwnerName || '-' },
  { title: '操作人', key: 'operatorName', width: 110, render: row => row.operatorName || '-' },
  { title: '原因', key: 'reason', minWidth: 140, render: row => row.reason || '-' },
  { title: '时间', key: 'createdAt', width: 170, render: row => formatTime(row.createdAt) }
];

const creditVisible = ref(false);
const creditLoading = ref(false);
const credit = ref<CreditView | null>(null);

async function openCredit(row: CustomerView) {
  creditVisible.value = true;
  creditLoading.value = true;
  const { data, error } = await fetchCustomerCredit(row.id);
  creditLoading.value = false;
  if (error || !data) return;
  credit.value = data;
}

function amount(value: number | null | undefined, unlimited = false) {
  if (value === null || value === undefined) return unlimited ? '不限' : '-';
  return Number(value).toFixed(2);
}

const contactColumns: DataTableColumns<Contact> = [
  { title: '姓名', key: 'name', width: 110 },
  {
    title: '主联系人',
    key: 'isPrimary',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.isPrimary === 1 ? 'success' : 'default' },
        { default: () => (row.isPrimary === 1 ? '是' : '否') }
      )
  },
  { title: '职务', key: 'title', width: 110 },
  { title: '手机', key: 'mobile', width: 130 },
  { title: '电话', key: 'phone', width: 130 },
  { title: '邮箱', key: 'email', minWidth: 160 },
  { title: '微信', key: 'wechat', width: 120 },
  {
    title: '操作',
    key: 'actions',
    width: 150,
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            h(
              NButton,
              { size: 'small', type: 'primary', ghost: true, onClick: () => openEditContact(row) },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => removeContact(row) },
              {
                trigger: () => h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
                default: () => '确认删除该联系人？'
              }
            )
          ]
        }
      )
  }
];

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    level?: string;
    intentLevel?: string;
    status?: number;
    employeeId?: string;
    deptId?: string;
  } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.level) params.level = query.level;
  if (query.intentLevel) params.intentLevel = query.intentLevel;
  if (query.status !== null) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await fetchCustomerPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

function search() {
  query.current = 1;
  load();
}

function resetQuery() {
  query.keyword = '';
  query.level = null;
  query.intentLevel = null;
  query.status = null;
  query.employeeId = null;
  query.deptId = null;
  query.current = 1;
  load();
}

function onPageChange(page: number) {
  query.current = page;
  load();
}

function onPageSizeChange(size: number) {
  query.size = size;
  query.current = 1;
  load();
}

function openCreate() {
  Object.assign(form, emptyForm());
  clearMap(customValues);
  form.companyId = defaultCompanyId.value;
  editing.value = false;
  showModal.value = true;
  void loadCustomDefinitions();
}

async function openEdit(row: CustomerView) {
  Object.assign(form, {
    id: row.id,
    companyId: row.companyId || null,
    name: row.name,
    shortName: row.shortName || '',
    type: row.type || 'COMPANY',
    level: row.level || 'B',
    intentLevel: row.intentLevel || '',
    source: row.source || 'PHONE',
    industry: row.industry || '',
    region: row.region || '',
    phone: row.phone || '',
    email: row.email || '',
    taxNo: row.taxNo || '',
    address: row.address || '',
    creditLimit: row.creditLimit || 0,
    status: row.status,
    remark: row.remark || ''
  });
  editing.value = true;
  await Promise.all([loadCustomDefinitions(), loadCustomValues(customValues, row.id)]);
  showModal.value = true;
}

async function submit(force = false) {
  if (!form.name) {
    message.error('客户名称必填');
    return;
  }
  if (!force && (await checkDuplicates())) {
    return;
  }
  saving.value = true;
  const payload: CustomerPayload = {
    companyId: form.companyId,
    name: form.name,
    shortName: form.shortName || null,
    type: form.type,
    level: form.level || null,
    intentLevel: form.intentLevel || null,
    source: form.source || null,
    industry: form.industry || null,
    region: form.region || null,
    phone: form.phone || null,
    email: form.email || null,
    taxNo: form.taxNo || null,
    address: form.address || null,
    creditLimit: form.creditLimit,
    status: form.status,
    remark: form.remark || null
  };
  const res = editing.value ? await updateCustomer(form.id, payload) : await createCustomer(payload);
  if (res.error) {
    saving.value = false;
    return;
  }
  const customerId = editing.value ? form.id : String(res.data ?? '');
  if (customerId && customDefinitions.value.length) {
    const values: Record<string, string> = {};
    customDefinitions.value.forEach(definition => {
      values[definition.fieldKey] = customValues[definition.fieldKey] ?? '';
    });
    const fieldRes = await saveCustomFieldValues('CUSTOMER', customerId, values);
    if (fieldRes.error) {
      saving.value = false;
      message.error('客户已保存，但自定义字段保存失败，请修正后重新保存');
      return;
    }
  }
  saving.value = false;
  message.success('保存成功');
  showModal.value = false;
  await load();
  if (mergeAfterSave.value && pendingDuplicateTarget.value) {
    const saved = rows.value.find(item => item.id === customerId) || null;
    mergeAfterSave.value = false;
    const target = pendingDuplicateTarget.value;
    pendingDuplicateTarget.value = null;
    if (saved) {
      await openMerge(saved, target);
    }
  }
}

async function remove(row: CustomerView) {
  const res = await deleteCustomer(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

async function exportCustomers() {
  try {
    const url = customerExportUrl({
      keyword: query.keyword || undefined,
      level: query.level || undefined,
      intentLevel: query.intentLevel || undefined,
      status: query.status ?? undefined
    });
    await downloadFile(url, '客户列表.xlsx');
    message.success('导出已开始');
  } catch {
    message.error('导出失败');
  }
}

async function openDetail(row: CustomerView) {
  currentCustomer.value = row;
  drawerVisible.value = true;
  await Promise.all([
    loadContacts(row.id),
    loadFollowUps(row.id),
    loadCustomDefinitions(),
    loadCustomValues(detailCustomValues, row.id)
  ]);
}

async function loadFollowUps(customerId: string) {
  followUpLoading.value = true;
  const { data, error } = await fetchCustomerFollowUps(customerId, { current: 1, size: 50 });
  if (!error && data) {
    followUps.value = data.records;
  }
  followUpLoading.value = false;
}

function openCreateFollowUp() {
  followUpForm.type = 'PHONE';
  followUpForm.content = '';
  followUpForm.nextTime = null;
  followUpModal.value = true;
}

async function submitFollowUp() {
  if (!currentCustomer.value || !followUpForm.content.trim()) {
    message.error('跟进内容必填');
    return;
  }
  followUpSaving.value = true;
  const payload: FollowUpPayload = {
    customerId: currentCustomer.value.id,
    type: followUpForm.type,
    content: followUpForm.content,
    nextTime: followUpForm.nextTime ? dayjs(followUpForm.nextTime).format('YYYY-MM-DD HH:mm:ss') : null
  };
  const res = await createFollowUp(payload);
  followUpSaving.value = false;
  if (res.error) {
    return;
  }
  message.success('跟进已记录');
  followUpModal.value = false;
  await loadFollowUps(currentCustomer.value.id);
}

async function loadContacts(customerId: string) {
  contactLoading.value = true;
  const { data, error } = await fetchContacts(customerId);
  if (!error && data) {
    contacts.value = data;
  }
  contactLoading.value = false;
}

function openCreateContact() {
  Object.assign(contactForm, {
    id: '',
    name: '',
    gender: 'M',
    title: '',
    phone: '',
    mobile: '',
    email: '',
    wechat: '',
    isPrimary: 0,
    remark: ''
  });
  editingContact.value = false;
  contactModal.value = true;
}

function openEditContact(row: Contact) {
  Object.assign(contactForm, {
    id: row.id,
    name: row.name,
    gender: row.gender || 'M',
    title: row.title || '',
    phone: row.phone || '',
    mobile: row.mobile || '',
    email: row.email || '',
    wechat: row.wechat || '',
    isPrimary: row.isPrimary,
    remark: row.remark || ''
  });
  editingContact.value = true;
  contactModal.value = true;
}

async function submitContact() {
  if (!currentCustomer.value || !contactForm.name) {
    message.error('联系人姓名必填');
    return;
  }
  contactSaving.value = true;
  const payload: ContactPayload = {
    name: contactForm.name,
    gender: contactForm.gender || null,
    title: contactForm.title || null,
    phone: contactForm.phone || null,
    mobile: contactForm.mobile || null,
    email: contactForm.email || null,
    wechat: contactForm.wechat || null,
    isPrimary: contactForm.isPrimary,
    remark: contactForm.remark || null
  };
  const res = editingContact.value
    ? await updateContact(currentCustomer.value.id, contactForm.id, payload)
    : await createContact(currentCustomer.value.id, payload);
  contactSaving.value = false;
  if (res.error) return;
  message.success('保存成功');
  contactModal.value = false;
  await loadContacts(currentCustomer.value.id);
}

async function removeContact(row: Contact) {
  if (!currentCustomer.value) return;
  const res = await deleteContact(currentCustomer.value.id, row.id);
  if (!res.error) {
    message.success('已删除');
    await loadContacts(currentCustomer.value.id);
  }
}

onMounted(async () => {
  await Promise.all([load(), loadCustomDefinitions(), loadEmployeeOptions(), loadDeptOptions()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="客户名称 / 编号 / 电话"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.level" class="w-120px" :options="levelOptions" placeholder="等级" clearable />
        <NSelect
          v-model:value="query.intentLevel"
          class="w-130px"
          :options="intentOptions"
          placeholder="意向"
          clearable
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NSelect
          v-model:value="query.employeeId"
          class="w-180px"
          :options="employeeOptions"
          placeholder="员工"
          filterable
          clearable
        />
        <NSelect
          v-model:value="query.deptId"
          class="w-160px"
          :options="deptOptions"
          placeholder="部门"
          filterable
          clearable
        />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton @click="exportCustomers">导出</NButton>
        <NButton @click="openPool">客户公海</NButton>
        <ExcelImport v-if="has('crm:customer:create')" type="customers" title="客户" @success="load" />
        <NButton v-if="has('crm:customer:create')" type="primary" @click="openCreate">新增客户</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="2160"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="onPageChange"
          @update:page-size="onPageSizeChange"
        />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑客户' : '新增客户'" style="width: 720px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="客户名称" required><NInput v-model:value="form.name" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="简称"><NInput v-model:value="form.shortName" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="类型"><NSelect v-model:value="form.type" :options="typeOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="等级"><NSelect v-model:value="form.level" :options="levelOptions" /></NFormItem>
            <NFormItem label="意向">
              <NSelect v-model:value="form.intentLevel" :options="intentOptions" clearable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="来源"><NSelect v-model:value="form.source" :options="sourceOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="行业"><NInput v-model:value="form.industry" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="区域"><NInput v-model:value="form.region" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="电话"><NInput v-model:value="form.phone" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="邮箱"><NInput v-model:value="form.email" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="税号"><NInput v-model:value="form.taxNo" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="信用额度">
              <NInputNumber v-model:value="form.creditLimit" :min="0" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="地址"><NInput v-model:value="form.address" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>
        <template v-if="customDefinitions.length">
          <NDivider>自定义字段</NDivider>
          <NGrid :cols="2" :x-gap="16">
            <NGi v-for="definition in customDefinitions" :key="definition.id">
              <NFormItem :label="definition.label" :required="definition.required">
                <NSelect
                  v-if="definition.fieldType === 'SELECT' || definition.fieldType === 'BOOLEAN'"
                  v-model:value="customValues[definition.fieldKey]"
                  :options="fieldOptions(definition)"
                  clearable
                />
                <NInput
                  v-else
                  v-model:value="customValues[definition.fieldKey]"
                  :placeholder="definition.fieldType === 'DATE' ? 'yyyy-MM-dd' : ''"
                />
              </NFormItem>
            </NGi>
          </NGrid>
        </template>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="() => submit()">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="creditVisible" preset="card" title="客户信用额度" style="width: 520px">
      <NSpin :show="creditLoading">
        <template v-if="credit">
          <NDescriptions :column="2" label-placement="left" bordered>
            <NDescriptionsItem label="客户">{{ credit.customerName }}</NDescriptionsItem>
            <NDescriptionsItem label="信用额度">{{ amount(credit.creditLimit, true) }}</NDescriptionsItem>
            <NDescriptionsItem label="已占用">{{ amount(credit.usedAmount) }}</NDescriptionsItem>
            <NDescriptionsItem label="可用额度">{{ amount(credit.availableAmount, true) }}</NDescriptionsItem>
            <NDescriptionsItem label="逾期未收">{{ amount(credit.overdueAmount) }}</NDescriptionsItem>
            <NDescriptionsItem label="未结期数">{{ credit.unpaidCount }}</NDescriptionsItem>
          </NDescriptions>
          <div class="mt-12px text-12px text-gray-500">已占用额度按合同未收款计划余额汇总；额度为 0 表示不限额。</div>
        </template>
      </NSpin>
    </NModal>

    <NModal v-model:show="printVisible" preset="card" title="打印客户资料" style="width: 480px">
      <NSpin :show="printLoading">
        <NForm label-placement="left" label-width="110">
          <NFormItem label="打印模板">
            <NSelect
              v-model:value="printTemplateId"
              :options="printTemplates.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }))"
            />
          </NFormItem>
        </NForm>
      </NSpin>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="printVisible = false">取消</NButton>
          <NButton type="primary" :disabled="!printTemplateId" @click="executePrint">打印</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="drawerVisible" :width="760">
      <NDrawerContent :title="customerTitle" closable>
        <NDescriptions v-if="currentCustomer" :column="2" label-placement="left" bordered>
          <NDescriptionsItem label="客户编号">{{ currentCustomer.code }}</NDescriptionsItem>
          <NDescriptionsItem label="等级">{{ levelLabels[currentCustomer.level || ''] || '-' }}</NDescriptionsItem>
          <NDescriptionsItem label="意向">
            {{ intentLabels[currentCustomer.intentLevel || ''] || '-' }}
          </NDescriptionsItem>
          <NDescriptionsItem label="类型">
            {{ typeLabels[currentCustomer.type] || currentCustomer.type }}
          </NDescriptionsItem>
          <NDescriptionsItem label="来源">
            {{ sourceLabels[currentCustomer.source || ''] || '-' }}
          </NDescriptionsItem>
          <NDescriptionsItem label="负责人">{{ currentCustomer.ownerName || '-' }}</NDescriptionsItem>
          <NDescriptionsItem label="部门">{{ currentCustomer.deptName || '-' }}</NDescriptionsItem>
          <NDescriptionsItem label="电话">{{ currentCustomer.phone || '-' }}</NDescriptionsItem>
          <NDescriptionsItem label="邮箱">{{ currentCustomer.email || '-' }}</NDescriptionsItem>
          <NDescriptionsItem label="地址" :span="2">{{ currentCustomer.address || '-' }}</NDescriptionsItem>
          <NDescriptionsItem label="备注" :span="2">{{ currentCustomer.remark || '-' }}</NDescriptionsItem>
        </NDescriptions>
        <NDescriptions v-if="customDefinitions.length" class="mt-12px" :column="2" label-placement="left" bordered>
          <NDescriptionsItem v-for="definition in customDefinitions" :key="definition.id" :label="definition.label">
            {{ detailCustomValues[definition.fieldKey] || '-' }}
          </NDescriptionsItem>
        </NDescriptions>

        <div class="mb-12px mt-20px flex items-center justify-between">
          <div class="text-16px font-500">跟进记录</div>
          <NButton type="primary" size="small" @click="openCreateFollowUp">新增跟进</NButton>
        </div>
        <NSpin :show="followUpLoading">
          <NTimeline v-if="followUps.length">
            <NTimelineItem v-for="item in followUps" :key="item.id" :time="formatTime(item.createdAt)">
              <div class="font-500">
                {{ followUpTypeLabels[item.type || ''] || '跟进' }} · {{ item.ownerName || '-' }}
              </div>
              <div class="mt-4px whitespace-pre-wrap">{{ item.content }}</div>
              <div v-if="item.nextTime" class="mt-4px text-12px text-#888">下次跟进：{{ item.nextTime }}</div>
            </NTimelineItem>
          </NTimeline>
          <NEmpty v-else description="暂无跟进记录" />
        </NSpin>

        <div class="mb-12px mt-20px flex items-center justify-between">
          <div class="text-16px font-500">联系人</div>
          <NButton type="primary" size="small" @click="openCreateContact">新增联系人</NButton>
        </div>
        <NDataTable
          :columns="contactColumns"
          :data="contacts"
          :loading="contactLoading"
          :row-key="row => row.id"
          :pagination="false"
        />

        <div class="mt-20px">
          <AttachmentPanel v-if="currentCustomer" biz-type="CUSTOMER" :biz-id="currentCustomer.id" />
        </div>
      </NDrawerContent>
    </NDrawer>

    <NModal v-model:show="transferVisible" preset="card" title="转移客户" style="width: 460px">
      <NFormItem label="接收人">
        <NSelect v-model:value="transferOwnerId" :options="userOptions" filterable placeholder="选择接收人" />
      </NFormItem>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="transferVisible = false">取消</NButton>
          <NButton type="primary" :loading="transferSaving" @click="submitTransfer">确认转移</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="duplicateVisible" preset="card" title="发现同名客户" style="width: 620px">
      <NAlert type="warning" :bordered="false" class="mb-12px">
        名称为“{{ form.name }}”的客户已存在。可以继续保存，或合并到已有客户。
      </NAlert>
      <NDataTable :columns="duplicateColumns" :data="duplicateRows" :row-key="row => row.id" :pagination="false" />
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="duplicateVisible = false">取消</NButton>
          <NButton @click="mergeFromDuplicate">去合并</NButton>
          <NButton type="primary" @click="continueSave">仍然保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="mergeVisible" preset="card" title="合并客户" style="width: 620px">
      <NForm label-placement="left" label-width="100">
        <NFormItem label="源客户">{{ mergeSource?.name }}（{{ mergeSource?.code }}）</NFormItem>
        <NFormItem label="目标客户">
          <NSelect
            v-model:value="mergeTargetId"
            :options="mergeTargetOptions"
            filterable
            remote
            clearable
            placeholder="搜索并选择保留的客户"
            @search="searchMergeTargets"
            @update:value="onMergeTargetChange"
          />
        </NFormItem>
      </NForm>
      <NSpin :show="mergeLoading">
        <NDescriptions v-if="mergePreview" :column="2" label-placement="left" bordered>
          <NDescriptionsItem label="联系人">{{ mergePreview.contacts }}</NDescriptionsItem>
          <NDescriptionsItem label="跟进记录">{{ mergePreview.followUps }}</NDescriptionsItem>
          <NDescriptionsItem label="附件">{{ mergePreview.attachments }}</NDescriptionsItem>
          <NDescriptionsItem label="合同/报价">
            {{ mergePreview.contracts }} / {{ mergePreview.quotations }}
          </NDescriptionsItem>
        </NDescriptions>
        <NAlert v-if="mergePreview && !mergePreview.mergeable" type="error" :bordered="false" class="mt-12px">
          {{ mergePreview.blockedReason }}
        </NAlert>
        <div v-else-if="mergePreview" class="mt-12px text-12px text-gray-500">
          合并后源客户将被删除，联系人与跟进记录转移到目标客户。
        </div>
      </NSpin>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="mergeVisible = false">取消</NButton>
          <NButton type="primary" :loading="mergeSaving" :disabled="!mergePreview?.mergeable" @click="submitMerge">
            确认合并
          </NButton>
        </div>
      </template>
    </NModal>

    <NModal
      v-model:show="releaseVisible"
      preset="card"
      :title="releaseMode === 'recycle' ? '回收到公海' : '放入公海'"
      style="width: 480px"
    >
      <NFormItem label="客户">{{ releaseRow?.name }}</NFormItem>
      <NFormItem label="原因">
        <NInput v-model:value="releaseReason" type="textarea" :rows="2" placeholder="可选，例如长期未跟进" />
      </NFormItem>
      <NAlert type="info" :bordered="false">放入公海后负责人将清空，可由销售人员领取或经理分配。</NAlert>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="releaseVisible = false">取消</NButton>
          <NButton type="primary" @click="submitRelease">确认</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="poolVisible" preset="card" title="客户公海" style="width: 1080px">
      <div class="mb-12px flex items-center gap-10px">
        <NInput
          v-model:value="poolKeyword"
          class="w-260px"
          placeholder="客户名称 / 编号 / 电话"
          clearable
          @keyup.enter="loadPool"
        />
        <NButton type="primary" @click="loadPool">查询</NButton>
      </div>
      <NDataTable
        :columns="poolColumns"
        :data="poolRows"
        :loading="poolLoading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1050"
      />
      <div class="mt-16px flex justify-end">
        <NPagination :page="poolCurrent" :page-size="10" :item-count="poolTotal" @update:page="onPoolPageChange" />
      </div>
    </NModal>

    <NModal v-model:show="assignVisible" preset="card" title="分配公海客户" style="width: 460px">
      <NFormItem label="客户">{{ assignRow?.name }}</NFormItem>
      <NFormItem label="接收人">
        <NSelect v-model:value="assignOwnerId" :options="userOptions" filterable placeholder="选择接收人" />
      </NFormItem>
      <template #footer>
        <div class="flex justify-end gap-10px">
          <NButton @click="assignVisible = false">取消</NButton>
          <NButton type="primary" @click="submitAssign">确认分配</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="poolLogVisible" preset="card" title="公海操作记录" style="width: 780px">
      <NSpin :show="poolLogLoading">
        <NDataTable :columns="poolLogColumns" :data="poolLogs" :row-key="row => row.id" :pagination="false" />
      </NSpin>
    </NModal>

    <NModal
      v-model:show="contactModal"
      preset="card"
      :title="editingContact ? '编辑联系人' : '新增联系人'"
      style="width: 560px"
    >
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi>
            <NFormItem label="姓名" required><NInput v-model:value="contactForm.name" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="性别"><NSelect v-model:value="contactForm.gender" :options="genderOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="职务"><NInput v-model:value="contactForm.title" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="主联系人">
              <NSelect v-model:value="contactForm.isPrimary" :options="primaryOptions" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="手机"><NInput v-model:value="contactForm.mobile" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="电话"><NInput v-model:value="contactForm.phone" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="邮箱"><NInput v-model:value="contactForm.email" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="微信"><NInput v-model:value="contactForm.wechat" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="备注"><NInput v-model:value="contactForm.remark" type="textarea" :rows="2" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="contactModal = false">取消</NButton>
          <NButton type="primary" :loading="contactSaving" @click="submitContact">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="followUpModal" preset="card" title="新增跟进" style="width: 520px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="跟进方式">
          <NSelect v-model:value="followUpForm.type" :options="followUpTypeOptions" />
        </NFormItem>
        <NFormItem label="跟进内容" required>
          <NInput v-model:value="followUpForm.content" type="textarea" :rows="4" />
        </NFormItem>
        <NFormItem label="下次跟进">
          <NDatePicker v-model:value="followUpForm.nextTime" type="datetime" clearable class="w-full" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="followUpModal = false">取消</NButton>
          <NButton type="primary" :loading="followUpSaving" @click="submitFollowUp">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
