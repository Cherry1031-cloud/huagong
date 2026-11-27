<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { prepareRequestOptions, serializeAssertionCredential } from '@/utils/webauthn';
import { fetchWebAuthnLoginOptions, verifyWebAuthnLogin } from '@/service/api';
import { $t } from '@/locales';
import { useAuthStore } from '@/store/modules/auth';
import { useBrandingStore } from '@/store/modules/branding';
import { useFormRules, useNaiveForm } from '@/hooks/common/form';

defineOptions({
  name: 'PwdLogin'
});

const authStore = useAuthStore();
const brandingStore = useBrandingStore();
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
const passkeyLoading = ref(false);
const rememberMe = ref(true);

onMounted(() => {
  brandingStore.load();
});

let brandingTimer: ReturnType<typeof setTimeout> | undefined;

watch(
  () => model.tenantCode,
  value => {
    clearTimeout(brandingTimer);
    brandingTimer = setTimeout(() => brandingStore.load(value.trim() || undefined), 400);
  }
);

async function handleSubmit() {
  await validate();
  await brandingStore.load(model.tenantCode || undefined);
  const result = await authStore.login(
    model.userName,
    model.password,
    true,
    model.tenantCode || undefined,
    rememberMe.value
  );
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

async function handlePasskeyLogin() {
  if (!window.PublicKeyCredential) {
    window.$message?.warning('当前浏览器不支持 Passkey');
    return;
  }
  if (!model.userName.trim()) {
    window.$message?.warning('请先输入用户名');
    return;
  }
  passkeyLoading.value = true;
  try {
    const { data, error } = await fetchWebAuthnLoginOptions(model.userName.trim(), model.tenantCode || undefined);
    if (error || !data) return;
    const credential = await navigator.credentials.get({ publicKey: prepareRequestOptions(data.publicKey) });
    if (!credential) return;
    const result = await verifyWebAuthnLogin(
      data.challengeId,
      serializeAssertionCredential(credential as PublicKeyCredential),
      rememberMe.value
    );
    if (result.error || !result.data) return;
    await authStore.finishLogin(result.data);
  } catch {
    window.$message?.error('Passkey 登录失败或已取消');
  } finally {
    passkeyLoading.value = false;
  }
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
      <NInput
        v-model:value="model.tenantCode"
        placeholder="租户编码（默认 default）"
        @blur="brandingStore.load(model.tenantCode.trim() || undefined)"
      />
    </NFormItem>
    <NSpace vertical :size="24">
      <div class="flex-y-center justify-between">
        <NCheckbox v-model:checked="rememberMe">{{ $t('page.login.pwdLogin.rememberMe') }}</NCheckbox>
      </div>
      <NButton type="primary" size="large" round block :loading="authStore.loginLoading" @click="handleSubmit">
        {{ $t('common.confirm') }}
      </NButton>
      <NButton block :loading="passkeyLoading" @click="handlePasskeyLogin">使用 Passkey 登录</NButton>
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
