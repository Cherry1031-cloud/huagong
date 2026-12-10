package com.huagong.erp.nativeapp.data

import kotlinx.serialization.Serializable

@Serializable
data class Envelope<T>(
    val code: String = "",
    val msg: String? = null,
    val data: T? = null,
    val traceId: String? = null
)

@Serializable
data class PageData<T>(
    val records: List<T> = emptyList(),
    val total: Long = 0,
    val current: Long = 1,
    val size: Long = 10
)

@Serializable
data class LoginBody(
    val userName: String,
    val password: String,
    val rememberMe: Boolean = true,
    val tenantCode: String? = null
)

@Serializable
data class LoginResult(
    val token: String? = null,
    val refreshToken: String? = null,
    val mfaRequired: Boolean? = null,
    val mfaToken: String? = null,
    val mfaSetupRequired: Boolean? = null
)

@Serializable
data class MfaBody(
    val mfaToken: String,
    val code: String
)

@Serializable
data class RefreshBody(val refreshToken: String)

@Serializable
data class Company(
    val id: String,
    val tenantId: String? = null,
    val code: String? = null,
    val name: String? = null,
    val sort: Int? = null,
    val status: Int? = null,
    val isDefault: Boolean = false
)

@Serializable
data class UserInfo(
    val userId: String? = null,
    val userName: String? = null,
    val roles: List<String> = emptyList(),
    val buttons: List<String> = emptyList()
)

@Serializable
data class Profile(
    val id: String? = null,
    val username: String? = null,
    val realName: String? = null,
    val nickname: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val deptName: String? = null,
    val postName: String? = null
)

@Serializable
data class DashboardSummary(
    val customerCount: Long = 0,
    val newCustomerCount: Long = 0,
    val contractCount: Long = 0,
    val contractAmount: Double? = null,
    val receivableAmount: Double? = null,
    val overdueAmount: Double? = null
)

@Serializable
data class DashboardInsights(
    val salesTrend: List<TrendPoint> = emptyList(),
    val purchaseTrend: List<TrendPoint> = emptyList(),
    val receivableAging: List<AgingBucket> = emptyList(),
    val lowStock: List<LowStockItem> = emptyList(),
    val inventoryValue: Double? = null,
    val monthSalesAmount: Double? = null,
    val monthPurchaseAmount: Double? = null,
    val monthGrossProfit: Double? = null,
    val monthCommissionAmount: Double? = null
)

@Serializable
data class TrendPoint(
    val month: String? = null,
    val amount: Double? = null,
    val grossProfit: Double? = null
)

@Serializable
data class AgingBucket(
    val label: String? = null,
    val amount: Double? = null
)

@Serializable
data class LowStockItem(
    val id: String? = null,
    val code: String? = null,
    val name: String? = null,
    val quantity: Double? = null,
    val safetyStock: Double? = null
)

@Serializable
data class Approval(
    val id: String,
    val bizType: String? = null,
    val bizNo: String? = null,
    val title: String? = null,
    val amount: Double? = null,
    val applicantName: String? = null,
    val status: String? = null,
    val currentStep: Int? = null,
    val totalSteps: Int? = null,
    val canApprove: Boolean = false,
    val createdAt: String? = null,
    val completedAt: String? = null,
    val tasks: List<ApprovalTask> = emptyList()
)

@Serializable
data class ApprovalTask(
    val id: String,
    val stepNo: Int? = null,
    val roleCode: String? = null,
    val status: String? = null,
    val approverName: String? = null,
    val comment: String? = null,
    val actedAt: String? = null
)

@Serializable
data class ApprovalAction(val comment: String? = null)

@Serializable
data class Customer(
    val id: String,
    val code: String? = null,
    val name: String? = null,
    val level: String? = null,
    val phone: String? = null,
    val ownerName: String? = null,
    val status: Int? = null,
    val address: String? = null
)

@Serializable
data class CustomerBody(
    val name: String,
    val shortName: String? = null,
    val type: String = "COMPANY",
    val level: String? = null,
    val phone: String? = null,
    val address: String? = null,
    val companyId: String? = null,
    val status: Int = 1,
    val remark: String? = null
)

@Serializable
data class LeaveType(
    val id: String,
    val code: String? = null,
    val name: String? = null,
    val annualQuotaDays: Double? = null,
    val usedDays: Double? = null,
    val remainingDays: Double? = null
)

@Serializable
data class LeaveRequestView(
    val id: String,
    val code: String? = null,
    val typeId: String? = null,
    val typeName: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val days: Double? = null,
    val halfDay: String? = null,
    val reason: String? = null,
    val status: String? = null,
    val createdAt: String? = null
)

@Serializable
data class LeaveBody(
    val typeId: Long,
    val startDate: String,
    val endDate: String,
    val halfDay: String? = null,
    val reason: String
)

@Serializable
data class Contract(
    val id: String,
    val code: String? = null,
    val title: String? = null,
    val customerName: String? = null,
    val status: String? = null,
    val totalAmount: Double? = null,
    val signDate: String? = null
)

@Serializable
data class Stock(
    val id: String,
    val productCode: String? = null,
    val productName: String? = null,
    val spec: String? = null,
    val unit: String? = null,
    val warehouseName: String? = null,
    val quantity: Double? = null
)

@Serializable
data class Payroll(
    val id: String,
    val period: String? = null,
    val realName: String? = null,
    val baseSalary: Double? = null,
    val attendanceDays: Double? = null,
    val commissionAmount: Double? = null,
    val grossAmount: Double? = null,
    val netAmount: Double? = null,
    val status: String? = null
)

@Serializable
data class Receivable(
    val id: String,
    val contractId: String? = null,
    val contractCode: String? = null,
    val contractTitle: String? = null,
    val customerName: String? = null,
    val planDate: String? = null,
    val amount: Double? = null,
    val receivedAmount: Double? = null,
    val outstandingAmount: Double? = null,
    val status: String? = null,
    val remark: String? = null
)

@Serializable
data class ReceiveResult(
    val status: String? = null,
    val approvalId: String? = null
)

@Serializable
data class Notification(
    val id: String,
    val type: String? = null,
    val title: String? = null,
    val content: String? = null,
    val bizType: String? = null,
    val bizId: String? = null,
    val level: String? = null,
    val readFlag: Int? = null,
    val createdAt: String? = null
)

@Serializable
data class Attachment(
    val id: String,
    val fileId: String? = null,
    val name: String? = null,
    val size: Long = 0,
    val contentType: String? = null,
    val uploaderName: String? = null,
    val createdAt: String? = null,
    val url: String? = null
)

@Serializable
data class AppVersion(
    val versionCode: Int = 0,
    val versionName: String = "",
    val downloadUrl: String = "",
    val notes: String = "",
    val force: Boolean = false
)

@Serializable
data class ClockStatus(
    val date: String? = null,
    val workday: Boolean = false,
    val holidayName: String? = null,
    val onCompanyNetwork: Boolean = false,
    val networkLabel: String? = null,
    val companyNetworkName: String? = null,
    val workStart: String? = null,
    val workEnd: String? = null,
    val flexMinutes: Int? = null,
    val canClockIn: Boolean = false,
    val canClockOut: Boolean = false,
    val records: List<ClockRecord> = emptyList()
)

@Serializable
data class ClockRecord(
    val id: String,
    val workDate: String? = null,
    val clockType: String? = null,
    val clockTime: String? = null,
    val method: String? = null,
    val status: String? = null,
    val reason: String? = null,
    val wifiSsid: String? = null
)

@Serializable
data class ClockBody(
    val clockType: String,
    val reason: String? = null,
    val wifiSsid: String? = null,
    val wifiBssid: String? = null
)

data class WifiSnapshot(
    val ssid: String? = null,
    val bssid: String? = null,
    val label: String = "未获取到 Wi-Fi 信息"
)

@Serializable
data class FollowUp(
    val id: String,
    val customerId: String? = null,
    val customerName: String? = null,
    val type: String? = null,
    val content: String = "",
    val nextTime: String? = null,
    val ownerName: String? = null,
    val createdAt: String? = null
)

@Serializable
data class FollowUpBody(
    val customerId: String,
    val type: String,
    val content: String,
    val nextTime: String? = null
)

@Serializable
data class Product(
    val id: String,
    val code: String? = null,
    val name: String? = null,
    val unit: String? = null,
    val salePrice: Double? = null
)

@Serializable
data class ContractItemBody(
    val productId: String? = null,
    val productName: String,
    val unit: String? = null,
    val quantity: Double,
    val unitPrice: Double
)

@Serializable
data class ContractBody(
    val customerId: String,
    val title: String,
    val type: String = "PRODUCT",
    val companyId: String? = null,
    val items: List<ContractItemBody>
)


@kotlinx.serialization.Serializable
data class IdName(
    val id: String,
    val name: String? = null,
    val code: String? = null
)


@kotlinx.serialization.Serializable
data class InvoiceSummary(
    val id: String,
    val invoiceNo: String? = null,
    val partnerName: String? = null,
    val totalAmount: Double? = null,
    val currency: String? = null,
    val status: String? = null,
    val direction: String? = null
)
