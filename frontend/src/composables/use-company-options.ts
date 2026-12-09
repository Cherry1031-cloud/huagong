import { computed, onActivated, onBeforeUnmount, ref } from 'vue';
import type { SelectOption } from 'naive-ui';
import { onDataChanged } from '@/utils/data-refresh';
import { fetchMyCompanies } from '@/service/api';
import type { Company } from '@/service/api';

/**
 * Company choices for create/edit forms. The selector is shown when the user
 * can see more than one company (R_SUPER / R_GROUP or multi-company assignment).
 */
export function useCompanyOptions() {
  const companies = ref<Company[]>([]);
  const loading = ref(false);

  const companyOptions = computed<SelectOption[]>(() =>
    companies.value.map(item => ({ label: item.name, value: item.id }))
  );

  const showCompany = computed(() => companies.value.length > 1);

  const defaultCompanyId = computed(
    () => companies.value.find(item => item.isDefault)?.id || companies.value[0]?.id || null
  );

  async function loadCompanies() {
    loading.value = true;
    const { data, error } = await fetchMyCompanies();
    loading.value = false;
    if (!error && data) companies.value = data;
  }

  const offDataChanged = onDataChanged('company', () => {
    void loadCompanies();
  });

  onActivated(() => {
    void loadCompanies();
  });

  onBeforeUnmount(offDataChanged);

  return { companies, companyOptions, showCompany, defaultCompanyId, loading, loadCompanies };
}
