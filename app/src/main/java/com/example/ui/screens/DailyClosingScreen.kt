package com.example.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ReportExporter
import com.example.domain.AccountingEngine
import com.example.domain.BusinessSettings
import com.example.domain.ClosingStatus
import com.example.domain.CurrencyUtils
import com.example.domain.DailyClosing
import com.example.domain.DateUtils
import com.example.domain.ExpenseEntry
import com.example.domain.PaymentCollection
import com.example.domain.TransactionEntry
import com.example.domain.safeEnum
import com.example.ui.components.ConfirmReasonDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KeyValueRow
import com.example.ui.components.LedgerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BmsTheme

@Composable
fun DailyClosingScreen(
  settings: BusinessSettings,
  selectedDate: String,
  transactions: List<TransactionEntry>,
  paymentCollections: List<PaymentCollection> = emptyList(),
  expenses: List<ExpenseEntry>,
  closings: List<DailyClosing>,
  onChangeDate: (String) -> Unit,
  onCloseDay: (AccountingEngine.DailyClosingSummary, String, Long?, Long?, Long?) -> Unit,
  onReopenDay: (String, String) -> Unit,
  onNotify: (String, Boolean) -> Unit,
) {
  val context: Context = LocalContext.current
  val existingClosing = remember(closings, selectedDate) { closings.firstOrNull { it.dateKey == selectedDate } }
  val isClosed = existingClosing != null && safeEnum(existingClosing.closingStatus, ClosingStatus.REOPENED) == ClosingStatus.CLOSED

  var openingCashText by remember(selectedDate, existingClosing?.openingCashPaise) {
    mutableStateOf(existingClosing?.openingCashPaise?.let { CurrencyUtils.paiseToInputString(it) }.orEmpty())
  }
  var countedCashText by remember(selectedDate, existingClosing?.countedCashPaise) {
    mutableStateOf(existingClosing?.countedCashPaise?.let { CurrencyUtils.paiseToInputString(it) }.orEmpty())
  }
  val openingCashPaise = CurrencyUtils.parseRupeesToPaise(openingCashText, allowNegative = true) ?: 0L
  val countedCashPaise = if (countedCashText.isBlank()) null else CurrencyUtils.parseRupeesToPaise(countedCashText, allowNegative = true)

  val summary = remember(selectedDate, transactions, paymentCollections, expenses, openingCashPaise) {
    AccountingEngine.calculateDailyClosing(
      dateKey = selectedDate,
      transactions = transactions,
      expenses = expenses,
      openingCashForDayPaise = openingCashPaise,
      paymentCollections = paymentCollections,
    )
  }
  val cashVariancePaise = countedCashPaise?.let { it - summary.closingCashBalancePaise }

  var showCloseDialog by remember { mutableStateOf(false) }
  var showReopenDialog by remember { mutableStateOf(false) }

  val pdfLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/pdf")
  ) { uri ->
    if (uri != null) {
      try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          val logo = ReportExporter.decodeLogo(context)
          try {
            ReportExporter.writeDailyReportPdf(out, settings, summary, logo)
          } finally {
            logo?.recycle()
          }
        }
        onNotify("Daily closing PDF exported.", false)
      } catch (e: Exception) {
        onNotify("Could not export PDF: ${e.message}", true)
      }
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Daily Closing", style = MaterialTheme.typography.headlineSmall)
          Text(
            "Net Profit = Business Income − Business Expenses",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        StatusPill(
          text = if (isClosed) "Closed" else "Open",
          textColor = if (isClosed) BmsTheme.colors.pending else BmsTheme.colors.credit,
          bgColor = if (isClosed) BmsTheme.colors.pendingBg else BmsTheme.colors.creditBg,
        )
      }
    }

    // Date Switcher
    item {
      LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          IconButton(onClick = { onChangeDate(DateUtils.shiftDateKey(selectedDate, -1)) }) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous day")
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(DateUtils.formatDisplayDate(selectedDate, settings.dateFormat), style = MaterialTheme.typography.titleMedium)
            Text(selectedDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          IconButton(onClick = { onChangeDate(DateUtils.shiftDateKey(selectedDate, 1)) }) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next day")
          }
        }
      }
    }

    // Summary Card
    item {
      LedgerCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader("Closing Summary", "Principal handled is excluded from business profit")
        Spacer(Modifier.height(8.dp))
        KeyValueRow("Total Transactions", summary.totalTransactions.toString())
        KeyValueRow("Principal Handled (Excluded)", CurrencyUtils.formatPaise(summary.totalPrincipalPaise), MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(color = BmsTheme.colors.border, modifier = Modifier.padding(vertical = 6.dp))
        KeyValueRow("Total Business Income", CurrencyUtils.formatPaise(summary.totalIncomePaise), BmsTheme.colors.credit)
        KeyValueRow("Business Expenses", CurrencyUtils.formatPaise(summary.totalBusinessExpensePaise), BmsTheme.colors.debit)
        KeyValueRow("Personal Expenses (Separate)", CurrencyUtils.formatPaise(summary.totalPersonalExpensePaise), BmsTheme.colors.info)
        HorizontalDivider(color = BmsTheme.colors.border, modifier = Modifier.padding(vertical = 6.dp))
        KeyValueRow(
          "Net Profit",
          CurrencyUtils.formatPaise(summary.netProfitPaise),
          if (summary.netProfitPaise >= 0L) BmsTheme.colors.credit else BmsTheme.colors.debit,
        )
        HorizontalDivider(color = BmsTheme.colors.border, modifier = Modifier.padding(vertical = 6.dp))
        KeyValueRow("Cash In", CurrencyUtils.formatPaise(summary.cashInPaise))
        KeyValueRow("UPI In", CurrencyUtils.formatPaise(summary.upiInPaise))
        KeyValueRow("Bank In", CurrencyUtils.formatPaise(summary.bankInPaise))
        KeyValueRow("Cash Out", CurrencyUtils.formatPaise(summary.cashOutPaise), BmsTheme.colors.debit)
        KeyValueRow("UPI Out", CurrencyUtils.formatPaise(summary.upiOutPaise), BmsTheme.colors.debit)
        KeyValueRow("Bank Out", CurrencyUtils.formatPaise(summary.bankOutPaise), BmsTheme.colors.debit)
        KeyValueRow("Pending Receivables", CurrencyUtils.formatPaise(summary.pendingReceivablesPaise), BmsTheme.colors.pending)
        HorizontalDivider(color = BmsTheme.colors.border, modifier = Modifier.padding(vertical = 6.dp))
        KeyValueRow("Expected Closing Cash", CurrencyUtils.formatPaise(summary.closingCashBalancePaise))
        KeyValueRow("Bank / UPI Net Movement", CurrencyUtils.formatPaise(summary.bankUpiMovementPaise))

        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = openingCashText,
            onValueChange = { openingCashText = it },
            label = { Text("Opening Cash (₹)") },
            singleLine = true,
            enabled = !isClosed,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).testTag("closing_opening_cash_input"),
          )
          OutlinedTextField(
            value = countedCashText,
            onValueChange = { countedCashText = it },
            label = { Text("Counted Cash (₹)") },
            singleLine = true,
            enabled = !isClosed,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f).testTag("closing_counted_cash_input"),
          )
        }
        Spacer(Modifier.height(6.dp))
        val varianceLabel = when {
          cashVariancePaise == null -> "Enter Counted Cash in drawer to check Short / Excess."
          cashVariancePaise == 0L -> "Cash Matched (₹0.00 difference)"
          cashVariancePaise < 0L -> "Short by ${CurrencyUtils.formatPaise(-cashVariancePaise)}"
          else -> "Excess by ${CurrencyUtils.formatPaise(cashVariancePaise)}"
        }
        val varianceColor = when {
          cashVariancePaise == null -> MaterialTheme.colorScheme.onSurfaceVariant
          cashVariancePaise == 0L -> BmsTheme.colors.credit
          cashVariancePaise < 0L -> BmsTheme.colors.debit
          else -> BmsTheme.colors.info
        }
        KeyValueRow("Short / Excess", varianceLabel, varianceColor, useMono = false)

        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          if (!isClosed) {
            Button(
              onClick = { showCloseDialog = true },
              modifier = Modifier.weight(1f).height(48.dp).testTag("close_books_button"),
            ) {
              Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Close Books")
            }
          } else {
            OutlinedButton(
              onClick = { showReopenDialog = true },
              modifier = Modifier.weight(1f).height(48.dp).testTag("reopen_books_button"),
            ) {
              Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Reopen Day")
            }
          }
          OutlinedButton(
            onClick = { pdfLauncher.launch("BMS_Daily_Closing_${selectedDate}.pdf") },
            modifier = Modifier.height(48.dp),
          ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("PDF")
          }
        }
      }
    }

    // History
    item {
      SectionHeader("Closing History", "Audited daily snapshots")
    }
    if (closings.isEmpty()) {
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          EmptyStateView(
            title = "No closed days yet",
            message = "Close today's books when finished to protect entries from accidental edits.",
          )
        }
      }
    } else {
      items(closings, key = { it.dateKey }) { cl ->
        val closed = safeEnum(cl.closingStatus, ClosingStatus.REOPENED) == ClosingStatus.CLOSED
        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp, onClick = { onChangeDate(cl.dateKey) }) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(DateUtils.formatDisplayDate(cl.dateKey, settings.dateFormat), style = MaterialTheme.typography.titleSmall)
                StatusPill(
                  text = if (closed) "Closed" else "Reopened",
                  textColor = if (closed) BmsTheme.colors.pending else BmsTheme.colors.info,
                  bgColor = if (closed) BmsTheme.colors.pendingBg else BmsTheme.colors.infoBg,
                )
              }
              Text(
                buildString {
                  append("${cl.totalTransactions} txn • In ${CurrencyUtils.formatPaise(cl.totalIncomePaise)} • Out ${CurrencyUtils.formatPaise(cl.totalExpensePaise)}")
                  cl.cashVariancePaise?.let { v ->
                    when {
                      v == 0L -> append(" • Cash Matched")
                      v < 0L -> append(" • Short ${CurrencyUtils.formatPaise(-v)}")
                      else -> append(" • Excess ${CurrencyUtils.formatPaise(v)}")
                    }
                  }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              CurrencyUtils.formatPaise(cl.netProfitPaise),
              style = MaterialTheme.typography.titleSmall,
              color = if (cl.netProfitPaise >= 0L) BmsTheme.colors.credit else BmsTheme.colors.debit,
            )
          }
        }
      }
    }
  }

  if (showCloseDialog) {
    ConfirmReasonDialog(
      title = "Close Books for $selectedDate",
      message = "Lock this day's entries? Net Profit: ${CurrencyUtils.formatPaise(summary.netProfitPaise)}. After closing, edits require authorized reopening.",
      confirmLabel = "Confirm Close",
      reasonLabel = "Closing notes (optional)",
      isDestructive = false,
      onDismiss = { showCloseDialog = false },
      onConfirm = { notes ->
        onCloseDay(
          summary,
          notes,
          if (openingCashText.isBlank()) null else openingCashPaise,
          countedCashPaise,
          cashVariancePaise,
        )
        showCloseDialog = false
      },
    )
  }

  if (showReopenDialog) {
    ConfirmReasonDialog(
      title = "Reopen Closed Day",
      message = "Reopening $selectedDate creates a permanent audit trail entry. Provide your authorization reason:",
      confirmLabel = "Authorize Reopen",
      reasonLabel = "Reason for reopening *",
      isDestructive = true,
      requireReason = true,
      onDismiss = { showReopenDialog = false },
      onConfirm = { reason ->
        onReopenDay(selectedDate, reason)
        showReopenDialog = false
      },
    )
  }
}
