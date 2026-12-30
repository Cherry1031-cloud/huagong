package com.huagong.erp.nativeapp.data

import com.huagong.erp.nativeapp.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.util.concurrent.TimeUnit

class ApiException(
    val code: String,
    override val message: String,
    val tenantOptions: List<TenantLookupItem> = emptyList()
) : Exception(message)

class ApiClient(private val session: SessionStore) {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val mediaType = "application/json; charset=utf-8".toMediaType()

    /** 刷新令牌只允许一个请求执行，其余并发请求等它完成后直接复用新 token。 */
    private val refreshMutex = Mutex()
    private val flushMutex = Mutex()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun login(
        userName: String,
        password: String,
        rememberMe: Boolean = true,
        tenantCode: String? = null
    ): LoginResult {
        val cleanUser = userName.trim()
        val explicit = tenantCode?.trim().orEmpty()
        val remembered = if (explicit.isBlank()) session.savedTenantCodeFor(cleanUser) else ""

        // Known tenant (explicitly chosen or remembered on this device): one single attempt against
        // the right tenant so wrong passwords only count once and never lock default:username by mistake.
        if (explicit.isNotBlank() || remembered.isNotBlank()) {
            val code = explicit.ifBlank { remembered }
            val result = doLogin(cleanUser, password, rememberMe, code)
            session.saveTenantCodeFor(cleanUser, code)
            return result
        }

        // First try plain username+password (works on new backend auto-resolution and default tenant).
        try {
            return doLogin(cleanUser, password, rememberMe, null)
        } catch (e: ApiException) {
            val retryable = e.code == "A0401" ||
                (e.code == "A0403" && e.message?.contains("租户") == true)
            if (!retryable) throw e

            // Resolve candidate enterprises by username WITHOUT re-sending password. Gracefully
            // degrades on older backends that do not expose /public/tenant/lookup yet.
            val tenants = try {
                lookupTenants(cleanUser)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (ex: Exception) {
                emptyList()
            }
            if (tenants.isEmpty()) throw e
            if (tenants.size == 1) {
                val onlyCode = tenants[0].code
                // Already tried default tenant in the failed first attempt; avoid 2nd lockout counter.
                if (onlyCode == "default" && e.code == "A0401") throw e
                val result = doLogin(cleanUser, password, rememberMe, onlyCode)
                session.saveTenantCodeFor(cleanUser, onlyCode)
                return result
            }
            // Same username exists in several enterprises: let user tap their company name once.
            throw ApiException("TENANT_CHOICE_REQUIRED", "该账号属于多个企业，请点选你所在的公司", tenants)
        }
    }

    private suspend fun doLogin(
        userName: String,
        password: String,
        rememberMe: Boolean,
        tenantCode: String?
    ): LoginResult {
        val body = json.encodeToString(
            LoginBody.serializer(),
            LoginBody(
                userName = userName,
                password = password,
                rememberMe = rememberMe,
                tenantCode = tenantCode?.trim()?.ifBlank { null }
            )
        )
        return decode(execute("POST", "auth/login", body, auth = false))
    }

    private suspend fun lookupTenants(userName: String): List<TenantLookupItem> {
        val text = execute(
            "GET", "public/tenant/lookup",
            params = listOf("username" to userName), auth = false
        )
        val envelope = json.decodeFromString<Envelope<List<TenantLookupItem>>>(text)
        return if (envelope.code == "0000") envelope.data.orEmpty() else emptyList()
    }

    suspend fun verifyMfa(mfaToken: String, code: String): LoginResult {
        val body = json.encodeToString(MfaBody.serializer(), MfaBody(mfaToken, code))
        return decode(execute("POST", "auth/mfa/verify", body, auth = false))
    }

    suspend fun userInfo(): UserInfo = decode(execute("GET", "auth/getUserInfo"))

    suspend fun changePassword(oldPassword: String, newPassword: String) {
        val body = json.encodeToString(ChangePasswordBody.serializer(), ChangePasswordBody(oldPassword, newPassword))
        ensureOk(execute("PUT", "auth/password", body))
    }

    suspend fun companies(): List<Company> = decode(execute("GET", "system/companies/my"))

    suspend fun profile(): Profile = decode(execute("GET", "auth/profile"))

    suspend fun dashboard(): DashboardSummary = withCache("dashboard", offlineFlag = true) {
        execute("GET", "dashboard/summary")
    }

    suspend fun appVersion(): AppVersion =
        decode(execute("GET", "public/app-version/android", auth = false))

    /**
     * Downloads an update APK to [dest] with progress, verifying MD5 when the
     * server provides one. Relative download URLs are resolved against the
     * configured server root so the backend can host the file itself.
     */
    suspend fun downloadApk(
        rawUrl: String,
        dest: File,
        expectedMd5: String = "",
        onProgress: (Float) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            throw ApiException("NO_DOWNLOAD_URL", "服务端未配置安装包下载地址")
        }
        val url = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            val base = session.serverUrl.trim().trimEnd('/')
            if (trimmed.startsWith("/")) base + trimmed else "$base/$trimmed"
        }
        val request = Request.Builder().url(url).get().build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw ApiException("HTTP_${response.code}", "下载失败：服务器返回 HTTP ${response.code}")
                }
                val body = response.body ?: throw ApiException("DOWNLOAD_EMPTY", "下载失败：安装包为空")
                val total = body.contentLength()
                val tmp = File(dest.parentFile, dest.name + ".part")
                val digest = java.security.MessageDigest.getInstance("MD5")
                var downloaded = 0L
                var lastFraction = -1f
                body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val fraction = (downloaded.toFloat() / total).coerceIn(0f, 1f)
                                if (fraction - lastFraction >= 0.01f || fraction >= 1f) {
                                    lastFraction = fraction
                                    onProgress(fraction)
                                }
                            }
                        }
                    }
                }
                if (total > 0 && downloaded != total) {
                    tmp.delete()
                    throw ApiException("DOWNLOAD_INCOMPLETE", "安装包下载不完整，请重试")
                }
                if (expectedMd5.isNotBlank()) {
                    val actual = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(expectedMd5.trim(), ignoreCase = true)) {
                        tmp.delete()
                        throw ApiException("DOWNLOAD_MD5", "安装包校验失败，请重新下载")
                    }
                }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.copyTo(dest, overwrite = true)
                    tmp.delete()
                }
                onProgress(1f)
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: java.io.IOException) {
            throw ApiException("NETWORK_ERROR", "下载失败：${e.message ?: "网络异常"}")
        }
    }

    suspend fun dashboardInsights(): DashboardInsights = decode(execute("GET", "dashboard/insights"))

    suspend fun approvals(
        status: String = "PENDING",
        keyword: String? = null,
        viewType: String? = null,
        page: Int = 1,
        size: Int = 20
    ): PageData<Approval> {
        val params = buildList {
            add("current" to page.toString())
            add("size" to size.toString())
            if (status.isNotBlank()) add("status" to status)
            if (!viewType.isNullOrBlank()) add("viewType" to viewType)
            if (!keyword.isNullOrBlank()) add("keyword" to keyword)
        }
        return withCache("approvals_${viewType.orEmpty()}_${status}_${page}_${keyword.orEmpty()}") {
            execute("GET", "approvals", params = params, baseUrl = approvalBase())
        }
    }

    suspend fun withdrawApprovalInstance(id: String) {
        ensureOk(execute("POST", "approvals/$id/withdraw", null, allowQueue = false))
    }

    /**
     * Network errors fall back to the last successful payload; authorization
     * and business errors are surfaced so stale data cannot mask them.
     */
    private inline fun <reified T> withCache(
        key: String,
        offlineFlag: Boolean = false,
        request: () -> String
    ): T {
        return try {
            val text = request()
            session.markCacheHit(false)
            session.saveCache(key, text)
            decode<T>(text)
        } catch (e: ApiException) {
            // execute() converts IOExceptions (offline / timeout) into ApiException(NETWORK_ERROR).
            // Only fall back to cache for pure network failures; business/permission errors must
            // surface immediately so stale cache never masks them.
            if (e.code == "NETWORK_ERROR") {
                val cached = session.readCache(key)
                if (cached != null) {
                    session.markCacheHit(true)
                    return decode<T>(cached)
                }
            }
            throw e
        } catch (e: Exception) {
            val cached = session.readCache(key) ?: throw e
            session.markCacheHit(true)
            decode<T>(cached)
        }
    }

    suspend fun decideApproval(id: String, approve: Boolean, comment: String) {
        val action = if (approve) "approve" else "reject"
        val body = json.encodeToString(ApprovalAction.serializer(), ApprovalAction(comment.ifBlank { null }))
        ensureOk(execute("POST", "approvals/$id/$action", body, baseUrl = approvalBase(), allowQueue = false))
    }

    /**
     * When APPROVAL_REMOTE_ENABLED is set at build time, approvals use the
     * approval-service gateway; otherwise they stay on the existing backend.
     */
    private fun approvalBase(): String? {
        if (!BuildConfig.APPROVAL_REMOTE_ENABLED) return null
        val base = BuildConfig.APPROVAL_REMOTE_BASE_URL.trim().trimEnd('/')
        if (base.isBlank()) return null
        return if (base.endsWith("/api/v1")) base else "$base/api/v1"
    }

    suspend fun customers(
        keyword: String? = null,
        page: Int = 1,
        size: Int = 20
    ): PageData<Customer> {
        val params = buildList {
            add("current" to page.toString())
            add("size" to size.toString())
            if (!keyword.isNullOrBlank()) add("keyword" to keyword)
        }
        return decode(execute("GET", "crm/customers", params = params))
    }

    suspend fun createCustomer(body: CustomerBody): String {
        val jsonBody = json.encodeToString(CustomerBody.serializer(), body)
        return decode(execute("POST", "crm/customers", jsonBody))
    }

    suspend fun leaveTypes(): List<LeaveType> = decode(execute("GET", "hr/leave/types"))

    suspend fun myLeaveRequests(): PageData<LeaveRequestView> {
        val params = listOf("current" to "1", "size" to "50")
        return decode(execute("GET", "hr/leave/requests/my", params = params))
    }

    suspend fun submitLeave(body: LeaveBody): LeaveRequestView {
        val jsonBody = json.encodeToString(LeaveBody.serializer(), body)
        return decode(execute("POST", "hr/leave/requests", jsonBody))
    }

    suspend fun cancelLeave(id: String) {
        ensureOk(execute("POST", "hr/leave/requests/$id/cancel", null, allowQueue = false))
    }

    suspend fun followUpReminders(scope: String = "TODAY"): PageData<FollowUp> {
        val params = buildList {
            add("scope" to scope)
            add("current" to "1")
            add("size" to "50")
        }
        return decode(execute("GET", "crm/follow-ups/reminders", params = params))
    }

    suspend fun createFollowUp(
        customerId: String,
        type: String,
        content: String,
        nextTime: String? = null
    ): String {
        val body = json.encodeToString(
            FollowUpBody.serializer(),
            FollowUpBody(customerId = customerId, type = type, content = content, nextTime = nextTime)
        )
        return decode(execute("POST", "crm/follow-ups", body))
    }

    suspend fun products(keyword: String? = null): PageData<Product> {
        val params = buildList {
            add("current" to "1")
            add("size" to "100")
            if (!keyword.isNullOrBlank()) add("keyword" to keyword)
        }
        return decode(execute("GET", "inventory/products", params = params))
    }

    suspend fun suppliers(): List<IdName> {
        val params = listOf("current" to "1", "size" to "200", "status" to "1")
        return decode<PageData<IdName>>(execute("GET", "purchase/suppliers", params = params)).records
    }

    suspend fun warehouses(): List<IdName> =
        decode(execute("GET", "inventory/warehouses/options"))

    /** Warehouse dropdown available to any logged-in user (no warehouse admin permission needed). */
    suspend fun warehouseOptions(): List<IdName> =
        decode(execute("GET", "inventory/warehouses/options"))

    // Stock-changing confirm/receive actions use allowQueue = false: never silently queue them offline
    // and tell the boss an unconfirmed inbound/outbound already succeeded.
    suspend fun purchaseOrdersByStatus(status: String, page: Int = 1, size: Int = 50): PageData<PurchaseOrderRow> {
        val params = buildList {
            add("current" to page.toString())
            add("size" to size.toString())
            if (status.isNotBlank()) add("status" to status)
        }
        return decode(execute("GET", "purchase/orders", params = params))
    }

    suspend fun receivePurchaseOrder(
        id: String,
        warehouseId: String,
        quantities: List<Pair<String, String>>
    ) {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("warehouseId", kotlinx.serialization.json.JsonPrimitive(warehouseId))
            put("items", kotlinx.serialization.json.buildJsonArray {
                for ((orderItemId, qty) in quantities) {
                    add(kotlinx.serialization.json.buildJsonObject {
                        put("orderItemId", kotlinx.serialization.json.JsonPrimitive(orderItemId))
                        put("quantity", kotlinx.serialization.json.JsonPrimitive(qty))
                    })
                }
            })
        }
        val text = execute(
            "POST", "purchase/orders/$id/receive",
            json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), body),
            allowQueue = false
        )
        ensureOk(text)
    }

    suspend fun salesDeliveriesByStatus(
        status: String,
        logisticsStatus: String? = null,
        page: Int = 1,
        size: Int = 50
    ): PageData<SalesDeliveryRow> {
        val params = buildList {
            add("current" to page.toString())
            add("size" to size.toString())
            if (status.isNotBlank()) add("status" to status)
            if (!logisticsStatus.isNullOrBlank()) add("logisticsStatus" to logisticsStatus)
        }
        return decode(execute("GET", "sales/deliveries", params = params))
    }

    suspend fun confirmSalesDelivery(id: String) {
        ensureOk(execute("POST", "sales/deliveries/$id/confirm", null, allowQueue = false))
    }

    suspend fun shipSalesDelivery(id: String, logisticsCompany: String, trackingNo: String) {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("logisticsCompany", kotlinx.serialization.json.JsonPrimitive(logisticsCompany.trim()))
            put("trackingNo", kotlinx.serialization.json.JsonPrimitive(trackingNo.trim()))
        }
        val text = execute(
            "POST", "sales/deliveries/$id/ship",
            json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), body),
            allowQueue = false
        )
        ensureOk(text)
    }

    suspend fun createExpenseDraft(
        title: String,
        amount: String,
        remark: String?,
        category: String = "其他",
        expenseDate: String = java.time.LocalDate.now().toString()
    ): String {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("title", kotlinx.serialization.json.JsonPrimitive(title))
            put("expenseDate", kotlinx.serialization.json.JsonPrimitive(expenseDate))
            if (!remark.isNullOrBlank()) put("remark", kotlinx.serialization.json.JsonPrimitive(remark))
            put("items", kotlinx.serialization.json.buildJsonArray {
                add(kotlinx.serialization.json.buildJsonObject {
                    put("amount", kotlinx.serialization.json.JsonPrimitive(amount))
                    put("category", kotlinx.serialization.json.JsonPrimitive(category))
                })
            })
        }
        return decode(execute("POST", "finance/expenses",
            json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), body)))
    }

    suspend fun createPurchaseDraft(
        supplierId: String,
        productId: String,
        quantity: String,
        unitPrice: String?
    ): String {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("supplierId", kotlinx.serialization.json.JsonPrimitive(supplierId))
            put("orderDate", kotlinx.serialization.json.JsonPrimitive(java.time.LocalDate.now().toString()))
            put("items", kotlinx.serialization.json.buildJsonArray {
                add(kotlinx.serialization.json.buildJsonObject {
                    put("productId", kotlinx.serialization.json.JsonPrimitive(productId))
                    put("quantity", kotlinx.serialization.json.JsonPrimitive(quantity))
                    if (!unitPrice.isNullOrBlank()) {
                        put("unitPrice", kotlinx.serialization.json.JsonPrimitive(unitPrice))
                    }
                })
            })
        }
        return decode(execute("POST", "purchase/orders",
            json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), body)))
    }

    suspend fun createStockOutDraft(
        warehouseId: String,
        productId: String,
        quantity: String
    ): String {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("warehouseId", kotlinx.serialization.json.JsonPrimitive(warehouseId))
            put("bizDate", kotlinx.serialization.json.JsonPrimitive(java.time.LocalDate.now().toString()))
            put("items", kotlinx.serialization.json.buildJsonArray {
                add(kotlinx.serialization.json.buildJsonObject {
                    put("productId", kotlinx.serialization.json.JsonPrimitive(productId))
                    put("quantity", kotlinx.serialization.json.JsonPrimitive(quantity))
                })
            })
        }
        return decode(execute("POST", "inventory/stock-outs",
            json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), body)))
    }

    suspend fun createContract(body: ContractBody): String {
        val jsonBody = json.encodeToString(ContractBody.serializer(), body)
        return decode(execute("POST", "sales/contracts", jsonBody))
    }

    suspend fun submitContract(id: String) {
        ensureOk(execute("POST", "sales/contracts/$id/submit", null, allowQueue = false))
    }

    suspend fun contracts(
        keyword: String? = null,
        page: Int = 1,
        size: Int = 20
    ): PageData<Contract> {
        val params = buildList {
            add("current" to page.toString())
            add("size" to size.toString())
            if (!keyword.isNullOrBlank()) add("keyword" to keyword)
        }
        return decode(execute("GET", "sales/contracts", params = params))
    }

    suspend fun stocks(
        keyword: String? = null,
        page: Int = 1,
        size: Int = 20
    ): PageData<Stock> {
        val params = buildList {
            add("current" to page.toString())
            add("size" to size.toString())
            if (!keyword.isNullOrBlank()) add("keyword" to keyword)
        }
        return decode(execute("GET", "inventory/stocks", params = params))
    }

    suspend fun myPayrolls(page: Int = 1, size: Int = 20): PageData<Payroll> {
        val params = listOf("current" to page.toString(), "size" to size.toString())
        return decode(execute("GET", "performance/payrolls/my", params = params))
    }

    suspend fun receivables(
        status: String? = null,
        page: Int = 1,
        size: Int = 20
    ): PageData<Receivable> {
        val params = buildList {
            add("current" to page.toString())
            add("size" to size.toString())
            if (!status.isNullOrBlank()) add("status" to status)
        }
        return decode(execute("GET", "finance/receivables", params = params))
    }

    suspend fun receiveReceivable(id: String, amount: Double, remark: String?): ReceiveResult {
        val body = kotlinx.serialization.json.buildJsonObject {
            put("amount", kotlinx.serialization.json.JsonPrimitive(amount))
            if (!remark.isNullOrBlank()) put("remark", kotlinx.serialization.json.JsonPrimitive(remark))
        }
        return decode(execute(
            "POST",
            "finance/receivables/$id/receive",
            json.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), body)
        ))
    }

    suspend fun notifications(page: Int = 1, size: Int = 20): PageData<Notification> {
        val params = listOf("current" to page.toString(), "size" to size.toString())
        return decode(execute("GET", "notifications", params = params))
    }

    suspend fun unreadNotificationCount(): Long =
        decode(execute("GET", "notifications/unread-count"))

    suspend fun markNotificationRead(id: String) {
        ensureOk(execute("POST", "notifications/$id/read"))
    }

    suspend fun markAllNotificationsRead() {
        ensureOk(execute("POST", "notifications/read-all"))
    }

    suspend fun invoices(keyword: String? = null): PageData<InvoiceSummary> {
        val params = buildList {
            add("current" to "1")
            add("size" to "50")
            if (!keyword.isNullOrBlank()) add("keyword" to keyword)
        }
        return decode(execute("GET", "finance/invoices", params = params))
    }

    suspend fun myExpenses(page: Int = 1, size: Int = 20): PageData<MyExpenseItem> {
        val params = listOf("current" to page.toString(), "size" to size.toString())
        return decode(execute("GET", "finance/expenses", params = params))
    }

    suspend fun submitExpense(id: String) {
        execute("POST", "finance/expenses/$id/submit", null, allowQueue = false).let { ensureBusinessOk(it) }
    }

    suspend fun withdrawExpense(id: String) {
        execute("POST", "finance/expenses/$id/withdraw", null, allowQueue = false).let { ensureBusinessOk(it) }
    }

    private fun ensureBusinessOk(text: String) {
        val obj = json.parseToJsonElement(text).jsonObject
        val code = obj["code"]?.jsonPrimitive?.contentOrNull
        if (code != "0000") {
            val msg = obj["msg"]?.jsonPrimitive?.contentOrNull ?: "操作失败"
            throw ApiException(code ?: "BIZ_ERROR", msg)
        }
    }

    suspend fun approvalAttachments(id: String): List<Attachment> {
        return decode(execute("GET", "approvals/$id/attachments"))
    }

    suspend fun attachments(bizType: String, bizId: String): List<Attachment> {
        val params = listOf("bizType" to bizType, "bizId" to bizId)
        return decode(execute("GET", "files/attachments", params = params))
    }

    suspend fun uploadAttachment(
        bizType: String,
        bizId: String,
        fileName: String,
        contentType: String,
        bytes: ByteArray
    ) {
        withContext(Dispatchers.IO) {
            val url = session.apiBase().toHttpUrl().newBuilder()
                .addPathSegments("files/attachments")
                .addQueryParameter("bizType", bizType)
                .addQueryParameter("bizId", bizId)
                .build()
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file", fileName,
                    bytes.toRequestBody(contentType.toMediaTypeOrNull())
                )
                .build()
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${session.token}")
                .post(body)
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ApiException("HTTP_${response.code}", "上传失败 HTTP ${response.code}")
                }
                ensureOk(text)
            }
        }
    }

    suspend fun downloadAttachment(fileId: String): ByteArray = withContext(Dispatchers.IO) {
        val url = session.apiBase().toHttpUrl().newBuilder()
            .addPathSegments("files/$fileId")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${session.token}")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw ApiException("HTTP_${response.code}", "下载失败 HTTP ${response.code}")
            }
            response.body?.bytes() ?: ByteArray(0)
        }
    }

    suspend fun clockStatus(
        wifi: WifiSnapshot,
        latitude: Double? = null,
        longitude: Double? = null
    ): ClockStatus {
        val params = buildList {
            if (!wifi.ssid.isNullOrBlank()) add("wifiSsid" to wifi.ssid)
            if (!wifi.bssid.isNullOrBlank()) add("wifiBssid" to wifi.bssid)
            if (latitude != null) add("latitude" to latitude.toString())
            if (longitude != null) add("longitude" to longitude.toString())
        }
        return decode(execute("GET", "hr/attendance/clock/status", params = params))
    }

    suspend fun clock(
        type: String,
        reason: String?,
        wifi: WifiSnapshot,
        slotNo: Int? = null,
        latitude: Double? = null,
        longitude: Double? = null,
        address: String? = null,
        device: String? = null
    ): ClockRecord {
        val body = json.encodeToString(
            ClockBody.serializer(),
            ClockBody(
                clockType = type,
                reason = reason,
                wifiSsid = wifi.ssid,
                wifiBssid = wifi.bssid,
                slotNo = slotNo,
                latitude = latitude,
                longitude = longitude,
                address = address,
                device = device
            )
        )
        return decode(execute("POST", "hr/attendance/clock", body, allowQueue = false))
    }

    suspend fun myClocks(month: String? = null): List<ClockRecord> {
        val params = buildList { if (!month.isNullOrBlank()) add("month" to month) }
        return decode(execute("GET", "hr/attendance/clocks/mine", params = params))
    }

    suspend fun attendanceSummary(month: String): AttendanceSummary {
        return decode(execute("GET", "hr/attendance/mine/summary", params = listOf("month" to month)))
    }

    suspend fun attendanceCalendar(month: String): List<AttendanceDay> {
        return decode(execute("GET", "hr/attendance/mine/calendar", params = listOf("month" to month)))
    }

    suspend fun myAttendanceApplies(): PageData<AttendanceApplyView> {
        val params = listOf("current" to "1", "size" to "30")
        return decode(execute("GET", "hr/attendance/applies/my", params = params))
    }

    suspend fun submitAttendanceApply(body: AttendanceApplyBody): AttendanceApplyView {
        val jsonBody = json.encodeToString(AttendanceApplyBody.serializer(), body)
        return decode(execute("POST", "hr/attendance/applies", jsonBody))
    }

    suspend fun cancelAttendanceApply(id: String) {
        ensureOk(execute("POST", "hr/attendance/applies/$id/cancel", null, allowQueue = false))
    }

    suspend fun logout() {
        val refresh = session.refreshToken
        val body = if (refresh.isBlank()) null else {
            json.encodeToString(RefreshBody.serializer(), RefreshBody(refresh))
        }
        runCatching { execute("POST", "auth/logout", body) }
    }

    private inline fun <reified T> decode(text: String): T {
        val envelope = json.decodeFromString<Envelope<T>>(text)
        if (envelope.code != "0000") {
            if (envelope.code == "8888") session.clearLogin()
            throw ApiException(envelope.code, envelope.msg ?: "请求失败")
        }
        return envelope.data ?: throw ApiException(envelope.code, envelope.msg ?: "服务器返回空数据")
    }

    private fun ensureOk(text: String) {
        val envelope = json.decodeFromString<Envelope<JsonElement>>(text)
        if (envelope.code != "0000") {
            if (envelope.code == "8888") session.clearLogin()
            throw ApiException(envelope.code, envelope.msg ?: "请求失败")
        }
    }

    suspend fun leads(keyword: String? = null, status: String? = null): PageData<Lead> {
        val params = buildList {
            add("current" to "1")
            add("size" to "50")
            if (!keyword.isNullOrBlank()) add("keyword" to keyword)
            if (!status.isNullOrBlank()) add("status" to status)
        }
        return decode(execute("GET", "crm/leads", params = params))
    }

    suspend fun createLead(body: LeadBody): String {
        val jsonBody = json.encodeToString(LeadBody.serializer(), body)
        return decode(execute("POST", "crm/leads", jsonBody))
    }

    suspend fun myKpiSummary(period: String): KpiSummaryItem? {
        val text = execute("GET", "performance/kpi/my", params = listOf("period" to period))
        val envelope = json.decodeFromString<Envelope<KpiSummaryItem?>>(text)
        if (envelope.code != "0000") {
            if (envelope.code == "8888") session.clearLogin()
            throw ApiException(envelope.code, envelope.msg ?: "请求失败")
        }
        return envelope.data
    }

    suspend fun convertLead(id: String): String =
        decode(execute("POST", "crm/leads/$id/convert", null, allowQueue = false))

    suspend fun leadFollowUps(leadId: String): List<LeadFollow> =
        decode(execute("GET", "crm/leads/$leadId/follow-ups"))

    suspend fun addLeadFollowUp(leadId: String, content: String, nextFollowTime: String? = null): LeadFollow {
        val body = json.encodeToString(LeadFollowBody.serializer(), LeadFollowBody(content, nextFollowTime))
        return decode(execute("POST", "crm/leads/$leadId/follow-ups", body))
    }

    suspend fun workLogs(date: String, ownerId: String? = null): WorkLogReport {
        val params = buildList {
            add("date" to date)
            add("current" to "1")
            add("size" to "50")
            if (!ownerId.isNullOrBlank()) add("ownerId" to ownerId)
        }
        return decode(execute("GET", "crm/work-logs", params = params))
    }

    private suspend fun execute(
        method: String,
        path: String,
        body: String? = null,
        auth: Boolean = true,
        allowRefresh: Boolean = true,
        params: List<Pair<String, String>> = emptyList(),
        baseUrl: String? = null,
        allowQueue: Boolean = true,
        idempotencyKey: String? = null
    ): String = withContext(Dispatchers.IO) {
        val url = (baseUrl ?: session.apiBase()).toHttpUrl().newBuilder().apply {
            path.trim('/').split('/').filter { it.isNotBlank() }.forEach { addPathSegment(it) }
            params.forEach { (key, value) -> addQueryParameter(key, value) }
        }.build()

        val builder = Request.Builder().url(url)
        if (auth && session.token.isNotBlank()) {
            builder.header("Authorization", "Bearer ${session.token}")
        }
        if (auth && session.companyId.isNotBlank() && session.companyId != "ALL") {
            builder.header("X-Company-Id", session.companyId)
        }
        val writeKey = if (method == "POST" || method == "PUT" || method == "DELETE") {
            idempotencyKey ?: java.util.UUID.randomUUID().toString()
        } else {
            null
        }
        if (writeKey != null) {
            builder.header("Idempotency-Key", writeKey)
        }

        val requestBody = body?.toRequestBody(mediaType)
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(requestBody ?: ByteArray(0).toRequestBody(mediaType))
            "PUT" -> builder.put(requestBody ?: ByteArray(0).toRequestBody(mediaType))
            "DELETE" -> builder.delete()
            else -> error("Unsupported method $method")
        }

        val sentToken = session.token
        try {
            client.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val backendMsg = runCatching {
                        json.parseToJsonElement(text).jsonObject["msg"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    throw ApiException("HTTP_${response.code}",
                        if (!backendMsg.isNullOrBlank()) backendMsg else "服务器繁忙（${response.code}），请稍后重试")
                }
                if (auth && allowRefresh && isExpired(text)) {
                    if (refreshTokens(sentToken)) {
                        return@withContext execute(
                            method, path, body, auth = true, allowRefresh = false,
                            params = params, baseUrl = baseUrl, allowQueue = allowQueue,
                            idempotencyKey = writeKey
                        )
                    }
                    // Refresh token itself expired/revoked: clear dead session so user lands on login cleanly.
                    session.clearLogin()
                }
                if (auth && path != "auth/password" && isMustChangePassword(text)) {
                    session.updateMustChangePassword(true)
                }
                return@withContext text
            }
        } catch (e: javax.net.ssl.SSLException) {
            // Certificate / hostname validation failure is a TLS configuration issue, not generic offline.
            throw ApiException("SSL_ERROR", "服务器 HTTPS 证书校验失败，请确认地址为 https:// 且证书在有效期内")
        } catch (e: java.io.IOException) {
            if (allowQueue && auth && writeKey != null && !path.startsWith("auth/")) {
                OfflineQueue.enqueue(
                    method, path, body, params,
                    idempotencyKey = writeKey,
                    userName = session.userName,
                    companyId = session.companyId
                )
                throw ApiException("OFFLINE_QUEUED", "网络不可用，操作已排队，恢复网络后自动重试")
            }
            throw ApiException("NETWORK_ERROR", "网络连接失败，请检查网络或稍后重试")
        }
    }

    /**
     * Replays queued writes belonging to the current user/company.
     * Only business code 0000 removes an item from the queue; business conflicts and
     * expired tokens keep the item and surface a visible error instead of losing data.
     */
    suspend fun flushQueue() = flushMutex.withLock {
        val curUser = session.userName
        val curCompany = session.companyId
        OfflineQueue.bindScope(curUser, curCompany)
        val candidates = OfflineQueue.snapshot().filter { item ->
            (item.userName.isBlank() || item.userName == curUser) &&
                (item.companyId.isBlank() || item.companyId == "ALL" || curCompany == "ALL" || item.companyId == curCompany)
        }
        val failures = mutableListOf<String>()
        for (item in candidates) {
            var handled = false
            var attempt = 0
            while (!handled && attempt < 2) {
                attempt++
                try {
                    val text = execute(
                        item.method, item.path, item.body, auth = true,
                        allowRefresh = false,
                        params = item.params.map { it.getOrElse(0) { "" } to it.getOrElse(1) { "" } },
                        allowQueue = false,
                        idempotencyKey = item.idempotencyKey
                    )
                    val code = runCatching {
                        json.parseToJsonElement(text).jsonObject["code"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    when {
                        code == "0000" -> {
                            OfflineQueue.remove(item.id)
                            handled = true
                        }
                        code == "8888" -> {
                            if (attempt == 1 && refreshTokens(session.token)) {
                                continue // token refreshed; retry same queued write once
                            }
                            failures.add("登录状态已过期，重新登录后请重试同步")
                            handled = true
                        }
                        else -> {
                            val msg = runCatching {
                                json.parseToJsonElement(text).jsonObject["msg"]?.jsonPrimitive?.contentOrNull
                            }.getOrNull()
                            failures.add(msg ?: "业务被拒绝（${code ?: "HTTP 非预期响应"}）")
                            handled = true
                        }
                    }
                } catch (e: ApiException) {
                    if (e.code == "NETWORK_ERROR" || e.code == "OFFLINE_QUEUED") {
                        OfflineQueue.markError("网络仍不稳定，剩余 ${OfflineQueue.snapshot().size} 条操作待网络恢复后同步")
                        return@withLock
                    }
                    failures.add("HTTP 异常（${e.message ?: e.code}），已保留在待同步队列")
                    handled = true
                } catch (e: Exception) {
                    failures.add(e.message ?: "未知异常，已保留在待同步队列")
                    handled = true
                }
            }
        }
        if (failures.isNotEmpty()) {
            val unique = failures.distinct()
            OfflineQueue.markError("有 ${failures.size} 项离线操作未成功（已保留）：${unique.take(2).joinToString("；")}")
        } else {
            OfflineQueue.markError(null)
        }
        OfflineQueue.refreshCount()
    }

    suspend fun ensureFreshToken() {
        if (session.token.isNotBlank() && isTokenExpired(session.token) && session.refreshToken.isNotBlank()) {
            refreshTokens(session.token)
        }
    }

    private fun isTokenExpired(token: String): Boolean = runCatching {
        val parts = token.split('.')
        if (parts.size < 2) return false
        val payload = String(android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP), Charsets.UTF_8)
        val exp = json.parseToJsonElement(payload).jsonObject["exp"]?.jsonPrimitive?.longOrNull ?: return false
        (exp * 1000L) - 30_000L <= System.currentTimeMillis()
    }.getOrDefault(false)

    private fun isExpired(text: String): Boolean = runCatching {
        val code = json.parseToJsonElement(text).jsonObject["code"]?.jsonPrimitive?.contentOrNull
        code == "8888" || code == "9999"
    }.getOrDefault(false)

    private fun isMustChangePassword(text: String): Boolean = runCatching {
        json.parseToJsonElement(text).jsonObject["code"]?.jsonPrimitive?.contentOrNull == "A0412"
    }.getOrDefault(false)

    /**
     * 并发请求同时拿到 8888 时，只让第一个真正去刷新，其余请求等锁释放后
     * 发现 token 已变化就直接重试，避免重复使用一次性 refreshToken 导致互踢。
     */
    private suspend fun refreshTokens(failedToken: String): Boolean = refreshMutex.withLock {
        if (session.token != failedToken && session.token.isNotBlank()) return@withLock true
        val refresh = session.refreshToken
        if (refresh.isBlank()) return@withLock false
        runCatching {
            val body = json.encodeToString(RefreshBody.serializer(), RefreshBody(refresh))
            val text = execute(
                "POST", "auth/refreshToken", body, auth = false, allowRefresh = false
            )
            val envelope = json.decodeFromString<Envelope<LoginResult>>(text)
            val data = envelope.data
            if (envelope.code == "0000" && data?.token != null) {
                session.updateTokens(data.token, data.refreshToken)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }
}
