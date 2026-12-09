package com.huagong.erp.nativeapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class QueuedRequest(
    val id: Long,
    val method: String,
    val path: String,
    val body: String? = null,
    val params: List<List<String>> = emptyList()
)

/**
 * Persisted queue for write requests that failed because the network is
 * unavailable. Replayed in order when connectivity returns; failures stay
 * visible through [count] and [lastError].
 */
object OfflineQueue {

    private val json = Json { ignoreUnknownKeys = true }

    private lateinit var prefs: android.content.SharedPreferences

    var count by mutableStateOf(0)
        private set

    var lastError by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) {
        prefs = context.applicationContext
            .getSharedPreferences("huagong_offline_queue", Context.MODE_PRIVATE)
        count = read().size
    }

    fun enqueue(method: String, path: String, body: String?, params: List<Pair<String, String>>) {
        val items = read().toMutableList()
        items.add(QueuedRequest(System.currentTimeMillis(), method, path, body,
            params.map { listOf(it.first, it.second) }))
        write(items)
        lastError = null
    }

    fun snapshot(): List<QueuedRequest> = read()

    fun remove(id: Long) {
        write(read().filterNot { it.id == id })
    }

    fun markError(message: String?) {
        lastError = message
    }

    private fun read(): List<QueuedRequest> = runCatching {
        json.decodeFromString<List<QueuedRequest>>(prefs.getString(KEY, "[]").orEmpty())
    }.getOrDefault(emptyList())

    private fun write(items: List<QueuedRequest>) {
        prefs.edit().putString(KEY, json.encodeToString(items)).apply()
        count = items.size
    }

    private const val KEY = "requests"
}
