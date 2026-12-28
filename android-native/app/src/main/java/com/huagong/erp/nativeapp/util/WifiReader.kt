package com.huagong.erp.nativeapp.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.huagong.erp.nativeapp.data.WifiSnapshot

fun requiredWifiPermissions(): Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.NEARBY_WIFI_DEVICES)
    }
}.toTypedArray()

fun hasWifiPermissions(context: Context): Boolean =
    requiredWifiPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

@Suppress("DEPRECATION")
fun readWifi(context: Context): WifiSnapshot {
    if (!hasWifiPermissions(context)) {
        return WifiSnapshot(label = "未授予精确位置/Wi-Fi 权限，无法读取 Wi-Fi 名称")
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val locationEnabled = runCatching {
            (context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager)?.isLocationEnabled ?: true
        }.getOrDefault(true)
        if (!locationEnabled) {
            return WifiSnapshot(label = "系统定位服务未开启，无法读取 Wi-Fi 名称")
        }
    }
    val manager = context.applicationContext
        .getSystemService(Context.WIFI_SERVICE) as? WifiManager
        ?: return WifiSnapshot(label = "设备不支持 Wi-Fi 信息")

    val info = runCatching { manager.connectionInfo }.getOrNull()
        ?: return WifiSnapshot(label = "未连接 Wi-Fi")

    val ssid = info.ssid
        ?.trim('"')
        ?.takeUnless { it.isBlank() || it == "<unknown ssid>" }
    val bssid = info.bssid
        ?.takeUnless { it.isBlank() || it == "02:00:00:00:00:00" }

    val label = when {
        ssid != null && bssid != null -> "$ssid / $bssid"
        ssid != null -> ssid
        else -> "未连接 Wi-Fi 或系统未提供名称"
    }
    return WifiSnapshot(ssid = ssid, bssid = bssid, label = label)
}
