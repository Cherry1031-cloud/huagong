<script setup lang="ts">
import { computed, onMounted, watch } from 'vue';
import { useRoute } from 'vue-router';
import { useTitle } from '@vueuse/core';
import { NConfigProvider, darkTheme } from 'naive-ui';
import type { WatermarkProps } from 'naive-ui';
import { $t } from './locales';
import { naiveDateLocales, naiveLocales } from './locales/naive';
import { useAppStore } from './store/modules/app';
import { useBrandingStore } from './store/modules/branding';
import { useThemeStore } from './store/modules/theme';

defineOptions({
  name: 'App'
});

const appStore = useAppStore();
const brandingStore = useBrandingStore();
const themeStore = useThemeStore();
const route = useRoute();

function applyDocumentTitle() {
  const { i18nKey, title } = route.meta;
  const documentTitle = i18nKey ? $t(i18nKey) : title;
  useTitle(brandingStore.name ? `${documentTitle} - ${brandingStore.name}` : documentTitle);
}

watch(() => brandingStore.name, applyDocumentTitle);

let defaultPrimary = '';

watch(
  () => brandingStore.themeColor,
  color => {
    if (color) {
      if (!defaultPrimary) {
        defaultPrimary = themeStore.themeColors.primary;
      }
      themeStore.updateThemeColors('primary', color);
    } else if (defaultPrimary) {
      themeStore.updateThemeColors('primary', defaultPrimary);
      defaultPrimary = '';
    }
  }
);

onMounted(() => {
  brandingStore.load();
});

const naiveDarkTheme = computed(() => (themeStore.darkMode ? darkTheme : undefined));

const naiveLocale = computed(() => {
  return naiveLocales[appStore.locale];
});

const naiveDateLocale = computed(() => {
  return naiveDateLocales[appStore.locale];
});

const watermarkProps = computed<WatermarkProps>(() => {
  return {
    content: themeStore.watermarkContent,
    cross: true,
    fullscreen: true,
    fontSize: 16,
    lineHeight: 16,
    width: 384,
    height: 384,
    xOffset: 12,
    yOffset: 60,
    rotate: -15,
    zIndex: 9999
  };
});
</script>

<template>
  <NConfigProvider
    :theme="naiveDarkTheme"
    :theme-overrides="themeStore.naiveTheme"
    :locale="naiveLocale"
    :date-locale="naiveDateLocale"
    class="h-full"
  >
    <AppProvider>
      <RouterView class="bg-layout" />
      <NWatermark v-if="themeStore.watermark.visible" v-bind="watermarkProps" />
    </AppProvider>
  </NConfigProvider>
</template>

<style scoped></style>
