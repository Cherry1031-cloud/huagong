<script setup lang="ts">
import { h, onMounted, reactive, ref } from 'vue';
import { NButton, NPopconfirm, NSpace, NTag, useMessage } from 'naive-ui';
import type { DataTableColumns, TreeSelectOption } from 'naive-ui';
import { createDept, deleteDept, fetchDeptTree, updateDept } from '@/service/api';
import type { DeptNode, DeptPayload } from '@/service/api';
import { usePermission } from '@/composables/use-permission';

defineOptions({
  name: 'SystemDept'
});

const message = useMessage();
const { has } = usePermission();

const loading = ref(false);
const rows = ref<DeptNode[]>([]);

const statusOptions = [
  { label: '正常', value: 1 },
  { label: '停用', value: 0 }
];

function toOptions(nodes: DeptNode[]): TreeSelectOption[] {
  return nodes.map(node => ({
    label: node.name,
    key: node.id,
    children: node.children?.length ? toOptions(node.children) : undefined
  }));
}

const columns: DataTableColumns<DeptNode> = [
  { title: '部门名称', key: 'name', minWidth: 200 },
  { title: '编码', key: 'code', minWidth: 120 },
  { title: '负责人', key: 'leader', minWidth: 100 },
  { title: '电话', key: 'phone', minWidth: 130 },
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
                onClick: () => openEdit(row),
                disabled: !has('system:dept:update')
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
                    { size: 'small', type: 'error', ghost: true, disabled: !has('system:dept:delete') },
                    { default: () => '删除' }
                  ),
                default: () => '确认删除该部门？'
              }
            )
          ]
        }
      )
  }
];

interface DeptForm {
  id: string;
  parentId: string;
  name: string;
  code: string;
  leader: string;
  phone: string;
  sort: number;
  status: number;
}

function emptyForm(): DeptForm {
  return { id: '', parentId: '100', name: '', code: '', leader: '', phone: '', sort: 0, status: 1 };
}

const showModal = ref(false);
const editing = ref(false);
const saving = ref(false);
const form = reactive<DeptForm>(emptyForm());
const deptOptions = ref<TreeSelectOption[]>([]);

async function load() {
  loading.value = true;
  const { data, error } = await fetchDeptTree();
  if (!error && data) {
    rows.value = data;
    deptOptions.value = [{ label: '顶级部门', key: '0' }, ...toOptions(data)];
  }
  loading.value = false;
}

function openCreate() {
  Object.assign(form, emptyForm());
  editing.value = false;
  showModal.value = true;
}

function openEdit(row: DeptNode) {
  Object.assign(form, {
    id: row.id,
    parentId: row.parentId,
    name: row.name,
    code: row.code,
    leader: row.leader || '',
    phone: row.phone || '',
    sort: row.sort,
    status: row.status
  });
  editing.value = true;
  showModal.value = true;
}

async function submit() {
  if (!form.name || !form.code) {
    message.error('部门名称和编码必填');
    return;
  }
  saving.value = true;
  const payload: DeptPayload = {
    parentId: form.parentId || '0',
    name: form.name,
    code: form.code,
    leader: form.leader || null,
    phone: form.phone || null,
    sort: form.sort,
    status: form.status
  };
  const res = editing.value ? await updateDept(form.id, payload) : await createDept(payload);
  saving.value = false;
  if (res.error) {
    return;
  }
  message.success('保存成功');
  showModal.value = false;
  await load();
}

async function remove(row: DeptNode) {
  const res = await deleteDept(row.id);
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
        <div class="text-16px font-500">组织架构</div>
        <div class="flex gap-12px">
          <NButton @click="load">刷新</NButton>
          <NButton type="primary" @click="openCreate">新增部门</NButton>
        </div>
      </div>

      <NDataTable
        :columns="columns"
        :data="rows"
        :loading="loading"
        :row-key="row => row.id"
        :pagination="false"
        default-expand-all
        :scroll-x="900"
      />
    </NCard>

    <NModal v-model:show="showModal" preset="card" :title="editing ? '编辑部门' : '新增部门'" style="width: 520px">
      <NForm label-placement="left" label-width="110">
        <NFormItem label="上级部门">
          <NTreeSelect v-model:value="form.parentId" :options="deptOptions" />
        </NFormItem>
        <NFormItem label="部门名称" required>
          <NInput v-model:value="form.name" />
        </NFormItem>
        <NFormItem label="部门编码" required>
          <NInput v-model:value="form.code" />
        </NFormItem>
        <NFormItem label="负责人">
          <NInput v-model:value="form.leader" />
        </NFormItem>
        <NFormItem label="电话">
          <NInput v-model:value="form.phone" />
        </NFormItem>
        <NFormItem label="排序">
          <NInputNumber v-model:value="form.sort" :min="0" class="w-full" />
        </NFormItem>
        <NFormItem label="状态">
          <NSelect v-model:value="form.status" :options="statusOptions" />
        </NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-12px">
          <NButton @click="showModal = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </div>
</template>
