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

    val isLoggedIn: Boolean get() = token.isNotBlank()

    fun setServer(raw: String) {
        val base = raw.trim().trimEnd('/').removeSuffix("/api/v1")
        if (base != serverUrl) {
            clearLogin()
        }
        serverUrl = base
        prefs.edit().putString(KEY_SERVER, base).apply()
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
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_REFRESH)
            .apply()
    }

    fun apiBase(): String = serverUrl.trimEnd('/') + "/api/v1"

    private companion object {
        const val KEY_SERVER = "server_url"
        const val KEY_TOKEN = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_USER_NAME = "user_name"
    }
}
