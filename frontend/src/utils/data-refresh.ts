export type DataScope = 'company' | 'customer' | 'supplier' | 'product' | 'warehouse';

const EVENT_NAME = 'huagong:data-changed';

/**
 * Notify mounted pages that master data changed. Pages that keep option
 * lists in memory subscribe with onDataChanged() and reload them.
 */
export function notifyDataChanged(scope: DataScope) {
  window.dispatchEvent(new CustomEvent<DataScope>(EVENT_NAME, { detail: scope }));
}

export function onDataChanged(scopes: DataScope | DataScope[], handler: (scope: DataScope) => void) {
  const scopeSet = new Set(Array.isArray(scopes) ? scopes : [scopes]);
  const listener = (event: Event) => {
    const scope = (event as CustomEvent<DataScope>).detail;
    if (scope && scopeSet.has(scope)) handler(scope);
  };
  window.addEventListener(EVENT_NAME, listener);
  return () => window.removeEventListener(EVENT_NAME, listener);
}
