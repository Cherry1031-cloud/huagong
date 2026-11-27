package com.huagong.erp.app

import android.Manifest
import android.content.Context
import android.net.wifi.WifiManager
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.Permission

/**
 * Reference implementation. Register it in MainActivity:
 *   registerPlugin(WifiPlugin::class.java)
 *
 * Android 13+ also needs NEARBY_WIFI_DEVICES; SSID/BSSID may still be redacted
 * unless location services are enabled.
 */
@CapacitorPlugin(
    name = "HuagongApp",
    permissions = [
        Permission(alias = "location", strings = [Manifest.permission.ACCESS_FINE_LOCATION]),
        Permission(alias = "nearbyWifi", strings = ["android.permission.NEARBY_WIFI_DEVICES"])
    ]
)
class WifiPlugin : Plugin() {

    @PluginMethod
    fun getWifiInfo(call: PluginCall) {
        if (!hasRequiredPermissions()) {
            requestPermissionForAliases(
                arrayOf("location", "nearbyWifi"),
                call,
                "wifiPermissionCallback"
            )
            return
        }
        resolveWifi(call)
    }

    @com.getcapacitor.annotation.PermissionCallback
    private fun wifiPermissionCallback(call: PluginCall) {
        if (!hasRequiredPermissions()) {
            call.resolve(JSObject())
            return
        }
        resolveWifi(call)
    }

    private fun resolveWifi(call: PluginCall) {
        try {
            val manager = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val info = manager.connectionInfo
            val result = JSObject()
            val ssid = info.ssid?.trim('"')
            if (!ssid.isNullOrBlank() && ssid != "<unknown ssid>") {
                result.put("ssid", ssid)
            }
            if (!info.bssid.isNullOrBlank()) {
                result.put("bssid", info.bssid)
            }
            call.resolve(result)
        } catch (ex: Exception) {
            call.reject("无法读取 Wi-Fi 信息", ex)
        }
    }
}
