package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.domain.BusinessSettings
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.PaymentMode
import com.example.domain.RecordStatus
import com.example.domain.TransactionEntry
import com.example.domain.TransactionFlowType
import com.example.domain.safeEnum
import java.io.File
import java.io.FileOutputStream

object InvoiceHelper {

  private const val CACHE_SUBDIR = "invoices"
  private val QTY_REGEX = Regex("""Qty:\s*(\d+)""", RegexOption.IGNORE_CASE)

  fun buildInvoiceNumber(tx: TransactionEntry): String {
    val compactDate = tx.dateKey.replace("-", "").ifBlank { "00000000" }
    val suffix = tx.id.filter { it.isLetterOrDigit() }.takeLast(6).uppercase().ifBlank { "000001" }
    return "INV-$compactDate-$suffix"
  }

  fun extractQuantity(tx: TransactionEntry): Int {
    val match = QTY_REGEX.find(tx.notes) ?: return 1
    return match.groupValues.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
  }

  fun renderInvoiceBitmap(
    settings: BusinessSettings,
    tx: TransactionEntry,
    invoiceNumber: String = buildInvoiceNumber(tx),
    quantity: Int = extractQuantity(tx),
    logo: Bitmap? = null,
  ): Bitmap {
    val w = 1080
    val h = 1480
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bitmap)

    // Soft lavender background
    c.drawColor(Color.parseColor("#EEEAF6"))

    // White rounded invoice card
    val cardRect = RectF(48f, 48f, w - 48f, h - 48f)
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    c.drawRoundRect(cardRect, 40f, 40f, cardPaint)

    // Header gradient band (Purple -> Pink)
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      shader = LinearGradient(
        cardRect.left, cardRect.top, cardRect.right, cardRect.top + 250f,
        Color.parseColor("#8E6BB8"),
        Color.parseColor("#E58BB5"),
        Shader.TileMode.CLAMP,
      )
    }
    val headerPath = android.graphics.Path().apply {
      addRoundRect(
        RectF(cardRect.left, cardRect.top, cardRect.right, cardRect.top + 250f),
        floatArrayOf(40f, 40f, 40f, 40f, 0f, 0f, 0f, 0f),
        android.graphics.Path.Direction.CW,
      )
    }
    c.drawPath(headerPath, headerPaint)

    if (logo != null) {
      val badge = RectF(w - 264f, 84f, w - 88f, 260f)
      c.drawRoundRect(badge, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
      ReportExporter.drawBitmapFit(c, logo, RectF(badge.left + 10f, badge.top + 10f, badge.right - 10f, badge.bottom - 10f))
    }

    val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 44f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.argb(230, 255, 255, 255)
      textSize = 25f
    }
    val shopName = settings.businessName.ifBlank { settings.appName.ifBlank { "BMS Daily REPORT" } }
    c.drawText(shopName.take(22), 96f, 134f, whiteTitle)
    c.drawText("Invoice / Receipt", 96f, 178f, whiteSub)
    if (settings.businessAddress.isNotBlank()) {
      c.drawText(settings.businessAddress.take(32), 96f, 218f, whiteSub)
    }
    if (settings.contactNumber.isNotBlank()) {
      c.drawText("Ph: ${settings.contactNumber}", 96f, 254f, whiteSub)
    }

    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#7D7292")
      textSize = 24f
    }
    val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#1F1A2C")
      textSize = 30f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#1F1A2C")
      textSize = 32f
      typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    val dividerPaint = Paint().apply {
      color = Color.parseColor("#E3DCEF")
      strokeWidth = 2f
    }

    var y = 368f
    // Invoice number & Date
    c.drawText("INVOICE NUMBER", 96f, y, labelPaint)
    val dateHdr = "DATE & TIME"
    c.drawText(dateHdr, w - 96f - labelPaint.measureText(dateHdr), y, labelPaint)
    y += 42f
    c.drawText(invoiceNumber, 96f, y, valuePaint)
    val dateVal = "${DateUtils.formatDisplayDate(tx.dateKey, settings.dateFormat)} • ${tx.timeKey}"
    c.drawText(dateVal, w - 96f - valuePaint.measureText(dateVal), y, valuePaint)
    y += 38f
    c.drawLine(96f, y, w - 96f, y, dividerPaint)
    y += 48f

    // Customer block (if present)
    if (tx.customerName.isNotBlank() || tx.mobileNumber.isNotBlank()) {
      c.drawText("BILL TO", 96f, y, labelPaint)
      y += 40f
      c.drawText(tx.customerName.ifBlank { "Customer" }.take(32), 96f, y, valuePaint)
      if (tx.mobileNumber.isNotBlank()) {
        val mob = tx.mobileNumber
        c.drawText(mob, w - 96f - labelPaint.measureText(mob), y, Paint(labelPaint).apply { color = Color.parseColor("#1F1A2C"); textSize = 28f })
      }
      y += 38f
      c.drawLine(96f, y, w - 96f, y, dividerPaint)
      y += 48f
    }

    // Service Item Header Box
    val itemBox = RectF(96f, y, w - 96f, y + 66f)
    c.drawRoundRect(itemBox, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5F2FA") })
    val boxHdr = Paint(labelPaint).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); color = Color.parseColor("#564C69") }
    c.drawText("SERVICE", 122f, y + 42f, boxHdr)
    c.drawText("QTY", 640f, y + 42f, boxHdr)
    val totHdr = "TOTAL"
    c.drawText(totHdr, w - 122f - boxHdr.measureText(totHdr), y + 42f, boxHdr)
    y += 116f

    // Service Row
    val totalStr = CurrencyUtils.formatPaise(tx.businessIncomePaise)
    c.drawText(tx.serviceNameSnapshot.take(26), 122f, y, valuePaint)
    c.drawText(quantity.toString(), 652f, y, valuePaint)
    c.drawText(totalStr, w - 122f - monoPaint.measureText(totalStr), y, monoPaint)
    val isTransfer = tx.resolvedFlowType() != TransactionFlowType.STANDARD
    if (isTransfer && tx.transactionAmountPaise > 0L) {
      y += 38f
      c.drawText("Principal: ${CurrencyUtils.formatPaise(tx.transactionAmountPaise)}", 122f, y, labelPaint)
    }
    y += 46f
    c.drawLine(96f, y, w - 96f, y, dividerPaint)
    y += 60f

    // Totals Section
    val paidPaise = tx.resolvedPaidAmountPaise()
    val duePaise = tx.balanceDuePaise()
    val mode = safeEnum(tx.paymentMode, PaymentMode.CASH)
    val isVoid = safeEnum(tx.recordStatus, RecordStatus.ACTIVE) == RecordStatus.VOIDED

    fun drawRow(label: String, amount: String, amountColor: Int, boldLabel: Boolean = false) {
      val lp = if (boldLabel) valuePaint else labelPaint
      c.drawText(label, 96f, y, lp)
      val ap = Paint(monoPaint).apply { color = amountColor }
      c.drawText(amount, w - 96f - ap.measureText(amount), y, ap)
      y += 56f
    }

    drawRow("Total Amount", totalStr, Color.parseColor("#1F1A2C"), boldLabel = true)
    drawRow("Paid Amount (${mode.label})", CurrencyUtils.formatPaise(paidPaise), Color.parseColor("#0E7C61"))
    drawRow(
      "Balance Due",
      CurrencyUtils.formatPaise(duePaise),
      if (duePaise > 0L) Color.parseColor("#B45309") else Color.parseColor("#0E7C61"),
      boldLabel = true,
    )

    // Status pill
    y += 12f
    val (statusLabel, pillBg, pillFg) = when {
      isVoid -> Triple("VOIDED", "#FCECEF", "#C23650")
      duePaise > 0L -> Triple("PAYMENT PENDING", "#FFF6E6", "#B45309")
      else -> Triple("PAID IN FULL", "#E8F7F2", "#0E7C61")
    }
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(pillBg) }
    val pillText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor(pillFg)
      textSize = 24f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val pw = pillText.measureText(statusLabel) + 64f
    val pillRect = RectF(96f, y, 96f + pw, y + 58f)
    c.drawRoundRect(pillRect, 29f, 29f, pillPaint)
    c.drawText(statusLabel, pillRect.left + 32f, pillRect.top + 38f, pillText)
    y += 100f

    if (tx.referenceNumber.isNotBlank()) {
      c.drawText("Ref / UTR: ${tx.referenceNumber}", 96f, y, labelPaint)
      y += 38f
    }
    if (tx.notes.isNotBlank()) {
      c.drawText("Notes: ${tx.notes.take(48)}", 96f, y, labelPaint)
      y += 38f
    }
    if (isVoid && tx.voidReason.isNotBlank()) {
      c.drawText("Void Reason: ${tx.voidReason.take(46)}", 96f, y, Paint(labelPaint).apply { color = Color.parseColor("#C23650") })
    }

    // Footer
    val footerPaint = Paint(labelPaint).apply { textSize = 22f }
    val thanks = "Thank you for your business!"
    c.drawText(thanks, (w - footerPaint.measureText(thanks)) / 2f, h - 118f, footerPaint)
    val brand = settings.appName.ifBlank { "BMS Daily REPORT" }
    c.drawText(brand, (w - footerPaint.measureText(brand)) / 2f, h - 84f, footerPaint)

    return bitmap
  }

  private fun invoiceCacheDir(context: Context): File =
    File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }

  private fun writeImageToCache(context: Context, settings: BusinessSettings, tx: TransactionEntry): File {
    val invNo = buildInvoiceNumber(tx)
    val qty = extractQuantity(tx)
    val file = File(invoiceCacheDir(context), "$invNo.png")
    val logo = ReportExporter.decodeLogo(context)
    val bitmap = try {
      renderInvoiceBitmap(settings, tx, invNo, qty, logo)
    } finally {
      logo?.recycle()
    }
    try {
      FileOutputStream(file).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      }
    } finally {
      bitmap.recycle()
    }
    return file
  }

  private fun writePdfToCache(context: Context, settings: BusinessSettings, tx: TransactionEntry): File {
    val invNo = buildInvoiceNumber(tx)
    val qty = extractQuantity(tx)
    val file = File(invoiceCacheDir(context), "$invNo.pdf")
    val logo = ReportExporter.decodeLogo(context)
    try {
      FileOutputStream(file).use { out ->
        ReportExporter.writeInvoicePdf(out, settings, tx, invNo, qty, logo)
      }
    } finally {
      logo?.recycle()
    }
    return file
  }

  fun shareInvoiceImage(context: Context, settings: BusinessSettings, tx: TransactionEntry): Result<Unit> = runCatching {
    val file = writeImageToCache(context, settings, tx)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "image/png"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, "Invoice ${buildInvoiceNumber(tx)}")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share Invoice Image"))
  }

  fun shareInvoicePdf(context: Context, settings: BusinessSettings, tx: TransactionEntry): Result<Unit> = runCatching {
    val file = writePdfToCache(context, settings, tx)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "application/pdf"
      putExtra(Intent.EXTRA_STREAM, uri)
      putExtra(Intent.EXTRA_SUBJECT, "Invoice ${buildInvoiceNumber(tx)}")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share Invoice PDF"))
  }

  /** Saves invoice PDF (Downloads) or PNG (Pictures/BMS Invoices) with zero storage permissions on Android 10+. */
  fun saveInvoiceToPhone(
    context: Context,
    settings: BusinessSettings,
    tx: TransactionEntry,
    asPdf: Boolean,
  ): Result<String> = runCatching {
    val invNo = buildInvoiceNumber(tx)
    val qty = extractQuantity(tx)
    val fileName = if (asPdf) "$invNo.pdf" else "$invNo.png"

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val resolver = context.contentResolver
      val (collection, mime, relPath) = if (asPdf) {
        Triple(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "application/pdf", Environment.DIRECTORY_DOWNLOADS + "/BMS Invoices")
      } else {
        Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/png", Environment.DIRECTORY_PICTURES + "/BMS Invoices")
      }
      val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
      }
      val uri = resolver.insert(collection, values)
        ?: error("Could not create destination file.")
      resolver.openOutputStream(uri)?.use { out ->
        val logo = ReportExporter.decodeLogo(context)
        try {
          if (asPdf) {
            ReportExporter.writeInvoicePdf(out, settings, tx, invNo, qty, logo)
          } else {
            val bmp = renderInvoiceBitmap(settings, tx, invNo, qty, logo)
            try {
              bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            } finally {
              bmp.recycle()
            }
          }
        } finally {
          logo?.recycle()
        }
      } ?: error("Could not open destination stream.")

      values.clear()
      values.put(MediaStore.MediaColumns.IS_PENDING, 0)
      resolver.update(uri, values, null, null)
      if (asPdf) "Saved PDF to Downloads/BMS Invoices/$fileName" else "Saved image to Pictures/BMS Invoices/$fileName"
    } else {
      val dir = context.getExternalFilesDir(
        if (asPdf) Environment.DIRECTORY_DOCUMENTS else Environment.DIRECTORY_PICTURES,
      ) ?: context.filesDir
      val targetDir = File(dir, "BMS Invoices").apply { mkdirs() }
      val destFile = File(targetDir, fileName)
      FileOutputStream(destFile).use { out ->
        val logo = ReportExporter.decodeLogo(context)
        try {
          if (asPdf) {
            ReportExporter.writeInvoicePdf(out, settings, tx, invNo, qty, logo)
          } else {
            val bmp = renderInvoiceBitmap(settings, tx, invNo, qty, logo)
            try {
              bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            } finally {
              bmp.recycle()
            }
          }
        } finally {
          logo?.recycle()
        }
      }
      "Saved to ${destFile.name}"
    }
  }
}
