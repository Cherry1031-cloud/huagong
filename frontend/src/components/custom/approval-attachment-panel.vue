<script setup lang="ts">
import { ref, watch } from 'vue';
import { NButton, NEmpty, NSpin, useMessage } from 'naive-ui';
import { downloadFile } from '@/utils/download';
import { fetchApprovalAttachments } from '@/service/api';
import type { AttachmentView } from '@/service/api';

defineOptions({ name: 'ApprovalAttachmentPanel' });

const props = defineProps<{ instanceId: string }>();
const message = useMessage();
const loading = ref(false);
const rows = ref<AttachmentView[]>([]);

function sizeText(size: number) {
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
  return `${(size / 1024 / 1024).toFixed(1)} MB`;
}

async function load() {
  if (!props.instanceId) return;
  loading.value = true;
  const { data, error } = await fetchApprovalAttachments(props.instanceId);
  loading.value = false;
  if (!error && data) rows.value = data;
}

async function download(row: AttachmentView) {
  try {
    await downloadFile(row.url, row.name);
  } catch {
    message.error('附件下载失败');
  }
}

watch(() => props.instanceId, load, { immediate: true });
</script>

<template>
  <div class="mt-20px">
    <div class="mb-10px text-16px font-500">业务单据附件</div>
    <NSpin :show="loading">
      <div v-if="rows.length" class="flex flex-col gap-6px">
        <div
          v-for="row in rows"
          :key="row.id"
          class="flex items-center justify-between rounded-6px bg-gray-50 px-12px py-8px dark:bg-gray-800"
        >
          <div class="min-w-0 flex-1">
            <div class="truncate text-13px">{{ row.name }}</div>
            <div class="text-11px text-gray-400">{{ sizeText(row.size) }} · {{ row.createdAt || '' }}</div>
          </div>
          <NButton size="tiny" type="primary" quaternary @click="download(row)">下载</NButton>
        </div>
      </div>
      <NEmpty v-else size="small" description="该业务单据暂无关联附件" />
    </NSpin>
  </div>
</template>
