package com.huagong.erp.nativeapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.huagong.erp.nativeapp.data.ApiClient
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
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(applicationContext)
        setContent {
            HuagongTheme {
                AppRoot()
            }
        }
    }
}
