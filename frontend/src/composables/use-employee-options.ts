import { ref } from 'vue';
import type { SelectOption } from 'naive-ui';
import { fetchEmployeeOptions as fetchEmployeeOptionList } from '@/service/api';

/** Shared employee filter options for list pages. */
export function useEmployeeOptions() {
  const employeeOptions = ref<SelectOption[]>([]);

  async function loadEmployeeOptions() {
    const { data, error } = await fetchEmployeeOptionList();
    if (!error && data) {
      employeeOptions.value = data.map(item => ({
        label: `${item.name}（${item.employeeNo}）`,
        value: item.id
      }));
    }
  }

  return { employeeOptions, loadEmployeeOptions };
}
