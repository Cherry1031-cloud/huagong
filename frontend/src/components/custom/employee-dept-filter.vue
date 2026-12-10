<script setup lang="ts">
import { onMounted } from 'vue';
import { NSelect } from 'naive-ui';
import { useDeptOptions } from '@/composables/use-dept-options';
import { useEmployeeOptions } from '@/composables/use-employee-options';

defineProps<{
  employeeId: string | null;
  deptId: string | null;
}>();

const emit = defineEmits<{
  (e: 'update:employeeId', value: string | null): void;
  (e: 'update:deptId', value: string | null): void;
}>();

const { employeeOptions, loadEmployeeOptions } = useEmployeeOptions();
const { deptOptions, loadDeptOptions } = useDeptOptions();

onMounted(() => {
  void loadEmployeeOptions();
  void loadDeptOptions();
});
</script>

<template>
  <NSelect
    :value="employeeId"
    class="w-180px"
    :options="employeeOptions"
    placeholder="员工"
    filterable
    clearable
    @update:value="emit('update:employeeId', $event)"
  />
  <NSelect
    :value="deptId"
    class="w-160px"
    :options="deptOptions"
    placeholder="部门"
    filterable
    clearable
    @update:value="emit('update:deptId', $event)"
  />
</template>
