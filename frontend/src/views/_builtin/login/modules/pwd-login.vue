<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue';
import { isNativeApp } from '@/utils/native-app';
import { APP_API_BASE_URL_KEY } from '@/utils/service';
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
  password: '',
  tenantCode: ''
});

const rules = computed<Record<keyof FormModel, App.Global.FormRule[]>>(() => {
  const { formRules } = useFormRules();

  return {
    userName: formRules.userName,
    password: formRules.pwd.slice(0, 1),
    tenantCode: []
  };
});

const mfaStep = ref(false);
const showTenantInput = ref(Boolean(model.tenantCode));
const mfaCode = ref('');
const passkeyLoading = ref(false);
const rememberMe = ref(true);
const passkeyAvailable = computed(
  () => typeof window !== 'undefined' && window.isSecureContext && 'PublicKeyCredential' in window
);

const storedServerUrl = (() => {
  try {
    return localStorage.getItem(APP_API_BASE_URL_KEY) || '';
  } catch {
    return '';
  }
})();
const needServer = ref(isNativeApp() && !storedServerUrl);
const serverUrlInput = ref(storedServerUrl);

function saveServer() {
  const raw = serverUrlInput.value.trim().replace(/\/+$/, '');
  if (!/^https?:\/\/.+/.test(raw)) {
    window.$message?.warning('请输入 http:// 或 https:// 开头的服务器地址');
    return;
  }
  const normalized = raw.endsWith('/api/v1') ? raw : `${raw}/api/v1`;
  localStorage.setItem(APP_API_BASE_URL_KEY, normalized);
  window.location.reload();
}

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
  try {
    await validate();
  } catch {
    return;
  }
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
  if (!window.isSecureContext || !window.PublicKeyCredential) {
    window.$message?.warning('Passkey 需要 HTTPS 或 localhost 环境');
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
  <div class="w-full">
    <div v-if="needServer" class="mb-16px">
      <NAlert type="info" :bordered="false" class="mb-12px">
        首次使用请填写服务器地址，保存后 App 会记住，下次直接进入登录。
      </NAlert>
      <NInput
        v-model:value="serverUrlInput"
        size="large"
        placeholder="例如 https://erp.example.com 或 http://192.168.1.10:8080"
        @keyup.enter="saveServer"
      />
      <NButton class="mt-12px" type="primary" size="large" round block @click="saveServer">保存并进入</NButton>
    </div>

    <NForm
      v-if="!mfaStep && !needServer"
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
      <NFormItem v-if="showTenantInput || model.tenantCode" path="tenantCode">
        <NInput
          v-model:value="model.tenantCode"
          placeholder="选填：默认自动匹配所属企业"
          clearable
          @blur="brandingStore.load(model.tenantCode.trim() || undefined)"
        />
      </NFormItem>
      <div v-if="!showTenantInput && !model.tenantCode" class="-mt-12px text-right">
        <NButton text size="small" type="primary" @click="showTenantInput = true">指定企业（租户编码）</NButton>
      </div>
      <NSpace vertical :size="24">
        <div class="flex-y-center justify-between">
          <NCheckbox v-model:checked="rememberMe">{{ $t('page.login.pwdLogin.rememberMe') }}</NCheckbox>
        </div>
        <NButton type="primary" size="large" round block :loading="authStore.loginLoading" @click="handleSubmit">
          {{ $t('common.confirm') }}
        </NButton>
        <NButton v-if="passkeyAvailable" block :loading="passkeyLoading" @click="handlePasskeyLogin">
          使用 Passkey 登录
        </NButton>
      </NSpace>
    </NForm>

    <div v-else-if="!needServer">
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
  </div>
</template>

<style scoped></style>
