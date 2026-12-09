import { computed, reactive, ref } from 'vue';
import { useRoute } from 'vue-router';
import { defineStore } from 'pinia';
import { useLoading } from '@sa/hooks';
import { localStg } from '@/utils/storage';
import { fetchGetUserInfo, fetchLogin, fetchVerifyMfa } from '@/service/api';
import { $t } from '@/locales';
import { useRouterPush } from '@/hooks/common/router';
import { router } from '@/router';
import { SetupStoreId } from '@/enum';
import { useRouteStore } from '../route';
import { useTabStore } from '../tab';
import { clearAuthStorage, getToken } from './shared';

export const useAuthStore = defineStore(SetupStoreId.Auth, () => {
  const route = useRoute();
  const authStore = useAuthStore();
  const routeStore = useRouteStore();
  const tabStore = useTabStore();
  const { toLogin, redirectFromLogin } = useRouterPush(false);
  const { loading: loginLoading, startLoading, endLoading } = useLoading();

  const token = ref('');

  /** Short-lived challenge token returned when the account has MFA enabled */
  const mfaToken = ref('');

  const userInfo: Api.Auth.UserInfo = reactive({
    userId: '',
    userName: '',
    roles: [],
    buttons: [],
    mustChangePassword: false,
    tenantId: '',
    tenantCode: null
  });

  /** is super role in static route */
  const isStaticSuper = computed(() => {
    const { VITE_AUTH_ROUTE_MODE, VITE_STATIC_SUPER_ROLE } = import.meta.env;

    return VITE_AUTH_ROUTE_MODE === 'static' && userInfo.roles.includes(VITE_STATIC_SUPER_ROLE);
  });

  /** Is login */
  const isLogin = computed(() => Boolean(token.value));

  /** Reset auth store */
  async function resetStore() {
    recordUserId();

    clearAuthStorage();

    authStore.$reset();

    if (!route.meta.constant) {
      await toLogin();
    }

    tabStore.cacheTabs();
    routeStore.resetStore();
  }

  /** Record the user ID of the previous login session Used to compare with the current user ID on next login */
  function recordUserId() {
    if (!userInfo.userId) {
      return;
    }

    // Store current user ID locally for next login comparison
    localStg.set('lastLoginUserId', userInfo.userId);
  }

  /**
   * Check if current login user is different from previous login user If different, clear all tabs
   *
   * @returns {boolean} Whether to clear all tabs
   */
  function checkTabClear(): boolean {
    if (!userInfo.userId) {
      return false;
    }

    const lastLoginUserId = localStg.get('lastLoginUserId');

    // Clear all tabs if current user is different from previous user
    if (!lastLoginUserId || lastLoginUserId !== userInfo.userId) {
      localStg.remove('globalTabs');
      tabStore.clearTabs();

      localStg.remove('lastLoginUserId');
      return true;
    }

    localStg.remove('lastLoginUserId');
    return false;
  }

  /**
   * Login
   *
   * @param userName User name
   * @param password Password
   * @param [redirect=true] Whether to redirect after login. Default is `true`
   */
  async function login(
    userName: string,
    password: string,
    redirect = true,
    tenantCode?: string,
    rememberMe = true
  ): Promise<'ok' | 'mfa' | 'error'> {
    startLoading();

    const { data: loginToken, error } = await fetchLogin(userName, password, tenantCode, rememberMe);

    let result: 'ok' | 'mfa' | 'error' = 'error';

    if (!error && loginToken) {
      if (loginToken.mfaRequired && loginToken.mfaToken) {
        mfaToken.value = loginToken.mfaToken;
        result = 'mfa';
      } else {
        const pass = await completeLogin(loginToken, redirect);
        result = pass ? 'ok' : 'error';
      }
    }

    if (result === 'error') {
      resetStore();
    }

    endLoading();
    return result;
  }

  /** Verify the second factor and finish the pending login */
  async function verifyMfa(code: string, redirect = true): Promise<boolean> {
    if (!mfaToken.value) {
      return false;
    }

    startLoading();
    const { data: loginToken, error } = await fetchVerifyMfa(mfaToken.value, code);
    let pass = false;

    if (!error && loginToken) {
      mfaToken.value = '';
      pass = await completeLogin(loginToken, redirect);
    }

    endLoading();
    return pass;
  }

  /** Abandon the pending second-factor challenge */
  function cancelMfa() {
    mfaToken.value = '';
  }

  /** Complete a login that already obtained tokens (e.g. WebAuthn/passkey) */
  async function finishLogin(loginToken: Api.Auth.LoginToken) {
    return completeLogin(loginToken, true);
  }

  async function completeLogin(loginToken: Api.Auth.LoginToken, redirect: boolean) {
    const pass = await loginByToken(loginToken);

    if (pass) {
      if (loginToken.mfaSetupRequired) {
        await router.push({ name: 'user-center', query: { mfa: '1' } });
        window.$notification?.warning({
          title: '需要启用两步验证',
          content: '当前租户要求所有用户启用两步验证，请完成绑定后继续使用。',
          duration: 8000
        });
        return true;
      }

      // Check if the tab needs to be cleared
      const isClear = checkTabClear();
      let needRedirect = redirect;

      if (isClear) {
        // If the tab needs to be cleared,it means we don't need to redirect.
        needRedirect = false;
      }
      await redirectFromLogin(needRedirect);

      window.$notification?.success({
        title: $t('page.login.common.loginSuccess'),
        content: $t('page.login.common.welcomeBack', { userName: userInfo.userName }),
        duration: 4500
      });
    }

    return pass;
  }

  async function loginByToken(loginToken: Api.Auth.LoginToken) {
    // 1. stored in the localStorage, the later requests need it in headers
    localStg.set('token', loginToken.token);
    localStg.set('refreshToken', loginToken.refreshToken);
    localStg.set('companyId', 'ALL');

    // 2. get user info
    const pass = await getUserInfo();

    if (pass) {
      token.value = loginToken.token;

      return true;
    }

    return false;
  }

  async function getUserInfo() {
    const { data: info, error } = await fetchGetUserInfo();

    if (!error) {
      // update store
      Object.assign(userInfo, info);
      if (info.mustChangePassword) {
        window.$notification?.warning({
          title: '需要修改密码',
          content: '首次登录或密码被重置，请先到个人中心修改密码后再使用其他功能。',
          duration: 10000
        });
      }

      return true;
    }

    return false;
  }

  async function initUserInfo() {
    const maybeToken = getToken();

    if (maybeToken) {
      token.value = maybeToken;
      const pass = await getUserInfo();

      if (!pass) {
        resetStore();
      }
    }
  }

  return {
    token,
    userInfo,
    isStaticSuper,
    isLogin,
    loginLoading,
    mfaToken,
    resetStore,
    login,
    verifyMfa,
    cancelMfa,
    finishLogin,
    initUserInfo
  };
});
