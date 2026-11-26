<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NTag } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { fetchAuditLogs, fetchLoginLogs } from '@/service/api';
import type { AuditLog, LoginLog } from '@/service/api';

defineOptions({
  name: 'SystemAudit'
});

const activeTab = ref<'audit' | 'login'>('audit');

const auditLoading = ref(false);
const auditRows = ref<AuditLog[]>([]);
const auditTotal = ref(0);
const auditQuery = reactive({ current: 1, size: 10, module: '', action: '' });

const loginLoading = ref(false);
const loginRows = ref<LoginLog[]>([]);
const loginTotal = ref(0);
const loginQuery = reactive({ current: 1, size: 10, username: '', success: null as number | null });

const successOptions: SelectOption[] = [
  { label: '成功', value: 1 },
  { label: '失败', value: 0 }
];

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-';
}

function truncate(value: string | null, length = 80) {
  if (!value) return '-';
  return value.length > length ? `${value.slice(0, length)}...` : value;
}

const auditColumns: DataTableColumns<AuditLog> = [
  { title: '时间', key: 'createdAt', width: 170, render: row => formatTime(row.createdAt) },
  { title: '模块', key: 'module', width: 100 },
  { title: '动作', key: 'action', width: 140 },
  { title: '操作人', key: 'operatorName', width: 110 },
  { title: '方法', key: 'method', width: 90 },
  { title: '路径', key: 'path', minWidth: 220 },
  { title: '目标 ID', key: 'targetId', width: 180 },
  { title: 'IP', key: 'ip', width: 130 },
  { title: '参数摘要', key: 'beforeJson', minWidth: 260, render: row => truncate(row.beforeJson, 70) }
];

const loginColumns: DataTableColumns<LoginLog> = [
  { title: '时间', key: 'createdAt', width: 170, render: row => formatTime(row.createdAt) },
  { title: '用户名', key: 'username', width: 140 },
  {
    title: '结果',
    key: 'success',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.success === 1 ? 'success' : 'error' },
        { default: () => (row.success === 1 ? '成功' : '失败') }
      )
  },
  { title: 'IP', key: 'ip', width: 140 },
  { title: '信息', key: 'message', minWidth: 200 },
  { title: 'UA', key: 'ua', minWidth: 260, render: row => truncate(row.ua, 70) }
];

async function loadAudit() {
  auditLoading.value = true;
  const params: { current: number; size: number; module?: string; action?: string } = {
    current: auditQuery.current,
    size: auditQuery.size
  };
  if (auditQuery.module) params.module = auditQuery.module;
  if (auditQuery.action) params.action = auditQuery.action;
  const { data, error } = await fetchAuditLogs(params);
  if (!error && data) {
    auditRows.value = data.records;
    auditTotal.value = data.total;
  }
  auditLoading.value = false;
}

async function loadLogin() {
  loginLoading.value = true;
  const params: { current: number; size: number; username?: string; success?: number } = {
    current: loginQuery.current,
    size: loginQuery.size
  };
  if (loginQuery.username) params.username = loginQuery.username;
  if (loginQuery.success !== null) params.success = loginQuery.success;
  const { data, error } = await fetchLoginLogs(params);
  if (!error && data) {
    loginRows.value = data.records;
    loginTotal.value = data.total;
  }
  loginLoading.value = false;
}

function searchAudit() {
  auditQuery.current = 1;
  loadAudit();
}

function searchLogin() {
  loginQuery.current = 1;
  loadLogin();
}

onMounted(async () => {
  await Promise.all([loadAudit(), loadLogin()]);
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NTabs v-model:value="activeTab" type="line">
        <NTabPane name="audit" tab="审计日志">
          <div class="mb-16px flex flex-wrap items-center gap-12px">
            <NInput v-model:value="auditQuery.module" class="w-180px" placeholder="模块，如 dept" clearable />
            <NInput v-model:value="auditQuery.action" class="w-180px" placeholder="动作，如 create" clearable />
            <NButton type="primary" @click="searchAudit">查询</NButton>
            <div class="flex-1"></div>
            <NButton @click="loadAudit">刷新</NButton>
          </div>
          <NDataTable
            :columns="auditColumns"
            :data="auditRows"
            :loading="auditLoading"
            :row-key="row => row.id"
            :pagination="false"
            :scroll-x="1500"
          />
          <div class="mt-16px flex justify-end">
            <NPagination
              v-model:page="auditQuery.current"
              v-model:page-size="auditQuery.size"
              :item-count="auditTotal"
              :page-sizes="[10, 20, 50]"
              show-size-picker
              @update:page="loadAudit"
              @update:page-size="loadAudit"
            />
          </div>
        </NTabPane>

        <NTabPane name="login" tab="登录日志">
          <div class="mb-16px flex flex-wrap items-center gap-12px">
            <NInput v-model:value="loginQuery.username" class="w-180px" placeholder="用户名" clearable />
            <NSelect
              v-model:value="loginQuery.success"
              class="w-120px"
              :options="successOptions"
              placeholder="结果"
              clearable
            />
            <NButton type="primary" @click="searchLogin">查询</NButton>
            <div class="flex-1"></div>
            <NButton @click="loadLogin">刷新</NButton>
          </div>
          <NDataTable
            :columns="loginColumns"
            :data="loginRows"
            :loading="loginLoading"
            :row-key="row => row.id"
            :pagination="false"
            :scroll-x="1100"
          />
          <div class="mt-16px flex justify-end">
            <NPagination
              v-model:page="loginQuery.current"
              v-model:page-size="loginQuery.size"
              :item-count="loginTotal"
              :page-sizes="[10, 20, 50]"
              show-size-picker
              @update:page="loadLogin"
              @update:page-size="loadLogin"
            />
          </div>
        </NTabPane>
      </NTabs>
    </NCard>
  </div>
</template>
