<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, SelectOption, TreeOption } from 'naive-ui';
import { createMenu, deleteMenu, fetchMenuTree, updateMenu } from '@/service/api';
import type { MenuNode, MenuPayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemMenu'
});

const message = useMessage();
const { has } = usePermission();
const rbacWritable = import.meta.env.VITE_LEGACY_RBAC_WRITE_ENABLED !== 'N';

const loading = ref(false);
const rows = ref<MenuNode[]>([]);
const parentOptions = ref<TreeOption[]>([]);

const typeLabels: Record<string, string> = {
  M: '目录',
  C: '菜单',
  F: '按钮'
};

const typeOptions: SelectOption[] = [
  { label: '目录', value: 'M' },
  { label: '菜单', value: 'C' },
  { label: '按钮', value: 'F' }
];

const statusOptions: SelectOption[] = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];

const flagOptions: SelectOption[] = [
  { label: '是', value: 1 },
  { label: '否', value: 0 }
];

function toOptions(nodes: MenuNode[]): TreeOption[] {
  return nodes.map(node => ({
    label: node.title,
    key: node.id,
    children: node.children?.length ? toOptions(node.children) : undefined
  }));
}

const columns: DataTableColumns<MenuNode> = [
  { title: '名称', key: 'title', minWidth: 160 },
  {
    title: '类型',
    key: 'type',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.type === 'M' ? 'info' : row.type === 'C' ? 'success' : 'default' },
        { default: () => typeLabels[row.type] || row.type }
      )
  },
  { title: '路由名', key: 'routeName', minWidth: 140 },
  { title: '路径', key: 'path', minWidth: 150 },
  { title: '组件', key: 'component', minWidth: 180 },
  { title: '权限标识', key: 'permission', minWidth: 160 },
  { title: '排序', key: 'sort', width: 80 },
  {
    title: '状态',
    key: 'status',
    width: 90,
    render: row =>
      h(
        NTag,
        { size: 'small', type: row.status === 1 ? 'success' : 'error' },
        { default: () => (row.status === 1 ? '正常' : '停用') }
      )
  },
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
                disabled: !rbacWritable || !has('system:menu:update'),
                onClick: () => openEdit(row)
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
                    { size: 'small', type: 'error', ghost: true, disabled: !rbacWritable },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该菜单？'
              }
            )
          ]
        }
      )
  }
];

interface MenuForm {
  id: string;
  parentId: string;
  routeName: string;
  title: string;
  type: string;
  path: string;
  component: string;
  permission: string;
  icon: string;
  sort: number;
  visible: number;
  keepAlive: number;
  constant: number;
  status: number;
}

function emptyForm(): MenuForm {
  return {
    id: '',
    parentId: '1000',
    routeName: '',
    title: '',
    type: 'C',
    path: '',
    component: '',
    permission: '',
    icon: '',
    sort: 0,
    visible: 1,
    keepAlive: 1,
    constant: 0,
    status: 1
  };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<MenuForm>(emptyForm());

async function load() {
  loading.value = true;
  const { data, error } = await fetchMenuTree();
  if (!error && data) {
    rows.value = data;
    parentOptions.value = [{ label: '顶级菜单', key: '0' }, ...toOptions(data)];
  }
  loading.value = false;
}

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: MenuNode) {
  Object.assign(form, {
    id: row.id,
    parentId: row.parentId,
    routeName: row.routeName,
    title: row.title,
    type: row.type,
    path: row.path || '',
    component: row.component || '',
    permission: row.permission || '',
    icon: row.icon || '',
    sort: row.sort,
    visible: row.visible,
    keepAlive: row.keepAlive,
    constant: row.constant,
    status: row.status
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.routeName || !form.title) {
    message.error('路由名和标题必填');
    return;
  }
  saving.value = true;
  const payload: MenuPayload = {
    parentId: form.parentId || '0',
    routeName: form.routeName,
    title: form.title,
    type: form.type,
    path: form.path || '',
    component: form.component || '',
    permission: form.permission || null,
    icon: form.icon || null,
    sort: form.sort,
    visible: form.visible,
    keepAlive: form.keepAlive,
    constant: form.constant,
    status: form.status
  };
  const res = editing.value ? await updateMenu(form.id, payload) : await createMenu(payload);
  saving.value = false;
  if (res.error) {
    return;
  }
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: MenuNode) {
  const res = await deleteMenu(row.id);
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
      <div class="mb-16px flex items-center justify-between">
        <div class="text-16px font-500">菜单与按钮权限</div>
        <div class="flex gap-12px">
          <NButton @click="load">刷新</NButton>
          <NButton type="primary" :disabled="!rbacWritable" @click="openCreate">新增菜单</NButton>
        </div>
      </div>
      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        default-expand-all
        :scroll-x="1300"
      />
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑菜单' : '新增菜单'" style="width: 680px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="上级菜单">
          <NTreeSelect v-model:value="form.parentId" :options="parentOptions" />
        </NFormItem>
        <NFormItem label="类型" required>
          <NSelect v-model:value="form.type" :options="typeOptions" />
        </NFormItem>
        <NFormItem label="路由名" required>
          <NInput v-model:value="form.routeName" placeholder="如 system_user" />
        </NFormItem>
        <NFormItem label="标题" required>
          <NInput v-model:value="form.title" />
        </NFormItem>
        <NFormItem v-if="form.type !== 'F'" label="路径">
          <NInput v-model:value="form.path" placeholder="/system/user" />
        </NFormItem>
        <NFormItem v-if="form.type !== 'F'" label="组件">
          <NInput v-model:value="form.component" placeholder="view.manage_user 或 layout.base" />
        </NFormItem>
        <NFormItem v-if="form.type !== 'M'" label="权限标识">
          <NInput v-model:value="form.permission" placeholder="system:user:query" />
        </NFormItem>
        <NFormItem label="图标">
          <NInput v-model:value="form.icon" placeholder="carbon:settings" />
        </NFormItem>
        <NFormItem label="排序">
          <NInputNumber v-model:value="form.sort" :min="0" class="w-full" />
        </NFormItem>
        <NFormItem label="显示">
          <NSelect v-model:value="form.visible" :options="flagOptions" />
        </NFormItem>
        <NFormItem label="缓存">
          <NSelect v-model:value="form.keepAlive" :options="flagOptions" />
        </NFormItem>
        <NFormItem label="常量路由">
          <NSelect v-model:value="form.constant" :options="flagOptions" />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect v-model:value="form.status" :options="statusOptions" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" :disabled="!rbacWritable" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
