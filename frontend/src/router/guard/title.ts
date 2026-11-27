import type { Router } from 'vue-router';
import { useTitle } from '@vueuse/core';
import { $t } from '@/locales';
import { useBrandingStore } from '@/store/modules/branding';

export function createDocumentTitleGuard(router: Router) {
  router.afterEach(to => {
    const { i18nKey, title } = to.meta;

    const documentTitle = i18nKey ? $t(i18nKey) : title;
    const brand = useBrandingStore().name;

    useTitle(brand ? `${documentTitle} - ${brand}` : documentTitle);
  });
}
