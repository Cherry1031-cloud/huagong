<script setup lang="ts">
import { computed, h, onMounted, reactive, ref } from 'vue';
import {
  NButton,
  NDescriptions,
  NDescriptionsItem,
  NModal,
  NPopconfirm,
  NSpace,
  NSpin,
  NTag,
  useMessage
} from 'naive-ui';
import type { DataTableColumns, SelectOption, TreeSelectOption } from 'naive-ui';
import {
  createEmployee,
  createEmployeeChange,
  createEmployeeContract,
  deleteEmployee,
  fetchDeptTree,
  fetchEmployeeChanges,
  fetchEmployeeContracts,
  fetchEmployeeOverview,
  fetchEmployeePage,
  fetchMyCompanies,
  fetchPosts,
  fetchUserPage,
  onboardEmployee,
  regularizeEmployee,
  updateEmployee
} from '@/service/api';
import type {
  Company,
  DeptNode,
  Employee,
  EmployeeChange,
  EmployeeContract,
  EmployeeOverview,
  EmployeePayload,
  Post,
  UserView
} from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import AttachmentPanel from '@/components/custom/attachment-panel.vue';

defineOptions({ name: 'PerformanceEmployee' });

const message = useMessage();
const { has } = usePermission();
const loading = ref(false);
const rows = ref<Employee[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10, keyword: '', status: null as string | null });

const companies = ref<Company[]>([]);
const depts = ref<DeptNode[]>([]);
const posts = ref<Post[]>([]);
const users = ref<UserView[]>([]);

const statusOptions: SelectOption[] = [
  { label: '在职', value: 'ACTIVE' },
  { label: '试用', value: 'PROBATION' },
  { label: '离职', value: 'RESIGNED' }
];
const genderOptions: SelectOption[] = [
  { label: '男', value: 'M' },
  { label: '女', value: 'F' }
];
const companyOptions = ref<SelectOption[]>([]);
const deptOptions = ref<TreeSelectOption[]>([]);
const postOptions = ref<SelectOption[]>([]);
const userOptions = computed<SelectOption[]>(() =>
  users.value
    .filter(item => item.status === 1 && (!item.employeeId || item.employeeId === form.id))
    .map(item => ({
      label: `${item.realName || item.username}（${item.username}）`,
      value: item.id
    }))
);

function toDeptOptions(nodes: DeptNode[]): TreeSelectOption[] {
  return nodes.map(node => ({
    label: node.name,
    key: node.id,
    children: node.children?.length ? toDeptOptions(node.children) : undefined
  }));
}
function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function statusText(status: string) {
  return status === 'ACTIVE' ? '在职' : status === 'PROBATION' ? '试用' : status === 'RESIGNED' ? '离职' : status;
}

const columns: DataTableColumns<Employee> = [
  { title: '员工编号', key: 'employeeNo', width: 120 },
  { title: '姓名', key: 'name', width: 100 },
  { title: '登录账号', key: 'userName', width: 120, render: row => row.userName || '未关联' },
  { title: '公司', key: 'companyName', width: 120, render: row => row.companyName || '-' },
  { title: '部门', key: 'deptName', width: 110, render: row => row.deptName || '-' },
  { title: '岗位', key: 'postName', width: 100, render: row => row.postName || '-' },
  { title: '手机', key: 'phone', width: 120, render: row => row.phone || '-' },
  { title: '入职日期', key: 'hireDate', width: 110, render: row => row.hireDate || '-' },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'RESIGNED' ? 'default' : 'success' },
        { default: () => statusText(row.status) }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 380,
    fixed: 'right',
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
                disabled: !has('hr:employee:update')
              },
              { default: () => '编辑' }
            ),
            h(NButton, { size: 'small', onClick: () => openOverview(row) }, { default: () => '业务概览' }),
            h(NButton, { size: 'small', onClick: () => openContracts(row) }, { default: () => '劳动合同' }),
            h(NButton, { size: 'small', onClick: () => openChanges(row) }, { default: () => '调岗/离职' }),
            row.status === 'PROBATION'
              ? h(
                  NButton,
                  { size: 'small', type: 'success', ghost: true, onClick: () => regularize(row) },
                  { default: () => '转正' }
                )
              : null,
            row.status !== 'RESIGNED'
              ? h(
                  NButton,
                  { size: 'small', type: 'info', ghost: true, onClick: () => onboard(row) },
                  { default: () => '重新入职' }
                )
              : null,
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('hr:employee:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该员工档案？'
              }
            )
          ]
        }
      )
  }
];

interface EmployeeForm {
  id: string;
  employeeNo: string;
  name: string;
  gender: string | null;
  phone: string;
  email: string;
  idCard: string;
  companyId: string | null;
  deptId: string | null;
  postId: string | null;
  userId: string | null;
  hireDate: string | null;
  status: string;
  address: string;
  emergencyContact: string;
  emergencyPhone: string;
  remark: string;
}
function emptyForm(): EmployeeForm {
  return {
    id: '',
    employeeNo: '',
    name: '',
    gender: null,
    phone: '',
    email: '',
    idCard: '',
    companyId: null,
    deptId: null,
    postId: null,
    userId: null,
    hireDate: null,
    status: 'ACTIVE',
    address: '',
    emergencyContact: '',
    emergencyPhone: '',
    remark: ''
  };
}
const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<EmployeeForm>(emptyForm());
const overviewVisible = ref(false);
const overviewLoading = ref(false);
const overview = ref<EmployeeOverview | null>(null);
const overviewName = ref('');

async function openOverview(row: Employee) {
  overviewName.value = row.name;
  overview.value = null;
  overviewVisible.value = true;
  overviewLoading.value = true;
  const { data, error } = await fetchEmployeeOverview(row.id);
  overviewLoading.value = false;
  if (!error && data) overview.value = data;
}

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  const { data, error } = await fetchEmployeePage(params);
  loading.value = false;
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
}

function openCreate() {
  Object.assign(form, emptyForm());
  if (!form.companyId && companies.value.length === 1) form.companyId = companies.value[0].id;
  editing.value = false;
  showModal.value = true;
}
function openEdit(row: Employee) {
  Object.assign(form, {
    ...row,
    phone: row.phone || '',
    email: row.email || '',
    idCard: row.idCard || '',
    address: row.address || '',
    emergencyContact: row.emergencyContact || '',
    emergencyPhone: row.emergencyPhone || '',
    remark: row.remark || '',
    hireDate: row.hireDate
  });
  editing.value = true;
  showModal.value = true;
}
async function submit() {
  if (!form.employeeNo.trim() || !form.name.trim()) {
    message.error('员工编号和姓名必填');
    return;
  }
  saving.value = true;
  const payload: EmployeePayload = { ...form, id: undefined } as EmployeePayload;
  const res = editing.value ? await updateEmployee(form.id, payload) : await createEmployee(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}
async function onboard(row: Employee) {
  const res = await onboardEmployee(row.id, { hireDate: null, reason: '重新入职' });
  if (res.error) return;
  message.success('已记录入职');
  await load();
}

async function regularize(row: Employee) {
  const res = await regularizeEmployee(row.id, { reason: '试用期转正' });
  if (res.error) return;
  message.success('已转正');
  await load();
}

async function remove(row: Employee) {
  const res = await deleteEmployee(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

const contractModal = ref(false);
const currentEmployee = ref<Employee | null>(null);
const contracts = ref<EmployeeContract[]>([]);
const contractForm = reactive({
  contractNo: '',
  contractType: 'FIXED',
  startDate: null as string | null,
  endDate: null as string | null,
  status: 'ACTIVE',
  remark: ''
});
async function openContracts(row: Employee) {
  currentEmployee.value = row;
  contractModal.value = true;
  const { data } = await fetchEmployeeContracts(row.id);
  contracts.value = data || [];
}
async function saveContract() {
  if (!currentEmployee.value || !contractForm.contractNo.trim()) {
    message.error('请填写合同编号');
    return;
  }
  const res = await createEmployeeContract(currentEmployee.value.id, { ...contractForm });
  if (!res.error) {
    message.success('合同已保存');
    contractForm.contractNo = '';
    await openContracts(currentEmployee.value);
  }
}

const changeModal = ref(false);
const changes = ref<EmployeeChange[]>([]);
const changeForm = reactive({
  changeType: 'TRANSFER',
  effectiveDate: null as string | null,
  toDeptId: null as string | null,
  toPostId: null as string | null,
  reason: ''
});
async function openChanges(row: Employee) {
  currentEmployee.value = row;
  changeModal.value = true;
  const { data } = await fetchEmployeeChanges(row.id);
  changes.value = data || [];
}
async function saveChange() {
  if (!currentEmployee.value) return;
  const res = await createEmployeeChange(currentEmployee.value.id, { ...changeForm });
  if (!res.error) {
    message.success('异动已保存');
    await openChanges(currentEmployee.value);
    await load();
  }
}

onMounted(async () => {
  const [companyRes, deptRes, postRes, userRes] = await Promise.all([
    fetchMyCompanies(),
    fetchDeptTree(),
    fetchPosts(),
    fetchUserPage({ current: 1, size: 200 })
  ]);
  if (!companyRes.error && companyRes.data) {
    companies.value = companyRes.data;
    companyOptions.value = companyRes.data.map(item => ({ label: item.name, value: item.id }));
  }
  if (!deptRes.error && deptRes.data) {
    depts.value = deptRes.data;
    deptOptions.value = toDeptOptions(deptRes.data);
  }
  if (!postRes.error && postRes.data) {
    posts.value = postRes.data;
    postOptions.value = postRes.data.map(item => ({ label: item.name, value: item.id }));
  }
  if (!userRes.error && userRes.data) {
    users.value = userRes.data.records;
  }
  await load();
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NInput
          v-model:value="query.keyword"
          class="w-220px"
          placeholder="姓名 / 工号 / 手机"
          clearable
          @keyup.enter="
            query.current = 1;
            load();
          "
        />
        <NSelect v-model:value="query.status" class="w-120px" :options="statusOptions" placeholder="状态" clearable />
        <NButton
          type="primary"
          @click="
            query.current = 1;
            load();
          "
        >
          查询
        </NButton>
        <div class="flex-1"></div>
        <NButton v-if="has('hr:employee:create')" type="primary" @click="openCreate">新增员工</NButton>
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1410"
      />
      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="total"
          @update:page="
            page => {
              query.current = page;
              load();
            }
          "
        />
      </div>
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑员工' : '新增员工'" style="width: 680px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="员工编号" required><NInput v-model:value="form.employeeNo" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="姓名" required><NInput v-model:value="form.name" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="性别">
              <NSelect v-model:value="form.gender" :options="genderOptions" clearable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="手机"><NInput v-model:value="form.phone" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" clearable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="部门">
              <NTreeSelect v-model:value="form.deptId" :options="deptOptions" clearable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="岗位"><NSelect v-model:value="form.postId" :options="postOptions" clearable /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="登录账号">
              <NSelect
                v-model:value="form.userId"
                :options="userOptions"
                placeholder="选择已创建的系统用户"
                filterable
                clearable
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="入职日期">
              <NDatePicker
                v-model:formatted-value="form.hireDate"
                type="date"
                value-format="yyyy-MM-dd"
                class="w-full"
                clearable
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
            <div v-if="form.id" class="mt-16px">
              <AttachmentPanel biz-type="EMPLOYEE" :biz-id="form.id" />
            </div>
          </NGi>
          <NGi>
            <NFormItem label="邮箱"><NInput v-model:value="form.email" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="身份证"><NInput v-model:value="form.idCard" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="紧急联系人"><NInput v-model:value="form.emergencyContact" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="紧急电话"><NInput v-model:value="form.emergencyPhone" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="地址"><NInput v-model:value="form.address" /></NFormItem>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="overviewVisible" preset="card" :title="`业务概览 - ${overviewName}`" style="width: 760px">
      <NSpin :show="overviewLoading">
        <NDescriptions v-if="overview" :column="2" label-placement="left" bordered>
          <NDescriptionsItem label="员工">{{ overview.employeeName }}（{{ overview.employeeNo }}）</NDescriptionsItem>
          <NDescriptionsItem label="部门">{{ overview.deptName || '-' }}</NDescriptionsItem>
          <NDescriptionsItem label="登录账号">{{ overview.username || '未关联' }}</NDescriptionsItem>
          <NDescriptionsItem label="客户数">{{ overview.customerCount }}</NDescriptionsItem>
          <NDescriptionsItem label="线索数">{{ overview.leadCount }}</NDescriptionsItem>
          <NDescriptionsItem label="合同数">{{ overview.contractCount }}</NDescriptionsItem>
          <NDescriptionsItem label="合同金额">{{ money(overview.contractAmount) }}</NDescriptionsItem>
          <NDescriptionsItem label="报价数">{{ overview.quotationCount }}</NDescriptionsItem>
          <NDescriptionsItem label="出库单">{{ overview.deliveryCount }}</NDescriptionsItem>
          <NDescriptionsItem label="销售退货">{{ overview.salesReturnCount }}</NDescriptionsItem>
          <NDescriptionsItem label="售后单">{{ overview.afterSaleCount }}</NDescriptionsItem>
          <NDescriptionsItem label="回款金额">{{ money(overview.receiptAmount) }}</NDescriptionsItem>
          <NDescriptionsItem label="提成金额">{{ money(overview.commissionAmount) }}</NDescriptionsItem>
          <NDescriptionsItem label="采购订单">{{ overview.purchaseOrderCount }}</NDescriptionsItem>
          <NDescriptionsItem label="采购退货">{{ overview.purchaseReturnCount }}</NDescriptionsItem>
          <NDescriptionsItem label="费用金额">{{ money(overview.expenseAmount) }}</NDescriptionsItem>
          <NDescriptionsItem label="审批发起">{{ overview.approvalCount }}</NDescriptionsItem>
          <NDescriptionsItem label="工资单">{{ overview.payrollCount }}</NDescriptionsItem>
        </NDescriptions>
        <div v-else-if="!overviewLoading" class="py-16px text-center text-13px text-#999">暂无数据</div>
      </NSpin>
    </NModal>

    <NModal
      v-model:show="contractModal"
      preset="card"
      :title="`劳动合同 - ${currentEmployee?.name || ''}`"
      style="width: 680px"
    >
      <NDataTable
        :columns="[
          { title: '合同编号', key: 'contractNo' },
          { title: '类型', key: 'contractType' },
          { title: '开始', key: 'startDate' },
          { title: '结束', key: 'endDate' },
          { title: '状态', key: 'status' }
        ]"
        :data="contracts"
        :row-key="row => row.id"
        :pagination="false"
        size="small"
      />
      <NDivider />
      <NForm label-placement="left" label-width="80">
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="合同编号"><NInput v-model:value="contractForm.contractNo" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="类型">
              <NSelect
                v-model:value="contractForm.contractType"
                :options="[
                  { label: '固定期限', value: 'FIXED' },
                  { label: '无固定期限', value: 'OPEN' },
                  { label: '实习', value: 'INTERN' }
                ]"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="开始日期">
              <NDatePicker
                v-model:formatted-value="contractForm.startDate"
                type="date"
                value-format="yyyy-MM-dd"
                class="w-full"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="结束日期">
              <NDatePicker
                v-model:formatted-value="contractForm.endDate"
                type="date"
                value-format="yyyy-MM-dd"
                class="w-full"
              />
            </NFormItem>
          </NGi>
        </NGrid>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="contractModal = false">关闭</NButton>
          <NButton type="primary" @click="saveContract">新增合同</NButton>
        </div>
      </template>
    </NModal>

    <NModal
      v-model:show="changeModal"
      preset="card"
      :title="`调岗/离职 - ${currentEmployee?.name || ''}`"
      style="width: 680px"
    >
      <NDataTable
        :columns="[
          { title: '类型', key: 'changeType' },
          { title: '生效日期', key: 'effectiveDate' },
          { title: '原因', key: 'reason' }
        ]"
        :data="changes"
        :row-key="row => row.id"
        :pagination="false"
        size="small"
      />
      <NDivider />
      <NForm label-placement="left" label-width="80">
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="类型">
              <NSelect
                v-model:value="changeForm.changeType"
                :options="[
                  { label: '调岗', value: 'TRANSFER' },
                  { label: '晋升', value: 'PROMOTION' },
                  { label: '离职', value: 'RESIGN' }
                ]"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="生效日期">
              <NDatePicker
                v-model:formatted-value="changeForm.effectiveDate"
                type="date"
                value-format="yyyy-MM-dd"
                class="w-full"
              />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="目标部门">
              <NTreeSelect v-model:value="changeForm.toDeptId" :options="deptOptions" clearable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="目标岗位">
              <NSelect v-model:value="changeForm.toPostId" :options="postOptions" clearable />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="原因"><NInput v-model:value="changeForm.reason" type="textarea" :rows="2" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="changeModal = false">关闭</NButton>
          <NButton type="primary" @click="saveChange">保存异动</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
