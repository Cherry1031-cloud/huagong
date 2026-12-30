package com.huagong.erp.nativeapp.data

import kotlinx.coroutines.CancellationException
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
 * Foreground SSE notification stream with bounded exponential backoff and token refresh.
 */
class NotificationStreamClient(
    private val session: SessionStore,
    private val ensureToken: suspend () -> Unit = {}
) {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var job: Job? = null

    @Volatile
    private var call: okhttp3.Call? = null

    fun start(scope: CoroutineScope, onNotification: (Notification) -> Unit) {
        if (job?.isActive == true) return
        job = scope.launch(Dispatchers.IO) {
            var backoffMs = 5_000L
            while (isActive && session.isLoggedIn) {
                try {
                    ensureToken()
                    if (!isActive || !session.isLoggedIn) break
                    val request = Request.Builder()
                        .url(session.apiBase() + "/notifications/stream")
                        .header("Authorization", "Bearer ${session.token}")
                        .header("Accept", "text/event-stream")
                        .build()
                    call = client.newCall(request)
                    call?.execute()?.use { response ->
                        if (!response.isSuccessful) {
                            throw IOException("SSE HTTP ${response.code}")
                        }
                        val contentType = response.header("Content-Type").orEmpty()
                        if (!contentType.contains("text/event-stream", ignoreCase = true)) {
                            // Token expired or gateway returned JSON error with HTTP 200: back off, never tight-loop.
                            throw IOException("非 SSE 响应类型：$contentType")
                        }
                        val startedAt = System.currentTimeMillis()
                        val source = response.body?.source() ?: throw IOException("empty stream")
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
                                        }.onSuccess { n -> if (isActive) onNotification(n) }
                                    }
                                    event = ""
                                    data.clear()
                                }
                            }
                        }
                        // Normal EOF (server/proxy closed stream): always delay before reconnecting.
                        if (isActive) {
                            val livedMs = System.currentTimeMillis() - startedAt
                            if (livedMs >= 30_000L) backoffMs = 5_000L
                            delay(backoffMs)
                            backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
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

    fun stop() {
        call?.cancel()
        call = null
        job?.cancel()
        job = null
    }
}
