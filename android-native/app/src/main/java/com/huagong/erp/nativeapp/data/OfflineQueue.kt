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
    val params: List<List<String>> = emptyList(),
    /** 重放时复用同一个幂等键，避免“请求其实已到达服务端”时重复入账。 */
    val idempotencyKey: String? = null,
    /** 归属账号与公司：换账号或换公司登录时绝不把上个身份的单据重放到新身份下。 */
    val userName: String = "",
    val companyId: String = ""
)

/**
 * Persisted queue for write requests that failed because the network is
 * unavailable. Replayed in order when connectivity returns; failures stay
 * visible through [count] and [lastError].
 */
object OfflineQueue {

    private val json = Json { ignoreUnknownKeys = true }

    private lateinit var prefs: android.content.SharedPreferences
    private var boundUserName: String = ""
    private var boundCompanyId: String = ""
    private var scopeBound: Boolean = false

    var count by mutableStateOf(0)
        private set

    var lastError by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) {
        prefs = context.applicationContext
            .getSharedPreferences("huagong_offline_queue", Context.MODE_PRIVATE)
        synchronized(this) { count = visibleItemsLocked().size }
    }

    @Synchronized
    fun enqueue(
        method: String,
        path: String,
        body: String?,
        params: List<Pair<String, String>>,
        idempotencyKey: String? = null,
        userName: String = "",
        companyId: String = ""
    ) {
        val items = read().toMutableList()
        if (items.size >= MAX_ITEMS) {
            lastError = "待同步操作过多，请联网后重试"
            return
        }
        val nextId = (items.maxOfOrNull { it.id } ?: 0L) + 1
        items.add(
            QueuedRequest(
                id = nextId,
                method = method,
                path = path,
                body = body,
                params = params.map { listOf(it.first, it.second) },
                idempotencyKey = idempotencyKey,
                userName = userName,
                companyId = companyId
            )
        )
        write(items)
        lastError = null
    }

    @Synchronized
    fun snapshot(): List<QueuedRequest> = read()

    @Synchronized
    fun visibleSnapshot(): List<QueuedRequest> = visibleItemsLocked()

    @Synchronized
    fun bindScope(userName: String, companyId: String) {
        boundUserName = userName
        boundCompanyId = companyId
        scopeBound = true
        count = visibleItemsLocked().size
    }

    private fun matchesScope(item: QueuedRequest): Boolean {
        if (!scopeBound) return true
        if (item.userName.isNotBlank() && item.userName != boundUserName) return false
        if (item.companyId.isNotBlank() && item.companyId != "ALL" && boundCompanyId != "ALL"
            && item.companyId != boundCompanyId) return false
        return true
    }

    private fun visibleItemsLocked(): List<QueuedRequest> = read().filter { matchesScope(it) }

    @Synchronized
    fun remove(id: Long) {
        write(read().filterNot { it.id == id })
    }

    @Synchronized
    fun refreshCount() {
        count = visibleItemsLocked().size
    }

    fun markError(message: String?) {
        lastError = message
    }

    private fun read(): List<QueuedRequest> = runCatching {
        json.decodeFromString<List<QueuedRequest>>(prefs.getString(KEY, "[]").orEmpty())
    }.getOrDefault(emptyList())

    private fun write(items: List<QueuedRequest>) {
        prefs.edit().putString(KEY, json.encodeToString(items)).apply()
        count = visibleItemsLocked().size
    }

    private const val KEY = "requests"
    private const val MAX_ITEMS = 50
}
