package com.huagong.erp.nativeapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class SessionStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("huagong_native_session", Context.MODE_PRIVATE)

    var serverUrl by mutableStateOf(prefs.getString(KEY_SERVER, "").orEmpty())
        private set
    var token by mutableStateOf(prefs.getString(KEY_TOKEN, "").orEmpty())
        private set
    var refreshToken by mutableStateOf(prefs.getString(KEY_REFRESH, "").orEmpty())
        private set
    var userName by mutableStateOf(prefs.getString(KEY_USER_NAME, "").orEmpty())
        private set
    var tenantCode by mutableStateOf(prefs.getString(KEY_TENANT_CODE, "").orEmpty())
        private set
    var roles by mutableStateOf<Set<String>>(emptySet())
        private set
    var permissions by mutableStateOf<Set<String>?>(null)
        private set
    var companyId by mutableStateOf(prefs.getString(KEY_COMPANY, "ALL").orEmpty().ifBlank { "ALL" })
        private set
    var cacheHit by mutableStateOf(false)
        private set

    val isLoggedIn: Boolean get() = token.isNotBlank()

    fun saveUserInfo(info: UserInfo) {
        roles = info.roles.toSet()
        permissions = info.buttons.toSet()
    }

    /** Returns true while permissions are still loading, and for R_SUPER. */
    fun can(permission: String?): Boolean {
        if (permission.isNullOrBlank()) return true
        if (roles.contains("R_SUPER")) return true
        return permissions?.contains(permission) ?: true
    }

    fun setServer(raw: String) {
        val base = raw.trim().trimEnd('/').removeSuffix("/api/v1")
        if (base != serverUrl) {
            clearLogin()
        }
        serverUrl = base
        prefs.edit().putString(KEY_SERVER, base).apply()
    }

    fun saveCompany(value: String) {
        companyId = value.ifBlank { "ALL" }
        prefs.edit().putString(KEY_COMPANY, companyId).apply()
    }

    fun saveTenantCode(value: String) {
        tenantCode = value.trim()
        prefs.edit().putString(KEY_TENANT_CODE, tenantCode).apply()
    }

    fun saveLogin(result: LoginResult, fallbackUserName: String? = null) {
        val newToken = result.token ?: return
        token = newToken
        refreshToken = result.refreshToken.orEmpty()
        if (!fallbackUserName.isNullOrBlank()) {
            userName = fallbackUserName
        }
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_REFRESH, refreshToken)
            .putString(KEY_USER_NAME, userName)
            .apply()
    }

    fun updateTokens(newToken: String, newRefreshToken: String?) {
        token = newToken
        if (!newRefreshToken.isNullOrBlank()) refreshToken = newRefreshToken
        prefs.edit()
            .putString(KEY_TOKEN, token)
            .putString(KEY_REFRESH, refreshToken)
            .apply()
    }

    fun clearLogin() {
        token = ""
        refreshToken = ""
        roles = emptySet()
        permissions = null
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_REFRESH)
            .apply()
    }

    fun apiBase(): String = serverUrl.trimEnd('/') + "/api/v1"

    /** Caches the last successful JSON response for offline fallback. */
    fun saveCache(key: String, value: String) {
        prefs.edit().putString(cacheKey(key), value).apply()
    }

    fun readCache(key: String): String? = prefs.getString(cacheKey(key), null)

    fun markCacheHit(value: Boolean) {
        cacheHit = value
    }

    private fun cacheKey(key: String): String =
        "cache_" + userName.ifBlank { "anonymous" } + "_" + key

    private companion object {
        const val KEY_SERVER = "server_url"
        const val KEY_TOKEN = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_USER_NAME = "user_name"
        const val KEY_TENANT_CODE = "tenant_code"
        const val KEY_COMPANY = "company_id"
    }
}
