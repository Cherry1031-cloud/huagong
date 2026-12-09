package com.huagong.erp.nativeapp.data

import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Reports uncaught exceptions to the in-app frontend error log (no third-party
 * crash service). Uses the current session token when available.
 */
object CrashReporter {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .build()

    fun install(session: SessionStore) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { report(session, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun report(session: SessionStore, thread: Thread, throwable: Throwable) {
        if (session.token.isBlank() || session.serverUrl.isBlank()) return
        val payload = JSONObject()
            .put("message", (throwable.message ?: throwable.javaClass.name).take(1000))
            .put("stack", Log.getStackTraceString(throwable).take(20000))
            .put("pageUrl", "android://${thread.name}")
            .put("userAgent", "huagong-native/${android.os.Build.VERSION.RELEASE}")
            .toString()
        val request = Request.Builder()
            .url(session.apiBase().trimEnd('/') + "/system/frontend-errors")
            .header("Authorization", "Bearer ${session.token}")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val latch = CountDownLatch(1)
        Thread {
            runCatching { client.newCall(request).execute().close() }
            latch.countDown()
        }.start()
        latch.await(2, TimeUnit.SECONDS)
    }
}
