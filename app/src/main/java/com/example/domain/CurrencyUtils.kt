package com.example.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object CurrencyUtils {

  /**
   * Formats integer paise into Indian numbering format with ₹ symbol.
   * Examples: 10000L -> "₹100.00", 10000000L -> "₹1,00,000.00", -5200L -> "-₹52.00"
   */
  fun formatPaise(paise: Long, showPlus: Boolean = false, includeDecimals: Boolean = true): String {
    val isNegative = paise < 0L
    val absPaise = if (paise == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(paise)
    val rupees = absPaise / 100L
    val remPaise = absPaise % 100L

    val intPart = formatIndianInteger(rupees)
    val numberPart = if (includeDecimals) {
      "$intPart.${remPaise.toString().padStart(2, '0')}"
    } else {
      intPart
    }

    return when {
      isNegative -> "-₹$numberPart"
      showPlus && paise > 0L -> "+₹$numberPart"
      else -> "₹$numberPart"
    }
  }

  fun formatIndianInteger(value: Long): String {
    val digits = value.toString()
    if (digits.length <= 3) return digits
    val lastThree = digits.takeLast(3)
    var remaining = digits.dropLast(3)
    val groups = mutableListOf<String>()
    while (remaining.length > 2) {
      groups.add(0, remaining.takeLast(2))
      remaining = remaining.dropLast(2)
    }
    if (remaining.isNotEmpty()) {
      groups.add(0, remaining)
    }
    return groups.joinToString(",") + "," + lastThree
  }

  /**
   * Formats paise as plain decimal string for text inputs (e.g., 1050L -> "10.50", 1000L -> "10")
   */
  fun paiseToInputString(paise: Long): String {
    if (paise == 0L) return ""
    val rupees = paise / 100L
    val rem = kotlin.math.abs(paise % 100L)
    return if (rem == 0L) {
      rupees.toString()
    } else {
      "$rupees.${rem.toString().padStart(2, '0')}"
    }
  }

  fun paiseToCsvDecimal(paise: Long): String {
    val isNegative = paise < 0L
    val absPaise = kotlin.math.abs(paise)
    val rupees = absPaise / 100L
    val rem = absPaise % 100L
    val prefix = if (isNegative) "-" else ""
    return "$prefix$rupees.${rem.toString().padStart(2, '0')}"
  }

  /**
   * Precision-safe rupee input parsing using BigDecimal (never Double arithmetic).
   * Returns null if input is invalid or out of range.
   */
  fun parseRupeesToPaise(input: String, allowNegative: Boolean = false): Long? {
    val cleaned = input.trim().replace(",", "").replace("₹", "").trim()
    if (cleaned.isEmpty()) return 0L
    return try {
      val bd = BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP)
      if (!allowNegative && bd < BigDecimal.ZERO) return null
      val paise = bd.movePointRight(2).longValueExact()
      if (kotlin.math.abs(paise) > 1_000_000_000_000L) null else paise
    } catch (_: Exception) {
      null
    }
  }
}

object DateUtils {
  private val keyFmt get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
  private val monthKeyFmt get() = SimpleDateFormat("yyyy-MM", Locale.US)
  private val timeKeyFmt get() = SimpleDateFormat("HH:mm", Locale.US)
  private val monthLabelFmt get() = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
  private val shortDayFmt get() = SimpleDateFormat("dd MMM", Locale.ENGLISH)

  fun todayDateKey(): String = keyFmt.format(Date())

  fun currentMonthKey(): String = monthKeyFmt.format(Date())

  fun currentTimeKey(): String = timeKeyFmt.format(Date())

  fun monthKeyFromDateKey(dateKey: String): String =
    if (dateKey.length >= 7) dateKey.substring(0, 7) else currentMonthKey()

  fun yesterdayDateKey(): String {
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -1)
    return keyFmt.format(cal.time)
  }

  fun startOfWeekDateKey(): String {
    val cal = Calendar.getInstance()
    cal.firstDayOfWeek = Calendar.MONDAY
    cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
    return keyFmt.format(cal.time)
  }

  fun startOfMonthDateKey(monthKey: String = currentMonthKey()): String = "$monthKey-01"

  fun endOfMonthDateKey(monthKey: String = currentMonthKey()): String {
    val cal = Calendar.getInstance()
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.YEAR)
    val month = (parts.getOrNull(1)?.toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1
    cal.set(year, month, 1)
    val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    return String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, maxDay)
  }

  fun shiftMonth(monthKey: String, deltaMonths: Int): String {
    val cal = Calendar.getInstance()
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.YEAR)
    val month = (parts.getOrNull(1)?.toIntOrNull() ?: (cal.get(Calendar.MONTH) + 1)) - 1
    cal.set(year, month, 1)
    cal.add(Calendar.MONTH, deltaMonths)
    return monthKeyFmt.format(cal.time)
  }

  fun shiftDateKey(dateKey: String, deltaDays: Int): String {
    val date = try { keyFmt.parse(dateKey) } catch (_: Exception) { null } ?: Date()
    val cal = Calendar.getInstance()
    cal.time = date
    cal.add(Calendar.DAY_OF_YEAR, deltaDays)
    return keyFmt.format(cal.time)
  }

  fun formatMonthLabel(monthKey: String): String {
    val date = try { monthKeyFmt.parse(monthKey) } catch (_: Exception) { null } ?: return monthKey
    return monthLabelFmt.format(date)
  }

  fun formatDisplayDate(dateKey: String, pattern: String = "dd MMM yyyy"): String {
    val date = try { keyFmt.parse(dateKey) } catch (_: Exception) { null } ?: return dateKey
    return try {
      SimpleDateFormat(pattern, Locale.ENGLISH).format(date)
    } catch (_: Exception) {
      SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(date)
    }
  }

  fun formatShortDay(dateKey: String): String {
    val date = try { keyFmt.parse(dateKey) } catch (_: Exception) { null } ?: return dateKey
    return shortDayFmt.format(date)
  }

  fun formatEpochMs(epochMs: Long): String {
    if (epochMs <= 0L) return "Never"
    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.ENGLISH).format(Date(epochMs))
  }

  fun isValidDateKey(value: String): Boolean =
    Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)

  fun isValidTimeKey(value: String): Boolean =
    Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(value)

  fun resolveDateRange(
    filter: DateRangeFilter,
    customStart: String,
    customEnd: String,
  ): Pair<String, String> = when (filter) {
    DateRangeFilter.TODAY -> {
      val t = todayDateKey()
      t to t
    }
    DateRangeFilter.YESTERDAY -> {
      val y = yesterdayDateKey()
      y to y
    }
    DateRangeFilter.THIS_WEEK -> startOfWeekDateKey() to todayDateKey()
    DateRangeFilter.THIS_MONTH -> {
      val m = currentMonthKey()
      startOfMonthDateKey(m) to endOfMonthDateKey(m)
    }
    DateRangeFilter.CUSTOM -> {
      val s = if (isValidDateKey(customStart)) customStart else startOfMonthDateKey()
      val e = if (isValidDateKey(customEnd)) customEnd else todayDateKey()
      if (s <= e) s to e else e to s
    }
  }

  fun formatCompactTime(timeKey: String): String = timeKey.ifBlank { "00:00" }

  fun formatPercent(part: Long, total: Long): String {
    if (total <= 0L) return "0%"
    val pct = (part.toDouble() / total.toDouble()) * 100.0
    return DecimalFormat("0.#").format(pct) + "%"
  }
}
