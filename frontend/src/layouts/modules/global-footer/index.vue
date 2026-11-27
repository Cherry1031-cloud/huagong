<script setup lang="ts">
import { useBrandingStore } from '@/store/modules/branding';

defineOptions({
  name: 'GlobalFooter'
});

const branding = useBrandingStore();
</script>

<template>
  <DarkModeContainer class="h-full flex-center">
    <span>{{ branding.name || '厘果 CRM' }} © 2026</span>
  </DarkModeContainer>
</template>

<style scoped></style>
