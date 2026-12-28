<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import {
  NAlert,
  NButton,
  NForm,
  NFormItem,
  NInput,
  NInputNumber,
  NModal,
  NPagination,
  NPopconfirm,
  NSpace,
  NSwitch,
  NTag,
  NUpload,
  useMessage
} from 'naive-ui';
import type { DataTableColumns, UploadFileInfo } from 'naive-ui';
import dayjs from 'dayjs';
import {
  deleteAppRelease,
  fetchAppReleases,
  publishAppRelease,
  unpublishAppRelease,
  uploadAppRelease
} from '@/service/api';
import type { AppReleaseView } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemAppVersion'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const rows = ref<AppReleaseView[]>([]);
const query = reactive({ current: 1, size: 10 });
const pagedRows = ref<AppReleaseView[]>([]);

function time(value: string | null | undefined) {
  return value ? dayjs(value).format('YYYY-MM-DD HH:mm') : '-';
}

function sizeText(bytes: number) {
  if (!bytes) return '-';
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(2)} MB`;
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

function downloadHref(row: AppReleaseView) {
  const base = String(import.meta.env.VITE_SERVICE_BASE_URL || '').replace(/\/api\/v1\/?$/, '');
  return `${base}${row.downloadUrl}`;
}

const columns: DataTableColumns<AppReleaseView> = [
  {
    title: '版本',
    key: 'versionName',
    minWidth: 160,
    render: row =>
      h('div', { class: 'leading-tight' }, [
        h('div', { class: 'font-500' }, `v${row.versionName}`),
        h('div', { class: 'text-12px text-#999' }, `versionCode ${row.versionCode}`)
      ])
  },
  {
    title: '安装包',
    key: 'fileName',
    minWidth: 220,
    render: row =>
      h('div', { class: 'leading-tight' }, [
        h('div', { class: 'text-13px break-all' }, row.fileName),
        h('div', { class: 'text-12px text-#999' }, `${sizeText(row.fileSize)} · MD5 ${row.md5.slice(0, 8)}…`)
      ])
  },
  {
    title: '更新说明',
    key: 'notes',
    minWidth: 220,
    ellipsis: { tooltip: true },
    render: row => row.notes || '-'
  },
  {
    title: '强制更新',
    key: 'force',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.force ? 'warning' : 'default', bordered: false },
        { default: () => (row.force ? '强制' : '可选') }
      )
  },
  {
    title: '状态',
    key: 'published',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.published ? 'success' : 'default' },
        { default: () => (row.published ? '已发布' : '未发布') }
      )
  },
  { title: '下载次数', key: 'downloadCount', width: 90 },
  {
    title: '上传信息',
    key: 'createdAt',
    width: 170,
    render: row =>
      h('div', { class: 'leading-tight' }, [
        h('div', { class: 'text-12px' }, row.createdBy || '-'),
        h('div', { class: 'text-12px text-#999' }, time(row.createdAt))
      ])
  },
  {
    title: '操作',
    key: 'actions',
    width: 220,
    fixed: 'right',
    render: row =>
      h(
        NSpace,
        { size: 4 },
        {
          default: () => [
            row.published
              ? h(
                  NPopconfirm,
                  { onPositiveClick: () => runUnpublish(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'warning', ghost: true, disabled: !has('system:app:publish') },
                        { default: () => '下线' }
                      ),
                    default: () => '下线后 App 不再提示该版本更新，确认下线？'
                  }
                )
              : h(
                  NPopconfirm,
                  { onPositiveClick: () => runPublish(row) },
                  {
                    trigger: () =>
                      h(
                        NButton,
                        { size: 'small', type: 'primary', ghost: true, disabled: !has('system:app:publish') },
                        { default: () => '发布' }
                      ),
                    default: () => `发布 v${row.versionName} 后，所有旧版本 App 都会收到更新提示，确认发布？`
                  }
                ),
            h(
              NButton,
              {
                size: 'small',
                tag: 'a',
                href: downloadHref(row),
                target: '_blank',
                disabled: !row.published
              },
              { default: () => '下载' }
            ),
            h(
              NPopconfirm,
              { onPositiveClick: () => remove(row) },
              {
                trigger: () =>
                  h(
                    NButton,
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:app:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '删除后安装包文件一并移除，确认删除？'
              }
            )
          ]
        }
      )
  }
];

const showUpload = ref(false);
const uploading = ref(false);
const apkFile = ref<File | null>(null);
const uploadFiles = ref<UploadFileInfo[]>([]);
const form = reactive({
  versionCode: null as number | null,
  versionName: '',
  notes: '',
  force: false,
  publish: true
});

async function load() {
  loading.value = true;
  const { data, error } = await fetchAppReleases();
  if (!error && data) {
    rows.value = data;
    if ((query.current - 1) * query.size >= data.length) query.current = 1;
    pagedRows.value = data.slice((query.current - 1) * query.size, query.current * query.size);
  }
  loading.value = false;
}

function search() {
  query.current = 1;
  load();
}

function onPage(page: number) {
  query.current = page;
  pagedRows.value = rows.value.slice((query.current - 1) * query.size, query.current * query.size);
}

function onPageSize(size: number) {
  query.size = size;
  query.current = 1;
  pagedRows.value = rows.value.slice(0, size);
}

function openUpload() {
  apkFile.value = null;
  uploadFiles.value = [];
  const maxCode = rows.value.reduce((max, item) => Math.max(max, item.versionCode), 0);
  Object.assign(form, {
    versionCode: maxCode + 1,
    versionName: '',
    notes: '',
    force: false,
    publish: true
  });
  showUpload.value = true;
}

function onFileChange(options: { fileList: UploadFileInfo[] }) {
  uploadFiles.value = options.fileList.slice(-1);
  apkFile.value = uploadFiles.value[0]?.file ?? null;
}

async function submitUpload() {
  if (!apkFile.value) {
    message.error('请选择 .apk 安装包');
    return;
  }
  if (!form.versionCode || form.versionCode <= 0) {
    message.error('请填写大于 0 的版本号');
    return;
  }
  if (!form.versionName.trim()) {
    message.error('请填写版本名称');
    return;
  }
  uploading.value = true;
  const { data, error } = await uploadAppRelease({
    file: apkFile.value,
    versionCode: form.versionCode,
    versionName: form.versionName.trim(),
    notes: form.notes.trim(),
    force: form.force,
    publish: form.publish
  });
  uploading.value = false;
  if (error) {
    message.error((error as { msg?: string }).msg || '上传失败');
    return;
  }
  if (data) {
    message.success(form.publish ? `v${data.versionName} 已上传并发布` : `v${data.versionName} 已上传，发布后 App 才会收到更新`);
    showUpload.value = false;
    await load();
  }
}

async function runPublish(row: AppReleaseView) {
  const res = await publishAppRelease(row.id);
  if (res.error) return;
  message.success(`v${row.versionName} 已发布`);
  await load();
}

async function runUnpublish(row: AppReleaseView) {
  const res = await unpublishAppRelease(row.id);
  if (res.error) return;
  message.success(`v${row.versionName} 已下线`);
  await load();
}

async function remove(row: AppReleaseView) {
  const res = await deleteAppRelease(row.id);
  if (res.error) return;
  message.success('已删除');
  await load();
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NCard :bordered="false" class="card-wrapper">
      <NAlert type="info" :bordered="false" class="mb-16px">
        上传新版 APK 并发布后，App 打开会自动检查更新，用户可在“我的 → 应用更新”中手动检查；App 内直接下载并调起安装。
        同一时间只有一个已发布版本，发布新版本会自动下线旧版本。请确保 APK 的 versionCode 大于旧版本。
      </NAlert>

      <div class="mb-16px flex flex-wrap items-center gap-12px">
        <NButton @click="load">刷新</NButton>
        <div class="flex-1"></div>
        <NButton type="primary" :disabled="!has('system:app:upload')" @click="openUpload">上传新版本</NButton>
      </div>

      <NDataTable
        :columns="columns"
        :data="pagedRows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        :scroll-x="1300"
      />

      <div class="mt-16px flex justify-end">
        <NPagination
          :page="query.current"
          :page-size="query.size"
          :item-count="rows.length"
          :page-sizes="[10, 20, 50]"
          show-size-picker
          @update:page="onPage"
          @update:page-size="onPageSize"
        />
      </div>
    </NCard>

    <NModal
      v-model:show="showUpload"
      preset="card"
      title="上传新版本 APK"
      style="width: 620px"
      :mask-closable="!uploading"
    >
      <NForm label-placement="left" label-width="110">
        <NFormItem label="安装包" required>
          <div class="w-full">
            <NUpload
              :default-upload="false"
              :max="1"
              accept=".apk"
              :file-list="uploadFiles"
              @change="onFileChange"
            >
              <NButton>选择 APK 文件</NButton>
            </NUpload>
            <div v-if="apkFile" class="mt-8px text-12px text-#666">
              已选择：{{ apkFile.name }}（{{ sizeText(apkFile.size) }}）
            </div>
          </div>
        </NFormItem>
        <NFormItem label="版本号" required>
          <NInputNumber
            v-model:value="form.versionCode"
            class="w-full"
            :min="1"
            placeholder="整数，必须大于 App 当前 versionCode"
          />
        </NFormItem>
        <NFormItem label="版本名称" required>
          <NInput v-model:value="form.versionName" placeholder="例如 1.0.1" />
        </NFormItem>
        <NFormItem label="更新说明">
          <NInput
            v-model:value="form.notes"
            type="textarea"
            :rows="4"
            placeholder="展示给用户的更新内容，例如：修复考勤补卡问题，优化页面样式"
          />
        </NFormItem>
        <NFormItem label="强制更新">
          <div class="flex items-center gap-8px">
            <NSwitch v-model:value="form.force" />
            <span class="text-12px text-#999">开启后旧版本 App 必须更新才能继续使用</span>
          </div>
        </NFormItem>
        <NFormItem label="上传后发布">
          <div class="flex items-center gap-8px">
            <NSwitch v-model:value="form.publish" />
            <span class="text-12px text-#999">关闭则仅保存，需在列表中手动点击发布</span>
          </div>
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton :disabled="uploading" @click="showUpload = false">取消</NButton>
          <NButton type="primary" :loading="uploading" @click="submitUpload">上传</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
