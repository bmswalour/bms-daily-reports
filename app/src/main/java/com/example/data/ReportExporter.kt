package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.R
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.domain.AccountingEngine
import com.example.domain.BusinessSettings
import com.example.domain.CurrencyUtils
import com.example.domain.CustomerRecord
import com.example.domain.DateUtils
import com.example.domain.ExpenseCategory
import com.example.domain.ExpenseEntry
import com.example.domain.OpeningBalance
import com.example.domain.PaymentMode
import com.example.domain.PaymentStatus
import com.example.domain.RecordStatus
import com.example.domain.ServiceItem
import com.example.domain.TransactionEntry
import com.example.domain.TransactionFlowType
import com.example.domain.safeEnum
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileOutputStream
import java.io.OutputStream

object ReportExporter {

  // --- JSON FULL BACKUP EXPORT ---

  fun buildBackupJson(
    settings: BusinessSettings,
    services: List<ServiceItem>,
    categories: List<ExpenseCategory>,
    customers: List<CustomerRecord>,
    transactions: List<TransactionEntry>,
    expenses: List<ExpenseEntry>,
    openingBalances: List<OpeningBalance>,
  ): String {
    val root = JSONObject()
    root.put("app", "BMS Daily REPORT")
    root.put("schemaVersion", 1)
    root.put("exportedAt", DateUtils.todayDateKey() + " " + DateUtils.currentTimeKey())
    root.put("businessName", settings.businessName)

    root.put("services", JSONArray().apply {
      services.forEach { s ->
        put(JSONObject().apply {
          put("id", s.id); put("name", s.name); put("category", s.category)
          put("defaultChargePaise", s.defaultChargePaise); put("defaultIncomePaise", s.defaultIncomePaise)
          put("description", s.description); put("activeStatus", s.activeStatus); put("archived", s.archived)
        })
      }
    })
    root.put("expenseCategories", JSONArray().apply {
      categories.forEach { c ->
        put(JSONObject().apply {
          put("id", c.id); put("name", c.name); put("expenseScope", c.expenseScope); put("activeStatus", c.activeStatus)
        })
      }
    })
    root.put("customers", JSONArray().apply {
      customers.forEach { c ->
        put(JSONObject().apply {
          put("id", c.id); put("name", c.name); put("mobileNumber", c.mobileNumber); put("notes", c.notes)
        })
      }
    })
    root.put("transactions", JSONArray().apply {
      transactions.forEach { t ->
        put(JSONObject().apply {
          put("id", t.id); put("dateKey", t.dateKey); put("timeKey", t.timeKey)
          put("customerName", t.customerName); put("mobileNumber", t.mobileNumber)
          put("serviceId", t.serviceId); put("serviceNameSnapshot", t.serviceNameSnapshot)
          put("serviceCategorySnapshot", t.serviceCategorySnapshot)
          put("transactionAmountPaise", t.transactionAmountPaise)
          put("businessIncomePaise", t.businessIncomePaise)
          put("paymentMode", t.paymentMode); put("paymentStatus", t.paymentStatus)
          put("notes", t.notes); put("referenceNumber", t.referenceNumber)
          put("recordStatus", t.recordStatus)
        })
      }
    })
    root.put("expenses", JSONArray().apply {
      expenses.forEach { e ->
        put(JSONObject().apply {
          put("id", e.id); put("dateKey", e.dateKey); put("timeKey", e.timeKey)
          put("categoryId", e.categoryId); put("categoryNameSnapshot", e.categoryNameSnapshot)
          put("expenseName", e.expenseName); put("amountPaise", e.amountPaise)
          put("paymentMode", e.paymentMode); put("expenseScope", e.expenseScope)
          put("entryMode", e.entryMode); put("description", e.description); put("notes", e.notes)
          put("recordStatus", e.recordStatus)
        })
      }
    })
    root.put("openingBalances", JSONArray().apply {
      openingBalances.forEach { b ->
        put(JSONObject().apply {
          put("monthKey", b.monthKey); put("cashPaise", b.cashPaise)
          put("bankPaise", b.bankPaise); put("upiPaise", b.upiPaise); put("totalPaise", b.totalPaise)
        })
      }
    })
    return root.toString(2)
  }

  // --- EXCEL-COMPATIBLE CSV (WITH UTF-8 BOM FOR MICROSOFT EXCEL ₹ SUPPORT) ---

  fun buildMonthlyStatementCsv(
    settings: BusinessSettings,
    statement: AccountingEngine.MonthlyStatement,
  ): ByteArray {
    val sb = StringBuilder()
    sb.append('\uFEFF') // UTF-8 BOM so Excel opens ₹ cleanly
    sb.appendLine("BMS Daily REPORT — Business Account Statement")
    sb.appendLine("Business Name,${csvEscape(settings.businessName)}")
    sb.appendLine("Month,${DateUtils.formatMonthLabel(statement.monthKey)}")
    sb.appendLine("Calculation Mode,${statement.mode.label} (${csvEscape(statement.mode.formula)})")
    sb.appendLine("Generated On,${DateUtils.todayDateKey()}")
    sb.appendLine()
    sb.appendLine("Date,Time,Particulars,Reference Number,Category,Payment Mode,Credit (INR),Debit (INR),Running Balance (INR)")
    sb.appendLine(",,,Opening Balance,,,,${CurrencyUtils.paiseToCsvDecimal(statement.openingBalancePaise)}")
    for (row in statement.rows) {
      sb.appendLine(
        listOf(
          row.dateKey,
          row.timeKey,
          csvEscape(row.particulars),
          csvEscape(row.referenceNumber),
          csvEscape(row.category),
          row.paymentMode.label,
          if (row.creditPaise > 0) CurrencyUtils.paiseToCsvDecimal(row.creditPaise) else "",
          if (row.debitPaise > 0) CurrencyUtils.paiseToCsvDecimal(row.debitPaise) else "",
          CurrencyUtils.paiseToCsvDecimal(row.runningBalancePaise),
        ).joinToString(",")
      )
    }
    sb.appendLine()
    sb.appendLine("Totals,,,,,,${CurrencyUtils.paiseToCsvDecimal(statement.totalCreditPaise)},${CurrencyUtils.paiseToCsvDecimal(statement.totalDebitPaise)},${CurrencyUtils.paiseToCsvDecimal(statement.closingBalancePaise)}")
    return sb.toString().toByteArray(Charsets.UTF_8)
  }

  private fun csvEscape(value: String): String {
    val safe = if (value.startsWith("=") || value.startsWith("+") || value.startsWith("-") || value.startsWith("@")) "'$value" else value
    return "\"${safe.replace("\"", "\"\"")}\""
  }

  // --- VECTOR PDF: MONTHLY BANK-STATEMENT STYLE ---

  fun decodeLogo(context: Context): Bitmap? = runCatching {
    BitmapFactory.decodeResource(context.resources, R.drawable.ic_bms_logo_fg)
  }.getOrNull()

  fun writeMonthlyStatementPdf(
    output: OutputStream,
    settings: BusinessSettings,
    statement: AccountingEngine.MonthlyStatement,
    logo: Bitmap? = null,
  ) {
    val pdf = buildStatementPdfDocument(settings, statement, logo)
    pdf.writeTo(output)
    pdf.close()
  }

  fun writeShortReportPdf(
    output: OutputStream,
    settings: BusinessSettings,
    report: AccountingEngine.ShortMonthlyReport,
    logo: Bitmap? = null,
  ) {
    val pdf = PdfDocument()
    val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val c = page.canvas
    drawHeader(c, settings, "Short Monthly Financial Summary", DateUtils.formatMonthLabel(report.monthKey), logo)

    var y = 135f
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#475569"); textSize = 11f }
    val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 12f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
    val linePaint = Paint().apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 1f }

    val rows = listOf(
      "Total Transactions" to report.totalTransactions.toString(),
      "Recognized Business Income" to CurrencyUtils.formatPaise(report.totalIncomePaise),
      "Business Expenses" to CurrencyUtils.formatPaise(report.totalBusinessExpensePaise),
      "Personal Expenses (Separate)" to CurrencyUtils.formatPaise(report.totalPersonalExpensePaise),
      "Net Business Profit" to CurrencyUtils.formatPaise(report.netProfitPaise),
      "Opening Balance (${report.mode.label})" to CurrencyUtils.formatPaise(report.openingBalancePaise),
      "Closing Balance (${report.mode.label})" to CurrencyUtils.formatPaise(report.closingBalancePaise),
      "Cash Income" to CurrencyUtils.formatPaise(report.cashIncomePaise),
      "UPI Income" to CurrencyUtils.formatPaise(report.upiIncomePaise),
      "Bank Income" to CurrencyUtils.formatPaise(report.bankIncomePaise),
      "Other Income" to CurrencyUtils.formatPaise(report.otherIncomePaise),
      "Top Service" to (report.topService?.let { "${it.serviceName} (${CurrencyUtils.formatPaise(it.totalIncomePaise)})" } ?: "—"),
      "Highest Income Day" to (report.highestIncomeDay?.let { "${it.label} (${CurrencyUtils.formatPaise(it.incomePaise)})" } ?: "—"),
      "Highest Expense Day" to (report.highestExpenseDay?.let { "${it.label} (${CurrencyUtils.formatPaise(it.expensePaise)})" } ?: "—"),
    )

    for ((k, v) in rows) {
      c.drawText(k, 40f, y, labelPaint)
      val w = valPaint.measureText(v)
      c.drawText(v, 555f - w, y, valPaint)
      c.drawLine(40f, y + 10f, 555f, y + 10f, linePaint)
      y += 32f
    }

    drawFooter(c, 1, 1)
    pdf.finishPage(page)
    pdf.writeTo(output)
    pdf.close()
  }

  fun writeDailyReportPdf(
    output: OutputStream,
    settings: BusinessSettings,
    summary: AccountingEngine.DailyClosingSummary,
    logo: Bitmap? = null,
  ) {
    val pdf = PdfDocument()
    val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val c = page.canvas
    drawHeader(c, settings, "Daily Closing Report", DateUtils.formatDisplayDate(summary.dateKey, settings.dateFormat), logo)

    var y = 135f
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#475569"); textSize = 11f }
    val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 12f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
    val linePaint = Paint().apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 1f }

    val rows = listOf(
      "Total Transactions" to summary.totalTransactions.toString(),
      "Principal Handled (Excluded from Profit)" to CurrencyUtils.formatPaise(summary.totalPrincipalPaise),
      "Recognized Business Income" to CurrencyUtils.formatPaise(summary.totalIncomePaise),
      "Business Expenses" to CurrencyUtils.formatPaise(summary.totalBusinessExpensePaise),
      "Personal Expenses (Separate)" to CurrencyUtils.formatPaise(summary.totalPersonalExpensePaise),
      "Net Profit (Income − Business Expenses)" to CurrencyUtils.formatPaise(summary.netProfitPaise),
      "Cash Received" to CurrencyUtils.formatPaise(summary.cashInPaise),
      "UPI Received" to CurrencyUtils.formatPaise(summary.upiInPaise),
      "Bank Received" to CurrencyUtils.formatPaise(summary.bankInPaise),
      "Cash Expenses" to CurrencyUtils.formatPaise(summary.cashOutPaise),
      "UPI Expenses" to CurrencyUtils.formatPaise(summary.upiOutPaise),
      "Bank Expenses" to CurrencyUtils.formatPaise(summary.bankOutPaise),
      "Pending Receivables" to CurrencyUtils.formatPaise(summary.pendingReceivablesPaise),
      "Closing Cash Balance" to CurrencyUtils.formatPaise(summary.closingCashBalancePaise),
      "Bank / UPI Net Movement" to CurrencyUtils.formatPaise(summary.bankUpiMovementPaise),
    )

    for ((k, v) in rows) {
      c.drawText(k, 40f, y, labelPaint)
      val w = valPaint.measureText(v)
      c.drawText(v, 555f - w, y, valPaint)
      c.drawLine(40f, y + 10f, 555f, y + 10f, linePaint)
      y += 30f
    }

    drawFooter(c, 1, 1)
    pdf.finishPage(page)
    pdf.writeTo(output)
    pdf.close()
  }

  /** Vector PDF invoice for any single transaction, reusing drawHeader and drawFooter. */
  fun writeInvoicePdf(
    output: OutputStream,
    settings: BusinessSettings,
    tx: TransactionEntry,
    invoiceNumber: String,
    quantity: Int,
    logo: Bitmap? = null,
  ) {
    val pdf = PdfDocument()
    val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val c = page.canvas

    drawHeader(
      c = c,
      settings = settings,
      subtitle = "Customer Invoice / Receipt",
      periodLabel = invoiceNumber,
      logo = logo,
    )

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#564C69"); textSize = 10.5f }
    val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1F1A2C"); textSize = 11.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    val monoBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1F1A2C"); textSize = 12f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
    val linePaint = Paint().apply { color = Color.parseColor("#E3DCEF"); strokeWidth = 1f }
    val hdrBg = Paint().apply { color = Color.parseColor("#8E6BB8") }
    val hdrText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    val accentPaint = Paint().apply { color = Color.parseColor("#E58BB5"); strokeWidth = 3f }

    c.drawLine(0f, 103f, 595f, 103f, accentPaint)

    var y = 132f
    // Shop & Invoice Metadata
    c.drawText("FROM (SHOP DETAILS)", 36f, y, labelPaint)
    c.drawText("INVOICE DETAILS", 330f, y, labelPaint)
    y += 18f
    c.drawText(settings.businessName.ifBlank { settings.appName }, 36f, y, valPaint)
    c.drawText("Invoice #: $invoiceNumber", 330f, y, valPaint)
    y += 16f
    if (settings.businessAddress.isNotBlank()) {
      c.drawText(settings.businessAddress.take(42), 36f, y, labelPaint)
    }
    val dateLabel = "${DateUtils.formatDisplayDate(tx.dateKey, settings.dateFormat)} • ${tx.timeKey}"
    c.drawText("Date: $dateLabel", 330f, y, labelPaint)
    y += 16f
    if (settings.contactNumber.isNotBlank()) {
      c.drawText("Phone: ${settings.contactNumber}", 36f, y, labelPaint)
    }
    val mode = safeEnum(tx.paymentMode, PaymentMode.CASH)
    val isVoid = safeEnum(tx.recordStatus, RecordStatus.ACTIVE) == RecordStatus.VOIDED
    val duePaise = tx.balanceDuePaise()
    val statusText = when {
      isVoid -> "VOIDED"
      duePaise > 0L -> "BALANCE DUE"
      else -> "PAID"
    }
    c.drawText("Mode: ${mode.label} • Status: $statusText", 330f, y, labelPaint)
    y += 28f

    if (tx.customerName.isNotBlank() || tx.mobileNumber.isNotBlank()) {
      c.drawLine(36f, y, 559f, y, linePaint)
      y += 20f
      c.drawText("BILL TO", 36f, y, labelPaint)
      y += 17f
      val custLine = buildString {
        if (tx.customerName.isNotBlank()) append(tx.customerName)
        if (tx.mobileNumber.isNotBlank()) {
          if (isNotEmpty()) append(" • ")
          append(tx.mobileNumber)
        }
      }
      c.drawText(custLine, 36f, y, valPaint)
      y += 20f
    }

    // Table Header
    y += 6f
    c.drawRect(36f, y, 559f, y + 26f, hdrBg)
    c.drawText("SERVICE / DESCRIPTION", 48f, y + 17f, hdrText)
    c.drawText("QTY", 350f, y + 17f, hdrText)
    val amtHdr = "AMOUNT"
    c.drawText(amtHdr, 545f - hdrText.measureText(amtHdr), y + 17f, hdrText)
    y += 26f

    // Line Item
    val isTransfer = tx.resolvedFlowType() != TransactionFlowType.STANDARD
    val totalStr = CurrencyUtils.formatPaise(tx.businessIncomePaise)
    c.drawText(tx.serviceNameSnapshot.take(40), 48f, y + 24f, valPaint)
    c.drawText(quantity.toString(), 356f, y + 24f, valPaint)
    c.drawText(totalStr, 545f - monoBold.measureText(totalStr), y + 24f, monoBold)
    if (isTransfer && tx.transactionAmountPaise > 0L) {
      c.drawText(
        "Transaction Principal: ${CurrencyUtils.formatPaise(tx.transactionAmountPaise)}",
        48f,
        y + 42f,
        labelPaint,
      )
      y += 54f
    } else {
      y += 40f
    }
    c.drawLine(36f, y, 559f, y, linePaint)
    y += 24f

    // Totals Summary
    val paidStr = CurrencyUtils.formatPaise(tx.resolvedPaidAmountPaise())
    val dueStr = CurrencyUtils.formatPaise(duePaise)
    val summaryRows = listOf(
      Triple("Total", totalStr, Color.parseColor("#1F1A2C")),
      Triple("Paid", paidStr, Color.parseColor("#0E7C61")),
      Triple("Balance Due", dueStr, if (duePaise > 0L) Color.parseColor("#B45309") else Color.parseColor("#0E7C61")),
    )
    for ((k, v, color) in summaryRows) {
      c.drawText(k, 320f, y, if (k == "Balance Due") valPaint else labelPaint)
      val p = Paint(monoBold).apply { this.color = color }
      c.drawText(v, 545f - p.measureText(v), y, p)
      y += 26f
    }

    if (tx.referenceNumber.isNotBlank() || tx.notes.isNotBlank()) {
      y += 14f
      c.drawLine(36f, y, 559f, y, linePaint)
      y += 20f
      if (tx.referenceNumber.isNotBlank()) {
        c.drawText("Ref / UTR: ${tx.referenceNumber}", 36f, y, labelPaint)
        y += 16f
      }
      if (tx.notes.isNotBlank()) {
        c.drawText("Notes: ${tx.notes.take(70)}", 36f, y, labelPaint)
        y += 16f
      }
    }

    if (isVoid && tx.voidReason.isNotBlank()) {
      y += 12f
      val voidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#C23650"); textSize = 10.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
      c.drawText("Void Reason: ${tx.voidReason.take(65)}", 36f, y, voidPaint)
    }

    drawFooter(c, 1, 1)
    pdf.finishPage(page)
    pdf.writeTo(output)
    pdf.close()
  }

  fun printStatement(
    context: Context,
    settings: BusinessSettings,
    statement: AccountingEngine.MonthlyStatement,
  ) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
    val jobName = "BMS_Statement_${statement.monthKey}"
    printManager.print(jobName, object : PrintDocumentAdapter() {
      override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: android.os.Bundle?,
      ) {
        val info = PrintDocumentInfo.Builder("$jobName.pdf")
          .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
          .build()
        callback.onLayoutFinished(info, true)
      }

      override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
      ) {
        try {
          val logo = decodeLogo(context)
          try {
            FileOutputStream(destination.fileDescriptor).use { out ->
              writeMonthlyStatementPdf(out, settings, statement, logo)
            }
          } finally {
            logo?.recycle()
          }
          callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
          callback.onWriteFailed(e.message)
        }
      }
    }, null)
  }

  private fun buildStatementPdfDocument(
    settings: BusinessSettings,
    statement: AccountingEngine.MonthlyStatement,
    logo: Bitmap? = null,
  ): PdfDocument {
    val pdf = PdfDocument()
    val rowsPerPage = 24
    val chunks = if (statement.rows.isEmpty()) listOf(emptyList()) else statement.rows.chunked(rowsPerPage)
    val totalPages = chunks.size

    val hdrBg = Paint().apply { color = Color.parseColor("#0B2545") }
    val hdrText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 8.5f }
    val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 8f; typeface = Typeface.MONOSPACE }
    val creditPaint = Paint(monoPaint).apply { color = Color.parseColor("#047857") }
    val debitPaint = Paint(monoPaint).apply { color = Color.parseColor("#B91C1C") }
    val linePaint = Paint().apply { color = Color.parseColor("#E2E8F0"); strokeWidth = 0.8f }
    val altBg = Paint().apply { color = Color.parseColor("#F8FAFC") }

    chunks.forEachIndexed { idx, chunk ->
      val pageNum = idx + 1
      val page = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
      val c = page.canvas

      drawHeader(c, settings, "Business Account Statement (${statement.mode.label})", DateUtils.formatMonthLabel(statement.monthKey), logo)

      var y = 128f
      if (idx == 0) {
        val summaryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 9.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        c.drawText("Opening: ${CurrencyUtils.formatPaise(statement.openingBalancePaise)}", 32f, y, summaryPaint)
        c.drawText("Credit: ${CurrencyUtils.formatPaise(statement.totalCreditPaise)}", 175f, y, Paint(summaryPaint).apply { color = Color.parseColor("#047857") })
        c.drawText("Debit: ${CurrencyUtils.formatPaise(statement.totalDebitPaise)}", 310f, y, Paint(summaryPaint).apply { color = Color.parseColor("#B91C1C") })
        c.drawText("Closing: ${CurrencyUtils.formatPaise(statement.closingBalancePaise)}", 430f, y, summaryPaint)
        y += 18f
      }

      // Table Header
      c.drawRect(30f, y, 565f, y + 22f, hdrBg)
      c.drawText("DATE", 35f, y + 14f, hdrText)
      c.drawText("PARTICULARS", 92f, y + 14f, hdrText)
      c.drawText("REF", 252f, y + 14f, hdrText)
      c.drawText("CATEGORY", 312f, y + 14f, hdrText)
      c.drawText("CREDIT", 392f, y + 14f, hdrText)
      c.drawText("DEBIT", 452f, y + 14f, hdrText)
      c.drawText("BALANCE", 506f, y + 14f, hdrText)
      y += 22f

      if (chunk.isEmpty()) {
        c.drawText("No ledger entries recorded for this period.", 40f, y + 26f, cellPaint)
      } else {
        chunk.forEachIndexed { rIdx, row ->
          if (rIdx % 2 == 1) c.drawRect(30f, y, 565f, y + 24f, altBg)
          c.drawText(DateUtils.formatShortDay(row.dateKey), 35f, y + 15f, cellPaint)
          c.drawText(row.particulars.take(28), 92f, y + 15f, cellPaint)
          c.drawText(row.referenceNumber.take(10), 252f, y + 15f, monoPaint)
          c.drawText(row.category.take(12), 312f, y + 15f, cellPaint)
          if (row.creditPaise > 0) {
            c.drawText(CurrencyUtils.formatPaise(row.creditPaise), 382f, y + 15f, creditPaint)
          } else {
            c.drawText("—", 395f, y + 15f, monoPaint)
          }
          if (row.debitPaise > 0) {
            c.drawText(CurrencyUtils.formatPaise(row.debitPaise), 442f, y + 15f, debitPaint)
          } else {
            c.drawText("—", 455f, y + 15f, monoPaint)
          }
          c.drawText(CurrencyUtils.formatPaise(row.runningBalancePaise), 500f, y + 15f, monoPaint)
          c.drawLine(30f, y + 24f, 565f, y + 24f, linePaint)
          y += 24f
        }
      }

      drawFooter(c, pageNum, totalPages)
      pdf.finishPage(page)
    }
    return pdf
  }

  internal fun drawHeader(
    c: Canvas,
    settings: BusinessSettings,
    subtitle: String,
    periodLabel: String,
    logo: Bitmap? = null,
  ) {
    val navy = Paint().apply { color = Color.parseColor("#0B2545") }
    c.drawRect(0f, 0f, 595f, 102f, navy)
    val textX = if (logo != null) {
      val badgeRect = RectF(32f, 20f, 94f, 82f)
      c.drawRoundRect(badgeRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
      drawBitmapFit(c, logo, RectF(35f, 23f, 91f, 79f))
      106f
    } else {
      32f
    }
    c.drawText(
      settings.appName.ifBlank { "BMS Daily REPORT" },
      textX, 38f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 19f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    )
    c.drawText(
      subtitle,
      textX, 60f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); textSize = 11f }
    )
    c.drawText(
      "${settings.businessName}${if (settings.contactNumber.isNotBlank()) " • ${settings.contactNumber}" else ""}",
      textX, 82f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#94A3B8"); textSize = 9.5f }
    )
    val rightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 11f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    val pw = rightPaint.measureText(periodLabel)
    c.drawText(periodLabel, 563f - pw, 40f, rightPaint)
    val genText = "Generated: ${DateUtils.todayDateKey()}"
    val gp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); textSize = 9f }
    c.drawText(genText, 563f - gp.measureText(genText), 60f, gp)
  }

  /** Draws a bitmap centered inside targetRect preserving exact aspect ratio (no stretch or crop). */
  internal fun drawBitmapFit(c: Canvas, bitmap: Bitmap, targetRect: RectF) {
    val bw = bitmap.width.toFloat().coerceAtLeast(1f)
    val bh = bitmap.height.toFloat().coerceAtLeast(1f)
    val scale = minOf(targetRect.width() / bw, targetRect.height() / bh)
    val dw = bw * scale
    val dh = bh * scale
    val left = targetRect.left + (targetRect.width() - dw) / 2f
    val top = targetRect.top + (targetRect.height() - dh) / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    c.drawBitmap(bitmap, null, RectF(left, top, left + dw, top + dh), paint)
  }

  internal fun drawFooter(c: Canvas, pageNum: Int, totalPages: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#64748B"); textSize = 8f }
    c.drawText("Internal Business Ledger — Not an actual bank statement. Transaction principal excluded from profit.", 32f, 818f, p)
    val pt = "Page $pageNum of $totalPages"
    c.drawText(pt, 563f - p.measureText(pt), 818f, p)
  }
}
