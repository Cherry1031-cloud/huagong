import { ref } from 'vue';
import type { SelectOption } from 'naive-ui';
import { fetchDeptOptions } from '@/service/api';
import type { DeptNode } from '@/service/api';

function flatten(nodes: DeptNode[], level = 0, output: SelectOption[] = []): SelectOption[] {
  nodes.forEach(node => {
    output.push({ label: `${'　'.repeat(level)}${node.name}`, value: node.id });
    if (node.children?.length) flatten(node.children, level + 1, output);
  });
  return output;
}

/** Shared department filter options for list pages. */
export function useDeptOptions() {
  const deptOptions = ref<SelectOption[]>([]);

  async function loadDeptOptions() {
    const { data, error } = await fetchDeptOptions();
    if (!error && data) deptOptions.value = flatten(data);
  }

  return { deptOptions, loadDeptOptions };
}
