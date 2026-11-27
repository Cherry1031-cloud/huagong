export interface NativeWifiInfo {
  ssid?: string;
  bssid?: string;
}

interface HuagongAppBridge {
  getWifiInfo?: () => Promise<NativeWifiInfo | string> | NativeWifiInfo | string;
}

declare global {
  interface Window {
    HuagongApp?: HuagongAppBridge;
  }
}

export function isNativeApp() {
  return typeof window !== 'undefined' && Boolean(window.HuagongApp);
}

/**
 * Returns the current Wi-Fi info from the native shell. H5/browsers cannot
 * read SSID/BSSID, so this resolves to null there and the backend falls back
 * to the office network IP allowlist.
 */
export async function getNativeWifiInfo(timeoutMs = 2500): Promise<NativeWifiInfo | null> {
  if (!isNativeApp() || !window.HuagongApp?.getWifiInfo) {
    return null;
  }
  try {
    const result = await Promise.race([
      Promise.resolve(window.HuagongApp.getWifiInfo()),
      new Promise<null>(resolve => setTimeout(() => resolve(null), timeoutMs))
    ]);
    if (!result) return null;
    const value = typeof result === 'string' ? JSON.parse(result) : result;
    if (!value || typeof value !== 'object') return null;
    return {
      ssid: typeof value.ssid === 'string' ? value.ssid : undefined,
      bssid: typeof value.bssid === 'string' ? value.bssid : undefined
    };
  } catch {
    return null;
  }
}
