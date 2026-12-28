package com.huagong.erp.nativeapp.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.huagong.erp.nativeapp.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class AppUpdateState(
    val checking: Boolean = false,
    val info: AppVersion? = null,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val downloaded: Boolean = false,
    val message: String? = null,
    val error: String? = null
)

/**
 * In-app self-update: checks the backend for a newer published release,
 * downloads the APK with progress + MD5 verification, then hands it to the
 * system installer through FileProvider.
 */
class AppUpdater(
    private val context: Context,
    private val api: ApiClient
) {
    var state by mutableStateOf(AppUpdateState())
        private set

    private var autoChecked = false
    private var dismissedVersion = -1
    private var downloadedFile: File? = null
    private var downloadedVersion = -1

    /** Silent check on app launch; only surfaces a dialog when a newer version exists. */
    suspend fun checkAuto() {
        if (autoChecked) return
        autoChecked = true
        check(silent = true)
    }

    /** Manual check from "我的 → 应用更新". */
    suspend fun checkManual() {
        check(silent = false)
    }

    private suspend fun check(silent: Boolean) {
        if (state.checking || state.downloading) return
        state = state.copy(checking = true, error = null, message = null)
        try {
            val info = withContext(Dispatchers.IO) { api.appVersion() }
            if (info.versionCode > BuildConfig.VERSION_CODE) {
                if (silent && info.versionCode == dismissedVersion) {
                    state = state.copy(checking = false)
                    return
                }
                val cached = downloadedFile?.takeIf { downloadedVersion == info.versionCode && it.exists() }
                state = state.copy(
                    checking = false,
                    info = info,
                    error = null,
                    message = null,
                    downloaded = cached != null,
                    progress = if (cached != null) 1f else 0f
                )
            } else {
                state = state.copy(
                    checking = false,
                    info = null,
                    message = if (silent) null else "已是最新版本 ${BuildConfig.VERSION_NAME}",
                    error = null
                )
            }
        } catch (e: Exception) {
            val msg = e.message ?: "检查更新失败"
            state = state.copy(
                checking = false,
                message = if (silent) null else msg,
                error = if (silent) null else msg
            )
        }
    }

    suspend fun download() {
        val info = state.info ?: return
        if (state.downloading) return
        val existing = downloadedFile
        if (existing != null && existing.exists() && downloadedVersion == info.versionCode) {
            state = state.copy(downloaded = true, progress = 1f, error = null)
            return
        }
        state = state.copy(downloading = true, progress = 0f, error = null, downloaded = false)
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val dest = File(dir, "huagong-erp-${info.versionName}.apk")
            withContext(Dispatchers.IO) {
                api.downloadApk(info.downloadUrl, dest, info.md5) { fraction ->
                    if (fraction - state.progress >= 0.01f || fraction >= 1f) {
                        state = state.copy(progress = fraction)
                    }
                }
            }
            downloadedFile = dest
            downloadedVersion = info.versionCode
            state = state.copy(downloading = false, progress = 1f, downloaded = true, error = null)
        } catch (e: Exception) {
            state = state.copy(
                downloading = false,
                error = e.message ?: "下载失败，请重试"
            )
        }
    }

    fun install() {
        val file = downloadedFile
        if (file == null || !file.exists()) {
            state = state.copy(downloaded = false, error = "安装包不存在，请重新下载")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            state = state.copy(error = "请允许“安装未知应用”，返回后点击“立即安装”继续")
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            state = state.copy(error = null)
        }.onFailure {
            state = state.copy(error = "无法启动安装程序：${it.message ?: "未知错误"}")
        }
    }

    fun dismiss() {
        val info = state.info
        if (info?.force == true || state.downloading) return
        dismissedVersion = info?.versionCode ?: dismissedVersion
        state = state.copy(info = null, error = null)
    }

    fun clearError() {
        if (state.error != null) state = state.copy(error = null)
    }
}
