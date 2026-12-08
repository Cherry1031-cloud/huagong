<script setup lang="ts">
import { useBrandingStore } from '@/store/modules/branding';

defineOptions({
  name: 'GlobalFooter'
});

const branding = useBrandingStore();
</script>

<template>
  <DarkModeContainer class="h-full flex-center">
    <span>{{ branding.name || '山东宇硕化工有限公司' }} © 2026</span>
  </DarkModeContainer>
</template>

<style scoped></style>
