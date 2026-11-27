<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import dayjs from 'dayjs';
import { cancelLeaveRequest, fetchLeaveTypes, fetchMyLeaveRequests, submitLeaveRequest } from '@/service/api';
import type { LeaveRequestView, LeaveType } from '@/service/api';
import MobileShell from '@/components/custom/mobile-shell.vue';

defineOptions({
  name: 'MobileLeave'
});

const types = ref<LeaveType[]>([]);
const requests = ref<LeaveRequestView[]>([]);
const total = ref(0);
const loading = ref(false);
const submitting = ref(false);

const form = reactive({
  typeId: null as string | null,
  range: null as [number, number] | null,
  halfDay: null as string | null,
  reason: ''
});

const sameDay = computed(
  () => Boolean(form.range) && dayjs(form.range![0]).format('YYYY-MM-DD') === dayjs(form.range![1]).format('YYYY-MM-DD')
);

const typeOptions = computed(() =>
  types.value.map(item => ({
    label: item.remainingDays === null ? `${item.name}（不限）` : `${item.name}（剩余 ${item.remainingDays} 天）`,
    value: item.id
  }))
);

const statusLabels: Record<string, string> = {
  PENDING: '审批中',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  CANCELLED: '已取消'
};

const statusTypes: Record<string, 'warning' | 'success' | 'error' | 'default'> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'error',
  CANCELLED: 'default'
};

async function load() {
  loading.value = true;
  const [typeRes, requestRes] = await Promise.all([fetchLeaveTypes(), fetchMyLeaveRequests({ current: 1, size: 20 })]);
  loading.value = false;
  if (!typeRes.error && typeRes.data) types.value = typeRes.data;
  if (!requestRes.error && requestRes.data) {
    requests.value = requestRes.data.records;
    total.value = requestRes.data.total;
  }
}

async function submit() {
  if (!form.typeId || !form.range) {
    window.$message?.warning('请选择请假类型和日期');
    return;
  }
  if (!form.reason.trim()) {
    window.$message?.warning('请填写请假理由');
    return;
  }
  if (form.halfDay && !sameDay.value) {
    window.$message?.warning('半天假只能选择同一天');
    return;
  }
  submitting.value = true;
  const res = await submitLeaveRequest({
    typeId: form.typeId,
    startDate: dayjs(form.range[0]).format('YYYY-MM-DD'),
    endDate: dayjs(form.range[1]).format('YYYY-MM-DD'),
    halfDay: form.halfDay,
    reason: form.reason.trim()
  });
  submitting.value = false;
  if (res.error) return;
  window.$message?.success('请假申请已提交');
  form.reason = '';
  form.range = null;
  form.halfDay = null;
  await load();
}

async function cancel(item: LeaveRequestView) {
  const res = await cancelLeaveRequest(item.id);
  if (res.error) return;
  window.$message?.success('已撤销');
  await load();
}

onMounted(load);
</script>

<template>
  <MobileShell title="请假">
    <div class="rounded-10px bg-white p-14px shadow-sm">
      <div class="mb-10px text-15px font-500">发起请假</div>
      <NSelect v-model:value="form.typeId" :options="typeOptions" placeholder="请假类型" />
      <NDatePicker
        v-model:value="form.range"
        class="mt-10px"
        type="daterange"
        clearable
        :input-read-only="true"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
      />
      <NSelect
        v-model:value="form.halfDay"
        class="mt-10px"
        clearable
        placeholder="全天（可选半天）"
        :options="[
          { label: '上午半天', value: 'AM' },
          { label: '下午半天', value: 'PM' }
        ]"
        :disabled="Boolean(form.range) && !sameDay"
      />
      <p v-if="form.range && !sameDay" class="mb-0 mt-4px text-11px text-gray-400">半天假仅支持同一天</p>
      <NInput
        v-model:value="form.reason"
        class="mt-10px"
        type="textarea"
        :rows="3"
        maxlength="500"
        show-count
        placeholder="请假理由"
      />
      <NButton class="mt-12px" block type="primary" :loading="submitting" @click="submit">提交申请</NButton>
      <p class="mb-0 mt-8px text-11px text-gray-400">请假按工作日计算；如已配置请假审批流，提交后进入审批中心。</p>
    </div>

    <div class="mb-8px mt-18px flex items-center justify-between">
      <span class="text-15px font-500">我的申请</span>
      <span class="text-11px text-gray-400">{{ total }} 条</span>
    </div>
    <NSpin :show="loading">
      <div v-if="requests.length" class="flex flex-col gap-8px">
        <div v-for="item in requests" :key="item.id" class="rounded-10px bg-white p-14px shadow-sm">
          <div class="flex items-center justify-between">
            <span class="text-14px font-500">{{ item.typeName }} · {{ item.days }} 天</span>
            <NTag size="small" :type="statusTypes[item.status] || 'default'">
              {{ statusLabels[item.status] || item.status }}
            </NTag>
          </div>
          <div class="mt-6px text-12px text-gray-500">
            {{ item.startDate }} ~ {{ item.endDate }}
            <span v-if="item.halfDay">· {{ item.halfDay === 'AM' ? '上午' : '下午' }}</span>
          </div>
          <div class="mt-4px text-12px text-gray-400">{{ item.reason }}</div>
          <div v-if="item.status === 'PENDING' || item.status === 'APPROVED'" class="mt-8px flex justify-end">
            <NButton size="tiny" tertiary type="error" @click="cancel(item)">
              {{ item.status === 'APPROVED' ? '销假' : '撤销' }}
            </NButton>
          </div>
        </div>
      </div>
      <div v-else class="rounded-10px bg-white p-20px text-center text-13px text-gray-400">暂无请假申请</div>
    </NSpin>
  </MobileShell>
</template>
