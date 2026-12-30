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
data class TenantLookupItem(
    val code: String,
    val name: String? = null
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
    val buttons: List<String> = emptyList(),
    val mustChangePassword: Boolean = false,
    val tenantCode: String? = null
)

@kotlinx.serialization.Serializable
data class ChangePasswordBody(val oldPassword: String, val newPassword: String)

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
    val canWithdraw: Boolean = false,
    val createdAt: String? = null,
    val completedAt: String? = null,
    val tasks: List<ApprovalTask> = emptyList(),
    val payload: String? = null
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
    val standardDays: Double? = null,
    val attendanceDays: Double? = null,
    val attendanceDeduction: Double? = null,
    val lateDeduction: Double? = null,
    val lateCount: Int? = null,
    val lateMinutes: Int? = null,
    val attendanceChanged: Boolean? = null,
    val commissionAmount: Double? = null,
    val performanceCoefficient: Double? = null,
    val performanceAmount: Double? = null,
    val socialInsurance: Double? = null,
    val housingFund: Double? = null,
    val incomeTax: Double? = null,
    val grossAmount: Double? = null,
    val bonusAmount: Double? = null,
    val deductionAmount: Double? = null,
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
    val force: Boolean = false,
    val fileSize: Long = 0,
    val md5: String = "",
    val publishedAt: String? = null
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
    val records: List<ClockRecord> = emptyList(),
    val groupName: String? = null,
    val shiftName: String? = null,
    val shiftType: String? = null,
    val segments: List<ClockSegment> = emptyList(),
    val nextPunch: NextPunch? = null,
    val canPunch: Boolean = false,
    val punchHint: String? = null,
    val locationMatched: Boolean = false,
    val locationLabel: String? = null,
    val locations: List<ClockLocation> = emptyList(),
    val fieldEnabled: Boolean = false,
    val fieldNeedReason: Boolean = true,
    val allowMakeup: Boolean = true,
    val freeClock: Boolean = false,
    val todayStatus: String? = null,
    val lateMinutes: Int = 0,
    val earlyMinutes: Int = 0,
    val missingCount: Int = 0,
    val overtimeMinutes: Int = 0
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
    val wifiSsid: String? = null,
    val slotNo: Int? = null,
    val slotLabel: String? = null,
    val source: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String? = null,
    val device: String? = null
)

@Serializable
data class ClockSegment(
    val slotNo: Int = 1,
    val label: String? = null,
    val start: String? = null,
    val end: String? = null,
    val inTime: String? = null,
    val outTime: String? = null,
    val inStatus: String? = null,
    val outStatus: String? = null,
    val complete: Boolean = false,
    val missing: Boolean = false
)

@Serializable
data class NextPunch(
    val slotNo: Int = 1,
    val clockType: String? = null,
    val label: String? = null,
    val start: String? = null,
    val end: String? = null
)

@Serializable
data class ClockLocation(
    val name: String? = null,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val radius: Int? = null
)

@Serializable
data class ClockBody(
    val clockType: String,
    val reason: String? = null,
    val wifiSsid: String? = null,
    val wifiBssid: String? = null,
    val slotNo: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String? = null,
    val device: String? = null
)

@Serializable
data class AttendanceDay(
    val workDate: String? = null,
    val dayType: String? = null,
    val status: String? = null,
    val inTime: String? = null,
    val outTime: String? = null,
    val lateMinutes: Int = 0,
    val earlyMinutes: Int = 0,
    val workMinutes: Int = 0,
    val overtimeMinutes: Int = 0,
    val missingCount: Int = 0,
    val leaveDays: Double = 0.0,
    val remark: String? = null
)

@Serializable
data class AttendanceSummary(
    val month: String? = null,
    val shouldDays: Int = 0,
    val actualDays: Double = 0.0,
    val lateCount: Int = 0,
    val lateMinutes: Int = 0,
    val earlyCount: Int = 0,
    val earlyMinutes: Int = 0,
    val missingCount: Int = 0,
    val absentDays: Int = 0,
    val leaveDays: Double = 0.0,
    val overtimeHours: Double = 0.0
)

@Serializable
data class AttendanceApplyView(
    val id: String,
    val code: String? = null,
    val applyType: String? = null,
    val applyDate: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val slotNo: Int? = null,
    val clockType: String? = null,
    val duration: Double? = null,
    val reason: String? = null,
    val status: String? = null,
    val createdAt: String? = null
)

@Serializable
data class AttendanceApplyBody(
    val applyType: String,
    val applyDate: String,
    val startTime: String? = null,
    val endTime: String? = null,
    val slotNo: Int? = null,
    val clockType: String? = null,
    val duration: Double? = null,
    val reason: String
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


@kotlinx.serialization.Serializable
data class Lead(
    val id: String,
    val name: String? = null,
    val contact: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val source: String? = null,
    val status: String? = null,
    val companyName: String? = null,
    val ownerName: String? = null,
    val nextFollowTime: String? = null,
    val remark: String? = null,
    val createdAt: String? = null
)

@kotlinx.serialization.Serializable
data class KpiScoreItem(
    val metricCode: String,
    val metricName: String,
    val actualValue: Double = 0.0,
    val targetValue: Double = 0.0,
    val score: Double = 0.0,
    val weight: Double = 0.0,
    val weightedScore: Double = 0.0
)

@kotlinx.serialization.Serializable
data class KpiSummaryItem(
    val employeeId: String? = null,
    val employeeName: String? = null,
    val deptName: String? = null,
    val period: String? = null,
    val totalScore: Double = 0.0,
    val grade: String? = null,
    val coefficient: Double = 0.0,
    val performanceBase: Double = 0.0,
    val performanceAmount: Double = 0.0,
    val status: String? = null,
    val scores: List<KpiScoreItem> = emptyList()
)

@kotlinx.serialization.Serializable
data class LeadBody(
    val name: String,
    val contact: String? = null,
    val phone: String? = null,
    val source: String? = null,
    val status: String? = "NEW",
    val remark: String? = null
)

@kotlinx.serialization.Serializable
data class LeadFollow(
    val id: String,
    val leadId: String? = null,
    val leadName: String? = null,
    val content: String? = null,
    val nextFollowTime: String? = null,
    val ownerName: String? = null,
    val createdAt: String? = null
)

@kotlinx.serialization.Serializable
data class LeadFollowBody(
    val content: String,
    val nextFollowTime: String? = null
)

@kotlinx.serialization.Serializable
data class WorkLogReport(
    val summary: WorkLogSummary? = null,
    val records: PageData<WorkLogView>? = null,
    val employees: List<EmployeeActivity> = emptyList(),
    val leadFollowUps: List<LeadFollow> = emptyList()
)

@kotlinx.serialization.Serializable
data class WorkLogSummary(
    val date: String? = null,
    val followUpCount: Long = 0,
    val visitCount: Long = 0,
    val customerCount: Long = 0,
    val highIntentCustomerCount: Long = 0,
    val newCustomerCount: Long = 0,
    val contractCount: Long = 0,
    val contractAmount: Double? = null,
    val receiptCount: Long = 0,
    val receiptAmount: Double? = null,
    val leadFollowUpCount: Long = 0,
    val newLeadCount: Long = 0
)

@kotlinx.serialization.Serializable
data class EmployeeActivity(
    val ownerId: String? = null,
    val ownerName: String? = null,
    val employeeNo: String? = null,
    val followUpCount: Long = 0,
    val visitCount: Long = 0,
    val customerCount: Long = 0,
    val newCustomerCount: Long = 0,
    val contractCount: Long = 0,
    val contractAmount: Double? = null,
    val approvalCount: Long = 0,
    val receiptCount: Long = 0,
    val receiptAmount: Double? = null,
    val attendanceIssueCount: Long = 0,
    val leadFollowUpCount: Long = 0,
    val newLeadCount: Long = 0,
    val clockIn: String? = null,
    val clockOut: String? = null
)

@kotlinx.serialization.Serializable
data class WorkLogView(
    val id: String,
    val customerName: String? = null,
    val type: String? = null,
    val content: String? = null,
    val ownerName: String? = null,
    val nextTime: String? = null,
    val createdAt: String? = null
)

@kotlinx.serialization.Serializable
data class MyExpenseItem(
    val id: String? = null,
    val code: String? = null,
    val title: String? = null,
    val expenseDate: String? = null,
    val totalAmount: Double? = null,
    val status: String? = null,
    val createdAt: String? = null
)

@kotlinx.serialization.Serializable
data class PurchaseOrderLine(
    val id: String,
    val productName: String? = null,
    val unit: String? = null,
    val quantity: Double? = null,
    val receivedQuantity: Double? = null
)

@kotlinx.serialization.Serializable
data class PurchaseOrderRow(
    val id: String,
    val code: String? = null,
    val supplierName: String? = null,
    val orderDate: String? = null,
    val expectedDate: String? = null,
    val status: String? = null,
    val totalQuantity: Double? = null,
    val totalAmount: Double? = null,
    val items: List<PurchaseOrderLine> = emptyList()
)

@kotlinx.serialization.Serializable
data class SalesDeliveryLine(
    val productName: String? = null,
    val quantity: Double? = null,
    val unit: String? = null
)

@kotlinx.serialization.Serializable
data class SalesDeliveryRow(
    val id: String,
    val code: String? = null,
    val contractCode: String? = null,
    val warehouseName: String? = null,
    val deliveryDate: String? = null,
    val status: String? = null,
    val logisticsStatus: String? = null,
    val logisticsCompany: String? = null,
    val trackingNo: String? = null,
    val totalQuantity: Double? = null,
    val totalAmount: Double? = null,
    val items: List<SalesDeliveryLine> = emptyList()
)
