import carbon from '@iconify/json/json/carbon.json';
import { addAPIProvider, addCollection } from '@iconify/vue';

/** Setup local icon collections so menu icons work without public CDN access. */
export function setupIconifyOffline() {
  addCollection(carbon as unknown as Parameters<typeof addCollection>[0]);

  const { VITE_ICONIFY_URL } = import.meta.env;

  if (VITE_ICONIFY_URL) {
    addAPIProvider('', { resources: [VITE_ICONIFY_URL] });
  }
}
