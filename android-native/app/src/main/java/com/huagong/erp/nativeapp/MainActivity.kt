package com.huagong.erp.nativeapp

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

    fun init(context: android.content.Context) {
        if (::session.isInitialized) return
        session = SessionStore(context)
        api = ApiClient(session)
        OfflineQueue.init(context)
        CrashReporter.install(session)
    }
}

class MainActivity : ComponentActivity() {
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
        lifecycleScope.launch {
            runCatching { AppGraph.api.flushQueue() }
        }
        setContent {
            HuagongTheme {
                AppRoot()
            }
        }
    }
}
