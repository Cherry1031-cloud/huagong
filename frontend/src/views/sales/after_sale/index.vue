<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import {
  confirmAfterSaleExchange,
  createAfterSale,
  deleteAfterSale,
  fetchAfterSalePage,
  fetchContractPage,
  fetchCustomerPage,
  updateAfterSale
} from '@/service/api';
import type { AfterSale, AfterSalePayload, ContractView, CustomerView } from '@/service/api';
import { useCompanyOptions } from '@/composables/use-company-options';

defineOptions({ name: 'SalesAfterSale' });

const message = useMessage();
const loading = ref(false);
const rows = ref<AfterSale[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  status: null as string | null,
  type: null as string | null
});

const customers = ref<CustomerView[]>([]);
const contracts = ref<ContractView[]>([]);
const customerOptions = ref<SelectOption[]>([]);
const contractOptions = ref<SelectOption[]>([]);

const typeOptions: SelectOption[] = [
  { label: '维修', value: 'REPAIR' },
  { label: '换货', value: 'EXCHANGE' },
  { label: '退货', value: 'RETURN' },
  { label: '投诉', value: 'COMPLAINT' }
];
const statusOptions: SelectOption[] = [
  { label: '待处理', value: 'OPEN' },
  { label: '处理中', value: 'PROCESSING' },
  { label: '已解决', value: 'RESOLVED' },
  { label: '已关闭', value: 'CLOSED' }
];
function labelOf(options: SelectOption[], value: string): string {
  const label = options.find(item => item.value === value)?.label;
  return typeof label === 'string' ? label : value;
}

const columns: DataTableColumns<AfterSale> = [
  { title: '售后单号', key: 'ticketNo', width: 140 },
  { title: '客户', key: 'customerName', width: 140, render: row => row.customerName || '-' },
  { title: '合同', key: 'contractCode', width: 140, render: row => row.contractCode || '-' },
  { title: '类型', key: 'type', width: 90, render: row => labelOf(typeOptions, row.type) },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'RESOLVED' || row.status === 'CLOSED' ? 'success' : 'warning' },
        { default: () => labelOf(statusOptions, row.status) }
      )
  },
  {
    title: '换货明细',
    key: 'items',
    width: 100,
    render: row => (row.items?.length ? `${row.items.length} 行` : '-')
  },
  { title: '问题描述', key: 'description', minWidth: 200, render: row => row.description || '-' },
  { title: '处理结果', key: 'resolution', minWidth: 180, render: row => row.resolution || '-' },
  { title: '负责人', key: 'ownerName', width: 100, render: row => row.ownerName || '-' },
  {
    title: '操作',
    key: 'actions',
    width: 160,
    fixed: 'right',
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            row.type === 'EXCHANGE' && row.inventoryStatus !== 'DONE'
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => confirmExchange(row) },
                  {
                    trigger: () =>
                      h(NButton, { size: 'small', type: 'success', ghost: true }, { default: () => '确认换货' }),
                    default: () => '确认生成退回入库和换出出库单？'
                  }
                )
              : null,
            h(
              NButton,
              { size: 'small', type: 'primary', ghost: true, onClick: () => openEdit(row) },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () => h(NButton, { size: 'small', type: 'error', ghost: true }, { default: () => '删除' }),
                default: () => '确认删除该售后单？'
              }
            )
          ]
        }
      )
  }
];

interface Form {
  id: string;
  companyId: string | null;
  ticketNo: string;
  customerId: string | null;
  contractId: string | null;
  type: string;
  status: string;
  description: string;
  resolution: string;
  itemsText: string;
}
function emptyForm(): Form {
  return {
    id: '',
    companyId: null,
    ticketNo: '',
    customerId: null,
    contractId: null,
    type: 'REPAIR',
    status: 'OPEN',
    description: '',
    resolution: '',
    itemsText: ''
  };
}
const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<Form>(emptyForm());
const { companyOptions, showCompany, defaultCompanyId, loadCompanies } = useCompanyOptions();

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; status?: string; type?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.status) params.status = query.status;
  if (query.type) params.type = query.type;
  const { data, error } = await fetchAfterSalePage(params);
  loading.value = false;
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
}
function openCreate() {
  Object.assign(form, emptyForm());
  form.companyId = defaultCompanyId.value;
  editing.value = false;
  showModal.value = true;
}
function openEdit(row: AfterSale) {
  Object.assign(form, {
    id: row.id,
    ticketNo: row.ticketNo,
    customerId: row.customerId,
    contractId: row.contractId,
    type: row.type,
    status: row.status,
    description: row.description || '',
    resolution: row.resolution || ''
  });
  editing.value = true;
  showModal.value = true;
}
async function submit() {
  if (!form.ticketNo.trim()) {
    message.error('售后单号必填');
    return;
  }
  saving.value = true;
  let items: AfterSalePayload['items'] = null;
  if (form.itemsText.trim()) {
    try {
      items = JSON.parse(form.itemsText);
    } catch {
      message.error('换货明细 JSON 格式不正确');
      return;
    }
  }
  const payload: AfterSalePayload = { ...form, items };
  const res = editing.value ? await updateAfterSale(form.id, payload) : await createAfterSale(payload);
  saving.value = false;
  if (res.error) return;
  message.success('保存成功');
  showModal.value = false;
  await load();
}
async function confirmExchange(row: AfterSale) {
  const res = await confirmAfterSaleExchange(row.id);
  if (res.error) return;
  message.success('换货库存已处理');
  await load();
}

async function remove(row: AfterSale) {
  const res = await deleteAfterSale(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

onMounted(async () => {
  const [customerRes, contractRes] = await Promise.all([
    fetchCustomerPage({ current: 1, size: 200 }),
    fetchContractPage({ current: 1, size: 200 })
  ]);
  if (!customerRes.error && customerRes.data) {
    customers.value = customerRes.data.records;
    customerOptions.value = customerRes.data.records.map(item => ({ label: item.name, value: item.id }));
  }
  if (!contractRes.error && contractRes.data) {
    contracts.value = contractRes.data.records;
    contractOptions.value = contractRes.data.records.map(item => ({
      label: `${item.code} / ${item.title}`,
      value: item.id
    }));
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
          placeholder="售后单号 / 描述"
          clearable
          @keyup.enter="
            query.current = 1;
            load();
          "
        />
        <NSelect v-model:value="query.type" class="w-120px" :options="typeOptions" placeholder="类型" clearable />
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
        <NButton type="primary" @click="openCreate">新增售后</NButton>
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1350"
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

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑售后' : '新增售后'" style="width: 680px">
      <NForm label-placement="left" label-width="80">
        <NGrid :cols="2" :x-gap="12">
          <NGi v-if="showCompany">
            <NFormItem label="所属公司">
              <NSelect v-model:value="form.companyId" :options="companyOptions" placeholder="选择公司" />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="售后单号" required><NInput v-model:value="form.ticketNo" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="类型"><NSelect v-model:value="form.type" :options="typeOptions" /></NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="客户">
              <NSelect v-model:value="form.customerId" :options="customerOptions" clearable filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="合同">
              <NSelect v-model:value="form.contractId" :options="contractOptions" clearable filterable />
            </NFormItem>
          </NGi>
          <NGi>
            <NFormItem label="状态"><NSelect v-model:value="form.status" :options="statusOptions" /></NFormItem>
          </NGi>
        </NGrid>
        <NFormItem label="问题描述"><NInput v-model:value="form.description" type="textarea" :rows="3" /></NFormItem>
        <NFormItem label="处理结果"><NInput v-model:value="form.resolution" type="textarea" :rows="3" /></NFormItem>
        <NFormItem v-if="form.type === 'EXCHANGE'" label="换货明细 JSON">
          <NInput
            v-model:value="form.itemsText"
            type="textarea"
            :rows="5"
            placeholder='[{"productId":"...","quantity":1,"warehouseId":"...","replacementProductId":"...","replacementQuantity":1}]'
          />
        </NFormItem>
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
