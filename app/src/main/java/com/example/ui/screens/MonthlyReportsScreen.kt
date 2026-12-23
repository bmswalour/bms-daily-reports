package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.ReportExporter
import com.example.domain.AccountingEngine
import com.example.domain.BusinessSettings
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.ExpenseEntry
import com.example.domain.OpeningBalance
import com.example.domain.PaymentMode
import com.example.domain.ReportBalanceMode
import com.example.domain.TransactionEntry
import com.example.domain.safeEnum
import com.example.ui.components.AmountText
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KeyValueRow
import com.example.ui.components.LedgerCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.BmsTheme

@Composable
fun MonthlyReportsScreen(
  settings: BusinessSettings,
  monthKey: String,
  transactions: List<TransactionEntry>,
  expenses: List<ExpenseEntry>,
  openingBalances: List<OpeningBalance>,
  onShiftMonth: (Int) -> Unit,
  onNotify: (String, Boolean) -> Unit,
) {
  val context = LocalContext.current
  var selectedTab by remember { mutableIntStateOf(0) }
  val reportMode = ReportBalanceMode.MODE_B
  var includePersonal by remember { mutableStateOf(false) }
  var filterPaymentMode by remember { mutableStateOf<PaymentMode?>(null) }

  val monthOpening = remember(openingBalances, monthKey, settings.defaultOpeningBalancePaise) {
    openingBalances.firstOrNull { it.monthKey == monthKey }?.totalPaise ?: settings.defaultOpeningBalancePaise
  }

  val detailed = remember(monthKey, transactions, expenses, monthOpening, reportMode, includePersonal, filterPaymentMode) {
    AccountingEngine.buildDetailedMonthlyReport(
      monthKey = monthKey,
      transactions = transactions,
      expenses = expenses,
      openingBalancePaise = monthOpening,
      mode = reportMode,
      includePersonalExpenses = includePersonal,
      filterPaymentMode = filterPaymentMode,
    )
  }
  val statement = detailed.statement

  val pdfLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/pdf")
  ) { uri ->
    if (uri != null) {
      try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          val logo = ReportExporter.decodeLogo(context)
          try {
            ReportExporter.writeMonthlyStatementPdf(out, settings, statement, logo)
          } finally {
            logo?.recycle()
          }
        }
        onNotify("Statement PDF downloaded.", false)
      } catch (e: Exception) {
        onNotify("PDF export failed: ${e.message}", true)
      }
    }
  }

  val csvLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("text/csv")
  ) { uri ->
    if (uri != null) {
      try {
        val bytes = ReportExporter.buildMonthlyStatementCsv(settings, statement)
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        onNotify("Excel-compatible CSV exported.", false)
      } catch (e: Exception) {
        onNotify("Excel export failed: ${e.message}", true)
      }
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Monthly Reports", style = MaterialTheme.typography.headlineSmall)
          Text(
            "Business Account Statement • Internal Ledger",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Month Selector & Exports
    item {
      LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = { onShiftMonth(-1) }) {
            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month")
          }
          Text(DateUtils.formatMonthLabel(monthKey), style = MaterialTheme.typography.titleMedium)
          IconButton(onClick = { onShiftMonth(1) }) {
            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month")
          }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(onClick = { pdfLauncher.launch("BMS_Statement_${monthKey}.pdf") }) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("PDF")
          }
          OutlinedButton(onClick = { csvLauncher.launch("BMS_Statement_${monthKey}.csv") }) {
            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Excel CSV")
          }
          OutlinedButton(onClick = { ReportExporter.printStatement(context, settings, statement) }) {
            Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Print")
          }
        }
      }
    }

    // Filters
    item {
      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = includePersonal,
          onClick = { includePersonal = !includePersonal },
          label = { Text("Include Personal") },
        )
        PaymentMode.entries.forEach { pm ->
          FilterChip(
            selected = filterPaymentMode == pm,
            onClick = { filterPaymentMode = if (filterPaymentMode == pm) null else pm },
            label = { Text(pm.label) },
          )
        }
      }
    }

    item {
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Bank Statement") })
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Detailed P&L") })
      }
    }

    if (selectedTab == 0) {
      // Formal Bank Statement Header & Summary
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
          Text("BMS Daily REPORT — Business Account Statement", style = MaterialTheme.typography.titleMedium)
          Text(
            "${settings.businessName} • ${DateUtils.formatMonthLabel(monthKey)} • Generated ${DateUtils.todayDateKey()}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            "Formula: ${reportMode.formula}",
            style = MaterialTheme.typography.labelSmall,
            color = BmsTheme.colors.info,
          )
          Spacer(Modifier.height(10.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MiniTotal("Opening", statement.openingBalancePaise, MaterialTheme.colorScheme.onSurface)
            MiniTotal("Credit", statement.totalCreditPaise, BmsTheme.colors.credit)
            MiniTotal("Debit", statement.totalDebitPaise, BmsTheme.colors.debit)
            MiniTotal("Closing", statement.closingBalancePaise, MaterialTheme.colorScheme.primary)
          }
        }
      }

      // Horizontally scrollable Bank Statement Table
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
          if (statement.rows.isEmpty()) {
            EmptyStateView(
              title = "No entries in ${DateUtils.formatMonthLabel(monthKey)}",
              message = "Transactions and recognized expenses appear chronologically with running balances.",
            )
          } else {
            val hScroll = rememberScrollState()
            Column(modifier = Modifier.horizontalScroll(hScroll)) {
              Row(
                modifier = Modifier
                  .background(BmsTheme.colors.sidebarBg)
                  .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                StmtHeaderCell("Date", 74.dp)
                StmtHeaderCell("Time", 50.dp)
                StmtHeaderCell("Particulars", 190.dp)
                StmtHeaderCell("Ref No.", 88.dp)
                StmtHeaderCell("Category", 104.dp)
                StmtHeaderCell("Credit", 92.dp, TextAlign.End)
                StmtHeaderCell("Debit", 92.dp, TextAlign.End)
                StmtHeaderCell("Balance", 104.dp, TextAlign.End)
              }
              statement.rows.forEachIndexed { idx, row ->
                val bg = if (idx % 2 == 1) BmsTheme.colors.subtleSurface else MaterialTheme.colorScheme.surface
                Row(
                  modifier = Modifier
                    .background(bg)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(DateUtils.formatShortDay(row.dateKey), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(74.dp))
                  Text(row.timeKey, style = AmountSmallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(50.dp))
                  Text(row.particulars, style = MaterialTheme.typography.bodySmall, maxLines = 2, modifier = Modifier.width(190.dp))
                  Text(row.referenceNumber, style = AmountSmallStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(88.dp))
                  Text(row.category, style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.width(104.dp))
                  Text(
                    if (row.creditPaise > 0) CurrencyUtils.formatPaise(row.creditPaise) else "—",
                    style = AmountSmallStyle,
                    color = if (row.creditPaise > 0) BmsTheme.colors.credit else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(92.dp),
                  )
                  Text(
                    if (row.debitPaise > 0) CurrencyUtils.formatPaise(row.debitPaise) else "—",
                    style = AmountSmallStyle,
                    color = if (row.debitPaise > 0) BmsTheme.colors.debit else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(92.dp),
                  )
                  Text(
                    CurrencyUtils.formatPaise(row.runningBalancePaise),
                    style = AmountSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(104.dp),
                  )
                }
                HorizontalDivider(color = BmsTheme.colors.border)
              }
            }
          }
        }
      }
    } else {
      // Detailed Monthly Report Breakdown
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("Monthly Profit & Loss")
          Spacer(Modifier.height(6.dp))
          KeyValueRow("Opening Balance (${reportMode.label})", CurrencyUtils.formatPaise(statement.openingBalancePaise))
          KeyValueRow("Total Credit (Business Income)", CurrencyUtils.formatPaise(statement.totalCreditPaise), BmsTheme.colors.credit)
          KeyValueRow("Total Debit (Expenses)", CurrencyUtils.formatPaise(statement.totalDebitPaise), BmsTheme.colors.debit)
          KeyValueRow("Net Movement (Profit/Loss)", CurrencyUtils.formatPaise(statement.netMovementPaise), if (statement.netMovementPaise >= 0L) BmsTheme.colors.credit else BmsTheme.colors.debit)
          KeyValueRow("Closing Balance", CurrencyUtils.formatPaise(statement.closingBalancePaise), MaterialTheme.colorScheme.primary)
        }
      }

      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("Payment Mode Summary")
          Spacer(Modifier.height(6.dp))
          detailed.paymentModeSummary.forEach { pm ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(pm.mode.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
              Text("+${CurrencyUtils.formatPaise(pm.incomePaise)}", style = AmountSmallStyle, color = BmsTheme.colors.credit, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
              Text("-${CurrencyUtils.formatPaise(pm.expensePaise)}", style = AmountSmallStyle, color = BmsTheme.colors.debit, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
            }
          }
        }
      }

      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("Service-wise Income")
          Spacer(Modifier.height(6.dp))
          if (detailed.servicePerformance.isEmpty()) {
            Text("No service transactions.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          } else {
            detailed.servicePerformance.forEach { s ->
              KeyValueRow("${s.serviceName} (${s.transactionCount} txn)", CurrencyUtils.formatPaise(s.totalIncomePaise), BmsTheme.colors.credit)
            }
          }
        }
      }

      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("Category-wise Expenses")
          Spacer(Modifier.height(6.dp))
          if (detailed.categoryExpenses.isEmpty()) {
            Text("No expenses.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          } else {
            detailed.categoryExpenses.forEach { c ->
              KeyValueRow("${c.categoryName} (${c.entryCount})", CurrencyUtils.formatPaise(c.totalPaise), BmsTheme.colors.debit)
            }
          }
        }
      }

      if (detailed.dailySummaries.isNotEmpty()) {
        item {
          LedgerCard(modifier = Modifier.fillMaxWidth()) {
            SectionHeader("Daily Summary")
            Spacer(Modifier.height(6.dp))
            detailed.dailySummaries.forEach { d ->
              Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(d.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text("+${CurrencyUtils.formatPaise(d.incomePaise)}", style = AmountSmallStyle, color = BmsTheme.colors.credit, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
                Text("-${CurrencyUtils.formatPaise(d.expensePaise)}", style = AmountSmallStyle, color = BmsTheme.colors.debit, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StmtHeaderCell(text: String, width: androidx.compose.ui.unit.Dp, align: TextAlign = TextAlign.Start) {
  Text(
    text = text.uppercase(),
    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
    color = androidx.compose.ui.graphics.Color.White,
    textAlign = align,
    modifier = Modifier.width(width),
  )
}

@Composable
private fun MiniTotal(label: String, paise: Long, color: androidx.compose.ui.graphics.Color) {
  Column {
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    AmountText(paise = paise, style = AmountSmallStyle.copy(fontWeight = FontWeight.SemiBold), color = color)
  }
}
