import { addAPIProvider, addCollection } from '@iconify/vue';
import usedCollections from './iconify-used.json';

/**
 * Bundle every icon referenced by the seeded menus and the UI. In mainland
 * China the public Iconify API is often unreachable, and a missing icon
 * otherwise blocks the page on three sequential CDN timeouts.
 */
export function setupIconifyOffline() {
  usedCollections.forEach(collection => {
    addCollection(collection as unknown as Parameters<typeof addCollection>[0]);
  });

  const { VITE_ICONIFY_URL } = import.meta.env;

  if (VITE_ICONIFY_URL) {
    addAPIProvider('', { resources: [VITE_ICONIFY_URL] });
  }
}
