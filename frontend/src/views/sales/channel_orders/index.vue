<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption, UploadFileInfo } from 'naive-ui';
import dayjs from 'dayjs';
import { downloadFile } from '@/utils/download';
import {
  channelOrderTemplateUrl,
  convertChannelOrder,
  deleteChannelOrder,
  fetchChannelOrder,
  fetchChannelOrderPage,
  importChannelOrders
} from '@/service/api';
import type { ChannelOrderItemView, ChannelOrderView, ImportResult } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SalesChannelOrders'
});

const message = useMessage();
const { has } = usePermission();

const channelLabels: Record<string, string> = {
  TAOBAO: '淘宝',
  JD: '京东',
  DOUYIN: '抖音',
  PDD: '拼多多',
  OTHER: '其他'
};
const channelOptions: SelectOption[] = Object.entries(channelLabels).map(([value, label]) => ({ label, value }));
const statusLabels: Record<string, string> = { IMPORTED: '待转合同', CONVERTED: '已转合同' };
const statusOptions: SelectOption[] = Object.entries(statusLabels).map(([value, label]) => ({ label, value }));

const loading = ref(false);
const rows = ref<ChannelOrderView[]>([]);
const total = ref(0);
const query = reactive({
  current: 1,
  size: 10,
  keyword: '',
  channel: null as string | null,
  status: null as string | null
});

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

const columns: DataTableColumns<ChannelOrderView> = [
  { title: '渠道订单号', key: 'externalNo', width: 170 },
  { title: '渠道', key: 'channel', width: 100, render: row => channelLabels[row.channel] || row.channel },
  { title: '客户', key: 'customerName', minWidth: 180 },
  { title: '下单日期', key: 'orderDate', width: 120, render: row => row.orderDate || '-' },
  { title: '订单金额', key: 'totalAmount', width: 130, render: row => money(row.totalAmount) },
  {
    title: '状态',
    key: 'status',
    width: 110,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 'CONVERTED' ? 'success' : 'warning' },
        { default: () => statusLabels[row.status] || row.status }
      )
  },
  { title: '关联合同', key: 'contractCode', width: 150, render: row => row.contractCode || '-' },
  { title: '导入时间', key: 'createdAt', width: 160, render: row => time(row.createdAt) },
  {
    title: '操作',
    key: 'actions',
    width: 240,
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
              row.status === 'IMPORTED'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => runConvert(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'primary', ghost: true, disabled: !has('sal:channel:convert') },
                          { default: () => '转合同' }
                        ),
                      default: () => '将生成一张草稿销售合同，是否继续？'
                    }
                  )
                : null,
              row.status === 'IMPORTED'
                ? h(
                    NPopconfirm,
                    { onPositiveClick: () => remove(row) },
                    {
                      trigger: () =>
                        h(
                          NButton,
                          { size: 'small', type: 'error', ghost: true, disabled: !has('sal:channel:delete') },
                          { default: () => '删除' }
                        ),
                      default: () => '确认删除该渠道订单？'
                    }
                  )
                : null
            ].filter(Boolean)
        }
      )
  }
];

const itemColumns: DataTableColumns<ChannelOrderItemView> = [
  { title: '商品名称', key: 'productName', minWidth: 200 },
  { title: '数量', key: 'quantity', width: 110, render: row => Number(row.quantity || 0).toFixed(2) },
  { title: '单价', key: 'unitPrice', width: 120, render: row => money(row.unitPrice) },
  { title: '金额', key: 'amount', width: 130, render: row => money(row.amount) }
];

const importVisible = ref(false);
const importing = ref(false);
const importFile = ref<File | null>(null);
const importFileList = ref<UploadFileInfo[]>([]);
const importResult = ref<ImportResult | null>(null);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detail = ref<ChannelOrderView | null>(null);

async function load() {
  loading.value = true;
  const params: { current: number; size: number; keyword?: string; channel?: string; status?: string } = {
    current: query.current,
    size: query.size
  };
  if (query.keyword) params.keyword = query.keyword;
  if (query.channel) params.channel = query.channel;
  if (query.status) params.status = query.status;
  const { data, error } = await fetchChannelOrderPage(params);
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

function openImport() {
  importVisible.value = true;
  importFile.value = null;
  importFileList.value = [];
  importResult.value = null;
}

function onImportFileChange(options: { fileList: UploadFileInfo[] }) {
  importFileList.value = options.fileList.slice(-1);
  importFile.value = importFileList.value[0]?.file ?? null;
  importResult.value = null;
}

async function downloadTemplate() {
  try {
    await downloadFile(channelOrderTemplateUrl(), '渠道订单导入模板.xlsx');
  } catch {
    message.error('模板下载失败');
  }
}

async function submitImport() {
  if (!importFile.value) {
    message.error('请选择 Excel 文件');
    return;
  }
  importing.value = true;
  const res = await importChannelOrders(importFile.value);
  importing.value = false;
  if (res.error || !res.data) return;
  importResult.value = res.data;
  if (res.data.success > 0) {
    message.success(`成功导入 ${res.data.success} 张渠道订单`);
    await load();
  } else {
    message.error('导入失败，请按错误提示修改后重试');
  }
}

async function runConvert(row: ChannelOrderView) {
  const res = await convertChannelOrder(row.id);
  if (res.error) return;
  message.success('已生成草稿销售合同');
  await load();
}

async function remove(row: ChannelOrderView) {
  const res = await deleteChannelOrder(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

async function openDetail(row: ChannelOrderView) {
  detailVisible.value = true;
  detailLoading.value = true;
  const { data, error } = await fetchChannelOrder(row.id);
  detailLoading.value = false;
  if (error || !data) return;
  detail.value = data;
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
          placeholder="渠道订单号 / 客户"
          clearable
          @keyup.enter="search"
        />
        <NSelect v-model:value="query.channel" class="w-130px" :options="channelOptions" placeholder="渠道" clearable />
        <NSelect v-model:value="query.status" class="w-140px" :options="statusOptions" placeholder="状态" clearable />
        <NButton type="primary" @click="search">查询</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" @click="openImport">导入渠道订单</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1400"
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

    <NModal v-model:show="importVisible" preset="card" title="导入渠道订单" style="width: 680px">
      <NAlert type="info" :bordered="false" class="mb-16px">
        列名：渠道订单号、渠道、客户名称、下单日期、商品名称、数量、单价；同一订单号多行会自动合并为一张订单。
      </NAlert>
      <div class="flex items-center gap-12px">
        <NButton @click="downloadTemplate">下载模板</NButton>
        <NUpload
          :default-upload="false"
          :max="1"
          accept=".xlsx,.xls"
          :file-list="importFileList"
          @change="onImportFileChange"
        >
          <NButton>选择文件</NButton>
        </NUpload>
      </div>
      <template v-if="importResult">
        <NAlert class="mt-16px" :type="importResult.success > 0 ? 'success' : 'error'" :bordered="false">
          共 {{ importResult.total }} 行，成功 {{ importResult.success }} 张，错误 {{ importResult.errors.length }} 条
        </NAlert>
        <div v-if="importResult.errors.length" class="mt-12px max-h-220px overflow-y-auto">
          <div v-for="err in importResult.errors" :key="`${err.row}-${err.message}`" class="text-13px text-#d03050">
            第 {{ err.row }} 行：{{ err.message }}
          </div>
        </div>
      </template>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="importVisible = false">关闭</NButton>
          <NButton type="primary" :loading="importing" @click="submitImport">开始导入</NButton>
        </div>
      </template>
    </NModal>

    <NDrawer v-model:show="detailVisible" :width="720">
      <NDrawerContent :title="detail?.externalNo || '渠道订单详情'" closable>
        <NSpin :show="detailLoading">
          <template v-if="detail">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="渠道">{{ channelLabels[detail.channel] || detail.channel }}</NDescriptionsItem>
              <NDescriptionsItem label="客户">{{ detail.customerName }}</NDescriptionsItem>
              <NDescriptionsItem label="下单日期">{{ detail.orderDate || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="订单金额">{{ money(detail.totalAmount) }}</NDescriptionsItem>
              <NDescriptionsItem label="状态">{{ statusLabels[detail.status] || detail.status }}</NDescriptionsItem>
              <NDescriptionsItem label="关联合同">{{ detail.contractCode || '-' }}</NDescriptionsItem>
            </NDescriptions>
            <div class="mb-12px mt-20px text-16px font-500">商品明细</div>
            <NDataTable :columns="itemColumns" :data="detail.items" :row-key="row => row.id" :pagination="false" />
          </template>
        </NSpin>
      </NDrawerContent>
    </NDrawer>
  </div>
</template>
