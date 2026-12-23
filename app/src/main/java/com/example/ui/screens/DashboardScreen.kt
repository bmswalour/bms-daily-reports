package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.MoneyOff
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AccountingEngine
import com.example.domain.CurrencyUtils
import com.example.domain.DateRangeFilter
import com.example.domain.DateUtils
import com.example.domain.ExpenseEntry
import com.example.domain.ExpenseScope
import com.example.domain.OpeningBalance
import com.example.domain.PaymentCollection
import com.example.domain.PaymentMode
import com.example.domain.PaymentStatus
import com.example.domain.RecordStatus
import com.example.domain.TransactionEntry
import com.example.domain.safeEnum
import com.example.ui.components.AmountText
import com.example.ui.components.DateRangeFilterBar
import com.example.ui.components.EmptyStateView
import com.example.ui.components.IncomeExpenseChart
import com.example.ui.components.KpiMetricTile
import com.example.ui.components.LedgerCard
import com.example.ui.components.PaymentModeBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.state.AppRoute
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.BmsTheme

@Composable
fun DashboardScreen(
  businessName: String,
  dateFormat: String,
  transactions: List<TransactionEntry>,
  paymentCollections: List<PaymentCollection> = emptyList(),
  expenses: List<ExpenseEntry>,
  openingBalances: List<OpeningBalance> = emptyList(),
  filter: DateRangeFilter,
  customStart: String,
  customEnd: String,
  onSelectFilter: (DateRangeFilter) -> Unit,
  onApplyCustomRange: (String, String) -> Unit,
  onNavigate: (AppRoute) -> Unit,
) {
  val todayKey = remember { DateUtils.todayDateKey() }
  val currentMonthKey = remember { DateUtils.currentMonthKey() }
  val (startDate, endDate) = remember(filter, customStart, customEnd) {
    DateUtils.resolveDateRange(filter, customStart, customEnd)
  }
  val summary = remember(transactions, paymentCollections, expenses, startDate, endDate) {
    AccountingEngine.calculateDashboardSummary(transactions, expenses, startDate, endDate, paymentCollections)
  }
  val todayIncomePaise = remember(transactions, paymentCollections, expenses, todayKey) {
    AccountingEngine.calculateDashboardSummary(transactions, expenses, todayKey, todayKey, paymentCollections).totalIncomePaise
  }
  val currentCashPaise = remember(openingBalances, transactions, paymentCollections, expenses, currentMonthKey) {
    val opening = openingBalances.firstOrNull { it.monthKey == currentMonthKey }
    AccountingEngine.computeAccountBalances(opening, transactions, expenses, currentMonthKey, paymentCollections)
      .firstOrNull { it.mode == PaymentMode.CASH }?.closingPaise ?: 0L
  }
  val totalPendingUdhaarPaise = remember(transactions) {
    transactions
      .filter { safeEnum(it.recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE }
      .sumOf { it.balanceDuePaise() }
  }
  var startInput by remember(customStart) { mutableStateOf(customStart) }
  var endInput by remember(customEnd) { mutableStateOf(customEnd) }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isWide = maxWidth >= 820.dp
    val gridCols = if (maxWidth >= 960.dp) 4 else 2

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Single Gradient Top Summary Card: Today's Income, Cash, Pending Udhaar
      item {
        val cardShape = RoundedCornerShape(20.dp)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .shadow(
              elevation = 10.dp,
              shape = cardShape,
              ambientColor = BmsTheme.colors.gradientStart.copy(alpha = 0.25f),
              spotColor = BmsTheme.colors.gradientEnd.copy(alpha = 0.28f),
            )
            .clip(cardShape)
            .background(
              Brush.linearGradient(
                colors = listOf(BmsTheme.colors.gradientStart, BmsTheme.colors.gradientEnd),
              ),
            )
            .padding(20.dp)
            .testTag("home_top_summary_card"),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top,
            ) {
              Column {
                Text(
                  text = "Today's Income",
                  style = MaterialTheme.typography.labelLarge,
                  color = Color.White.copy(alpha = 0.9f),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = CurrencyUtils.formatPaise(todayIncomePaise),
                  style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                  color = Color.White,
                )
              }
              Text(
                text = DateUtils.formatDisplayDate(todayKey, dateFormat),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Column(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Color.White.copy(alpha = 0.18f))
                  .padding(horizontal = 12.dp, vertical = 10.dp),
              ) {
                Text(
                  text = "Cash",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.9f),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                  text = CurrencyUtils.formatPaise(currentCashPaise),
                  style = AmountMediumStyle.copy(fontWeight = FontWeight.Bold),
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Column(
                modifier = Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Color.White.copy(alpha = 0.18f))
                  .clickable { onNavigate(AppRoute.UDHAAR) }
                  .padding(horizontal = 12.dp, vertical = 10.dp)
                  .testTag("home_pending_udhaar_btn"),
              ) {
                Text(
                  text = "Pending Udhaar",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.9f),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                  text = CurrencyUtils.formatPaise(totalPendingUdhaarPaise),
                  style = AmountMediumStyle.copy(fontWeight = FontWeight.Bold),
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Overview — ${filter.label}",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
              )
              Text(
                text = "$businessName • ${DateUtils.formatDisplayDate(startDate, dateFormat)}" +
                  if (startDate != endDate) " to ${DateUtils.formatDisplayDate(endDate, dateFormat)}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          DateRangeFilterBar(selected = filter, onSelect = onSelectFilter)

          if (filter == DateRangeFilter.CUSTOM) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = startInput,
                onValueChange = { startInput = it },
                label = { Text("Start (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
                value = endInput,
                onValueChange = { endInput = it },
                label = { Text("End (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              Button(onClick = { onApplyCustomRange(startInput.trim(), endInput.trim()) }) {
                Text("Apply")
              }
            }
          }
        }
      }

      // Quick Actions Row
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            Button(
              onClick = { onNavigate(AppRoute.NEW_ENTRY) },
              modifier = Modifier.testTag("quick_add_income_btn"),
            ) {
              Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Add Income")
            }
          }
          item {
            FilledTonalButton(
              onClick = { onNavigate(AppRoute.EXPENSES) },
              modifier = Modifier.testTag("quick_add_expense_btn"),
            ) {
              Icon(Icons.Outlined.MoneyOff, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Add Expense")
            }
          }
          item {
            OutlinedButton(onClick = { onNavigate(AppRoute.TRANSACTIONS) }) {
              Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Transactions")
            }
          }
          item {
            OutlinedButton(onClick = { onNavigate(AppRoute.DAILY_CLOSING) }) {
              Icon(Icons.Outlined.EventAvailable, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Daily Closing")
            }
          }
          item {
            OutlinedButton(onClick = { onNavigate(AppRoute.MONTHLY_REPORTS) }) {
              Icon(Icons.Outlined.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Monthly Report")
            }
          }
        }
      }

      // Primary KPI Grid (8 metrics requested)
      item {
        val profitColor = if (summary.netProfitPaise >= 0L) BmsTheme.colors.credit else BmsTheme.colors.debit
        val cards = listOf(
          KpiSpec("Business Income", summary.totalIncomePaise, null, "Principal: ${CurrencyUtils.formatPaise(summary.totalPrincipalPaise)}", BmsTheme.colors.credit, Icons.Outlined.TrendingUp, BmsTheme.colors.credit, BmsTheme.colors.creditBg),
          KpiSpec("Business Expenses", summary.totalBusinessExpensePaise, null, "Personal: ${CurrencyUtils.formatPaise(summary.totalPersonalExpensePaise)}", BmsTheme.colors.debit, Icons.Outlined.TrendingDown, BmsTheme.colors.debit, BmsTheme.colors.debitBg),
          KpiSpec("Net Profit", summary.netProfitPaise, null, "Income − Business Expense", profitColor, Icons.Outlined.Assessment, profitColor, if (summary.netProfitPaise >= 0L) BmsTheme.colors.creditBg else BmsTheme.colors.debitBg),
          KpiSpec("Transactions", null, summary.totalTransactions.toString(), "Active entries", MaterialTheme.colorScheme.onSurface, Icons.AutoMirrored.Outlined.ReceiptLong, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer),
          KpiSpec("Cash Income", summary.cashIncomePaise, null, "Received in cash", MaterialTheme.colorScheme.onSurface, Icons.Outlined.Payments, BmsTheme.colors.credit, BmsTheme.colors.creditBg),
          KpiSpec("UPI Income", summary.upiIncomePaise, null, "Received via UPI", MaterialTheme.colorScheme.onSurface, Icons.Outlined.Smartphone, BmsTheme.colors.info, BmsTheme.colors.infoBg),
          KpiSpec("Bank Income", summary.bankIncomePaise, null, "Received in bank", MaterialTheme.colorScheme.onSurface, Icons.Outlined.AccountBalance, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer),
          KpiSpec("Pending Payments", summary.pendingPaymentsPaise, null, "Receivable income", BmsTheme.colors.pending, Icons.Outlined.PendingActions, BmsTheme.colors.pending, BmsTheme.colors.pendingBg),
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          cards.chunked(gridCols).forEach { rowItems ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              rowItems.forEach { spec ->
                KpiMetricTile(
                  label = spec.label,
                  amountPaise = spec.amountPaise,
                  rawValue = spec.rawValue,
                  subtitle = spec.subtitle,
                  valueColor = spec.valueColor,
                  icon = spec.icon,
                  iconTint = spec.iconTint,
                  iconBg = spec.iconBg,
                  modifier = Modifier.weight(1f),
                )
              }
              repeat(gridCols - rowItems.size) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }

      // Analytics: Income vs Expense Chart + Top Performing Services
      item {
        if (isWide) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            LedgerCard(modifier = Modifier.weight(1.4f)) {
              SectionHeader("Income vs Business Expense", "Calculated live from database entries")
              Spacer(Modifier.height(12.dp))
              IncomeExpenseChart(series = summary.dailySeries)
            }
            LedgerCard(modifier = Modifier.weight(1f)) {
              TopServicesContent(summary.topServices, onViewAll = { onNavigate(AppRoute.SERVICES) })
            }
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
              SectionHeader("Income vs Business Expense", "Calculated live from database entries")
              Spacer(Modifier.height(12.dp))
              IncomeExpenseChart(series = summary.dailySeries)
            }
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
              TopServicesContent(summary.topServices, onViewAll = { onNavigate(AppRoute.SERVICES) })
            }
          }
        }
      }

      // Recent Transactions + Recent Expenses
      item {
        if (isWide) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            LedgerCard(modifier = Modifier.weight(1f)) {
              RecentTransactionsSection(summary.recentTransactions, dateFormat) { onNavigate(AppRoute.TRANSACTIONS) }
            }
            LedgerCard(modifier = Modifier.weight(1f)) {
              RecentExpensesSection(summary.recentExpenses, dateFormat) { onNavigate(AppRoute.EXPENSES) }
            }
          }
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
              RecentTransactionsSection(summary.recentTransactions, dateFormat) { onNavigate(AppRoute.TRANSACTIONS) }
            }
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
              RecentExpensesSection(summary.recentExpenses, dateFormat) { onNavigate(AppRoute.EXPENSES) }
            }
          }
        }
      }
    }
  }
}

private data class KpiSpec(
  val label: String,
  val amountPaise: Long?,
  val rawValue: String?,
  val subtitle: String,
  val valueColor: androidx.compose.ui.graphics.Color,
  val icon: androidx.compose.ui.graphics.vector.ImageVector,
  val iconTint: androidx.compose.ui.graphics.Color,
  val iconBg: androidx.compose.ui.graphics.Color,
)

@Composable
private fun TopServicesContent(
  services: List<AccountingEngine.ServicePerformance>,
  onViewAll: () -> Unit,
) {
  SectionHeader(
    title = "Top Services",
    subtitle = "By recognized income",
    action = { TextButton(onClick = onViewAll) { Text("Catalogue") } },
  )
  Spacer(Modifier.height(8.dp))
  if (services.isEmpty()) {
    EmptyStateView(
      title = "No service income yet",
      message = "Record a customer service entry to see service performance here.",
    )
  } else {
    services.forEachIndexed { idx, svc ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(svc.serviceName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("${svc.transactionCount} txn • ${svc.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AmountText(paise = svc.totalIncomePaise, color = BmsTheme.colors.credit)
      }
      if (idx < services.lastIndex) HorizontalDivider(color = BmsTheme.colors.border)
    }
  }
}

@Composable
private fun RecentTransactionsSection(
  items: List<TransactionEntry>,
  dateFormat: String,
  onViewAll: () -> Unit,
) {
  SectionHeader(
    title = "Recent Income Entries",
    action = { TextButton(onClick = onViewAll) { Text("View all") } },
  )
  Spacer(Modifier.height(8.dp))
  if (items.isEmpty()) {
    EmptyStateView(
      title = "No entries in range",
      message = "Tap Add Income to log your first customer service entry.",
    )
  } else {
    items.forEachIndexed { idx, tx ->
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tx.serviceNameSnapshot, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (safeEnum(tx.paymentStatus, PaymentStatus.RECEIVED) == PaymentStatus.PENDING) {
              StatusPill("Pending", BmsTheme.colors.pending, BmsTheme.colors.pendingBg)
            }
          }
          val subtitle = buildString {
            append(DateUtils.formatDisplayDate(tx.dateKey, dateFormat))
            append(" • ")
            append(tx.timeKey)
            if (tx.customerName.isNotBlank()) append(" • ${tx.customerName}")
          }
          Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
          AmountText(paise = tx.businessIncomePaise, color = BmsTheme.colors.credit, showPlus = true, style = AmountMediumStyle)
          Spacer(Modifier.height(2.dp))
          PaymentModeBadge(safeEnum(tx.paymentMode, PaymentMode.CASH))
        }
      }
      if (idx < items.lastIndex) HorizontalDivider(color = BmsTheme.colors.border)
    }
  }
}

@Composable
private fun RecentExpensesSection(
  items: List<ExpenseEntry>,
  dateFormat: String,
  onViewAll: () -> Unit,
) {
  SectionHeader(
    title = "Recent Expenses",
    action = { TextButton(onClick = onViewAll) { Text("View all") } },
  )
  Spacer(Modifier.height(8.dp))
  if (items.isEmpty()) {
    EmptyStateView(
      title = "No expenses in range",
      message = "Record business or personal expenses to track net profit accurately.",
    )
  } else {
    items.forEachIndexed { idx, ex ->
      val isPersonal = safeEnum(ex.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.PERSONAL
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(ex.expenseName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (isPersonal) StatusPill("Personal", BmsTheme.colors.info, BmsTheme.colors.infoBg)
          }
          Text(
            "${DateUtils.formatDisplayDate(ex.dateKey, dateFormat)} • ${ex.categoryNameSnapshot}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = "-${CurrencyUtils.formatPaise(ex.amountPaise)}",
            style = AmountMediumStyle,
            color = BmsTheme.colors.debit,
          )
          Spacer(Modifier.height(2.dp))
          PaymentModeBadge(safeEnum(ex.paymentMode, PaymentMode.CASH))
        }
      }
      if (idx < items.lastIndex) HorizontalDivider(color = BmsTheme.colors.border)
    }
  }
}
