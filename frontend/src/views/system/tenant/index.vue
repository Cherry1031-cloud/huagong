<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NDropdown, NPopconfirm, NSpace, NTag, useDialog, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { notifyDataChanged } from '@/utils/data-refresh';
import {
  createTenant,
  createTenantBill,
  createTenantCompany,
  createTenantPaymentOrder,
  deleteTenant,
  deleteTenantCompany,
  fetchTenantCompanies,
  fetchTenantBills,
  fetchTenantDunning,
  fetchTenantPage,
  fetchTenantPlans,
  payTenantBill,
  resetTenantAdminPassword,
  retryTenantDunning,
  updateTenantCompany,
  syncAllTenants,
  syncAllTenantsFull,
  syncTenant,
  syncTenantFull,
  updateTenant,
  voidTenantBill
} from '@/service/api';
import type {
  Company,
  DunningMessage,
  TenantBill,
  TenantPayload,
  TenantPaymentOrder,
  TenantPlan,
  TenantView
} from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemTenant'
});

const message = useMessage();
const dialog = useDialog();
const { has } = usePermission();
const statusOptions = [
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
];

const loading = ref(false);
const rows = ref<TenantView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '' });

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const tenantMoreOptions = [
  { label: '重置密码', key: 'reset' },
  { label: '同步平台配置', key: 'sync' },
  { label: '全量同步', key: 'syncFull' },
  { type: 'divider' as const, key: 'divider' },
  { label: '删除租户', key: 'delete' }
];

function onTenantMore(key: string, row: TenantView) {
  if (key === 'reset') {
    openResetPassword(row);
    return;
  }
  if (key === 'sync') {
    syncOne(row);
    return;
  }
  if (key === 'syncFull') {
    dialog.warning({
      title: '全量同步',
      content: '全量同步会用平台配置覆盖该租户的平台菜单，并停用平台已删除的菜单。确认继续？',
      positiveText: '确认同步',
      negativeText: '取消',
      onPositiveClick: () => syncOneFull(row)
    });
    return;
  }
  if (key === 'delete') {
    dialog.warning({
      title: '删除租户',
      content: '删除后该租户无法登录，数据保留但列表不再显示。确认删除？',
      positiveText: '确认删除',
      negativeText: '取消',
      onPositiveClick: () => removeTenant(row)
    });
  }
}

const columns: DataTableColumns<TenantView> = [
  {
    title: '租户',
    key: 'code',
    minWidth: 190,
    render: row =>
      h('div', { class: 'leading-tight' }, [
        h('div', { class: 'font-500' }, row.name),
        h('div', { class: 'text-12px text-#999' }, row.code)
      ])
  },
  { title: '套餐', key: 'plan', width: 90, render: row => row.plan || '-' },
  { title: '用户上限', key: 'maxUsers', width: 85, render: row => row.maxUsers ?? '-' },
  {
    title: '独立域名',
    key: 'domain',
    width: 150,
    ellipsis: { tooltip: true },
    render: row => row.domain || '-'
  },
  {
    title: '自动续费',
    key: 'autoRenew',
    width: 85,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.autoRenew ? 'success' : 'default' },
        { default: () => (row.autoRenew ? '是' : '否') }
      )
  },
  {
    title: '自动扣款',
    key: 'autoCharge',
    width: 85,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.autoCharge ? 'success' : 'default' },
        { default: () => (row.autoCharge ? '是' : '否') }
      )
  },
  {
    title: '2FA',
    key: 'requireMfa',
    width: 70,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.requireMfa ? 'warning' : 'default' },
        { default: () => (row.requireMfa ? '是' : '否') }
      )
  },
  {
    title: '状态',
    key: 'status',
    width: 75,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'default' },
        { default: () => (row.status === 1 ? '启用' : '停用') }
      )
  },
  { title: '到期日', key: 'expireAt', width: 110, render: row => row.expireAt || '长期' },
  { title: '备注', key: 'remark', minWidth: 120, ellipsis: { tooltip: true }, render: row => row.remark || '-' },
  { title: '创建时间', key: 'createdAt', width: 145, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 250,
    render: row =>
      h(
        NSpace,
        { size: 4, wrap: false },
        {
          default: () => [
            h(
              NButton,
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('system:tenant:update')
              },
              { default: () => '编辑' }
            ),
            h(NButton, { size: 'small', onClick: () => openBills(row) }, { default: () => '账单' }),
            h(NButton, { size: 'small', onClick: () => openCompanies(row) }, { default: () => '公司' }),
            h(
              NDropdown,
              {
                trigger: 'click',
                options: tenantMoreOptions,
                onSelect: (key: string) => onTenantMore(key, row)
              },
              { default: () => h(NButton, { size: 'small' }, { default: () => '更多' }) }
            )
          ]
        }
      )
  }
];

interface Form {
  id: string;
  code: string;
  name: string;
  plan: string;
  maxUsers: number;
  logoUrl: string;
  themeColor: string;
  domain: string;
  billingEmail: string;
  billingPhone: string;
  autoRenew: boolean;
  autoCharge: boolean;
  paymentCustomerId: string;
  requireMfa: boolean;
  status: number;
  expireAt: number | null;
  adminUsername: string;
  adminPassword: string;
  remark: string;
}

function emptyForm(): Form {
  return {
    id: '',
    code: '',
    name: '',
    plan: 'STANDARD',
    maxUsers: 50,
    logoUrl: '',
    themeColor: '',
    domain: '',
    billingEmail: '',
    billingPhone: '',
    autoRenew: false,
    autoCharge: false,
    paymentCustomerId: '',
    requireMfa: false,
    status: 1,
    expireAt: null,
    adminUsername: 'admin',
    adminPassword: 'Admin@123',
    remark: ''
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  const { data, error } = await fetchTenantPage(params);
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

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: TenantView) {
  Object.assign(form, {
    id: row.id,
    code: row.code,
    name: row.name,
    plan: row.plan || 'STANDARD',
    maxUsers: row.maxUsers || 50,
    logoUrl: row.logoUrl || '',
    themeColor: row.themeColor || '',
    domain: row.domain || '',
    billingEmail: row.billingEmail || '',
    billingPhone: row.billingPhone || '',
    autoRenew: Boolean(row.autoRenew),
    autoCharge: Boolean(row.autoCharge),
    paymentCustomerId: row.paymentCustomerId || '',
    requireMfa: Boolean(row.requireMfa),
    status: row.status,
    expireAt: row.expireAt ? dayjs(row.expireAt).valueOf() : null,
    adminUsername: '',
    adminPassword: '',
    remark: row.remark || ''
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.code || !form.name) {
    message.error('请填写租户编码与名称');
    return;
  }
  const payload: TenantPayload = {
    code: form.code,
    name: form.name,
    plan: form.plan,
    maxUsers: Number(form.maxUsers || 0),
    logoUrl: form.logoUrl || null,
    themeColor: form.themeColor || null,
    domain: form.domain || null,
    billingEmail: form.billingEmail || null,
    billingPhone: form.billingPhone || null,
    autoRenew: form.autoRenew,
    autoCharge: form.autoRenew && form.autoCharge,
    paymentCustomerId: form.paymentCustomerId || null,
    requireMfa: form.requireMfa,
    status: form.status,
    expireAt: form.expireAt ? dayjs(form.expireAt).format('YYYY-MM-DD') : null,
    adminUsername: editing.value ? null : form.adminUsername || null,
    adminPassword: editing.value ? null : form.adminPassword || null,
    remark: form.remark || null
  };
  saving.value = true;
  const res = editing.value ? await updateTenant(form.id, payload) : await createTenant(payload);
  saving.value = false;
  if (res.error) return;
  message.success(editing.value ? '保存成功' : '租户已创建，管理员可直接登录');
  showModal.value = false;
  await load();
}

const resetModal = ref(false);
const resetTarget = ref<TenantView | null>(null);
const resetPassword = ref('');
const resetting = ref(false);

function openResetPassword(row: TenantView) {
  resetTarget.value = row;
  resetPassword.value = '';
  resetModal.value = true;
}

async function submitResetPassword() {
  if (!resetTarget.value) return;
  if (resetPassword.value.length < 8) {
    message.error('新密码至少 8 位');
    return;
  }
  resetting.value = true;
  const res = await resetTenantAdminPassword(resetTarget.value.id, resetPassword.value);
  resetting.value = false;
  if (res.error) return;
  message.success('租户管理员密码已重置');
  resetModal.value = false;
}

async function removeTenant(row: TenantView) {
  const res = await deleteTenant(row.id);
  if (res.error) return;
  message.success('租户已删除');
  await load();
}

const companyModal = ref(false);
const companyTenant = ref<TenantView | null>(null);
const companyRows = ref<Company[]>([]);
const companyLoading = ref(false);
const companySaving = ref(false);
const companyForm = reactive({ id: '', code: '', name: '', sort: 0, status: 1 });

function resetCompanyForm() {
  companyForm.id = '';
  companyForm.code = '';
  companyForm.name = '';
  companyForm.sort = 0;
  companyForm.status = 1;
}

async function loadCompanies() {
  if (!companyTenant.value) return;
  companyLoading.value = true;
  const res = await fetchTenantCompanies(companyTenant.value.id);
  companyLoading.value = false;
  if (!res.error && res.data) companyRows.value = res.data;
}

function openCompanies(row: TenantView) {
  companyTenant.value = row;
  resetCompanyForm();
  companyModal.value = true;
  loadCompanies();
}

function editCompany(row: Company) {
  companyForm.id = row.id;
  companyForm.code = row.code;
  companyForm.name = row.name;
  companyForm.sort = row.sort;
  companyForm.status = row.status;
}

async function saveCompany() {
  if (!companyTenant.value || !companyForm.code.trim() || !companyForm.name.trim()) {
    message.error('请填写公司编码和名称');
    return;
  }
  companySaving.value = true;
  const payload = {
    tenantId: companyTenant.value.id,
    code: companyForm.code.trim(),
    name: companyForm.name.trim(),
    sort: companyForm.sort,
    status: companyForm.status
  };
  const res = companyForm.id ? await updateTenantCompany(companyForm.id, payload) : await createTenantCompany(payload);
  companySaving.value = false;
  if (res.error) return;
  message.success(companyForm.id ? '公司已更新' : '公司已新增');
  resetCompanyForm();
  await loadCompanies();
  notifyDataChanged('company');
}

async function removeCompany(row: Company) {
  const res = await deleteTenantCompany(row.id);
  if (res.error) return;
  message.success('公司已删除');
  if (companyForm.id === row.id) resetCompanyForm();
  await loadCompanies();
  notifyDataChanged('company');
}

const syncing = ref(false);

async function syncOne(row: TenantView) {
  const res = await syncTenant(row.id);
  if (!res.error && res.data) {
    const d = res.data;
    message.success(
      `同步完成：菜单 ${d.menusAdded}、角色授权 ${d.roleMenusAdded}、科目 ${d.accountsAdded}、字典 ${d.dictTypesAdded + d.dictItemsAdded}`
    );
  }
}

async function syncAll() {
  syncing.value = true;
  const res = await syncAllTenants();
  syncing.value = false;
  if (!res.error && res.data) {
    const d = res.data;
    message.success(`全部租户同步完成：新增菜单 ${d.menusAdded} 项、角色授权 ${d.roleMenusAdded} 项`);
  }
}

async function syncOneFull(row: TenantView) {
  const res = await syncTenantFull(row.id);
  if (!res.error && res.data) {
    const d = res.data;
    message.success(`全量同步完成：更新菜单 ${d.menusUpdated}、停用 ${d.menusDisabled}、新增 ${d.menusAdded}`);
  }
}

async function syncAllFull() {
  syncing.value = true;
  const res = await syncAllTenantsFull();
  syncing.value = false;
  if (!res.error && res.data) {
    const d = res.data;
    message.success(`全部租户全量同步完成：更新 ${d.menusUpdated}、停用 ${d.menusDisabled}`);
  }
}

const plans = ref<TenantPlan[]>([]);
const planOptions = computed<SelectOption[]>(() =>
  plans.value.map(item => ({
    label: `${item.name}（¥${item.monthlyPrice}/月，含 ${item.includedUsers} 人）`,
    value: item.code
  }))
);

const billVisible = ref(false);
const billTenant = ref<TenantView | null>(null);
const bills = ref<TenantBill[]>([]);
const billsLoading = ref(false);
const billTotal = ref(0);
const billQuery = reactive({ current: 1, size: 10 });
const billSaving = ref(false);
const billForm = reactive({
  range: null as [number, number] | null,
  plan: 'STANDARD',
  seats: 50,
  remark: ''
});

const billStatusLabels: Record<string, string> = { UNPAID: '未支付', PAID: '已支付', VOID: '已作废' };

const paymentOrder = ref<TenantPaymentOrder | null>(null);
const payVisible = ref(false);
const payLoading = ref(false);

async function createPayLink(row: TenantBill) {
  payLoading.value = true;
  const res = await createTenantPaymentOrder(row.id);
  payLoading.value = false;
  if (res.error || !res.data) return;
  paymentOrder.value = res.data;
  payVisible.value = true;
}

const dunning = ref<DunningMessage[]>([]);
const dunningLoading = ref(false);
const dunningTotal = ref(0);
const dunningQuery = reactive({ current: 1, size: 5 });

const dunningStatusLabels: Record<string, string> = { PENDING: '待发送', SENT: '已发送', DEAD: '已终止' };
const dunningStatusTypes: Record<string, 'warning' | 'success' | 'error'> = {
  PENDING: 'warning',
  SENT: 'success',
  DEAD: 'error'
};
const deliveryLabels: Record<string, string> = { PENDING: '待回执', DELIVERED: '已送达', FAILED: '失败' };

const dunningColumns: DataTableColumns<DunningMessage> = [
  {
    title: '渠道',
    key: 'channel',
    width: 80,
    render: row => (row.channel === 'EMAIL' ? '邮件' : '短信')
  },
  { title: '接收人', key: 'recipient', width: 190, ellipsis: { tooltip: true } },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: dunningStatusTypes[row.status] || 'default' },
        { default: () => dunningStatusLabels[row.status] || row.status }
      )
  },
  {
    title: '投递',
    key: 'deliveryStatus',
    width: 90,
    render: row => deliveryLabels[row.deliveryStatus] || row.deliveryStatus || '-'
  },
  { title: '尝试', key: 'attempts', width: 60, align: 'center' },
  {
    title: '最近错误',
    key: 'lastError',
    minWidth: 160,
    ellipsis: { tooltip: true },
    render: row => row.lastError || '-'
  },
  { title: '发送时间', key: 'sentAt', width: 150, render: row => time(row.sentAt) },
  {
    title: '操作',
    key: 'actions',
    width: 80,
    render: row =>
      row.status === 'SENT'
        ? '-'
        : h(NButton, { size: 'small', onClick: () => retryDunningMessage(row) }, { default: () => '重试' })
  }
];

async function loadDunning() {
  if (!billTenant.value) {
    return;
  }
  dunningLoading.value = true;
  const res = await fetchTenantDunning(billTenant.value.id, {
    current: dunningQuery.current,
    size: dunningQuery.size
  });
  dunningLoading.value = false;
  if (!res.error && res.data) {
    dunning.value = res.data.records;
    dunningTotal.value = res.data.total;
  }
}

async function retryDunningMessage(row: DunningMessage) {
  const res = await retryTenantDunning(row.id);
  if (!res.error) {
    message.success('已重新入队，稍后自动发送');
    await loadDunning();
  }
}
const billStatusTypes: Record<string, 'warning' | 'success' | 'default' | 'error'> = {
  UNPAID: 'warning',
  PAID: 'success',
  VOID: 'default'
};

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

async function copyText(value: string) {
  try {
    await navigator.clipboard.writeText(value);
    message.success('已复制');
  } catch {
    message.error('复制失败，请手动复制');
  }
}

const billColumns: DataTableColumns<TenantBill> = [
  { title: '账单号', key: 'billNo', width: 160 },
  { title: '套餐', key: 'plan', width: 100 },
  { title: '用户数', key: 'seats', width: 80, align: 'center' },
  {
    title: '账期',
    key: 'period',
    width: 200,
    render: row => `${row.periodStart} ~ ${row.periodEnd}`
  },
  { title: '金额', key: 'amount', width: 110, align: 'right', render: row => money(row.amount) },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row => {
      const overdue = row.status === 'UNPAID' && row.overdue;
      return h(
        NTag,
        { size: 'small', type: overdue ? 'error' : billStatusTypes[row.status] || 'default' },
        { default: () => (overdue ? '已逾期' : billStatusLabels[row.status] || row.status) }
      );
    }
  },
  { title: '支付时间', key: 'paidAt', width: 160, render: row => time(row.paidAt) },
  {
    title: '操作',
    key: 'actions',
    width: 150,
    render: row =>
      row.status === 'UNPAID'
        ? h(
            NSpace,
            { size: 4 },
            {
              default: () => [
                h(NButton, { size: 'small', onClick: () => createPayLink(row) }, { default: () => '支付链接' }),
                h(
                  NPopconfirm,
                  { onPositiveClick: () => payBill(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'primary', ghost: true, disabled: !has('system:tenant:update') },
                        { default: () => '收款' }
                      ),
                    default: () => '确认收款？租户到期日将顺延至账期结束。'
                  }
                ),
                h(
                  NPopconfirm,
                  { onPositiveClick: () => voidBill(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'error', ghost: true, disabled: !has('system:tenant:delete') },
                        { default: () => '作废' }
                      ),
                    default: () => '确认作废该账单？'
                  }
                )
              ]
            }
          )
        : '-'
  }
];

async function loadBills() {
  if (!billTenant.value) {
    return;
  }
  billsLoading.value = true;
  const res = await fetchTenantBills(billTenant.value.id, {
    current: billQuery.current,
    size: billQuery.size
  });
  billsLoading.value = false;
  if (!res.error && res.data) {
    bills.value = res.data.records;
    billTotal.value = res.data.total;
  }
}

async function openBills(row: TenantView) {
  billTenant.value = row;
  billVisible.value = true;
  billQuery.current = 1;
  const start = dayjs().add(1, 'month').startOf('month');
  billForm.range = [start.valueOf(), start.endOf('month').valueOf()];
  billForm.plan = row.plan || 'STANDARD';
  billForm.seats = row.maxUsers || 50;
  billForm.remark = '';
  dunningQuery.current = 1;
  if (!plans.value.length) {
    const res = await fetchTenantPlans();
    if (!res.error && res.data) {
      plans.value = res.data;
    }
  }
  await Promise.all([loadBills(), loadDunning()]);
}

async function generateBill() {
  if (!billTenant.value || !billForm.range) {
    message.warning('请选择账期');
    return;
  }
  billSaving.value = true;
  const res = await createTenantBill(billTenant.value.id, {
    periodStart: dayjs(billForm.range[0]).format('YYYY-MM-DD'),
    periodEnd: dayjs(billForm.range[1]).format('YYYY-MM-DD'),
    plan: billForm.plan,
    seats: Number(billForm.seats || 0),
    remark: billForm.remark || null
  });
  billSaving.value = false;
  if (res.error) {
    return;
  }
  message.success('账单已生成');
  await loadBills();
  await loadDunning();
  await load();
}

async function payBill(row: TenantBill) {
  const res = await payTenantBill(row.id);
  if (!res.error) {
    message.success('已收款，租户到期日已顺延');
    await loadBills();
    await load();
  }
}

async function voidBill(row: TenantBill) {
  const res = await voidTenantBill(row.id);
  if (!res.error) {
    message.success('账单已作废');
    await loadBills();
  }
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NAlert type="info" :bordered="false" class="mb-16px">
        新建租户会自动初始化菜单、角色、部门、岗位、编号规则、字典、会计科目与管理员账号。
        登录时选择/填写租户编码，默认租户为
        <code>default</code>
        。
      </NAlert>

      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-260px"
          placeholder="租户编码 / 名称"
          clearable
          @keyup.enter="search"
        />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton :loading="syncing" @click="syncAll">同步全部租户</NButton>
        <NPopconfirm @positive-click="syncAllFull">
          <template #trigger>
            <NButton :loading="syncing" type="warning" ghost>全量同步</NButton>
          </template>
          全量同步会覆盖所有租户的平台菜单并停用平台已删除菜单，确认继续？
        </NPopconfirm>
        <NButton type="primary" @click="openCreate">新增租户</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1520"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑租户' : '新增租户'" style="width: 600px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="租户编码" required>
          <NInput v-model:value="form.code" :disabled="editing" placeholder="小写字母/数字/下划线" />
        </NFormItem>
        <NFormItem label="租户名称" required><NInput v-model:value="form.name" /></NFormItem>
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="套餐">
              <NSelect
                v-model:value="form.plan"
                :options="[
                  { label: '基础版', value: 'BASIC' },
                  { label: '标准版', value: 'STANDARD' },
                  { label: '专业版', value: 'PRO' }
                ]"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="用户上限">
              <NInputNumber v-model:value="form.maxUsers" class="w-full" :min="1" :precision="0" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="Logo 地址"><NInput v-model:value="form.logoUrl" /></NFormItem>
        <NFormItem label="主题色">
          <NColorPicker v-model:value="form.themeColor" :show-alpha="false" :modes="['hex']" />
          <span class="ml-8px text-12px text-#999">租户登录后覆盖主色</span>
        </NFormItem>
        <NFormItem label="独立域名"><NInput v-model:value="form.domain" placeholder="erp.example.com" /></NFormItem>
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="账单邮箱">
              <NInput v-model:value="form.billingEmail" placeholder="finance@example.com" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="账单手机">
              <NInput v-model:value="form.billingPhone" placeholder="13xxxxxxxxx" />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="自动续费">
          <NSwitch
            :value="form.autoRenew"
            @update:value="
              value => {
                form.autoRenew = value;
                if (!value) form.autoCharge = false;
              }
            "
          />
          <span class="ml-8px text-12px text-#999">到期前 14 天自动生成下一期账单</span>
        </NFormItem>
        <NFormItem label="自动扣款">
          <NSwitch v-model:value="form.autoCharge" :disabled="!form.autoRenew" />
          <span class="ml-8px text-12px text-#999">需渠道侧已签约，由定时任务自动扣款</span>
        </NFormItem>
        <NFormItem label="支付客户号">
          <NInput
            v-model:value="form.paymentCustomerId"
            :disabled="!form.autoCharge"
            placeholder="支付渠道侧的客户 / 签约标识"
          />
        </NFormItem>
        <NFormItem label="强制两步验证">
          <NSwitch v-model:value="form.requireMfa" />
          <span class="ml-8px text-12px text-#999">未绑定 2FA 的用户只能访问个人中心</span>
        </NFormItem>
        <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
        <NFormItem label="到期日">
          <NDatePicker v-model:value="form.expireAt" type="date" class="w-full" clearable />
        </NFormItem>
        <template v-if="!editing">
          <NFormItem label="管理员账号"><NInput v-model:value="form.adminUsername" /></NFormItem>
          <NFormItem label="管理员密码"><NInput v-model:value="form.adminPassword" type="password" /></NFormItem>
        </template>
        <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">{{ editing ? '保存' : '创建租户' }}</NButton>
        </div>
      </template>
    </NModal>

    <NModal
      v-model:show="billVisible"
      preset="card"
      :title="`租户账单 - ${billTenant?.name || ''}`"
      style="width: 900px"
    >
      <div class="mb-12px text-13px text-#666">
        当前套餐：{{ billTenant?.plan || '-' }}，用户上限：{{ billTenant?.maxUsers ?? '-' }}，到期日：{{
          billTenant?.expireAt || '长期'
        }}，自动续费：{{ billTenant?.autoRenew ? '是' : '否' }}，自动扣款：{{
          billTenant?.autoCharge ? '是' : '否'
        }}。收款后到期日自动顺延至账期结束。
      </div>

      <NDataTable
        :columns="billColumns"
        :data="bills"
        :loading="billsLoading"
        :row-key="row => row.id"
        :pagination="false"
        size="small"
      />

      <div class="mt-12px flex justify-end">
        <NPagination
          :page="billQuery.current"
          :page-size="billQuery.size"
          :item-count="billTotal"
          @update:page="
            billQuery.current = $event;
            loadBills();
          "
        />
      </div>

      <NCollapse class="mt-8px">
        <NCollapseItem :title="`催缴记录（${dunningTotal}）`" name="dunning">
          <NDataTable
            :columns="dunningColumns"
            :data="dunning"
            :loading="dunningLoading"
            :row-key="row => row.id"
            :pagination="false"
            size="small"
          />
          <div class="mt-12px flex justify-end">
            <NPagination
              :page="dunningQuery.current"
              :page-size="dunningQuery.size"
              :item-count="dunningTotal"
              @update:page="
                dunningQuery.current = $event;
                loadDunning();
              "
            />
          </div>
          <p class="mt-8px text-12px text-#999">
            催缴消息先写入发件箱，由定时任务投递并指数退避重试；短信送达回执通过签名回调更新。
          </p>
        </NCollapseItem>
      </NCollapse>

      <NDivider />

      <h4 class="mb-12px mt-0 text-15px">生成账单</h4>
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="账期" required>
              <NDatePicker v-model:value="billForm.range" type="daterange" class="w-full" clearable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="套餐">
              <NSelect v-model:value="billForm.plan" :options="planOptions" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="用户数">
              <NInputNumber v-model:value="billForm.seats" class="w-full" :min="1" :precision="0" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="备注">
              <NInput v-model:value="billForm.remark" placeholder="续费/新购" />
            </NFormItem>
          </NGi>
        </NGrid>
      </NForm>
      <div class="flex justify-end">
        <NButton type="primary" :loading="billSaving" @click="generateBill">生成账单</NButton>
      </div>
    </NModal>

    <NModal
      v-model:show="companyModal"
      preset="card"
      :title="`公司管理 - ${companyTenant?.name || ''}`"
      class="w-620px max-w-94vw"
    >
      <div class="mb-12px flex items-center justify-between">
        <span class="text-13px text-#888">客户内部的多个公司，用于区分客户、合同、报价和采购订单。</span>
        <NButton size="small" type="primary" @click="resetCompanyForm">新增公司</NButton>
      </div>
      <NSpin :show="companyLoading">
        <div v-if="!companyRows.length" class="py-20px text-center text-13px text-#999">暂无公司</div>
        <div
          v-for="item in companyRows"
          :key="item.id"
          class="mb-8px flex items-center gap-12px border-b border-#f0f0f0 pb-8px"
        >
          <div class="flex-1">
            <span class="font-500">{{ item.name }}</span>
            <span class="ml-8px text-12px text-#888">{{ item.code }}</span>
            <NTag v-if="item.isDefault" class="ml-8px" size="small" type="success">默认</NTag>
            <NTag v-if="item.status !== 1" class="ml-8px" size="small">停用</NTag>
          </div>
          <NButton text type="primary" size="small" @click="editCompany(item)">编辑</NButton>
          <NPopconfirm v-if="!item.isDefault" @positive-click="removeCompany(item)">
            <template #trigger>
              <NButton text type="error" size="small">删除</NButton>
            </template>
            确认删除该公司？
          </NPopconfirm>
        </div>
      </NSpin>

      <NDivider />
      <NForm label-placement="left" label-width="80">
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="公司编码" required>
              <NInput v-model:value="companyForm.code" placeholder="小写字母/数字" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="公司名称" required>
              <NInput v-model:value="companyForm.name" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="排序">
              <NInputNumber v-model:value="companyForm.sort" :min="0" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态">
              <NSelect
                v-model:value="companyForm.status"
                :options="[
                  { label: '正常', value: 1 },
                  { label: '停用', value: 0 }
                ]"
              />
            </NFormItem>
          </NGi>
        </NGrid>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="companyModal = false">关闭</NButton>
          <NButton type="primary" :loading="companySaving" @click="saveCompany">
            {{ companyForm.id ? '保存公司' : '新增公司' }}
          </NButton>
        </div>
      </template>
    </NModal>

    <NModal
      v-model:show="resetModal"
      preset="card"
      :title="`重置租户管理员密码 - ${resetTarget?.name || ''}`"
      class="w-460px max-w-92vw"
    >
      <NForm label-placement="left" label-width="80">
        <NFormItem label="新密码" required>
          <NInput
            v-model:value="resetPassword"
            type="password"
            show-password-on="click"
            placeholder="至少 8 位"
            @keyup.enter="submitResetPassword"
          />
        </NFormItem>
      </NForm>
      <p class="m-0 text-12px text-#999">只重置该租户的超级管理员账号，不影响平台管理员。</p>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="resetModal = false">取消</NButton>
          <NButton type="primary" :loading="resetting" @click="submitResetPassword">确认重置</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="payVisible" preset="card" title="在线支付" class="w-520px max-w-92vw">
      <NDescriptions v-if="paymentOrder" :column="1" label-placement="left" bordered>
        <NDescriptionsItem label="订单号">{{ paymentOrder.orderNo }}</NDescriptionsItem>
        <NDescriptionsItem label="渠道">{{ paymentOrder.channel }}</NDescriptionsItem>
        <NDescriptionsItem label="金额">{{ money(paymentOrder.amount) }}</NDescriptionsItem>
        <NDescriptionsItem label="状态">{{ paymentOrder.status }}</NDescriptionsItem>
        <NDescriptionsItem label="支付地址">
          <a :href="paymentOrder.payUrl" target="_blank" rel="noopener noreferrer" class="break-all text-primary">
            {{ paymentOrder.payUrl }}
          </a>
        </NDescriptionsItem>
      </NDescriptions>
      <p class="mt-12px text-12px text-#999">
        支付渠道未配置时可设置 PAYMENT_CHANNEL=mock/generic；真实支付宝/微信需按厂商协议接入。
      </p>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton v-if="paymentOrder" @click="copyText(paymentOrder.payUrl)">复制链接</NButton>
          <NButton type="primary" @click="payVisible = false">关闭</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
