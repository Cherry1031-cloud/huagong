<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import {
  createExpense,
  deleteExpense,
  fetchExpense,
  fetchExpensePage,
  withdrawExpense,
  payExpense,
  submitExpense,
  updateExpense
} from '@/service/api';
import type { ExpenseItemView, ExpensePayload, ExpenseView } from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';

defineOptions({
  name: 'FinanceExpense'
});

const message = useMessage();
const { has } = usePermission();

const statusLabels: Record<string, string> = {
  DRAFT: '草稿',
  SUBMITTED: '审批中',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  PAID: '已付款'
};

const statusTypes: Record<string, 'default' | 'warning' | 'success' | 'error' | 'info'> = {
  DRAFT: 'default',
  SUBMITTED: 'warning',
  APPROVED: 'success',
  REJECTED: 'error',
  PAID: 'info'
};

const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));
const categoryLabels: Record<string, string> = {
  TRAVEL: '差旅费',
  MEAL: '餐饮费',
  TRANSPORT: '交通费',
  OFFICE: '办公费',
  ENTERTAIN: '招待费',
  OTHER: '其他'
};
const categoryOptions: SelectOption[] = Object.entries(categoryLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<ExpenseView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<ExpenseView> = [
  { title: '报销单号', key: 'code', width: 150 },
  { title: '报销事由', key: 'title', minWidth: 200 },
  { title: '申请人', key: 'applicantName', width: 110, render: row => row.applicantName || '-' },
  { title: '工号', key: 'employeeNo', width: 100, render: row => row.employeeNo || '-' },
  { title: '费用日期', key: 'expenseDate', width: 120, render: row => row.expenseDate || '-' },
  { title: '报销金额', key: 'totalAmount', width: 120, render: row => money(row.totalAmount) },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: statusTypes[row.status] || 'default' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '收款人', key: 'payee', width: 110, render: row => row.payee || '-' },
  { title: '创建时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 280,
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
              row.status === 'DRAFT' || row.status === 'REJECTED'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'primary',
                      ghost: true,
                      onClick: () => openEdit(row),
                      disabled: !has('fin:expense:update')
                    },
                    { default: () => '编辑' }
                  )
                : null,
              row.status === 'DRAFT' || row.status === 'REJECTED'
                ? h(
                    NButton,
                    {
                      size: 'small',
                      type: 'success',
                      ghost: true,
                      onClick: () => runSubmit(row),
                      disabled: !has('fin:expense:submit')
                    },
                    { default: () => '提交' }
                  )
                : null,
                            row.status === 'SUBMITTED'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runWithdraw(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'warning', ghost: true, disabled: !has('fin:expense:submit') },
                          { default: () => '撤回' }
                        ),
                      default: () => '撤回后单据退回草稿，确认撤回？'
                    }
                  )
                : null,
row.status === 'APPROVED'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runPay(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'warning', ghost: true, disabled: !has('fin:expense:pay') },
                          { default: () => '付款' }
                        ),
                      default: () => '确认已完成付款？'
                    }
                  )
                : null,
              row.status === 'DRAFT'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => remove(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'error', ghost: true, disabled: !has('fin:expense:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该报销单？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

const detailItemColumns: DataTableColumns<ExpenseItemView> = [
  { title: '费用日期', key: 'expenseDate', width: 120, render: row => row.expenseDate || '-' },
  {
    title: '费用类别',
    key: 'category',
    width: 120,
    render: row => categoryLabels[row.category || ''] || row.category || '-'
  },
  { title: '金额', key: 'amount', width: 120, render: row => money(row.amount) },
  { title: '备注', key: 'remark', minWidth: 180, render: row => row.remark || '-' }
];

interface ItemForm {
  expenseDate: number | null;
  category: string;
  amount: number | null;
  remark: string;
}

interface ExpenseForm {
  id: string;
  companyId: string | null;
  title: string;
  expenseDate: number | null;
  payee: string;
  remark: string;
  items: ItemForm[];
}

function emptyItem(): ItemForm {
  return { expenseDate: Date.now(), category: 'TRAVEL', amount: null, remark: '' };
}

function emptyForm(): ExpenseForm {
  return {
    id: '',
    companyId: null,
    title: '',
    expenseDate: Date.now(),
    payee: '',
    remark: '',
    items: [emptyItem()]
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<ExpenseForm>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

const previewAmount = computed(() => form.items.reduce((sum, item) => sum + Number(item.amount || 0), 0));

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<ExpenseView | null>(null);

async function load() {
  loading.value = true;
  const params: {
    current: number;
    size: number;
    keyword?: string;
    status?: string;
    employeeId?: string;
    deptId?: string;
  } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  if (query.employeeId) params.employeeId = query.employeeId;
  if (query.deptId) params.deptId = query.deptId;
  const { data, error } = await fetchExpensePage(params);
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

function addItem() {
  form.items.push(emptyItem());
}

function removeItem(index: number) {
  form.items.splice(index, 1);
}

function openCreate() {
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  editing.value = false;
  showModal.value = true;
}

async function openEdit(row: ExpenseView) {
  const { data, error } = await fetchExpense(row.id);
  if (error || !data) return;
  Object.assign(form, {
    id: data.id,
    title: data.title,
    expenseDate: data.expenseDate ? dayjs(data.expenseDate).valueOf() : null,
    payee: data.payee || '',
    remark: data.remark || '',
    items: data.items.map(item => ({
      expenseDate: item.expenseDate ? dayjs(item.expenseDate).valueOf() : null,
      category: item.category || 'OTHER',
      amount: item.amount,
      remark: item.remark || ''
    }))
  });
  if (!form.items.length) form.items.push(emptyItem());
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.title) {
    message.error('请填写报销事由');
    return;
  }
  const items = form.items.filter(item => Number(item.amount) > 0);
  if (!items.length) {
    message.error('请至少填写一条有效费用明细');
    return;
  }
  const payload: ExpensePayload = {
    companyId: form.companyId,
    title: form.title,
    expenseDate: form.expenseDate ? dayjs(form.expenseDate).format('YYYY-MM-DD') : null,
    payee: form.payee || null,
    remark: form.remark || null,
    items: items.map(item => ({
      expenseDate: item.expenseDate ? dayjs(item.expenseDate).format('YYYY-MM-DD') : null,
      category: item.category || null,
      amount: Number(item.amount),
      remark: item.remark || null
    }))
  };
  saving.value = true;
  const res = editing.value ? await updateExpense(form.id, payload) : await createExpense(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function runWithdraw(row: ExpenseView) {
  const res = await withdrawExpense(row.id);
  if (res.error) return;
  message.success('已撤回到草稿');
  await load();
}

async function runSubmit(row: ExpenseView) {
  const res = await submitExpense(row.id);
  if (res.error) return;
  message.success('报销单已提交');
  await load();
}

async function runPay(row: ExpenseView) {
  const res = await payExpense(row.id);
  if (res.error) return;
  message.success('已登记付款');
  await load();
}

async function remove(row: ExpenseView) {
  const res = await deleteExpense(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: ExpenseView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchExpense(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
}

onMounted(() => {
  load();
  loadCompanies();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-240px"
          placeholder="报销单号 / 事由"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
        <NButton type="primary" @click="search">查询</NButton>
        <NButton @click="resetQuery">重置</NButton>
        <div class="flex-1"></div>
        <NButton v-if="has('fin:expense:create')" type="primary" @click="openCreate">新增报销</NButton>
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑报销单' : '新增报销单'" style="width: 900px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="16">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="报销事由" required>
              <NInput v-model:value="form.title" placeholder="如：11 月客户拜访差旅" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="费用日期">
              <NDatePicker v-model:value="form.expenseDate" type="date" class="w-full" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="收款人"><NInput v-model:value="form.payee" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="备注"><NInput v-model:value="form.remark" /></NFormItem>
          </NGi>
        </NGrid>

        <div class="mb-10px flex items-center justify-between">
          <span class="text-15px font-500">费用明细</span>
          <NButton size="small" type="primary" ghost @click="addItem">添加明细</NButton>
        </div>
        <div v-for="(item, index) in form.items" :key="index" class="mb-8px flex items-center gap-8px">
          <NDatePicker v-model:value="item.expenseDate" type="date" class="w-150px flex-none" />
          <NSelect v-model:value="item.category" class="w-130px flex-none" :options="categoryOptions" />
          <NInputNumber
            v-model:value="item.amount"
            class="w-140px flex-none"
            :min="0"
            :precision="2"
            placeholder="金额"
          />
          <NInput v-model:value="item.remark" class="flex-1" placeholder="明细说明" />
          <NButton text type="error" :disabled="form.items.length === 1" @click="removeItem(index)">删除</NButton>
        </div>
        <div class="mt-12px flex justify-end text-14px">合计：{{ money(previewAmount) }}</div>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="700">
      <NDrawerContent :title="detail?.code || '报销单详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="报销事由" :span="2">{{ detail.title }}</NDescriptionsItem>
              <NDescriptionsItem label="申请人">{{ detail.applicantName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="费用日期">{{ detail.expenseDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="报销金额">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="收款人">{{ detail.payee || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="提交时间">{{ time(detail.submittedAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="审批通过">{{ time(detail.approvedAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="付款时间">{{ time(detail.paidAt) }}</NDescriptionsItem>
              <NDescriptionsItem label="备注" :span="2">{{ detail.remark || '-' }}</NDescriptionsItem>
            </NDescriptions>
            <div class="mb-12px mt-20px text-16px font-500">费用明细</div>
            <NDataTable
              :columns="detailItemColumns"
              :data="detail.items"
              :row-key="row => row.id"
              :pagination="false"
            />
          </template>
        </NSpin>
        <div v-if="detail" class="mt-20px">
          <AttachmentPanel biz-type="EXPENSE" :biz-id="detail.id" />
        </div>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
