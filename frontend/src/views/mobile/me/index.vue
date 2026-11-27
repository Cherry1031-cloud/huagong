<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { fetchMyPayrolls, fetchProfile, updateProfile } from '@/service/api';
import type { PayrollView, Profile } from '@/service/api';
import { useAuthStore } from '@/store/modules/auth';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileMe'
});

const authStore = useAuthStore();
const router = useRouter();
const loading = ref(false);
const profile = ref<Profile | null>(null);
const payrolls = ref<PayrollView[]>([]);
const payrollTotal = ref(0);
const payrollCurrent = ref(1);

const editVisible = ref(false);
const saving = ref(false);
const form = reactive({ realName: '', nickname: '', phone: '', email: '' });

const displayName = computed(() => profile.value?.realName || profile.value?.nickname || profile.value?.username || '');

const payrollStatusLabels: Record<string, string> = { DRAFT: '待发放', PAID: '已发放' };

function money(value: number | null | undefined) {
  return Number(value || 0).toFixed(2);
}

async function load() {
  loading.value = true;
  const [profileRes, payrollRes] = await Promise.all([fetchProfile(), fetchMyPayrolls({ current: 1, size: 12 })]);
  loading.value = false;
  if (!profileRes.error && profileRes.data) profile.value = profileRes.data;
  if (!payrollRes.error && payrollRes.data) {
    payrolls.value = payrollRes.data.records;
    payrollTotal.value = payrollRes.data.total;
  }
}

function openEdit() {
  form.realName = profile.value?.realName || '';
  form.nickname = profile.value?.nickname || '';
  form.phone = profile.value?.phone || '';
  form.email = profile.value?.email || '';
  editVisible.value = true;
}

async function submit() {
  saving.value = true;
  const res = await updateProfile({
    realName: form.realName || null,
    nickname: form.nickname || null,
    phone: form.phone || null,
    email: form.email || null
  });
  saving.value = false;
  if (res.error || !res.data) return;
  profile.value = res.data;
  editVisible.value = false;
  window.$message?.success('资料已更新');
}

async function loadMorePayrolls() {
  if (payrolls.value.length >= payrollTotal.value) return;
  payrollCurrent.value += 1;
  const { data } = await fetchMyPayrolls({ current: payrollCurrent.value, size: 12 });
  if (data) payrolls.value = [...payrolls.value, ...data.records];
}

async function logout() {
  await authStore.resetStore();
}

onMounted(load);
</script>

<template>
  <MobileShell title="我的">
    <NSpin :show="loading">
      <div class="rounded-12px bg-gradient-to-r from-blue-600 to-blue-500 p-18px text-white">
        <div class="flex items-center gap-12px">
          <div class="flex h-46px w-46px items-center justify-center rounded-full bg-white/20 text-18px font-600">
            {{ displayName.slice(0, 1) || '?' }}
          </div>
          <div class="min-w-0">
            <div class="truncate text-16px font-600">{{ displayName || '-' }}</div>
            <div class="mt-2px text-11px text-white/80">
              {{ profile?.username }} · {{ profile?.deptName || '未分配部门' }} ·
              {{ profile?.postName || '未分配岗位' }}
            </div>
          </div>
        </div>
      </div>

      <div class="mt-10px rounded-10px bg-white p-14px shadow-sm">
        <div class="flex items-center justify-between text-13px">
          <span class="text-gray-500">手机号</span>
          <span>{{ profile?.phone || '-' }}</span>
        </div>
        <div class="mt-8px flex items-center justify-between text-13px">
          <span class="text-gray-500">邮箱</span>
          <span class="truncate pl-12px">{{ profile?.email || '-' }}</span>
        </div>
        <div class="mt-8px flex items-center justify-between text-13px">
          <span class="text-gray-500">角色</span>
          <span class="truncate pl-12px">{{ (profile?.roles || []).map(item => item.name).join('、') || '-' }}</span>
        </div>
        <NButton class="mt-12px" block secondary @click="openEdit">编辑资料</NButton>
      </div>

      <div class="mt-10px grid grid-cols-2 gap-8px">
        <NButton block type="primary" ghost @click="router.push('/m/attendance')">考勤打卡</NButton>
        <NButton block type="primary" ghost @click="router.push('/m/leave')">请假</NButton>
      </div>

      <div class="mb-8px mt-18px flex items-center justify-between">
        <span class="text-15px font-500">我的工资条</span>
        <span class="text-11px text-gray-400">{{ payrollTotal }} 条</span>
      </div>
      <div v-if="payrolls.length" class="flex flex-col gap-8px">
        <div v-for="item in payrolls" :key="item.id" class="rounded-10px bg-white p-14px shadow-sm">
          <div class="flex items-center justify-between">
            <span class="text-14px font-500">{{ item.period }}</span>
            <NTag size="small" :type="item.status === 'PAID' ? 'success' : 'warning'">
              {{ payrollStatusLabels[item.status] || item.status }}
            </NTag>
          </div>
          <div class="mt-8px flex items-end justify-between">
            <div class="text-11px text-gray-400">
              基本 ¥{{ money(item.baseSalary) }} · 提成 ¥{{ money(item.commissionAmount) }} · 个税 ¥{{
                money(item.incomeTax)
              }}
            </div>
            <div class="text-16px font-600 text-blue-600">¥{{ money(item.netAmount) }}</div>
          </div>
        </div>
        <NButton v-if="payrolls.length < payrollTotal" block secondary @click="loadMorePayrolls">加载更多</NButton>
      </div>
      <div v-else-if="!loading" class="rounded-10px bg-white p-20px text-center text-13px text-gray-400">
        暂无工资条
      </div>

      <div class="mt-18px">
        <NButton block type="error" ghost @click="logout">退出登录</NButton>
      </div>
    </NSpin>

    <NModal v-model:show="editVisible" preset="card" title="编辑资料" class="w-92vw max-w-420px">
      <NForm label-placement="top">
        <NFormItem label="姓名"><NInput v-model:value="form.realName" maxlength="100" /></NFormItem>
        <NFormItem label="昵称"><NInput v-model:value="form.nickname" maxlength="100" /></NFormItem>
        <NFormItem label="手机号"><NInput v-model:value="form.phone" maxlength="32" /></NFormItem>
        <NFormItem label="邮箱"><NInput v-model:value="form.email" maxlength="128" /></NFormItem>
      </NForm>
      <template #footer>
        <div class="flex justify-end gap-8px">
          <NButton @click="editVisible = false">取消</NButton>
          <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
        </div>
      </template>
    </NModal>
  </MobileShell>
</template>
