package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.InvoiceHelper
import com.example.domain.BusinessSettings
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.PaymentMode
import com.example.domain.RecordStatus
import com.example.domain.TransactionEntry
import com.example.domain.TransactionFlowType
import com.example.domain.safeEnum
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.BmsTheme

@Composable
fun InvoicePreviewDialog(
  settings: BusinessSettings,
  tx: TransactionEntry,
  onDismiss: () -> Unit,
  onNotify: (String, Boolean) -> Unit,
) {
  val context = LocalContext.current
  val invoiceNo = remember(tx) { InvoiceHelper.buildInvoiceNumber(tx) }
  val quantity = remember(tx) { InvoiceHelper.extractQuantity(tx) }
  val paidPaise = tx.resolvedPaidAmountPaise()
  val duePaise = tx.balanceDuePaise()
  val mode = safeEnum(tx.paymentMode, PaymentMode.CASH)
  val isVoid = safeEnum(tx.recordStatus, RecordStatus.ACTIVE) == RecordStatus.VOIDED
  val isTransfer = tx.resolvedFlowType() != TransactionFlowType.STANDARD

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 24.dp),
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 0.dp,
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Invoice Preview",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = invoiceNo,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("invoice_close_btn")) {
            Icon(Icons.Outlined.Close, contentDescription = "Close invoice")
          }
        }

        // Invoice Card Preview
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(BmsTheme.colors.subtleSurface)
            .padding(14.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Shop Details
            Text(
              text = settings.businessName.ifBlank { settings.appName },
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            if (settings.businessAddress.isNotBlank()) {
              Text(
                text = settings.businessAddress,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (settings.contactNumber.isNotBlank()) {
              Text(
                text = "Ph: ${settings.contactNumber}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            HorizontalDivider(color = BmsTheme.colors.border)

            // Meta
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${DateUtils.formatDisplayDate(tx.dateKey, settings.dateFormat)} • ${tx.timeKey}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              val (label, fg, bg) = when {
                isVoid -> Triple("Voided", BmsTheme.colors.debit, BmsTheme.colors.debitBg)
                duePaise > 0L -> Triple("Balance Due", BmsTheme.colors.pending, BmsTheme.colors.pendingBg)
                else -> Triple("Paid", BmsTheme.colors.credit, BmsTheme.colors.creditBg)
              }
              StatusPill(text = label, textColor = fg, bgColor = bg)
            }

            if (tx.customerName.isNotBlank() || tx.mobileNumber.isNotBlank()) {
              Text(
                text = buildString {
                  append("Customer: ")
                  append(tx.customerName.ifBlank { "—" })
                  if (tx.mobileNumber.isNotBlank()) append(" (${tx.mobileNumber})")
                },
                style = MaterialTheme.typography.bodySmall,
              )
            }

            HorizontalDivider(color = BmsTheme.colors.border)

            // Line item & amounts
            KeyValueRow("Service", tx.serviceNameSnapshot, useMono = false)
            KeyValueRow("Quantity", quantity.toString(), useMono = true)
            if (isTransfer && tx.transactionAmountPaise > 0L) {
              KeyValueRow("Principal Amount", CurrencyUtils.formatPaise(tx.transactionAmountPaise))
            }
            KeyValueRow("Total", CurrencyUtils.formatPaise(tx.businessIncomePaise))
            KeyValueRow("Paid (${mode.label})", CurrencyUtils.formatPaise(paidPaise), BmsTheme.colors.credit)
            KeyValueRow(
              "Balance Due",
              CurrencyUtils.formatPaise(duePaise),
              if (duePaise > 0L) BmsTheme.colors.pending else BmsTheme.colors.credit,
            )

            if (tx.referenceNumber.isNotBlank()) {
              Text(
                text = "Ref / UTR: ${tx.referenceNumber}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (isVoid && tx.voidReason.isNotBlank()) {
              Text(
                text = "Void Reason: ${tx.voidReason}",
                style = MaterialTheme.typography.labelSmall,
                color = BmsTheme.colors.debit,
              )
            }
          }
        }

        // Share Actions
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = {
              InvoiceHelper.shareInvoiceImage(context, settings, tx)
                .onFailure { onNotify("Could not share image: ${it.message}", true) }
            },
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("invoice_share_image_btn"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = Color.White,
            ),
          ) {
            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share Image", maxLines = 1)
          }
          Button(
            onClick = {
              InvoiceHelper.shareInvoicePdf(context, settings, tx)
                .onFailure { onNotify("Could not share PDF: ${it.message}", true) }
            },
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("invoice_share_pdf_btn"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
              containerColor = BmsTheme.colors.pinkAccent,
              contentColor = Color.White,
            ),
          ) {
            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share PDF", maxLines = 1)
          }
        }

        // Save to phone actions
        Text(
          text = "Save to phone",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = {
              InvoiceHelper.saveInvoiceToPhone(context, settings, tx, asPdf = false)
                .onSuccess { msg -> onNotify(msg, false) }
                .onFailure { onNotify("Could not save image: ${it.message}", true) }
            },
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("invoice_save_image_btn"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Save Image", maxLines = 1)
          }
          OutlinedButton(
            onClick = {
              InvoiceHelper.saveInvoiceToPhone(context, settings, tx, asPdf = true)
                .onSuccess { msg -> onNotify(msg, false) }
                .onFailure { onNotify("Could not save PDF: ${it.message}", true) }
            },
            modifier = Modifier
              .weight(1f)
              .height(48.dp)
              .testTag("invoice_save_pdf_btn"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("Save PDF", maxLines = 1)
          }
        }
      }
    }
  }
}
