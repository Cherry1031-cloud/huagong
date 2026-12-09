<script setup lang="ts">
import { ref } from 'vue';
import { NButton, NSelect, useMessage } from 'naive-ui';
import type { UploadFileInfo } from 'naive-ui';
import { downloadFile } from '@/utils/download';
import { importExcel, importTemplateUrl } from '@/service/api';
import type { ImportResult, ImportType } from '@/service/api';

defineOptions({
  name: 'ExcelImport'
});

const props = defineProps<{
  type: ImportType;
  title: string;
}>();

const emit = defineEmits<{
  success: [];
}>();

const message = useMessage();

const visible = ref(false);
const importing = ref(false);
const file = ref<File | null>(null);
const fileList = ref<UploadFileInfo[]>([]);
const result = ref<ImportResult | null>(null);
const onDuplicate = ref<'SKIP' | 'UPDATE'>('SKIP');
const duplicateOptions = [
  { label: '按编号查重：跳过已存在', value: 'SKIP' },
  { label: '按编号查重：更新已存在', value: 'UPDATE' }
];

function open() {
  visible.value = true;
  file.value = null;
  fileList.value = [];
  result.value = null;
  onDuplicate.value = 'SKIP';
}

async function downloadTemplate() {
  try {
    await downloadFile(importTemplateUrl(props.type), `${props.title}导入模板.xlsx`);
  } catch {
    message.error('模板下载失败');
  }
}

function onFileChange(options: { fileList: UploadFileInfo[] }) {
  fileList.value = options.fileList.slice(-1);
  file.value = fileList.value[0]?.file ?? null;
  result.value = null;
}

async function submit() {
  if (!file.value) {
    message.warning('请选择 Excel 文件');
    return;
  }
  importing.value = true;
  const res = await importExcel(props.type, file.value, onDuplicate.value);
  importing.value = false;
  if (res.error || !res.data) return;
  result.value = res.data;
  if (res.data.success > 0) {
    message.success(`成功导入 ${res.data.success} 条`);
    emit('success');
  } else {
    message.error('导入失败，请按错误提示修改后重试');
  }
}
</script>

<template>
  <NButton @click="open">导入</NButton>

  <NModal v-model:show="visible" preset="card" :title="`导入${title}`" style="width: 640px">
    <NAlert type="info" :bordered="false" class="mb-16px">
      请先下载模板，按表头填写后上传 .xlsx 文件；存在错误行时整批不导入。
    </NAlert>
    <div class="flex items-center gap-12px">
      <NButton @click="downloadTemplate">下载模板</NButton>
      <NUpload :default-upload="false" :max="1" accept=".xlsx,.xls" :file-list="fileList" @change="onFileChange">
        <NButton>选择文件</NButton>
      </NUpload>
    </div>
    <NFormItem label="重复编号" class="mt-16px">
      <NSelect v-model:value="onDuplicate" :options="duplicateOptions" />
    </NFormItem>
    <template v-if="result">
      <NAlert
        class="mt-16px"
        :type="result.success > 0 ? (result.errors.length ? 'warning' : 'success') : 'error'"
        :bordered="false"
      >
        共 {{ result.total }} 行，成功 {{ result.success }} 行，跳过 {{ result.skipped || 0 }} 行，错误
        {{ result.errors.length }} 行
      </NAlert>
      <div v-if="result.errors.length" class="mt-12px max-h-260px overflow-y-auto">
        <div v-for="err in result.errors" :key="`${err.row}-${err.message}`" class="text-13px text-#d03050">
          第 {{ err.row }} 行：{{ err.message }}
        </div>
      </div>
    </template>
    <template #footer>
      <div class="flex justify-end gap-12px">
        <NButton @click="visible = false">关闭</NButton>
        <NButton type="primary" :loading="importing" @click="submit">开始导入</NButton>
      </div>
    </template>
  </NModal>
</template>
