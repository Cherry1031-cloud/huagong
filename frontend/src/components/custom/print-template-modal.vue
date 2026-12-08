<script setup lang="ts">
import { ref, watch } from 'vue';
import { NButton, NForm, NFormItem, NModal, NSelect, NSpin, useMessage } from 'naive-ui';
import type { SelectOption } from 'naive-ui';
import { downloadPostFile } from '@/utils/download';
import { fetchPrintTemplates, renderPrintTemplate } from '@/service/api';
import type { PrintTemplate } from '@/service/api';

defineOptions({
  name: 'PrintTemplateModal'
});

const props = defineProps<{
  show: boolean;
  bizType: string;
  title?: string;
  data: Record<string, string>;
}>();

const emit = defineEmits<{
  'update:show': [value: boolean];
}>();

const message = useMessage();
const loading = ref(false);
const pdfLoading = ref(false);
const templates = ref<PrintTemplate[]>([]);
const templateId = ref<string | null>(null);

const templateOptions = (): SelectOption[] =>
  templates.value.map(item => ({ label: `${item.name}（${item.code}）`, value: item.id }));

async function load() {
  loading.value = true;
  const { data, error } = await fetchPrintTemplates(props.bizType);
  loading.value = false;
  if (error) {
    emit('update:show', false);
    return;
  }
  templates.value = data || [];
  if (!templates.value.length) {
    message.warning('请先在“打印模板”中配置该业务类型的模板');
    emit('update:show', false);
    return;
  }
  templateId.value = templates.value[0].id;
}

watch(
  () => props.show,
  show => {
    if (show) load();
  }
);

async function downloadPdf() {
  if (!templateId.value) {
    message.warning('请选择打印模板');
    return;
  }
  const selected = templates.value.find(item => item.id === templateId.value);
  pdfLoading.value = true;
  try {
    await downloadPostFile(
      `${import.meta.env.VITE_SERVICE_BASE_URL}/system/print-templates/${templateId.value}/pdf`,
      { data: props.data },
      `${selected?.name || '打印模板'}.pdf`
    );
  } catch {
    message.error('PDF 生成失败，请检查模板或中文字体配置');
  } finally {
    pdfLoading.value = false;
  }
}

async function print() {
  if (!templateId.value) {
    message.warning('请选择打印模板');
    return;
  }
  const { data, error } = await renderPrintTemplate(templateId.value, props.data);
  if (error || !data) return;
  if (data.missing.length) {
    message.warning(`模板缺少字段：${data.missing.join('、')}`);
  }
  const win = window.open('', '_blank');
  if (!win) {
    message.error('浏览器拦截了打印窗口，请允许弹窗后重试');
    return;
  }
  win.document.write(data.html);
  win.document.close();
  win.focus();
  win.print();
  emit('update:show', false);
}
</script>

<template>
  <NModal
    :show="show"
    preset="card"
    :title="title || '模板打印'"
    style="width: 480px"
    @update:show="value => emit('update:show', value)"
  >
    <NSpin :show="loading">
      <NForm label-placement="left" label-width="90">
        <NFormItem label="打印模板">
          <NSelect v-model:value="templateId" :options="templateOptions()" />
        </NFormItem>
      </NForm>
    </NSpin>
    <template #footer>
      <div class="flex justify-end gap-12px">
        <NButton @click="emit('update:show', false)">取消</NButton>
        <NButton :loading="pdfLoading" :disabled="!templateId" @click="downloadPdf">下载 PDF</NButton>
        <NButton type="primary" :disabled="!templateId" @click="print">打印</NButton>
      </div>
    </template>
  </NModal>
</template>
