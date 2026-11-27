<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
import { $t } from '@/locales';
import { useAuthStore } from '@/store/modules/auth';
import { useFormRules, useNaiveForm } from '@/hooks/common/form';

defineOptions({
  name: 'PwdLogin'
});

const authStore = useAuthStore();
const { formRef, validate } = useNaiveForm();

interface FormModel {
  userName: string;
  password: string;
  tenantCode: string;
}

const model: FormModel = reactive({
  userName: 'admin',
  password: 'Admin@123',
  tenantCode: ''
});

const rules = computed<Record<keyof FormModel, App.Global.FormRule[]>>(() => {
  const { formRules } = useFormRules();

  return {
    userName: formRules.userName,
    password: formRules.pwd,
    tenantCode: []
  };
});

const mfaStep = ref(false);
const mfaCode = ref('');

async function handleSubmit() {
  await validate();
  const result = await authStore.login(model.userName, model.password, true, model.tenantCode || undefined);
  if (result === 'mfa') {
    mfaStep.value = true;
    mfaCode.value = '';
  }
}

async function handleVerify() {
  if (!mfaCode.value.trim()) {
    window.$message?.warning('请输入动态验证码或恢复码');
    return;
  }
  await authStore.verifyMfa(mfaCode.value.trim());
}

function backToCredentials() {
  authStore.cancelMfa();
  mfaStep.value = false;
  mfaCode.value = '';
}
</script>

<template>
  <NForm
    v-if="!mfaStep"
    ref="formRef"
    :model="model"
    :rules="rules"
    size="large"
    :show-label="false"
    @keyup.enter="handleSubmit"
  >
    <NFormItem path="userName">
      <NInput v-model:value="model.userName" :placeholder="$t('page.login.common.userNamePlaceholder')" />
    </NFormItem>
    <NFormItem path="password">
      <NInput
        v-model:value="model.password"
        type="password"
        show-password-on="click"
        :placeholder="$t('page.login.common.passwordPlaceholder')"
      />
    </NFormItem>
    <NFormItem path="tenantCode">
      <NInput v-model:value="model.tenantCode" placeholder="租户编码（默认 default）" />
    </NFormItem>
    <NSpace vertical :size="24">
      <div class="flex-y-center justify-between">
        <NCheckbox>{{ $t('page.login.pwdLogin.rememberMe') }}</NCheckbox>
      </div>
      <NButton type="primary" size="large" round block :loading="authStore.loginLoading" @click="handleSubmit">
        {{ $t('common.confirm') }}
      </NButton>
      <p class="m-0 text-center text-13px text-#999">开发账号：admin / Admin@123</p>
    </NSpace>
  </NForm>

  <div v-else>
    <NAlert type="info" :bordered="false" class="mb-16px">
      该账号已启用两步验证，请输入身份验证器中的 6 位动态码，或使用一次性的恢复码。
    </NAlert>
    <NInput
      v-model:value="mfaCode"
      size="large"
      maxlength="32"
      placeholder="6 位动态码 / XXXX-XXXX 恢复码"
      autofocus
      @keyup.enter="handleVerify"
    />
    <NSpace vertical :size="16" class="mt-20px">
      <NButton type="primary" size="large" round block :loading="authStore.loginLoading" @click="handleVerify">
        验证并登录
      </NButton>
      <NButton text block :disabled="authStore.loginLoading" @click="backToCredentials">返回重新输入账号</NButton>
    </NSpace>
  </div>
</template>

<style scoped></style>
