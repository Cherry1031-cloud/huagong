<script setup lang="ts">
import { computed, h, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { NButton, NDataTable, NInput, NModal, NPagination, NSelect, NSpace, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption } from 'naive-ui';
import { fetchSessions, fetchTenantPage, kickSession, kickUserSessions } from '@/service/api';
import type { SessionInfo, TenantView } from '@/service/api';
import { useAuthStore } from '@/store/modules/auth';

defineOptions({
  name: 'SystemSession'
});

interface ApiError {
  response?: { status?: number; data?: { code?: string; msg?: string } };
  message?: string;
}

interface KickTarget {
  mode: 'session' | 'user';
  sessionId: string;
  userId: string;
  username: string;
}

const message = useMessage();
const authStore = useAuthStore();

const isPlatformAdmin = computed(
  () => authStore.userInfo.tenantId === '1' && authStore.userInfo.roles.includes('R_SUPER')
);

const loading = ref(false);
const rows = ref<SessionInfo[]>([]);
const total = ref(0);
const tenants = ref<TenantView[]>([]);
const selectedTenantId = ref<string | null>(null);
const query = reactive({ current: 1, size: 20 });

const tenantOptions = computed<SelectOption[]>(() =>
  tenants.value.map(tenant => ({
    label: `${tenant.name} (${tenant.code})`,
    value: tenant.id
  }))
);

const selectedTenantLabel = computed(() => {
  if (!isPlatformAdmin.value) {
    return authStore.userInfo.tenantCode || '本租户';
  }
  const tenant = tenants.value.find(item => item.id === selectedTenantId.value);
  return tenant ? `${tenant.name} (${tenant.code})` : '-';
});

const reasonRequired = computed(() => isPlatformAdmin.value && selectedTenantId.value !== authStore.userInfo.tenantId);

const kickModal = ref(false);
const kickSubmitting = ref(false);
const kickReason = ref('');
const kickTarget = ref<KickTarget>({ mode: 'session', sessionId: '', userId: '', username: '' });

const kickTitle = computed(() =>
  kickTarget.value.mode === 'user'
    ? `踢出用户 ${kickTarget.value.username} 的全部会话`
    : `踢出用户 ${kickTarget.value.username} 的当前会话`
);

function errorText(error: unknown) {
  const err = error as ApiError;
  if (err?.response?.status === 401) {
    return '登录已失效，请重新登录';
  }
  const code = err?.response?.data?.code;
  if (code === 'A0401' || code === 'A0403') {
    return '无权限访问在线用户';
  }
  return err?.response?.data?.msg || err?.message || '操作失败';
}

function formatTime(value: string | null) {
  return value ? value.replace('T', ' ').slice(0, 19) : '-';
}

function truncate(value: string | null, length = 48) {
  if (!value) return '-';
  return value.length > length ? `${value.slice(0, length)}...` : value;
}

const columns: DataTableColumns<SessionInfo> = [
  {
    title: '用户',
    key: 'username',
    minWidth: 150,
    render: row => `${row.username} #${row.userId}`
  },
  {
    title: '租户',
    key: 'tenant',
    minWidth: 180,
    render: () => selectedTenantLabel.value
  },
  { title: 'IP', key: 'ip', width: 140, render: row => row.ip || '-' },
  {
    title: '设备 / UA',
    key: 'userAgent',
    minWidth: 220,
    render: row => truncate(row.userAgent)
  },
  {
    title: '登录时间',
    key: 'loginAt',
    width: 170,
    render: row => formatTime(row.loginAt)
  },
  {
    title: '最近活跃',
    key: 'lastSeenAt',
    width: 170,
    render: row => formatTime(row.lastSeenAt)
  },
  {
    title: '过期时间',
    key: 'expiresAt',
    width: 170,
    render: row => formatTime(row.expiresAt)
  },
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
              {
                size: 'small',
                type: 'error',
                ghost: true,
                onClick: () => openKick(row, 'session')
              },
              { default: () => '踢下线' }
            ),
            h(
              NButton,
              {
                size: 'small',
                type: 'warning',
                ghost: true,
                onClick: () => openKick(row, 'user')
              },
              { default: () => '按用户踢出' }
            )
          ]
        }
      )
  }
];

function scopeTenantId() {
  return isPlatformAdmin.value && selectedTenantId.value ? selectedTenantId.value : undefined;
}

async function loadTenants() {
  if (!isPlatformAdmin.value) return;
  const { data, error } = await fetchTenantPage({ current: 1, size: 200 });
  if (error || !data) {
    message.error(errorText(error));
    return;
  }
  tenants.value = data.records;
  if (!selectedTenantId.value) {
    selectedTenantId.value = authStore.userInfo.tenantId || data.records[0]?.id || null;
  }
}

async function load() {
  if (loading.value) return;
  loading.value = true;
  const params: { tenantId?: string; current: number; size: number } = {
    current: query.current,
    size: query.size
  };
  const tenantId = scopeTenantId();
  if (tenantId) params.tenantId = tenantId;
  const { data, error } = await fetchSessions(params);
  loading.value = false;
  if (error || !data) {
    message.error(errorText(error));
    return;
  }
  rows.value = data.records;
  total.value = data.total;
}

function openKick(row: SessionInfo, mode: 'session' | 'user') {
  kickTarget.value = {
    mode,
    sessionId: row.sessionId,
    userId: row.userId,
    username: row.username
  };
  kickReason.value = '';
  kickModal.value = true;
}

async function submitKick() {
  if (reasonRequired.value && !kickReason.value.trim()) {
    message.warning('跨租户踢下线必须填写原因');
    return;
  }
  kickSubmitting.value = true;
  const params: { tenantId?: string; reason?: string } = {};
  const tenantId = scopeTenantId();
  if (tenantId) params.tenantId = tenantId;
  if (kickReason.value.trim()) params.reason = kickReason.value.trim();
  const target = kickTarget.value;
  const result =
    target.mode === 'user'
      ? await kickUserSessions({ ...params, userId: target.userId })
      : await kickSession(target.sessionId, params);
  kickSubmitting.value = false;
  if (result.error) {
    message.error(errorText(result.error));
    return;
  }
  message.success(target.mode === 'user' ? '已踢出该用户的全部会话' : '已踢下线');
  kickModal.value = false;
  await load();
}

function changeTenant(value: string | number | null) {
  selectedTenantId.value = value == null ? null : String(value);
  query.current = 1;
  load();
}

function refresh() {
  load();
}

let timer: ReturnType<typeof setInterval> | null = null;

onMounted(async () => {
  await loadTenants();
  await load();
  timer = setInterval(() => {
    load();
  }, 30_000);
});

onBeforeUnmount(() => {
  if (timer) {
    clearInterval(timer);
    timer = null;
  }
});
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NSelect
          v-if="isPlatformAdmin"
          :value="selectedTenantId"
          :options="tenantOptions"
          class="w-260px"
          placeholder="选择租户"
          filterable
          @update:value="changeTenant"
        />
        <NButton @click="refresh">刷新</NButton>
        <span class="text-13px text-#888">每 30 秒自动刷新</span>
        <div class="flex-1"></div>
        <span class="text-13px text-#888">共 {{ total }} 个在线会话</span>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.sessionId"
        :pagination="false"
      >
        <template #empty>暂无在线会话</template>
      </NDataTable>

      <div class="mt-12px flex justify-end">
        <NPagination
          v-model:page="query.current"
          v-model:page-size="query.size"
          :item-count="total"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="load"
          @update:page-size="load"
        />
      </div>
    </NCard>

    <NModal v-model:show="kickModal" preset="card" :title="kickTitle" style="width: 520px">
      <NForm label-placement="left" label-width="80">
        <NFormItem label="原因" :required="reasonRequired">
          <NInput v-model:value="kickReason" type="textarea" :rows="3" placeholder="平台超管跨租户踢下线时必须填写" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="kickModal = false">取消</NButton>
          <NButton type="error" :loading="kickSubmitting" @click="submitKick">确认踢下线</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
