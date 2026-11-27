<script setup lang="ts">
import { useBrandingStore } from '@/store/modules/branding';

const branding = useBrandingStore();
</script>

<template>
  <div class="app-logo flex-center overflow-hidden rounded-8px" :class="branding.logoUrl ? '' : 'bg-primary'">
    <img v-if="branding.logoUrl" :src="branding.logoUrl" alt="logo" class="h-full w-full object-contain" />
    <span v-else class="text-white font-700 leading-none" style="font-size: 52%">华</span>
  </div>
</template>

<style scoped>
.app-logo {
  overflow: hidden;
}
</style>
