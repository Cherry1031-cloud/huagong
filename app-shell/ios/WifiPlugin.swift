import Foundation
import Capacitor
import NetworkExtension

/**
 * Reference implementation for Capacitor.
 *
 * Requirements:
 * - Capability: Access WiFi Information
 * - Info.plist: NSLocationWhenInUseUsageDescription
 * - Location permission granted; otherwise fetchCurrent returns nil.
 */
@objc(HuagongAppPlugin)
public class HuagongAppPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "HuagongAppPlugin"
    public let jsName = "HuagongApp"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "getWifiInfo", returnType: CAPPluginReturnPromise)
    ]

    @objc func getWifiInfo(_ call: CAPPluginCall) {
        NEHotspotNetwork.fetchCurrent { network in
            let result = JSObject()
            if let network = network {
                if !network.ssid.isEmpty {
                    result["ssid"] = network.ssid
                }
                // BSSID availability depends on iOS version and entitlement review.
                result["bssid"] = network.bssid
            }
            call.resolve(result)
        }
    }
}
