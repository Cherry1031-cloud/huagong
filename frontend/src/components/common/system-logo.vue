<script setup lang="ts">
import { useBrandingStore } from '@/store/modules/branding';
import defaultLogo from '@/assets/imgs/logo-ys.png';

const branding = useBrandingStore();
</script>

<template>
  <div class="app-logo flex-center overflow-hidden rounded-8px">
    <img :src="branding.logoUrl || defaultLogo" alt="山东宇硕化工有限公司" class="h-full w-full object-contain" />
  </div>
</template>

<style scoped>
.app-logo {
  overflow: hidden;
}
</style>
