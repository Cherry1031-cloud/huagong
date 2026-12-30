package com.huagong.erp.nativeapp

import android.net.ConnectivityManager
import android.net.Network
import android.os.Bundle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.app.ActivityCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import com.huagong.erp.nativeapp.data.ApiClient
import com.huagong.erp.nativeapp.data.AppUpdater
import com.huagong.erp.nativeapp.data.CrashReporter
import com.huagong.erp.nativeapp.data.OfflineQueue
import com.huagong.erp.nativeapp.data.NotificationWorker
import com.huagong.erp.nativeapp.data.SessionStore
import com.huagong.erp.nativeapp.ui.AppRoot
import com.huagong.erp.nativeapp.ui.HuagongTheme

object AppGraph {
    lateinit var session: SessionStore
        private set
    lateinit var api: ApiClient
        private set
    lateinit var updater: AppUpdater
        private set

    fun init(context: android.content.Context) {
        if (::session.isInitialized) return
        session = SessionStore(context)
        api = ApiClient(session)
        updater = AppUpdater(context.applicationContext, api)
        OfflineQueue.init(context)
        CrashReporter.install(session)
    }
}

class MainActivity : ComponentActivity() {

    // 网络恢复（或冷启动时已有网络）时自动重放离线队列，不必等用户手动点“立即重试”。
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (!AppGraph.session.isLoggedIn) return
            lifecycleScope.launch { runCatching { AppGraph.api.flushQueue() } }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全屏边到边：状态栏/导航栏透明，内容交给 Compose Insets 处理。
        enableEdgeToEdge()
        AppGraph.init(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2001
            )
        }
        NotificationWorker.schedule(applicationContext)
        runCatching {
            getSystemService(ConnectivityManager::class.java)
                ?.registerDefaultNetworkCallback(networkCallback)
        }
        setContent {
            HuagongTheme {
                AppRoot()
            }
        }
    }

    override fun onDestroy() {
        runCatching {
            getSystemService(ConnectivityManager::class.java)
                ?.unregisterNetworkCallback(networkCallback)
        }
        super.onDestroy()
    }
}
