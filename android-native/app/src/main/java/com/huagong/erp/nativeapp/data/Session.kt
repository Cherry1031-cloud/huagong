package com.huagong.erp.nativeapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.huagong.erp.nativeapp.BuildConfig

class SessionStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("huagong_native_session", Context.MODE_PRIVATE)

    private val secure = SecureStore(prefs)

    // 正式包固定用打包时内置的服务器，避免员工看到/改到测试地址；
    // Debug 包保留本地保存的地址，方便实施切环境。
    private val initialServerUrl: String = run {
        val stored = prefs.getString(KEY_SERVER, "").orEmpty()
        val configured = BuildConfig.DEFAULT_SERVER_URL
        val effective = if (BuildConfig.DEBUG) {
            when {
                stored.isBlank() -> configured
                isLegacyServer(stored) -> configured.ifBlank { stored }
                else -> stored
            }
        } else {
            configured.ifBlank { stored }
        }
        normalizeServer(effective)
    }

    var serverUrl by mutableStateOf(initialServerUrl)
        private set
    var token by mutableStateOf(secure.getString(KEY_TOKEN))
        private set
    var refreshToken by mutableStateOf(secure.getString(KEY_REFRESH))
        private set
    var userName by mutableStateOf(prefs.getString(KEY_USER_NAME, "").orEmpty())
        private set
    var roles by mutableStateOf(prefs.getStringSet(KEY_ROLES, null)?.toSet() ?: emptySet())
        private set
    var permissions by mutableStateOf(prefs.getStringSet(KEY_PERMISSIONS, null)?.toSet())
        private set
    var companyId by mutableStateOf(prefs.getString(KEY_COMPANY, "ALL").orEmpty().ifBlank { "ALL" })
        private set
    var cacheHit by mutableStateOf(false)
        private set
    var mustChangePassword by mutableStateOf(prefs.getBoolean(KEY_MUST_CHANGE_PWD, false))
        private set

    val isLoggedIn: Boolean get() = token.isNotBlank()

    fun saveUserInfo(info: UserInfo) {
        roles = info.roles.toSet()
        permissions = info.buttons.toSet()
        mustChangePassword = info.mustChangePassword
        // Backend returns the resolved tenantCode on userInfo: learn it even for MFA or auto-resolved logins.
        if (!info.tenantCode.isNullOrBlank()) {
            saveTenantCodeFor(userName, info.tenantCode)
        }
        prefs.edit()
            .putStringSet(KEY_ROLES, roles)
            .putStringSet(KEY_PERMISSIONS, permissions)
            .putBoolean(KEY_MUST_CHANGE_PWD, info.mustChangePassword)
            .apply()
    }

    fun updateMustChangePassword(value: Boolean) {
        mustChangePassword = value
        prefs.edit().putBoolean(KEY_MUST_CHANGE_PWD, value).apply()
    }

    /** Returns true while permissions are still loading, and for R_SUPER. */
    fun can(permission: String?): Boolean {
        if (permission.isNullOrBlank()) return true
        if (roles.contains("R_SUPER")) return true
        return permissions?.contains(permission) ?: true
    }

    fun setServer(raw: String) {
        val base = normalizeServer(raw)
        if (base != serverUrl) {
            clearLogin()
        }
        serverUrl = base
        prefs.edit().putString(KEY_SERVER, base).apply()
    }

    private fun normalizeServer(raw: String): String =
        raw.trim().trimEnd('/').removeSuffix("/api/v1")

    /** 旧实施版留下的错误地址：HTTPS 带了 8080，或 HTTP 只写到 80。 */
    private fun isLegacyServer(raw: String): Boolean {
        val value = raw.trim().trimEnd('/')
        return value == "https://59.110.41.207:8080" ||
            value == "http://59.110.41.207"
    }

    fun saveCompany(value: String) {
        companyId = value.ifBlank { "ALL" }
        prefs.edit().putString(KEY_COMPANY, companyId).apply()
    }

    /** Remembers which enterprise tenant this account successfully logged into on this device. */
    fun savedTenantCodeFor(userName: String): String =
        prefs.getString("tenant_code_" + userName.trim(), "").orEmpty()

    fun saveTenantCodeFor(userName: String, code: String) {
        val key = "tenant_code_" + userName.trim()
        if (code.isBlank()) prefs.edit().remove(key).apply()
        else prefs.edit().putString(key, code.trim()).apply()
    }

    fun saveLogin(result: LoginResult, fallbackUserName: String? = null) {
        val newToken = result.token ?: return
        // A new login may belong to a different account or tenant; never send stale X-Company-Id
        // from a previous session on initial concurrent requests (MainScreen will pick valid companies).
        saveCompany("ALL")
        token = newToken
        refreshToken = result.refreshToken.orEmpty()
        if (!fallbackUserName.isNullOrBlank()) {
            userName = fallbackUserName
        }
        secure.putString(KEY_TOKEN, token)
        secure.putString(KEY_REFRESH, refreshToken)
        prefs.edit()
            .putString(KEY_USER_NAME, userName)
            .apply()
    }

    fun updateTokens(newToken: String, newRefreshToken: String?) {
        token = newToken
        if (!newRefreshToken.isNullOrBlank()) refreshToken = newRefreshToken
        secure.putString(KEY_TOKEN, token)
        secure.putString(KEY_REFRESH, refreshToken)
    }

    fun clearLogin() {
        token = ""
        refreshToken = ""
        roles = emptySet()
        permissions = null
        mustChangePassword = false
        secure.remove(KEY_TOKEN)
        secure.remove(KEY_REFRESH)
        prefs.edit()
            .remove(KEY_ROLES)
            .remove(KEY_PERMISSIONS)
            .putBoolean(KEY_MUST_CHANGE_PWD, false)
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
        "cache_" + userName.ifBlank { "anonymous" } + "_" + companyId.ifBlank { "ALL" } + "_" + key

    private companion object {
        const val KEY_SERVER = "server_url"
        const val KEY_TOKEN = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_USER_NAME = "user_name"
        const val KEY_COMPANY = "company_id"
        const val KEY_ROLES = "user_roles"
        const val KEY_PERMISSIONS = "user_permissions"
        const val KEY_MUST_CHANGE_PWD = "must_change_password"
    }
}
