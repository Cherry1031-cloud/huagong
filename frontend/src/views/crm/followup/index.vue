<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import dayjs from 'dayjs';
import { deleteFollowUp, fetchFollowUpReminders, updateFollowUp } from '@/service/api';
import type { FollowUpPayload, FollowUpView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'CrmFollowUp'
});

const message = useMessage();
const { has } = usePermission();

const activeTab = ref<'TODAY' | 'OVERDUE'>('TODAY');
const loading = ref(false);
const rows = ref<FollowUpView[]>([]);
const total = ref(0);
const query = reactive({ current: 1, size: 10 });

const typeLabels: Record<string, string> = {
  PHONE: '电话',
  VISIT: '拜访',
  WECHAT: '微信',
  EMAIL: '邮件',
  OTHER: '其他'
};
const typeOptions: SelectOption[] = Object.entries(typeLabels).map(([value, label]) => ({ label, value }));

const editModal = ref(false);
const editing = ref<FollowUpView | null>(null);
const editForm = reactive({
  type: 'PHONE',
  content: '',
  nextTime: null as number | null
});

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-';
}

const columns: DataTableColumns<FollowUpView> = [
  { title: '客户', key: 'customerName', minWidth: 180 },
  { title: '方式', key: 'type', width: 90, render: row => typeLabels[row.type || ''] || row.type || '-' },
  { title: '跟进内容', key: 'content', minWidth: 260 },
  { title: '下次跟进', key: 'nextTime', width: 170, render: row => formatTime(row.nextTime) },
  { title: '跟进人', key: 'ownerName', width: 110 },
  { title: '创建时间', key: 'createdAt', width: 170, render: row => formatTime(row.createdAt) },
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
              {
                size: 'small',
                type: 'primary',
                ghost: true,
                onClick: () => openEdit(row),
                disabled: !has('crm:followup:update')
              },
              { default: () => '编辑' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('crm:followup:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该跟进记录？'
              }
            )
          ]
        }
      )
  }
];

async function load() {
  loading.value = true;
  const { data, error } = await fetchFollowUpReminders(activeTab.value, {
    current: query.current,
    size: query.size
  });
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

function changeTab(value: string | number) {
  activeTab.value = value === 'OVERDUE' ? 'OVERDUE' : 'TODAY';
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

function openEdit(row: FollowUpView) {
  editing.value = row;
  editForm.type = row.type || 'PHONE';
  editForm.content = row.content;
  editForm.nextTime = row.nextTime ? dayjs(row.nextTime).valueOf() : null;
  editModal.value = true;
}

async function submitEdit() {
  if (!editing.value || !editForm.content.trim()) {
    message.error('跟进内容必填');
    return;
  }
  const payload: FollowUpPayload = {
    customerId: editing.value.customerId,
    type: editForm.type,
    content: editForm.content,
    nextTime: editForm.nextTime ? dayjs(editForm.nextTime).format('YYYY-MM-DD HH:mm:ss') : null
  };
  const res = await updateFollowUp(editing.value.id, payload);
  if (res.error) return;
  message.success('保存成功');
  editModal.value = false;
  await load();
}

async function remove(row: FollowUpView) {
  const res = await deleteFollowUp(row.id);
  if (!res.error) {
    message.success('已删除');
    await load();
  }
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NRadioGroup :value="activeTab" class="mb-16px" @update:value="changeTab">
        <NRadioButton value="TODAY">今日待跟进</NRadioButton>
        <NRadioButton value="OVERDUE">已逾期</NRadioButton>
      </NRadioGroup>

      <div class="mb-16px flex justify-end">
        <NButton @click="load">刷新</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1170"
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

    <NModal v-model:show="editModal" preset="card" title="编辑跟进" style="width: 520px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="跟进方式">
          <NSelect v-model:value="editForm.type" :options="typeOptions" />
        </NFormItem>
        <NFormItem label="跟进内容" required>
          <NInput v-model:value="editForm.content" type="textarea" :rows="4" />
        </NFormItem>
        <NFormItem label="下次跟进">
          <NDatePicker v-model:value="editForm.nextTime" type="datetime" clearable class="w-full" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="editModal = false">取消</NButton>
          <NButton type="primary" @click="submitEdit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
