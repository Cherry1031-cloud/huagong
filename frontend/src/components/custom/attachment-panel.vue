<script setup lang="ts">
import { onMounted, ref, watch } from 'vue';
import { NButton, NEmpty, NPopconfirm, NSpin, useMessage } from 'naive-ui';
import { downloadFile } from '@/utils/download';
import { deleteAttachment, fetchAttachments, uploadAttachment } from '@/service/api';
import type { AttachmentView } from '@/service/api';

defineOptions({
  name: 'AttachmentPanel'
});

const props = defineProps<{
  bizType: string;
  bizId: string;
}>();

const message = useMessage();
const loading = ref(false);
const uploading = ref(false);
const rows = ref<AttachmentView[]>([]);
const input = ref<HTMLInputElement | null>(null);

function sizeText(size: number) {
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
  return `${(size / 1024 / 1024).toFixed(1)} MB`;
}

async function load() {
  if (!props.bizId) return;
  loading.value = true;
  const { data, error } = await fetchAttachments(props.bizType, props.bizId);
  loading.value = false;
  if (error) return;
  rows.value = data || [];
}

async function onFile(event: Event) {
  const files = (event.target as HTMLInputElement).files;
  if (!files || !files.length) return;
  uploading.value = true;
  for (const file of Array.from(files)) {
    const res = await uploadAttachment(props.bizType, props.bizId, file);
    if (res.error) {
      message.error(`上传失败：${file.name}`);
    }
  }
  uploading.value = false;
  if (input.value) input.value.value = '';
  await load();
}

async function download(row: AttachmentView) {
  try {
    await downloadFile(row.url, row.name);
  } catch {
    message.error('下载失败');
  }
}

async function remove(row: AttachmentView) {
  const res = await deleteAttachment(row.id);
  if (res.error) return;
  message.success('附件已删除');
  await load();
}

onMounted(load);
watch(() => props.bizId, load);
</script>

<template>
  <div class="attachment-panel">
    <div class="mb-8px flex items-center justify-between">
      <div class="text-14px font-500">附件</div>
      <div>
        <input ref="input" type="file" multiple class="hidden" @change="onFile" />
        <NButton size="small" type="primary" ghost :loading="uploading" @click="input?.click()">上传附件</NButton>
      </div>
    </div>
    <NSpin :show="loading">
      <div v-if="rows.length" class="flex flex-col gap-6px">
        <div
          v-for="row in rows"
          :key="row.id"
          class="flex items-center justify-between rounded-6px bg-gray-50 px-10px py-7px"
        >
          <div class="min-w-0 flex-1">
            <div class="truncate text-13px">{{ row.name }}</div>
            <div class="text-11px text-gray-400">{{ sizeText(row.size) }} · {{ row.createdAt || '' }}</div>
          </div>
          <div class="ml-8px flex shrink-0 items-center gap-4px">
            <NButton size="tiny" quaternary @click="download(row)">下载</NButton>
            <NPopconfirm @positive-click="remove(row)">
              <template #trigger>
                <NButton size="tiny" quaternary type="error">删除</NButton>
              </template>
              确认删除该附件？
            </NPopconfirm>
          </div>
        </div>
      </div>
      <NEmpty v-else size="small" description="暂无附件" />
    </NSpin>
  </div>
</template>
