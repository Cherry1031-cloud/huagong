<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  addLeadFollowUp,
  convertLead,
  createLead,
  deleteLead,
  fetchLeadFollowUps,
  fetchLeadPage,
  fetchMyCompanies,
  updateLead
} from '@/service/api';
import type { Company, Lead, LeadFollowView, LeadPayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';
import EmployeeDeptFilter from '@/components/custom/employee-dept-filter.vue';

defineOptions({ name: 'CrmLead' });

const message = useMessage();
const { has } = usePermission();
const loading = ref(false);
const rows = ref<Lead[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as string | null,
  employeeId: null as string | null,
  deptId: null as string | null
});
const companies = ref<Company[]>([]);
const companyOptions = ref<SelectOption[]>([]);

const statusOptions: SelectOption[] = [
  { label: '新线索', value: 'NEW' },
  { label: '跟进中', value: 'FOLLOWING' },
  { label: '已确认', value: 'QUALIFIED' },
  { label: '已转客户', value: 'CONVERTED' },
  { label: '无效', value: 'INVALID' }
];
function statusText(status: string) {
  return statusOptions.find(item => item.value === status)?.label || status;
}

const columns: DataTableColumns<Lead> = [
  { title: '线索名称', key: 'name', minWidth: 160 },
  { title: '联系人', key: 'contact', width: 100, render: row => row.contact || '-' },
  { title: '电话', key: 'phone', width: 120, render: row => row.phone || '-' },
  { title: '公司', key: 'companyName', width: 120, render: row => row.companyName || '-' },
  { title: '来源', key: 'source', width: 100, render: row => row.source || '-' },
  { title: '负责人', key: 'ownerName', width: 100, render: row => row.ownerName || '-' },
  {
    title: '下次跟进',
    key: 'nextFollowTime',
    width: 150,
    render: row => (row.nextFollowTime ? row.nextFollowTime.replace('T', ' ').slice(0, 16) : '-')
  },
  {
    title: '状态',
    key: 'status',
    width: 100,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'CONVERTED' ? 'success' : 'default' },
        { default: () => statusText(row.status) }
      )
  },
  {
    title: '操作',
    key: 'actions',
    width: 240,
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
                type: 'info',
                ghost: true,
                onClick: () => openFollow(row)
              },
              { default: () => '跟进' }
            ),
            h(
              NButton,
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('crm:lead:update')
              },
              { default: () => '编辑' }
            ),
            row.status !== 'CONVERTED'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => convert(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'success', ghost: true, disabled: !has('crm:lead:convert') },
                        { default: () => '转客户' }
                      ),
                    default: () => '确认把该线索转为客户？'
                  }
                )
              : null,
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('crm:lead:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该线索？'
              }
            )
          ]
        }
      )
  }
];

interface LeadForm {
  id: string;
  name: string;
  contact: string;
  phone: string;
  email: string;
  source: string;
  status: string;
  companyId: string | null;
  nextFollowTime: string | null;
  remark: string;
}
function emptyForm(): LeadForm {
  return {
    id: '',
    name: '',
    contact: '',
    phone: '',
    email: '',
    source: '',
    status: 'NEW',
    companyId: null,
    nextFollowTime: null,
    remark: ''
  };
}
const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<LeadForm>(emptyForm());

const followVisible = ref(false);
const followLead = ref<Lead | null>(null);
const followRows = ref<LeadFollowView[]>([]);
const followLoading = ref(false);
const followContent = ref('');
const followNextTime = ref<string | null>(null);
const followSaving = ref(false);

async function openFollow(row: Lead) {
  followLead.value = row;
  followContent.value = '';
  followNextTime.value = row.nextFollowTime || null;
  followRows.value = [];
  followVisible.value = true;
  followLoading.value = true;
  const { data, error } = await fetchLeadFollowUps(row.id);
  followLoading.value = false;
  if (!error && data) followRows.value = data;
}

async function submitFollow() {
  if (!followLead.value) return;
  if (!followContent.value.trim()) {
    message.warning('请填写跟进内容');
    return;
  }
  followSaving.value = true;
  const res = await addLeadFollowUp(followLead.value.id, {
    content: followContent.value.trim(),
    nextFollowTime: followNextTime.value || null
  });
  followSaving.value = false;
  if (res.error) return;
  message.success('跟进已记录');
  followContent.value = '';
  const { data } = await fetchLeadFollowUps(followLead.value.id);
  if (data) followRows.value = data;
  await load();
}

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
  const { data, error } = await fetchLeadPage(params);
  loading.value = false;
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
}
function openCreate() {
  Object.assign(form, emptyForm());
  if (companies.value.length === 1) form.companyId = companies.value[0].id;
  editing.value = false;
  showModal.value = true;
}
function openEdit(row: Lead) {
  Object.assign(form, {
    ...row,
    contact: row.contact || '',
    phone: row.phone || '',
    email: row.email || '',
    source: row.source || '',
    remark: row.remark || '',
    nextFollowTime: row.nextFollowTime
  });
  editing.value = true;
  showModal.value = true;
}
async function submit() {
  if (!form.name.trim()) {
    message.error('线索名称必填');
    return;
  }
  saving.value = true;
  const { id: _id, ...rest } = form;
  const payload: LeadPayload = { ...rest };
  const res = editing.value ? await updateLead(form.id, payload) : await createLead(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}
async function convert(row: Lead) {
  const res = await convertLead(row.id);
  if (!res.error) {
    message.success(`已转为客户，客户ID：${res.data}`);
    await load();
  }
}
async function remove(row: Lead) {
  const res = await deleteLead(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

onMounted(async () => {
  const { data } = await fetchMyCompanies();
  if (data) {
    companies.value = data;
    companyOptions.value = data.map(item => ({ label: item.name, value: item.id }));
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
          placeholder="线索 / 联系人 / 电话"
          clearable
          @keyup.enter="
            query.current = 1;
            load();
          "
        />
        <NSelect v-model:value="query.status" class="w-130px" :options="statusOptions" placeholder="状态" clearable />
        <EmployeeDeptFilter v-model:employee-id="query.employeeId" v-model:dept-id="query.deptId" />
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
        <NButton v-if="has('crm:lead:create')" type="primary" @click="openCreate">新增线索</NButton>
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1230"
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

    <NModal
      v-model:show="followVisible"
      preset="card"
      :title="`跟进线索：${followLead?.name || ''}`"
      style="width: 620px"
    >
      <div class="mb-12px flex flex-wrap gap-8px text-12px text-#666">
        <span>联系人：{{ followLead?.contact || '-' }}</span>
        <span>电话：{{ followLead?.phone || '-' }}</span>
        <span>负责人：{{ followLead?.ownerName || '-' }}</span>
      </div>
      <div class="mb-16px max-h-260px overflow-auto rounded-8px bg-#f7f8fa p-12px">
        <NSpin :show="followLoading">
          <div v-if="!followRows.length" class="py-16px text-center text-13px text-#999">暂无跟进记录</div>
          <div v-for="item in followRows" :key="item.id" class="mb-10px border-l-2 border-#1677ff pl-10px">
            <div class="text-13px">{{ item.content }}</div>
            <div class="mt-2px text-12px text-#999">
              {{ item.ownerName || '-' }} · {{ item.createdAt ? item.createdAt.replace('T', ' ').slice(0, 16) : '-' }}
              <template v-if="item.nextFollowTime"> · 下次跟进 {{ item.nextFollowTime.replace('T', ' ').slice(0, 16) }}</template>
            </div>
          </div>
        </NSpin>
      </div>
      <NForm label-placement="left" label-width="90">
        <NFormItem label="跟进内容" required>
          <NInput
            v-model:value="followContent"
            type="textarea"
            :rows="3"
            maxlength="2000"
            show-count
            placeholder="记录本次沟通情况、客户需求与下一步计划"
          />
        </NFormItem>
        <NFormItem label="下次跟进">
          <NDatePicker
            v-model:formatted-value="followNextTime"
            type="datetime"
            value-format="yyyy-MM-dd HH:mm:ss"
            class="w-full"
            clearable
          />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="followVisible = false">关闭</NButton>
          <NButton type="primary" :loading="followSaving" :disabled="!has('crm:lead:update')" @click="submitFollow">
            记录跟进
          </NButton>
        </div>
      </template>
    </NModal>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑线索' : '新增线索'" style="width: 620px">
      <NForm label-placement="left" label-width="110">
        <NGrid :cols="2" :x-gap="12">
          <NGi>
            <NFormItem label="线索名称" required><NInput v-model:value="form.name" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="联系人"><NInput v-model:value="form.contact" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="电话"><NInput v-model:value="form.phone" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="邮箱"><NInput v-model:value="form.email" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="来源">
              <NInput v-model:value="form.source" placeholder="电话/展会/网络/转介绍" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" clearable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="下次跟进">
              <NDatePicker
                v-model:formatted-value="form.nextFollowTime"
                type="datetime"
                value-format="yyyy-MM-dd HH:mm:ss"
                class="w-full"
                clearable
              />
            </NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="备注"><NInput v-model:value="form.remark" type="textarea" :rows="2" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
