package com.huagong.erp.nativeapp.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * App 前台实时通知。
 *
 * 后台已经有 SSE：/api/v1/notifications/stream。
 * 这里用 OkHttp 直接读 text/event-stream，不引入额外推送 SDK：
 * - App 在前台时，新通知立即回调给界面弹提示；
 * - App 退到后台/被杀掉时，连接会断开，继续由 NotificationWorker
 *   每 15 分钟轮询兜底。
 *
 * 注意：这不是 FCM/厂商推送，不能唤醒已经退出的 App；
 * 真正的系统级推送仍然需要推送通道。
 */
class NotificationStreamClient(private val session: SessionStore) {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        // SSE 是长连接，读超时必须为 0，否则会被 OkHttp 主动断开。
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var job: Job? = null

    @Volatile
    private var call: okhttp3.Call? = null

    /** 开始监听；重复调用不会创建第二条连接。 */
    fun start(scope: CoroutineScope, onNotification: (Notification) -> Unit) {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            var backoffMs = 5_000L
            while (isActive && session.isLoggedIn) {
                try {
                    val request = Request.Builder()
                        .url(session.apiBase() + "/notifications/stream")
                        .header("Authorization", "Bearer ${session.token}")
                        .header("Accept", "text/event-stream")
                        .build()
                    call = client.newCall(request)
                    call?.execute()?.use { response ->
                        if (!response.isSuccessful) {
                            throw IOException("HTTP ${response.code}")
                        }
                        val source = response.body?.source()
                            ?: throw IOException("empty stream")
                        var event = ""
                        val data = StringBuilder()

                        while (isActive && !source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            when {
                                line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                                line.startsWith("data:") -> data.appendLine(line.removePrefix("data:").trim())
                                line.isBlank() -> {
                                    if (event == "notification" && data.isNotBlank()) {
                                        runCatching {
                                            json.decodeFromString(Notification.serializer(), data.toString().trim())
                                        }.onSuccess(onNotification)
                                    }
                                    event = ""
                                    data.clear()
                                }
                            }
                        }
                    }
                    backoffMs = 5_000L
                } catch (e: Exception) {
                    if (!isActive) break
                    delay(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
                } finally {
                    call = null
                }
            }
        }
    }

    /** App 退到后台或退出登录时断开，避免后台耗电。 */
    fun stop() {
        call?.cancel()
        call = null
        job?.cancel()
        job = null
    }
}
