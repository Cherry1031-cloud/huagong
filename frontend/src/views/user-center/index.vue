<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useMessage } from 'naive-ui';
import { prepareCreationOptions, serializeRegistrationCredential } from '@/utils/webauthn';
import {
  changePassword,
  fetchMfaDisable,
  fetchMfaEnable,
  fetchMfaRegenerateRecoveryCodes,
  fetchMfaSetup,
  fetchMfaStatus,
  fetchProfile,
  fetchWebAuthnCredentials,
  fetchWebAuthnRegisterOptions,
  deleteWebAuthnCredential,
  updateProfile,
  verifyWebAuthnRegister
} from '@/service/api';
import type { Profile, WebAuthnCredential } from '@/service/api';
import { useAuthStore } from '@/store/modules/auth';

defineOptions({
  name: 'UserCenter'
});

const message = useMessage();
const router = useRouter();
const route = useRoute();
const authStore = useAuthStore();

const loading = ref(true);
const profile = ref<Profile | null>(null);
const editVisible = ref(false);
const profileSaving = ref(false);
const profileForm = reactive({
  realName: '',
  nickname: '',
  phone: '',
  email: ''
});

const form = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
});
const saving = ref(false);

const mfa = ref<Api.Auth.MfaStatus | null>(null);
const mfaLoading = ref(false);

const setupVisible = ref(false);
const setup = ref<Api.Auth.MfaSetup | null>(null);
const setupCode = ref('');
const setupPassword = ref('');
const setupSaving = ref(false);

const recoveryVisible = ref(false);
const recoveryCodes = ref<string[]>([]);

const disableVisible = ref(false);
const disableForm = reactive({ password: '', code: '' });
const disableSaving = ref(false);

const regenVisible = ref(false);
const regenCode = ref('');
const regenSaving = ref(false);

const passkeys = ref<WebAuthnCredential[]>([]);
const passkeyLoading = ref(false);

async function load() {
  loading.value = true;
  const { data, error } = await fetchProfile();
  if (!error && data) {
    profile.value = data;
  }
  loading.value = false;
}

function openEditProfile() {
  profileForm.realName = profile.value?.realName || '';
  profileForm.nickname = profile.value?.nickname || '';
  profileForm.phone = profile.value?.phone || '';
  profileForm.email = profile.value?.email || '';
  editVisible.value = true;
}

async function submitProfile() {
  profileSaving.value = true;
  const res = await updateProfile({
    realName: profileForm.realName || null,
    nickname: profileForm.nickname || null,
    phone: profileForm.phone || null,
    email: profileForm.email || null
  });
  profileSaving.value = false;
  if (res.error || !res.data) {
    return;
  }
  profile.value = res.data;
  editVisible.value = false;
  message.success('资料已更新');
}

async function loadMfa() {
  mfaLoading.value = true;
  const { data, error } = await fetchMfaStatus();
  if (!error && data) {
    mfa.value = data;
  }
  mfaLoading.value = false;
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

async function startSetup() {
  setupCode.value = '';
  setupPassword.value = '';
  const { data, error } = await fetchMfaSetup();
  if (error || !data) {
    return;
  }
  setup.value = data;
  setupVisible.value = true;
}

function cancelSetup() {
  setupVisible.value = false;
  setup.value = null;
  setupCode.value = '';
  setupPassword.value = '';
}

async function confirmEnable() {
  if (!/^\s*\d{6}\s*$/.test(setupCode.value)) {
    message.warning('请输入 6 位动态验证码');
    return;
  }
  if (!setupPassword.value) {
    message.warning('请输入当前登录密码');
    return;
  }
  setupSaving.value = true;
  const { data, error } = await fetchMfaEnable(setupCode.value.trim(), setupPassword.value);
  setupSaving.value = false;
  if (error || !data) {
    return;
  }
  setupVisible.value = false;
  setup.value = null;
  setupPassword.value = '';
  recoveryCodes.value = data.codes;
  recoveryVisible.value = true;
  message.success('两步验证已启用');
  await loadMfa();
}

async function confirmDisable() {
  if (!disableForm.password || !disableForm.code) {
    message.warning('请输入密码和动态验证码');
    return;
  }
  disableSaving.value = true;
  const { error } = await fetchMfaDisable(disableForm.password, disableForm.code.trim());
  disableSaving.value = false;
  if (error) {
    return;
  }
  disableVisible.value = false;
  disableForm.password = '';
  disableForm.code = '';
  message.success('两步验证已关闭');
  await loadMfa();
}

async function confirmRegenerate() {
  if (!/^\s*\d{6}\s*$/.test(regenCode.value)) {
    message.warning('请输入 6 位动态验证码');
    return;
  }
  regenSaving.value = true;
  const { data, error } = await fetchMfaRegenerateRecoveryCodes(regenCode.value.trim());
  regenSaving.value = false;
  if (error || !data) {
    return;
  }
  regenVisible.value = false;
  regenCode.value = '';
  recoveryCodes.value = data.codes;
  recoveryVisible.value = true;
  await loadMfa();
}

async function loadPasskeys() {
  const { data, error } = await fetchWebAuthnCredentials();
  if (!error && data) {
    passkeys.value = data;
  }
}

async function addPasskey() {
  if (!window.PublicKeyCredential) {
    message.warning('当前浏览器不支持 Passkey');
    return;
  }
  passkeyLoading.value = true;
  try {
    const { data, error } = await fetchWebAuthnRegisterOptions();
    if (error || !data) return;
    const credential = await navigator.credentials.create({
      publicKey: prepareCreationOptions(data.publicKey)
    });
    if (!credential) return;
    const result = await verifyWebAuthnRegister(
      data.challengeId,
      serializeRegistrationCredential(credential as PublicKeyCredential),
      `Passkey ${passkeys.value.length + 1}`
    );
    if (result.error) return;
    message.success('Passkey 已添加');
    await loadPasskeys();
  } catch {
    message.error('Passkey 添加失败或已取消');
  } finally {
    passkeyLoading.value = false;
  }
}

async function removePasskey(row: WebAuthnCredential) {
  const { error } = await deleteWebAuthnCredential(row.id);
  if (error) return;
  message.success('Passkey 已删除');
  await loadPasskeys();
}

async function copy(text: string) {
  try {
    await navigator.clipboard.writeText(text);
    message.success('已复制');
  } catch {
    message.error('复制失败，请手动选择复制');
  }
}

onMounted(async () => {
  load();
  loadPasskeys();
  await loadMfa();
  if (route.query.mfa === '1' && !mfa.value?.enabled) {
    message.warning('当前租户要求启用两步验证，请完成绑定');
    await startSetup();
  }
});
</script>

<template>
  <div class="p-16px">
    <NGrid :x-gap="16" :y-gap="16" responsive="screen" item-responsive>
      <NGi span="24 m:14">
        <NCard title="个人中心" :bordered="false" class="card-wrapper">
          <template #header-extra>
            <NButton size="small" @click="openEditProfile">编辑资料</NButton>
          </template>
          <NSpin :show="loading">
            <NDescriptions :column="2" label-placement="left" bordered>
              <NDescriptionsItem label="用户名">{{ profile?.username || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="姓名">{{ profile?.realName || '-' }}</NDescriptionsItem>
              <NDescriptionsItem label="昵称">{{ profile?.nickname || '-' }}</NDescriptionsItem>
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
          <NForm label-placement="left" label-width="110">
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

      <NGi span="24">
        <NCard title="两步验证（2FA）" :bordered="false" class="card-wrapper">
          <NAlert v-if="route.query.mfa === '1' && !mfa?.enabled" type="warning" :bordered="false" class="mb-12px">
            当前租户强制要求启用两步验证，未完成绑定前无法使用业务功能。
          </NAlert>
          <NSpin :show="mfaLoading">
            <div class="flex flex-wrap items-center justify-between gap-12px">
              <div>
                <div class="mb-6px flex items-center gap-8px">
                  <NTag :type="mfa?.enabled ? 'success' : 'default'" size="small">
                    {{ mfa?.enabled ? '已启用' : '未启用' }}
                  </NTag>
                  <span v-if="mfa?.enabled" class="text-12px text-#999">
                    剩余恢复码 {{ mfa.recoveryCodesRemaining }} 个
                  </span>
                </div>
                <p class="m-0 text-13px text-#666">
                  启用后登录需要额外输入身份验证器中的动态验证码，可显著降低密码泄露风险。
                </p>
              </div>
              <NSpace>
                <template v-if="mfa?.enabled">
                  <NButton
                    @click="
                      regenCode = '';
                      regenVisible = true;
                    "
                  >
                    重新生成恢复码
                  </NButton>
                  <NButton type="error" ghost @click="disableVisible = true">关闭两步验证</NButton>
                </template>
                <NButton v-else type="primary" @click="startSetup">启用两步验证</NButton>
              </NSpace>
            </div>
          </NSpin>
        </NCard>
      </NGi>

      <NGi span="24">
        <NCard title="Passkey（无密码登录）" :bordered="false" class="card-wrapper">
          <div class="mb-12px flex flex-wrap items-center justify-between gap-12px">
            <p class="m-0 text-13px text-#666">添加后可使用系统指纹、面容或安全密钥直接登录，无需输入密码。</p>
            <NButton type="primary" :loading="passkeyLoading" @click="addPasskey">添加 Passkey</NButton>
          </div>
          <NList v-if="passkeys.length" bordered>
            <NListItem v-for="item in passkeys" :key="item.id">
              <NSpace justify="space-between" align="center">
                <div>
                  <div class="text-14px">{{ item.name }}</div>
                  <div class="text-12px text-#999">
                    添加于 {{ (item.createdAt || '').replace('T', ' ').slice(0, 19) }}
                    <span v-if="item.lastUsedAt">· 最近使用 {{ item.lastUsedAt.replace('T', ' ').slice(0, 19) }}</span>
                  </div>
                </div>
                <NPopconfirm @positive-click="removePasskey(item)">
                  <template #trigger>
                    <NButton size="small" type="error" ghost>删除</NButton>
                  </template>
                  确认删除该 Passkey？
                </NPopconfirm>
              </NSpace>
            </NListItem>
          </NList>
          <NEmpty v-else description="尚未添加 Passkey" />
        </NCard>
      </NGi>
    </NGrid>

    <NModal
      v-model:show="setupVisible"
      preset="card"
      title="启用两步验证"
      class="w-440px max-w-92vw"
      :mask-closable="false"
      :closable="!setupSaving"
    >
      <div v-if="setup" class="flex flex-col items-center">
        <img :src="setup.qrCode" alt="两步验证二维码" class="h-200px w-200px" />
        <p class="mb-8px mt-12px text-13px text-#666">使用 Google Authenticator、Microsoft Authenticator 等扫码</p>
        <p class="m-0 flex flex-wrap items-center justify-center gap-6px text-13px text-#666">
          无法扫码？手动输入密钥：
          <code class="rounded bg-#f5f5f5 px-6px py-2px text-#333">{{ setup.secret }}</code>
          <NButton text type="primary" size="tiny" @click="copy(setup.secret)">复制</NButton>
        </p>
        <NInput
          v-model:value="setupCode"
          class="mt-16px"
          maxlength="6"
          placeholder="输入 6 位动态码完成绑定"
          @keyup.enter="confirmEnable"
        />
        <NInput
          v-model:value="setupPassword"
          class="mt-8px"
          type="password"
          show-password-on="click"
          placeholder="当前登录密码（用于确认身份）"
          @keyup.enter="confirmEnable"
        />
      </div>
      <template #footer>
        <NSpace justify="end">
          <NButton :disabled="setupSaving" @click="cancelSetup">取消</NButton>
          <NButton type="primary" :loading="setupSaving" @click="confirmEnable">确认启用</NButton>
        </NSpace>
      </template>
    </NModal>

    <NModal
      v-model:show="recoveryVisible"
      preset="card"
      title="恢复码"
      class="w-440px max-w-92vw"
      :mask-closable="false"
    >
      <NAlert type="warning" :bordered="false" class="mb-12px">
        恢复码仅显示这一次。当无法获取动态验证码时，每个恢复码可使用一次，请妥善离线保存。
      </NAlert>
      <div class="grid grid-cols-2 gap-8px">
        <code v-for="code in recoveryCodes" :key="code" class="rounded bg-#f5f5f5 px-8px py-6px text-center">
          {{ code }}
        </code>
      </div>
      <template #footer>
        <NSpace justify="end">
          <NButton @click="copy(recoveryCodes.join('\n'))">复制全部</NButton>
          <NButton type="primary" @click="recoveryVisible = false">我已保存</NButton>
        </NSpace>
      </template>
    </NModal>

    <NModal
      v-model:show="disableVisible"
      preset="card"
      title="关闭两步验证"
      class="w-400px max-w-92vw"
      :mask-closable="false"
    >
      <NForm label-placement="left" label-width="80">
        <NFormItem label="登录密码" required>
          <NInput v-model:value="disableForm.password" type="password" show-password-on="click" />
        </NFormItem>
        <NFormItem label="动态验证码" required>
          <NInput v-model:value="disableForm.code" maxlength="6" placeholder="6 位动态码" />
        </NFormItem>
      </NForm>
      <template #footer>
        <NSpace justify="end">
          <NButton @click="disableVisible = false">取消</NButton>
          <NButton type="error" :loading="disableSaving" @click="confirmDisable">确认关闭</NButton>
        </NSpace>
      </template>
    </NModal>

    <NModal
      v-model:show="regenVisible"
      preset="card"
      title="重新生成恢复码"
      class="w-400px max-w-92vw"
      :mask-closable="false"
    >
      <p class="mt-0 text-13px text-#666">生成后旧恢复码立即失效，请输入当前动态验证码。</p>
      <NInput v-model:value="regenCode" maxlength="6" placeholder="6 位动态码" @keyup.enter="confirmRegenerate" />
      <template #footer>
        <NSpace justify="end">
          <NButton @click="regenVisible = false">取消</NButton>
          <NButton type="primary" :loading="regenSaving" @click="confirmRegenerate">生成</NButton>
        </NSpace>
      </template>
    </NModal>

    <NModal v-model:show="editVisible" preset="card" title="编辑资料" class="w-420px max-w-92vw">
      <NForm label-placement="top">
        <NFormItem label="姓名">
          <NInput v-model:value="profileForm.realName" maxlength="100" />
        </NFormItem>
        <NFormItem label="昵称">
          <NInput v-model:value="profileForm.nickname" maxlength="100" />
        </NFormItem>
        <NFormItem label="手机号">
          <NInput v-model:value="profileForm.phone" maxlength="32" />
        </NFormItem>
        <NFormItem label="邮箱">
          <NInput v-model:value="profileForm.email" maxlength="128" placeholder="name@example.com" />
        </NFormItem>
      </NForm>
      <template #footer>
        <NSpace justify="end">
          <NButton @click="editVisible = false">取消</NButton>
          <NButton type="primary" :loading="profileSaving" @click="submitProfile">保存</NButton>
        </NSpace>
      </template>
    </NModal>
  </div>
</template>
