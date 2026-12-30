<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import dayjs from 'dayjs';
import { getServiceBaseURL } from '@/utils/service';
import {
  fetchNotificationPage,
  fetchNotificationUnreadCount,
  markAllNotificationsRead,
  markNotificationRead
} from '@/service/api';
import type { NotificationView } from '@/service/api';
import { getAuthorization } from '@/service/request/shared';

defineOptions({
  name: 'NotificationBell'
});

const router = useRouter();

const visible = ref(false);
const loading = ref(false);
const rows = ref<NotificationView[]>([]);
const total = ref(0);
const current = ref(1);
const size = 10;
const unread = ref(0);
const filter = ref<'unread' | 'all'>('unread');

let timer: ReturnType<typeof setInterval> | undefined;
let streamController: AbortController | null = null;
let streamRetry: ReturnType<typeof setTimeout> | undefined;
let streamStopped = false;

const routeMap: Record<string, string> = {
  RECEIVABLE: '/finance/receivable',
  BATCH: '/inventory/batch',
  PRODUCT: '/inventory/stock',
  PURCHASE: '/purchase/order',
  APPROVAL: '/approval/center',
  AFTER_SALE: '/sales/after_sale',
  FOLLOW_UP: '/crm/followup',
  CONTRACT: '/sales/contract'
};

function levelType(level: string) {
  if (level === 'ERROR') return 'error';
  if (level === 'WARNING') return 'warning';
  return 'info';
}

function levelText(level: string) {
  if (level === 'ERROR') return '紧急';
  if (level === 'WARNING') return '提醒';
  return '信息';
}

function levelDot(level: string) {
  if (level === 'ERROR') return 'bg-#d03050';
  if (level === 'WARNING') return 'bg-#f0a020';
  return 'bg-#2080f0';
}

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('MM-DD HH:mm') : '-';
}

async function refreshCount() {
  const { data, error } = await fetchNotificationUnreadCount();
  if (!error && data !== undefined) unread.value = Number(data || 0);
}

async function load() {
  loading.value = true;
  const params: { current: number; size: number; readFlag?: number } = {
    current: current.value,
    size
  };
  if (filter.value === 'unread') params.readFlag = 0;
  const { data, error } = await fetchNotificationPage(params);
  if (!error && data) {
    rows.value = data.records;
    total.value = data.total;
  }
  loading.value = false;
}

async function open() {
  visible.value = true;
  current.value = 1;
  await Promise.all([load(), refreshCount()]);
}

function switchFilter(value: 'unread' | 'all') {
  filter.value = value;
  current.value = 1;
  load();
}

async function readAll() {
  const { error } = await markAllNotificationsRead();
  if (error) return;
  unread.value = 0;
  await load();
}

async function openItem(item: NotificationView) {
  if (item.readFlag === 0) {
    await markNotificationRead(item.id);
    item.readFlag = 1;
    unread.value = Math.max(0, unread.value - 1);
  }
  visible.value = false;
  const path = item.bizType ? routeMap[item.bizType] : undefined;
  if (path) {
    if (item.bizType === 'APPROVAL') {
      router.push({ path, query: { viewType: item.type === 'APPROVAL_RESULT' ? 'MINE' : 'TODO' } });
    } else {
      router.push(path);
    }
  } else if (filter.value === 'unread') {
    load();
  }
}

function onPageChange(page: number) {
  current.value = page;
  load();
}

function handleStreamChunk(chunk: string) {
  const lines = chunk.split('\n');
  let eventName = 'message';
  const data: string[] = [];
  for (const line of lines) {
    if (line.startsWith('event:')) eventName = line.slice(6).trim();
    else if (line.startsWith('data:')) data.push(line.slice(5).trim());
  }
  if (eventName !== 'notification' || !data.length) return;
  refreshCount();
  if (visible.value) {
    load();
  }
}

async function connectStream() {
  if (streamController || streamStopped) return;
  const controller = new AbortController();
  streamController = controller;
  const isHttpProxy = import.meta.env.DEV && import.meta.env.VITE_HTTP_PROXY === 'Y';
  const { baseURL } = getServiceBaseURL(import.meta.env, isHttpProxy);
  try {
    const response = await fetch(`${baseURL}/notifications/stream`, {
      headers: {
        Authorization: getAuthorization() || '',
        Accept: 'text/event-stream'
      },
      signal: controller.signal
    });
    if (!response.ok || !response.body) {
      throw new Error(`notification stream failed: ${response.status}`);
    }
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    while (!controller.signal.aborted) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      let index = buffer.indexOf('\n\n');
      while (index >= 0) {
        handleStreamChunk(buffer.slice(0, index));
        buffer = buffer.slice(index + 2);
        index = buffer.indexOf('\n\n');
      }
    }
  } catch {
    // Fall through to the reconnect timer; polling remains active regardless.
  } finally {
    if (streamController === controller) streamController = null;
    if (!streamStopped && !controller.signal.aborted) {
      streamRetry = setTimeout(connectStream, 15_000);
    }
  }
}

onMounted(() => {
  refreshCount();
  timer = setInterval(refreshCount, 60_000);
  connectStream();
});

onUnmounted(() => {
  streamStopped = true;
  if (timer) clearInterval(timer);
  if (streamRetry) clearTimeout(streamRetry);
  streamController?.abort();
  streamController = null;
});
</script>

<template>
  <NBadge :value="unread" :max="99" :show="unread > 0" :offset="[-4, 4]">
    <ButtonIcon icon="carbon:notification" tooltip-content="消息通知" @click="open" />
  </NBadge>

  <NDrawer v-model:show="visible" :width="440" placement="right">
    <NDrawerContent title="消息通知" closable>
      <div class="mb-12px flex items-center justify-between">
        <div class="flex gap-8px">
          <NButton size="small" :type="filter === 'unread' ? 'primary' : 'default'" @click="switchFilter('unread')">
            未读
          </NButton>
          <NButton size="small" :type="filter === 'all' ? 'primary' : 'default'" @click="switchFilter('all')">
            全部
          </NButton>
        </div>
        <NButton text type="primary" :disabled="unread === 0" @click="readAll">全部已读</NButton>
      </div>

      <NSpin :show="loading">
        <div v-if="!rows.length" class="py-40px text-center text-13px text-#888">暂无消息</div>
        <div v-else class="flex flex-col gap-10px">
          <div
            v-for="item in rows"
            :key="item.id"
            class="cursor-pointer rounded-6px border border-#eee p-10px"
            :class="item.readFlag === 0 ? 'bg-#f5f7ff' : ''"
            @click="openItem(item)"
          >
            <div class="flex items-center justify-between gap-8px">
              <div class="flex items-center gap-6px">
                <span class="h-6px w-6px rounded-full" :class="levelDot(item.level)"></span>
                <span class="text-14px font-500">{{ item.title }}</span>
              </div>
              <NTag size="small" :type="levelType(item.level)">{{ levelText(item.level) }}</NTag>
            </div>
            <div class="mt-6px text-13px text-#666">{{ item.content }}</div>
            <div class="mt-6px text-12px text-#aaa">{{ time(item.createdAt) }}</div>
          </div>
        </div>
        <div v-if="total > size" class="mt-16px flex justify-end">
          <NPagination :page="current" :page-size="size" :item-count="total" @update:page="onPageChange" />
        </div>
      </NSpin>
    </NDrawerContent>
  </NDrawer>
</template>
