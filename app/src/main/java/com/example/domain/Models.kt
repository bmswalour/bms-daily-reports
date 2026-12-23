package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// --- ENUMS (Safe deserialization via safeEnum) ---

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
  enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default

enum class PaymentMode(val label: String) {
  CASH("Cash"),
  UPI("UPI"),
  BANK("Bank"),
  OTHER("Other"),
}

enum class PaymentStatus(val label: String) {
  RECEIVED("Received"),
  PENDING("Pending"),
}

enum class ExpenseScope(val label: String) {
  BUSINESS("Business"),
  PERSONAL("Personal"),
}

enum class ExpenseEntryMode(val label: String) {
  INDIVIDUAL("Individual"),
  DAILY_TOTAL("Daily Total"),
}

enum class RecordStatus(val label: String) {
  ACTIVE("Active"),
  VOIDED("Voided"),
}

enum class ClosingStatus(val label: String) {
  CLOSED("Closed"),
  REOPENED("Reopened"),
}

enum class TransactionFlowType(val label: String) {
  STANDARD("Standard"),
  WITHDRAWAL("Withdrawal"),
  DEPOSIT_TRANSFER("Deposit / Transfer"),
}

enum class ReportBalanceMode(val label: String, val formula: String) {
  MODE_B("Standard", "Closing = Opening Balance + Money In − Money Out"),
}

enum class ThemeMode(val label: String) {
  LIGHT("Light"),
  DARK("Dark"),
  SYSTEM("System"),
}

enum class PrimaryColorKey(val label: String) {
  NAVY("Navy Blue"),
  SLATE("Executive Slate"),
  INDIGO("Deep Indigo"),
  TEAL("Ledger Teal"),
}

enum class LayoutDensity(val label: String) {
  COMFORTABLE("Comfortable"),
  COMPACT("Compact"),
}

enum class RecurringFrequency(val label: String) {
  MONTHLY("Monthly"),
  WEEKLY("Weekly"),
}

enum class BackupType(val label: String) {
  MANUAL("Manual Backup"),
  CLOUD("Cloud Snapshot"),
  EXPORT("File Export"),
  PRE_RESTORE("Pre-Restore Safety"),
}

enum class DateRangeFilter(val label: String) {
  TODAY("Today"),
  YESTERDAY("Yesterday"),
  THIS_WEEK("This Week"),
  THIS_MONTH("This Month"),
  CUSTOM("Custom"),
}

// --- FIRESTORE DATA MODELS (@Keep, @IgnoreExtraProperties, defaults, no is-prefixed booleans) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val email: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BusinessSettings(
  @DocumentId val id: String = "",
  val appName: String = "BMS Daily REPORT",
  val businessName: String = "My Business",
  val businessAddress: String = "",
  val contactNumber: String = "",
  val currencyCode: String = "INR",
  val dateFormat: String = "dd MMM yyyy",
  val financialYear: String = "2026-27",
  val defaultReportMode: String = ReportBalanceMode.MODE_B.name,
  val defaultOpeningBalancePaise: Long = 0L,
  val defaultPaymentMode: String = PaymentMode.CASH.name,
  val themeMode: String = ThemeMode.LIGHT.name,
  val primaryColorKey: String = PrimaryColorKey.NAVY.name,
  val layoutDensity: String = LayoutDensity.COMFORTABLE.name,
  val pinEnabled: Boolean = false,
  val pinHash: String = "",
  val seededDefaults: Boolean = false,
  val lastBackupAtMs: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ServiceItem(
  @DocumentId val id: String = "",
  val name: String = "",
  val category: String = "General",
  val defaultChargePaise: Long = 0L,
  val defaultIncomePaise: Long = 0L,
  val description: String = "",
  val activeStatus: Boolean = true,
  val archived: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TransactionEntry(
  @DocumentId val id: String = "",
  val clientMutationId: String = "",
  val dateKey: String = "",
  val timeKey: String = "00:00",
  val monthKey: String = "",
  val customerId: String = "",
  val customerName: String = "",
  val mobileNumber: String = "",
  val serviceId: String = "",
  val serviceNameSnapshot: String = "",
  val serviceCategorySnapshot: String = "",
  val transactionAmountPaise: Long = 0L,
  val businessIncomePaise: Long = 0L,
  val paidAmountPaise: Long? = null,
  val flowType: String = "",
  val cashInPaise: Long = 0L,
  val cashOutPaise: Long = 0L,
  val bankInPaise: Long = 0L,
  val bankOutPaise: Long = 0L,
  val paymentMode: String = PaymentMode.CASH.name,
  val paymentStatus: String = PaymentStatus.RECEIVED.name,
  val notes: String = "",
  val referenceNumber: String = "",
  val voidReason: String = "",
  val recordStatus: String = RecordStatus.ACTIVE.name,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  fun resolvedFlowType(): TransactionFlowType =
    if (flowType.isNotBlank()) {
      safeEnum(flowType, TransactionFlowType.STANDARD)
    } else {
      inferFlowTypeFromName(serviceNameSnapshot)
    }

  /** Old RECEIVED entries without paidAmountPaise are treated as fully paid; PENDING as 0. */
  fun resolvedPaidAmountPaise(): Long {
    val explicit = paidAmountPaise
    return if (explicit != null) {
      explicit.coerceIn(0L, businessIncomePaise.coerceAtLeast(0L))
    } else {
      if (safeEnum(paymentStatus, PaymentStatus.RECEIVED) == PaymentStatus.RECEIVED) {
        businessIncomePaise.coerceAtLeast(0L)
      } else {
        0L
      }
    }
  }

  fun balanceDuePaise(): Long =
    (businessIncomePaise - resolvedPaidAmountPaise()).coerceAtLeast(0L)
}

fun inferFlowTypeFromName(serviceName: String): TransactionFlowType {
  val lower = serviceName.lowercase()
  return when {
    lower.contains("withdraw") || lower.contains("aeps") -> TransactionFlowType.WITHDRAWAL
    lower.contains("deposit") || lower.contains("transfer") || lower.contains("dmt") -> TransactionFlowType.DEPOSIT_TRANSFER
    else -> TransactionFlowType.STANDARD
  }
}

@Keep
@IgnoreExtraProperties
data class ExpenseEntry(
  @DocumentId val id: String = "",
  val clientMutationId: String = "",
  val dateKey: String = "",
  val timeKey: String = "00:00",
  val monthKey: String = "",
  val categoryId: String = "",
  val categoryNameSnapshot: String = "",
  val expenseName: String = "",
  val amountPaise: Long = 0L,
  val paymentMode: String = PaymentMode.CASH.name,
  val expenseScope: String = ExpenseScope.BUSINESS.name,
  val entryMode: String = ExpenseEntryMode.INDIVIDUAL.name,
  val description: String = "",
  val notes: String = "",
  val voidReason: String = "",
  val recurringId: String = "",
  val recordStatus: String = RecordStatus.ACTIVE.name,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentCollection(
  @DocumentId val id: String = "",
  val clientMutationId: String = "",
  val transactionId: String = "",
  val customerName: String = "",
  val dateKey: String = "",
  val timeKey: String = "00:00",
  val monthKey: String = "",
  val amountPaise: Long = 0L,
  val paymentMode: String = PaymentMode.CASH.name,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ExpenseCategory(
  @DocumentId val id: String = "",
  val name: String = "",
  val expenseScope: String = ExpenseScope.BUSINESS.name,
  val activeStatus: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CustomerRecord(
  @DocumentId val id: String = "",
  val name: String = "",
  val mobileNumber: String = "",
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DailyClosing(
  @DocumentId val id: String = "",
  val dateKey: String = "",
  val totalTransactions: Long = 0L,
  val totalIncomePaise: Long = 0L,
  val totalExpensePaise: Long = 0L,
  val personalExpensePaise: Long = 0L,
  val netProfitPaise: Long = 0L,
  val cashInPaise: Long = 0L,
  val upiInPaise: Long = 0L,
  val bankInPaise: Long = 0L,
  val otherInPaise: Long = 0L,
  val cashOutPaise: Long = 0L,
  val upiOutPaise: Long = 0L,
  val bankOutPaise: Long = 0L,
  val otherOutPaise: Long = 0L,
  val pendingReceivablesPaise: Long = 0L,
  val closingCashBalancePaise: Long = 0L,
  val openingCashPaise: Long? = null,
  val countedCashPaise: Long? = null,
  val cashVariancePaise: Long? = null,
  val bankUpiMovementPaise: Long = 0L,
  val closingStatus: String = ClosingStatus.CLOSED.name,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class OpeningBalance(
  @DocumentId val id: String = "",
  val monthKey: String = "",
  val cashPaise: Long = 0L,
  val bankPaise: Long = 0L,
  val upiPaise: Long = 0L,
  val totalPaise: Long = 0L,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RecurringExpense(
  @DocumentId val id: String = "",
  val expenseName: String = "",
  val categoryId: String = "",
  val categoryNameSnapshot: String = "",
  val amountPaise: Long = 0L,
  val paymentMode: String = PaymentMode.CASH.name,
  val expenseScope: String = ExpenseScope.BUSINESS.name,
  val frequency: String = RecurringFrequency.MONTHLY.name,
  val dayOfMonth: Long = 1L,
  val lastPostedPeriodKey: String = "",
  val autoConfirm: Boolean = false,
  val activeStatus: Boolean = true,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
  @DocumentId val id: String = "",
  val action: String = "",
  val entityType: String = "",
  val entityId: String = "",
  val summary: String = "",
  val dateKey: String = "",
  val actorUid: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BackupRecord(
  @DocumentId val id: String = "",
  val label: String = "",
  val fileName: String = "",
  val recordCount: Long = 0L,
  val backupType: String = BackupType.MANUAL.name,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)
