<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { useMessage } from 'naive-ui';
import { changePassword, fetchProfile } from '@/service/api';
import type { Profile } from '@/service/api';
import { useAuthStore } from '@/store/modules/auth';

defineOptions({
  name: 'UserCenter'
});

const message = useMessage();
const router = useRouter();
const authStore = useAuthStore();

const loading = ref(true);
const profile = ref<Profile | null>(null);

const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
});
const saving = ref(false);

async function load() {
  loading.value = true;
  const { data, error } = await fetchProfile();
  if (!error && data) {
    profile.value = data;
  }
  loading.value = false;
}

async function submit() {
  if (!form.oldPassword || form.newPassword.length < 8) {
    message.error('请填写原密码，新密码至少 8 位');
    return;
  }
  if (form.newPassword !== form.confirmPassword) {
    message.error('两次输入的新密码不一致');
    return;
  }
  saving.value = true;
  const res = await changePassword(form.oldPassword, form.newPassword);
  saving.value = false;
  if (res.error) {
    return;
  }
  message.success('密码已修改，请重新登录');
  authStore.resetStore();
  router.push({ name: 'login' });
}

onMounted(load);
</script>

<template>
  <div class="p-16px">
    <NGrid :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi span="24 m:14">
        <NCard title="个人中心" :bordered="false" class="card-wrapper">
          <NSpin :show="loading">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="用户名">{{ profile?.username || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="姓名">{{ profile?.realName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="部门">{{ profile?.deptName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="岗位">{{ profile?.postName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="手机号">{{ profile?.phone || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="邮箱">{{ profile?.email || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="角色">
                <NSpace>
                  <NTag v-for="role in profile?.roles || []" :key="role.id" size="small">
                    {{ role.name }}
                  </NTag>
                </NSpace>
              </NDescriptionsItem>
              <NDescriptionsItem label="创建时间">
                {{ (profile?.createdAt || '').replace('T', ' ').slice(0, 19) || '-' }}
              </NDescriptionsItem>
            </NDescriptions>
          </NSpin>
        </NCard>
      </NGi>

      <NGi span="24 m:10">
        <NCard title="修改密码" :bordered="false" class="card-wrapper">
          <NForm label-placement="left" label-width="90">
            <NFormItem label="原密码" required>
              <NInput v-model:value="form.oldPassword" type="password" show-password-on="click" />
            </NFormItem>
            <NFormItem label="新密码" required>
              <NInput
                v-model:value="form.newPassword"
                type="password"
                show-password-on="click"
                placeholder="至少 8 位"
              />
            </NFormItem>
            <NFormItem label="确认密码" required>
              <NInput v-model:value="form.confirmPassword" type="password" show-password-on="click" />
            </NFormItem>
          </NForm>
          <div class="flex justify-end">
            <NButton type="primary" :loading="saving" @click="submit">保存</NButton>
          </div>
          <p class="mt-12px text-12px text-#999">修改成功后当前登录会失效，需要使用新密码重新登录。</p>
        </NCard>
      </NGi>
    </NGrid>
  </div>
</template>
