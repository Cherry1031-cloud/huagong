import { reactive, ref } from 'vue';
import type { SelectOption } from 'naive-ui';
import { fetchCustomFieldDefinitions, fetchCustomFieldValues, saveCustomFieldValues } from '@/service/api';
import type { CustomFieldDefinition } from '@/service/api';

/** Tenant custom fields for one entity type (form values + detail values). */
export function useCustomFields(entityType: string) {
  const definitions = ref<CustomFieldDefinition[]>([]);
  const values = reactive<Record<string, string>>({});
  const detailValues = reactive<Record<string, string>>({});

  function clearMap(target: Record<string, string>) {
    Object.keys(target).forEach(key => delete target[key]);
  }

  async function loadDefinitions() {
    const { data, error } = await fetchCustomFieldDefinitions(entityType);
    if (!error && data) {
      definitions.value = data;
    }
  }

  async function fill(target: Record<string, string>, entityId: string) {
    clearMap(target);
    const { data, error } = await fetchCustomFieldValues(entityType, entityId);
    if (!error && data) {
      Object.assign(target, data.values || {});
    }
  }

  function clearValues() {
    clearMap(values);
  }

  function collect() {
    const result: Record<string, string> = {};
    definitions.value.forEach(definition => {
      result[definition.fieldKey] = values[definition.fieldKey] ?? '';
    });
    return result;
  }

  async function save(entityId: string) {
    if (!definitions.value.length) {
      return null;
    }
    return saveCustomFieldValues(entityType, entityId, collect());
  }

  return {
    definitions,
    values,
    detailValues,
    loadDefinitions,
    fill,
    clearValues,
    collect,
    save
  };
}

export function customFieldOptions(definition: CustomFieldDefinition): SelectOption[] {
  if (definition.fieldType === 'BOOLEAN') {
    return [
      { label: '是', value: 'true' },
      { label: '否', value: 'false' }
    ];
  }
  return definition.options.map(option => ({ label: option, value: option }));
}
