import { useAuthStore } from '@/store/modules/auth';

/**
 * Button-level permission helper. `userInfo.buttons` is the effective
 * permission list returned by /auth/getUserInfo (role menus + user grants -
 * user denies). R_SUPER bypasses, matching the backend.
 */
export function usePermission() {
  const authStore = useAuthStore();

  function has(permission?: string | string[]): boolean {
    if (!permission) return true;
    if (authStore.userInfo.roles.includes('R_SUPER')) return true;
    const codes = Array.isArray(permission) ? permission : [permission];
    return codes.some(code => authStore.userInfo.buttons.includes(code));
  }

  return { has };
}
