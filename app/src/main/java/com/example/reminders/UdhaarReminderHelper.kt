package com.example.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.RecordStatus
import com.example.domain.TransactionEntry
import com.example.domain.safeEnum
import java.util.Calendar
import java.util.concurrent.TimeUnit

data class UdhaarCustomerSummary(
  val key: String,
  val customerName: String,
  val mobileNumber: String,
  val totalDuePaise: Long,
  val oldestDateKey: String,
  val entries: List<TransactionEntry>,
)

object UdhaarReminderHelper {
  const val EXTRA_OPEN_ROUTE = "extra_open_route"
  const val ROUTE_UDHAAR = "UDHAAR"

  private const val PREFS_NAME = "bms_udhaar_reminder_prefs"
  private const val KEY_DUE_COUNT = "udhaar_customer_count"
  private const val KEY_DUE_TOTAL_PAISE = "udhaar_total_paise"
  private const val KEY_SHOP_NAME = "udhaar_shop_name"

  private const val CHANNEL_ID = "udhaar_daily_reminders"
  private const val NOTIFICATION_ID = 1004
  private const val UNIQUE_WORK_NAME = "bms_udhaar_daily_10am_reminder"

  /** Groups active unpaid/partial entries by customer and sorts oldest due date first. */
  fun buildUdhaarSummaries(transactions: List<TransactionEntry>): List<UdhaarCustomerSummary> {
    val unpaid = transactions.filter {
      safeEnum(it.recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE &&
        it.balanceDuePaise() > 0L
    }
    if (unpaid.isEmpty()) return emptyList()

    val grouped = unpaid.groupBy { tx ->
      val digits = cleanIndianMobile(tx.mobileNumber)
      when {
        digits.isNotEmpty() -> "m:$digits"
        tx.customerName.isNotBlank() -> "n:${tx.customerName.trim().lowercase()}"
        else -> "t:${tx.id}"
      }
    }

    return grouped.map { (key, list) ->
      val sortedEntries = list.sortedWith(compareBy({ it.dateKey }, { it.timeKey }))
      val displayName = sortedEntries.firstNotNullOfOrNull { it.customerName.trim().takeIf(String::isNotBlank) }
        ?: "Unnamed Customer"
      val displayMobile = sortedEntries.firstNotNullOfOrNull { cleanIndianMobile(it.mobileNumber).takeIf(String::isNotEmpty) }
        ?: ""
      UdhaarCustomerSummary(
        key = key,
        customerName = displayName,
        mobileNumber = displayMobile,
        totalDuePaise = sortedEntries.sumOf { it.balanceDuePaise() },
        oldestDateKey = sortedEntries.first().dateKey,
        entries = sortedEntries,
      )
    }.sortedWith(compareBy<UdhaarCustomerSummary> { it.oldestDateKey }.thenByDescending { it.totalDuePaise })
  }

  fun cleanIndianMobile(raw: String): String {
    val digits = raw.filter { it.isDigit() }
    return when {
      digits.length >= 10 -> digits.takeLast(10)
      else -> ""
    }
  }

  /** Builds a https://wa.me/91<mobile>?text=... URI with a prefilled Hinglish reminder. */
  fun buildWhatsAppReminderUri(
    customerName: String,
    mobileNumber: String,
    amountPaise: Long,
    oldestDateKey: String,
    shopName: String,
    dateFormat: String,
  ): Uri? {
    val cleanMobile = cleanIndianMobile(mobileNumber)
    if (cleanMobile.length != 10) return null
    val formattedDate = DateUtils.formatDisplayDate(oldestDateKey, dateFormat)
    val formattedAmount = CurrencyUtils.formatPaise(amountPaise)
    val resolvedShop = shopName.trim().ifBlank { "BMS Daily REPORT" }
    val resolvedName = customerName.trim().ifBlank { "Customer" }

    val message = "Namaste $resolvedName ji,\n" +
      "$resolvedShop se yaad dilana tha ki aapka $formattedAmount udhaar $formattedDate se baaki hai.\n" +
      "Kripya suvidha anusar payment kar dein. Dhanyavaad!"

    return Uri.parse("https://wa.me/91$cleanMobile?text=${Uri.encode(message)}")
  }

  /** Saves derived count/total so the background 10 AM worker works instantaneously offline. */
  fun updateCachedSummary(
    context: Context,
    transactions: List<TransactionEntry>,
    shopName: String,
  ) {
    val summaries = buildUdhaarSummaries(transactions)
    val count = summaries.size
    val totalPaise = summaries.sumOf { it.totalDuePaise }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putInt(KEY_DUE_COUNT, count)
      .putLong(KEY_DUE_TOTAL_PAISE, totalPaise)
      .putString(KEY_SHOP_NAME, shopName.trim().ifBlank { "BMS Daily REPORT" })
      .apply()
  }

  fun isNotificationPermissionGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  /** Computes milliseconds until the next 10:00 AM local time. */
  fun computeInitialDelayTo10AmMs(nowMs: Long = System.currentTimeMillis()): Long {
    val now = Calendar.getInstance().apply { timeInMillis = nowMs }
    val target = Calendar.getInstance().apply {
      timeInMillis = nowMs
      set(Calendar.HOUR_OF_DAY, 10)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }
    if (!target.after(now)) {
      target.add(Calendar.DAY_OF_YEAR, 1)
    }
    return (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
  }

  fun scheduleDaily10AmReminder(context: Context) {
    ensureNotificationChannel(context)
    val initialDelayMs = computeInitialDelayTo10AmMs()
    val request = PeriodicWorkRequestBuilder<UdhaarReminderWorker>(24, TimeUnit.HOURS)
      .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
      .build()
    WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
      UNIQUE_WORK_NAME,
      ExistingPeriodicWorkPolicy.KEEP,
      request,
    )
  }

  internal fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val existing = manager.getNotificationChannel(CHANNEL_ID)
      if (existing == null) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          "Udhaar Reminders",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Daily 10 AM reminder showing customers with pending udhaar."
        }
        manager.createNotificationChannel(channel)
      }
    }
  }

  internal fun postUdhaarNotificationIfNeeded(context: Context) {
    if (!isNotificationPermissionGranted(context)) return
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val count = prefs.getInt(KEY_DUE_COUNT, 0)
    if (count <= 0) return
    val totalPaise = prefs.getLong(KEY_DUE_TOTAL_PAISE, 0L)

    ensureNotificationChannel(context)
    val tapIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      putExtra(EXTRA_OPEN_ROUTE, ROUTE_UDHAAR)
    }
    val pendingIntent = PendingIntent.getActivity(
      context,
      NOTIFICATION_ID,
      tapIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val customerWord = if (count == 1) "customer owes" else "customers owe"
    val body = "$count $customerWord ${CurrencyUtils.formatPaise(totalPaise)}. Tap to open Udhaar."

    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_notification_reminder)
      .setContentTitle("Udhaar Reminder")
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .setAutoCancel(true)
      .setContentIntent(pendingIntent)
      .build()

    NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
  }
}

class UdhaarReminderWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
  override suspend fun doWork(): Result {
    UdhaarReminderHelper.postUdhaarNotificationIfNeeded(applicationContext)
    return Result.success()
  }
}
