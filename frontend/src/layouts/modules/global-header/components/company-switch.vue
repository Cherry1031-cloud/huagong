<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { onDataChanged } from '@/utils/data-refresh';
import { localStg } from '@/utils/storage';
import { fetchMyCompanies } from '@/service/api';
import type { Company } from '@/service/api';

const companies = ref<Company[]>([]);
const currentId = ref(localStg.get('companyId') || 'ALL');
const loading = ref(false);

const options = computed(() => [
  { label: '全部公司', value: 'ALL' },
  ...companies.value.map(item => ({
    label: item.name,
    value: item.id
  }))
]);

const visible = computed(() => companies.value.length > 1);

async function load() {
  loading.value = true;
  const { data, error } = await fetchMyCompanies();
  loading.value = false;
  if (error) return;
  companies.value = data || [];
  if (currentId.value === 'ALL') return;
  const exists = companies.value.some(item => item.id === currentId.value);
  if (!exists) {
    currentId.value = 'ALL';
    localStg.set('companyId', 'ALL');
    window.location.reload();
  }
}

function change(value: string) {
  localStg.set('companyId', value);
  window.location.reload();
}

let offDataChanged: (() => void) | null = null;

onMounted(() => {
  void load();
  offDataChanged = onDataChanged('company', () => {
    void load();
  });
});

onBeforeUnmount(() => {
  offDataChanged?.();
  offDataChanged = null;
});
</script>

<template>
  <NSelect
    v-if="visible"
    :value="currentId"
    :options="options"
    :loading="loading"
    size="small"
    class="mr-8px w-140px"
    @update:value="change"
  />
</template>
