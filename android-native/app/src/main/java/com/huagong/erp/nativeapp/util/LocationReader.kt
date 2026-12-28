package com.huagong.erp.nativeapp.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class LocationSnapshot(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String? = null,
    val label: String = "未获取到定位"
)

private const val LOCATION_MAX_AGE_MS = 5 * 60 * 1000L
private const val LOCATION_MAX_ACCURACY_M = 500f

fun requiredLocationPermissions(): Array<String> = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

fun hasLocationPermission(context: Context): Boolean =
    requiredLocationPermissions().any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

@SuppressLint("MissingPermission")
suspend fun readLocation(context: Context): LocationSnapshot = withContext(Dispatchers.IO) {
    if (!hasLocationPermission(context)) {
        return@withContext LocationSnapshot(label = "未授予定位权限")
    }
    val manager = context.applicationContext
        .getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return@withContext LocationSnapshot(label = "设备不支持定位")
    val location = bestFreshLocation(manager) ?: requestCurrentLocation(context, manager)
        ?: return@withContext LocationSnapshot(label = "定位失败，请开启定位服务后重试")
    val address = runCatching {
        reverseGeocode(context, location.latitude, location.longitude)
    }.getOrNull()
    val fallback = String.format(Locale.US, "%.5f, %.5f", location.latitude, location.longitude)
    LocationSnapshot(
        latitude = location.latitude,
        longitude = location.longitude,
        address = address,
        label = address ?: fallback
    )
}

/** 只采用足够新、精度可接受的位置，避免残留的旧定位被用来异地打卡。 */
private fun bestFreshLocation(manager: LocationManager): Location? {
    val now = System.currentTimeMillis()
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER
    )
    return providers.mapNotNull { provider ->
        runCatching {
            if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
        }.getOrNull()
    }.filter { location ->
        now - location.time <= LOCATION_MAX_AGE_MS &&
            (location.accuracy <= 0f || location.accuracy <= LOCATION_MAX_ACCURACY_M)
    }.maxByOrNull { it.time }
}

/** Android 11+ 主动请求一次当前位置，室内优先用网络定位，失败再试 GPS。 */
@SuppressLint("MissingPermission")
private suspend fun requestCurrentLocation(context: Context, manager: LocationManager): Location? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
        return null
    }
    val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
    for (provider in providers) {
        if (!runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)) {
            continue
        }
        val location = withTimeoutOrNull(6000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                runCatching {
                    manager.getCurrentLocation(
                        provider,
                        null,
                        ContextCompat.getMainExecutor(context)
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
        if (location != null) {
            return location
        }
    }
    return null
}

@Suppress("DEPRECATION")
private fun reverseGeocode(context: Context, latitude: Double, longitude: Double): String? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.getDefault())
    val results = geocoder.getFromLocation(latitude, longitude, 1)
    val first = results?.firstOrNull() ?: return null
    val parts = listOfNotNull(
        first.adminArea,
        first.locality ?: first.subAdminArea,
        first.thoroughfare,
        first.featureName
    ).distinct()
    return parts.joinToString("").takeIf { it.isNotBlank() }
}
