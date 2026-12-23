package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.ReportExporter
import com.example.domain.AccountingEngine
import com.example.domain.BusinessSettings
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.ExpenseEntry
import com.example.domain.OpeningBalance
import com.example.domain.ReportBalanceMode
import com.example.domain.TransactionEntry
import com.example.domain.safeEnum
import com.example.ui.components.KeyValueRow
import com.example.ui.components.LedgerCard
import com.example.ui.theme.BmsTheme

@Composable
fun ShortReportsScreen(
  settings: BusinessSettings,
  monthKey: String,
  transactions: List<TransactionEntry>,
  expenses: List<ExpenseEntry>,
  openingBalances: List<OpeningBalance>,
  onShiftMonth: (Int) -> Unit,
  onNotify: (String, Boolean) -> Unit,
) {
  val context = LocalContext.current
  val mode = safeEnum(settings.defaultReportMode, ReportBalanceMode.MODE_B)
  val openingPaise = remember(openingBalances, monthKey, settings.defaultOpeningBalancePaise) {
    openingBalances.firstOrNull { it.monthKey == monthKey }?.totalPaise ?: settings.defaultOpeningBalancePaise
  }
  val report = remember(monthKey, transactions, expenses, openingPaise, mode) {
    AccountingEngine.buildShortMonthlyReport(monthKey, transactions, expenses, openingPaise, mode)
  }

  val pdfLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/pdf")
  ) { uri ->
    if (uri != null) {
      try {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          val logo = ReportExporter.decodeLogo(context)
          try {
            ReportExporter.writeShortReportPdf(out, settings, report, logo)
          } finally {
            logo?.recycle()
          }
        }
        onNotify("Short Monthly Report PDF exported.", false)
      } catch (e: Exception) {
        onNotify("Could not export PDF: ${e.message}", true)
      }
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Short Monthly Report", style = MaterialTheme.typography.headlineSmall)
            Text("Compact one-page A4 executive summary", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Button(onClick = { pdfLauncher.launch("BMS_Short_Report_${monthKey}.pdf") }) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("PDF")
          }
        }

        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onShiftMonth(-1) }) { Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month") }
            Text(DateUtils.formatMonthLabel(monthKey), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { onShiftMonth(1) }) { Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month") }
          }
        }

        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
          Text(settings.appName, style = MaterialTheme.typography.titleLarge)
          Text(
            "${settings.businessName} • ${DateUtils.formatMonthLabel(monthKey)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))
          HorizontalDivider(color = BmsTheme.colors.border)
          Spacer(Modifier.height(8.dp))

          KeyValueRow("Total Transactions", report.totalTransactions.toString())
          KeyValueRow("Recognized Income", CurrencyUtils.formatPaise(report.totalIncomePaise), BmsTheme.colors.credit)
          KeyValueRow("Business Expenses", CurrencyUtils.formatPaise(report.totalBusinessExpensePaise), BmsTheme.colors.debit)
          KeyValueRow("Personal Expenses (Separate)", CurrencyUtils.formatPaise(report.totalPersonalExpensePaise), BmsTheme.colors.info)
          KeyValueRow(
            "Net Profit",
            CurrencyUtils.formatPaise(report.netProfitPaise),
            if (report.netProfitPaise >= 0L) BmsTheme.colors.credit else BmsTheme.colors.debit,
          )
          HorizontalDivider(color = BmsTheme.colors.border, modifier = Modifier.padding(vertical = 8.dp))
          KeyValueRow("Opening Balance (${report.mode.label})", CurrencyUtils.formatPaise(report.openingBalancePaise))
          KeyValueRow("Closing Balance (${report.mode.label})", CurrencyUtils.formatPaise(report.closingBalancePaise), MaterialTheme.colorScheme.primary)
          HorizontalDivider(color = BmsTheme.colors.border, modifier = Modifier.padding(vertical = 8.dp))
          KeyValueRow("Cash Income", CurrencyUtils.formatPaise(report.cashIncomePaise))
          KeyValueRow("UPI Income", CurrencyUtils.formatPaise(report.upiIncomePaise))
          KeyValueRow("Bank Income", CurrencyUtils.formatPaise(report.bankIncomePaise))
          KeyValueRow("Other Income", CurrencyUtils.formatPaise(report.otherIncomePaise))
          HorizontalDivider(color = BmsTheme.colors.border, modifier = Modifier.padding(vertical = 8.dp))
          KeyValueRow(
            "Top Service",
            report.topService?.let { "${it.serviceName} (${CurrencyUtils.formatPaise(it.totalIncomePaise)})" } ?: "—",
            useMono = false,
          )
          KeyValueRow(
            "Highest Income Day",
            report.highestIncomeDay?.let { "${it.label} (${CurrencyUtils.formatPaise(it.incomePaise)})" } ?: "—",
            useMono = false,
          )
          KeyValueRow(
            "Highest Expense Day",
            report.highestExpenseDay?.let { "${it.label} (${CurrencyUtils.formatPaise(it.expensePaise)})" } ?: "—",
            useMono = false,
          )
        }
      }
    }
  }
}
