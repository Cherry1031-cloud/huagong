import { ref } from 'vue';
import type { SelectOption } from 'naive-ui';
import { fetchEmployeePage } from '@/service/api';

/** Shared employee filter options for list pages. */
export function useEmployeeOptions() {
  const employeeOptions = ref<SelectOption[]>([]);

  async function loadEmployeeOptions() {
    const { data, error } = await fetchEmployeePage({ current: 1, size: 200 });
    if (!error && data) {
      employeeOptions.value = data.records.map(item => ({
        label: `${item.name}（${item.employeeNo}）`,
        value: item.id
      }));
    }
  }

  return { employeeOptions, loadEmployeeOptions };
}
