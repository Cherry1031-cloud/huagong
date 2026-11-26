<script setup lang="ts">
import StockDocumentPage from '@/components/custom/stock-document-page.vue';

defineOptions({
  name: 'InventoryStockout'
});
</script>

<template>
  <StockDocumentPage kind="out" />
</template>
