import { ref } from 'vue';
import { defineStore } from 'pinia';
import { fetchTenantBranding } from '@/service/api';
import { SetupStoreId } from '@/enum';

/**
 * Tenant white-label branding. Resolved by tenant code or request host before
 * login; empty values fall back to the built-in 山东宇硕化工有限公司 branding.
 */
export const useBrandingStore = defineStore(SetupStoreId.Branding, () => {
  const tenantCode = ref('');
  const name = ref('');
  const logoUrl = ref('');
  const themeColor = ref('');

  async function load(code?: string) {
    const { data, error } = await fetchTenantBranding(code);
    if (error || !data) {
      return;
    }
    tenantCode.value = data.code || '';
    // The platform tenant keeps the built-in 山东宇硕化工有限公司 branding.
    name.value = data.code === 'default' ? '' : data.name || '';
    logoUrl.value = data.code === 'default' ? '' : data.logoUrl || '';
    themeColor.value = data.code === 'default' ? '' : data.themeColor || '';
  }

  return {
    tenantCode,
    name,
    logoUrl,
    themeColor,
    load
  };
});
