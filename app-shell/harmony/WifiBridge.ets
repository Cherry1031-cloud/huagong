import wifiManager from '@ohos.wifiManager';

/**
 * HarmonyOS NEXT reference bridge. Register with the Web component:
 *
 *   Web({ src: $rawfile('index.html'), controller: this.controller })
 *     .javaScriptProxy({
 *       object: new WifiBridge(),
 *       name: 'HuagongApp',
 *       methodList: ['getWifiInfo'],
 *       controller: this.controller
 *     })
 *
 * Permissions: ohos.permission.GET_WIFI_INFO (+ location permission on versions
 * that require it for SSID). Returned value is a JSON string because the Web
 * proxy serializes primitive/JSON values.
 */
class WifiBridge {
  async getWifiInfo(): Promise<string> {
    try {
      const info = await wifiManager.getLinkedInfo();
      const result: Record<string, string> = {};
      if (info.ssid) {
        result.ssid = info.ssid;
      }
      if (info.bssid) {
        result.bssid = info.bssid;
      }
      return JSON.stringify(result);
    } catch (error) {
      return '{}';
    }
  }
}
