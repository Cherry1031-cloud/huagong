<script setup lang="ts">
import StockDocumentPage from '@/components/custom/stock-document-page.vue';

defineOptions({
  name: 'InventoryStockin'
});
</script>

<template>
  <StockDocumentPage kind="in" />
</template>
