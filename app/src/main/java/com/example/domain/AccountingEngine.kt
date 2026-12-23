package com.example.domain

/**
 * Centralized accounting calculation engine for BMS Daily REPORT.
 * All financial math uses precision-safe integer paise (Long) — never Double/Float.
 *
 * CORE ACCOUNTING RULE:
 * - Transaction Amount (principal, e.g. AEPS ₹1,000) is NEVER counted as business income or profit.
 * - Only Business Income (e.g. AEPS ₹10) is recognized as Income / Credit.
 * - Net Profit = Recognized Business Income - Recognized Business Expenses.
 * - Personal Expenses are tracked separately and excluded from Business Net Profit by default
 *   (and clearly broken out in reports).
 */
object AccountingEngine {

  data class DailySeriesPoint(
    val dateKey: String,
    val label: String,
    val incomePaise: Long,
    val expensePaise: Long,
  )

  data class ServicePerformance(
    val serviceId: String,
    val serviceName: String,
    val category: String,
    val transactionCount: Int,
    val totalPrincipalPaise: Long,
    val totalIncomePaise: Long,
  )

  data class CategoryExpenseSummary(
    val categoryId: String,
    val categoryName: String,
    val scope: ExpenseScope,
    val entryCount: Int,
    val totalPaise: Long,
  )

  data class PaymentModeSummary(
    val mode: PaymentMode,
    val incomePaise: Long,
    val expensePaise: Long,
    val netMovementPaise: Long,
  )

  data class DashboardSummary(
    val startDate: String,
    val endDate: String,
    val totalIncomePaise: Long,
    val totalBusinessExpensePaise: Long,
    val totalPersonalExpensePaise: Long,
    val netProfitPaise: Long,
    val totalTransactions: Int,
    val totalPrincipalPaise: Long,
    val cashIncomePaise: Long,
    val upiIncomePaise: Long,
    val bankIncomePaise: Long,
    val otherIncomePaise: Long,
    val pendingPaymentsPaise: Long,
    val dailySeries: List<DailySeriesPoint>,
    val topServices: List<ServicePerformance>,
    val recentTransactions: List<TransactionEntry>,
    val recentExpenses: List<ExpenseEntry>,
  )

  data class DailyClosingSummary(
    val dateKey: String,
    val totalTransactions: Int,
    val totalPrincipalPaise: Long,
    val totalIncomePaise: Long,
    val totalBusinessExpensePaise: Long,
    val totalPersonalExpensePaise: Long,
    val netProfitPaise: Long,
    val cashInPaise: Long,
    val upiInPaise: Long,
    val bankInPaise: Long,
    val otherInPaise: Long,
    val cashOutPaise: Long,
    val upiOutPaise: Long,
    val bankOutPaise: Long,
    val otherOutPaise: Long,
    val pendingReceivablesPaise: Long,
    val closingCashBalancePaise: Long,
    val bankUpiMovementPaise: Long,
  )

  data class StatementRow(
    val id: String,
    val dateKey: String,
    val timeKey: String,
    val particulars: String,
    val referenceNumber: String,
    val category: String,
    val paymentMode: PaymentMode,
    val creditPaise: Long,
    val debitPaise: Long,
    val runningBalancePaise: Long,
    val isExpense: Boolean,
    val principalNotePaise: Long = 0L,
  )

  data class MonthlyStatement(
    val monthKey: String,
    val mode: ReportBalanceMode,
    val includePersonalExpenses: Boolean,
    val openingBalancePaise: Long,
    val totalCreditPaise: Long,
    val totalDebitPaise: Long,
    val netMovementPaise: Long,
    val closingBalancePaise: Long,
    val rows: List<StatementRow>,
  )

  data class ShortMonthlyReport(
    val monthKey: String,
    val mode: ReportBalanceMode,
    val totalTransactions: Int,
    val totalIncomePaise: Long,
    val totalBusinessExpensePaise: Long,
    val totalPersonalExpensePaise: Long,
    val netProfitPaise: Long,
    val openingBalancePaise: Long,
    val closingBalancePaise: Long,
    val cashIncomePaise: Long,
    val upiIncomePaise: Long,
    val bankIncomePaise: Long,
    val otherIncomePaise: Long,
    val topService: ServicePerformance?,
    val highestIncomeDay: DailySeriesPoint?,
    val highestExpenseDay: DailySeriesPoint?,
  )

  data class DetailedMonthlyReport(
    val monthKey: String,
    val statement: MonthlyStatement,
    val shortReport: ShortMonthlyReport,
    val servicePerformance: List<ServicePerformance>,
    val categoryExpenses: List<CategoryExpenseSummary>,
    val paymentModeSummary: List<PaymentModeSummary>,
    val dailySummaries: List<DailySeriesPoint>,
    val transactions: List<TransactionEntry>,
    val expenses: List<ExpenseEntry>,
  )

  data class CustomerSummary(
    val key: String,
    val customerId: String,
    val name: String,
    val mobileNumber: String,
    val notes: String,
    val totalTransactions: Int,
    val totalServiceChargesPaise: Long,
    val totalBusinessIncomePaise: Long,
    val pendingPaise: Long,
    val lastTransactionDate: String,
  )

  data class AccountBalanceSnapshot(
    val mode: PaymentMode,
    val openingPaise: Long,
    val totalInPaise: Long,
    val totalOutPaise: Long,
    val closingPaise: Long,
  )

  data class MoneyMovement(
    val cashInPaise: Long = 0L,
    val cashOutPaise: Long = 0L,
    val bankInPaise: Long = 0L,
    val bankOutPaise: Long = 0L,
  ) {
    val cashNetPaise: Long get() = cashInPaise - cashOutPaise
    val bankNetPaise: Long get() = bankInPaise - bankOutPaise
  }

  // --- CORE FORMULAS ---

  /**
   * Computes cash in/out and bank/UPI in/out strictly separately from business income.
   * - Withdrawal: cash = fee - amount, bank = +amount (fee paid in cash).
   * - Deposit / Money Transfer: cash = +amount + fee, bank = -amount.
   * - Standard Service: fee enters cash or bank/UPI based on paymentMode.
   * Pending entries produce zero cash/bank movement until received.
   */
  fun calculateTransactionMovement(
    flowType: TransactionFlowType,
    transactionAmountPaise: Long,
    businessIncomePaise: Long,
    paymentMode: PaymentMode,
    paymentStatus: PaymentStatus,
  ): MoneyMovement {
    if (paymentStatus == PaymentStatus.PENDING) return MoneyMovement()
    val amount = transactionAmountPaise.coerceAtLeast(0L)
    val fee = businessIncomePaise.coerceAtLeast(0L)
    return when (flowType) {
      TransactionFlowType.WITHDRAWAL -> {
        val netCash = fee - amount
        MoneyMovement(
          cashInPaise = if (netCash > 0L) netCash else 0L,
          cashOutPaise = if (netCash < 0L) -netCash else 0L,
          bankInPaise = amount,
          bankOutPaise = 0L,
        )
      }
      TransactionFlowType.DEPOSIT_TRANSFER -> MoneyMovement(
        cashInPaise = amount + fee,
        cashOutPaise = 0L,
        bankInPaise = 0L,
        bankOutPaise = amount,
      )
      TransactionFlowType.STANDARD -> when (paymentMode) {
        PaymentMode.CASH -> MoneyMovement(cashInPaise = fee)
        PaymentMode.UPI, PaymentMode.BANK -> MoneyMovement(bankInPaise = fee)
        PaymentMode.OTHER -> MoneyMovement()
      }
    }
  }

  fun calculateTransactionMovement(tx: TransactionEntry): MoneyMovement =
    calculateServiceDateMovement(tx, collectedLaterPaise = 0L)

  /**
   * Computes cash/bank movement on the transaction's service date (tx.dateKey).
   * Cash/bank changes only when money is actually received; income is still recognized once on tx.dateKey.
   */
  fun calculateServiceDateMovement(
    tx: TransactionEntry,
    collectedLaterPaise: Long = 0L,
  ): MoneyMovement {
    val paidOnServiceDate = (tx.resolvedPaidAmountPaise() - collectedLaterPaise)
      .coerceIn(0L, tx.businessIncomePaise.coerceAtLeast(0L))
    val flow = tx.resolvedFlowType()
    val mode = safeEnum(tx.paymentMode, PaymentMode.CASH)
    val amount = tx.transactionAmountPaise.coerceAtLeast(0L)
    val isPending = safeEnum(tx.paymentStatus, PaymentStatus.RECEIVED) == PaymentStatus.PENDING
    return when (flow) {
      TransactionFlowType.WITHDRAWAL -> {
        if (paidOnServiceDate == 0L && isPending) {
          MoneyMovement()
        } else {
          val netCash = paidOnServiceDate - amount
          MoneyMovement(
            cashInPaise = if (netCash > 0L) netCash else 0L,
            cashOutPaise = if (netCash < 0L) -netCash else 0L,
            bankInPaise = amount,
            bankOutPaise = 0L,
          )
        }
      }
      TransactionFlowType.DEPOSIT_TRANSFER -> {
        if (paidOnServiceDate == 0L && isPending) {
          MoneyMovement()
        } else {
          MoneyMovement(
            cashInPaise = amount + paidOnServiceDate,
            cashOutPaise = 0L,
            bankInPaise = 0L,
            bankOutPaise = amount,
          )
        }
      }
      TransactionFlowType.STANDARD -> when (mode) {
        PaymentMode.CASH -> MoneyMovement(cashInPaise = paidOnServiceDate)
        PaymentMode.UPI, PaymentMode.BANK -> MoneyMovement(bankInPaise = paidOnServiceDate)
        PaymentMode.OTHER -> MoneyMovement()
      }
    }
  }

  /** Net Profit = Recognized Business Income - Recognized Business Expenses (personal excluded) */
  fun calculateNetProfit(businessIncomePaise: Long, businessExpensePaise: Long): Long =
    businessIncomePaise - businessExpensePaise

  /** Closing = Opening Balance + Money In − Money Out */
  fun calculateClosingBalance(
    openingBalancePaise: Long,
    moneyInPaise: Long,
    moneyOutPaise: Long,
  ): Long = openingBalancePaise + moneyInPaise - moneyOutPaise

  private fun TransactionEntry.isActive(): Boolean =
    safeEnum(recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE

  private fun ExpenseEntry.isActive(): Boolean =
    safeEnum(recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE

  // --- DASHBOARD ---

  fun calculateDashboardSummary(
    transactions: List<TransactionEntry>,
    expenses: List<ExpenseEntry>,
    startDate: String,
    endDate: String,
    paymentCollections: List<PaymentCollection> = emptyList(),
  ): DashboardSummary {
    val activeTxAll = transactions.filter { it.isActive() }
    val activeTxIds = activeTxAll.map { it.id }.toSet()
    val collectedByTxId = paymentCollections
      .filter { it.transactionId in activeTxIds }
      .groupBy { it.transactionId }
      .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

    val activeTx = activeTxAll.filter { it.dateKey in startDate..endDate }
    val activeEx = expenses.filter { it.isActive() && it.dateKey in startDate..endDate }

    var totalIncome = 0L
    var totalPrincipal = 0L
    var cashIn = 0L
    var upiIn = 0L
    var bankIn = 0L
    var otherIn = 0L
    var pending = 0L

    for (tx in activeTx) {
      totalIncome += tx.businessIncomePaise
      totalPrincipal += tx.transactionAmountPaise
      pending += tx.balanceDuePaise()
      val paidOnServiceDate = (tx.resolvedPaidAmountPaise() - (collectedByTxId[tx.id] ?: 0L))
        .coerceIn(0L, tx.businessIncomePaise.coerceAtLeast(0L))
      if (paidOnServiceDate > 0L) {
        when (safeEnum(tx.paymentMode, PaymentMode.CASH)) {
          PaymentMode.CASH -> cashIn += paidOnServiceDate
          PaymentMode.UPI -> upiIn += paidOnServiceDate
          PaymentMode.BANK -> bankIn += paidOnServiceDate
          PaymentMode.OTHER -> otherIn += paidOnServiceDate
        }
      }
    }

    for (col in paymentCollections) {
      if (col.transactionId !in activeTxIds) continue
      if (col.dateKey !in startDate..endDate) continue
      when (safeEnum(col.paymentMode, PaymentMode.CASH)) {
        PaymentMode.CASH -> cashIn += col.amountPaise
        PaymentMode.UPI -> upiIn += col.amountPaise
        PaymentMode.BANK -> bankIn += col.amountPaise
        PaymentMode.OTHER -> otherIn += col.amountPaise
      }
    }

    val businessEx = activeEx.filter { safeEnum(it.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.BUSINESS }
    val personalEx = activeEx.filter { safeEnum(it.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.PERSONAL }

    val totalBusinessExpense = businessEx.sumOf { it.amountPaise }
    val totalPersonalExpense = personalEx.sumOf { it.amountPaise }

    val allDates = (activeTx.map { it.dateKey } + businessEx.map { it.dateKey }).distinct().sorted()
    val txByDate = activeTx.groupBy { it.dateKey }
    val exByDate = businessEx.groupBy { it.dateKey }
    val series = if (allDates.isEmpty()) {
      listOf(DailySeriesPoint(startDate, DateUtils.formatShortDay(startDate), 0L, 0L))
    } else {
      allDates.takeLast(14).map { dk ->
        DailySeriesPoint(
          dateKey = dk,
          label = DateUtils.formatShortDay(dk),
          incomePaise = txByDate[dk]?.sumOf { it.businessIncomePaise } ?: 0L,
          expensePaise = exByDate[dk]?.sumOf { it.amountPaise } ?: 0L,
        )
      }
    }

    return DashboardSummary(
      startDate = startDate,
      endDate = endDate,
      totalIncomePaise = totalIncome,
      totalBusinessExpensePaise = totalBusinessExpense,
      totalPersonalExpensePaise = totalPersonalExpense,
      netProfitPaise = calculateNetProfit(totalIncome, totalBusinessExpense),
      totalTransactions = activeTx.size,
      totalPrincipalPaise = totalPrincipal,
      cashIncomePaise = cashIn,
      upiIncomePaise = upiIn,
      bankIncomePaise = bankIn,
      otherIncomePaise = otherIn,
      pendingPaymentsPaise = pending,
      dailySeries = series,
      topServices = computeServicePerformance(activeTx).take(5),
      recentTransactions = activeTx.sortedWith(compareByDescending<TransactionEntry> { it.dateKey }.thenByDescending { it.timeKey }).take(5),
      recentExpenses = activeEx.sortedWith(compareByDescending<ExpenseEntry> { it.dateKey }.thenByDescending { it.timeKey }).take(5),
    )
  }

  // --- DAILY CLOSING ---

  fun calculateDailyClosing(
    dateKey: String,
    transactions: List<TransactionEntry>,
    expenses: List<ExpenseEntry>,
    openingCashForDayPaise: Long = 0L,
    paymentCollections: List<PaymentCollection> = emptyList(),
  ): DailyClosingSummary {
    val activeTxAll = transactions.filter { it.isActive() }
    val activeTxIds = activeTxAll.map { it.id }.toSet()
    val collectedByTxId = paymentCollections
      .filter { it.transactionId in activeTxIds }
      .groupBy { it.transactionId }
      .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

    val activeTx = activeTxAll.filter { it.dateKey == dateKey }
    val activeEx = expenses.filter { it.isActive() && it.dateKey == dateKey }

    var totalPrincipal = 0L
    var totalIncome = 0L
    var cashIn = 0L
    var upiIn = 0L
    var bankIn = 0L
    var otherIn = 0L
    var cashOut = 0L
    var upiOut = 0L
    var bankOut = 0L
    var otherOut = 0L
    var pending = 0L

    for (tx in activeTx) {
      totalPrincipal += tx.transactionAmountPaise
      totalIncome += tx.businessIncomePaise
      pending += tx.balanceDuePaise()
      val collectedLater = collectedByTxId[tx.id] ?: 0L
      val mode = safeEnum(tx.paymentMode, PaymentMode.CASH)
      val mv = calculateServiceDateMovement(tx, collectedLater)
      cashIn += mv.cashInPaise
      cashOut += mv.cashOutPaise
      if (mode == PaymentMode.UPI) {
        upiIn += mv.bankInPaise
        upiOut += mv.bankOutPaise
      } else {
        bankIn += mv.bankInPaise
        bankOut += mv.bankOutPaise
      }
      val paidOnServiceDate = (tx.resolvedPaidAmountPaise() - collectedLater)
        .coerceIn(0L, tx.businessIncomePaise.coerceAtLeast(0L))
      if (mode == PaymentMode.OTHER && tx.resolvedFlowType() == TransactionFlowType.STANDARD) {
        otherIn += paidOnServiceDate
      }
    }

    // Udhaar collections change cash/bank on the collection date without recounting income
    for (col in paymentCollections) {
      if (col.transactionId !in activeTxIds || col.dateKey != dateKey) continue
      when (safeEnum(col.paymentMode, PaymentMode.CASH)) {
        PaymentMode.CASH -> cashIn += col.amountPaise
        PaymentMode.UPI -> upiIn += col.amountPaise
        PaymentMode.BANK -> bankIn += col.amountPaise
        PaymentMode.OTHER -> otherIn += col.amountPaise
      }
    }

    var businessExpense = 0L
    var personalExpense = 0L

    for (ex in activeEx) {
      val scope = safeEnum(ex.expenseScope, ExpenseScope.BUSINESS)
      if (scope == ExpenseScope.BUSINESS) {
        businessExpense += ex.amountPaise
      } else {
        personalExpense += ex.amountPaise
      }
      // Personal expenses reduce cash/bank balances, but never reduce Net Profit
      when (safeEnum(ex.paymentMode, PaymentMode.CASH)) {
        PaymentMode.CASH -> cashOut += ex.amountPaise
        PaymentMode.UPI -> upiOut += ex.amountPaise
        PaymentMode.BANK -> bankOut += ex.amountPaise
        PaymentMode.OTHER -> otherOut += ex.amountPaise
      }
    }

    return DailyClosingSummary(
      dateKey = dateKey,
      totalTransactions = activeTx.size,
      totalPrincipalPaise = totalPrincipal,
      totalIncomePaise = totalIncome,
      totalBusinessExpensePaise = businessExpense,
      totalPersonalExpensePaise = personalExpense,
      netProfitPaise = calculateNetProfit(totalIncome, businessExpense),
      cashInPaise = cashIn,
      upiInPaise = upiIn,
      bankInPaise = bankIn,
      otherInPaise = otherIn,
      cashOutPaise = cashOut,
      upiOutPaise = upiOut,
      bankOutPaise = bankOut,
      otherOutPaise = otherOut,
      pendingReceivablesPaise = pending,
      closingCashBalancePaise = calculateClosingBalance(openingCashForDayPaise, cashIn, cashOut),
      bankUpiMovementPaise = (upiIn + bankIn) - (upiOut + bankOut),
    )
  }

  // --- MONTHLY BANK-STATEMENT-STYLE REPORT ---

  fun buildMonthlyStatement(
    monthKey: String,
    transactions: List<TransactionEntry>,
    expenses: List<ExpenseEntry>,
    openingBalancePaise: Long,
    mode: ReportBalanceMode,
    includePersonalExpenses: Boolean = false,
  ): MonthlyStatement {
    val activeTx = transactions.filter { it.isActive() && it.monthKey == monthKey }
    val activeEx = expenses.filter {
      it.isActive() && it.monthKey == monthKey &&
        (includePersonalExpenses || safeEnum(it.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.BUSINESS)
    }

    data class RawLine(
      val id: String,
      val dateKey: String,
      val timeKey: String,
      val particulars: String,
      val ref: String,
      val category: String,
      val paymentMode: PaymentMode,
      val credit: Long,
      val debit: Long,
      val isExpense: Boolean,
      val principalNote: Long,
    )

    val combined = mutableListOf<RawLine>()
    for (tx in activeTx) {
      val customerSuffix = if (tx.customerName.isNotBlank()) " — ${tx.customerName}" else ""
      combined += RawLine(
        id = "tx_${tx.id}",
        dateKey = tx.dateKey,
        timeKey = tx.timeKey,
        particulars = "${tx.serviceNameSnapshot} Income$customerSuffix",
        ref = tx.referenceNumber.ifBlank { "TX-${tx.id.take(6).uppercase()}" },
        category = tx.serviceCategorySnapshot.ifBlank { "Service" },
        paymentMode = safeEnum(tx.paymentMode, PaymentMode.CASH),
        credit = tx.businessIncomePaise,
        debit = 0L,
        isExpense = false,
        principalNote = if (tx.transactionAmountPaise != tx.businessIncomePaise) tx.transactionAmountPaise else 0L,
      )
    }
    for (ex in activeEx) {
      val scopeTag = if (safeEnum(ex.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.PERSONAL) " [Personal]" else ""
      combined += RawLine(
        id = "ex_${ex.id}",
        dateKey = ex.dateKey,
        timeKey = ex.timeKey,
        particulars = "${ex.expenseName}$scopeTag",
        ref = if (ex.entryMode == ExpenseEntryMode.DAILY_TOTAL.name) "DAY-EXP" else "EX-${ex.id.take(6).uppercase()}",
        category = ex.categoryNameSnapshot.ifBlank { "Expense" },
        paymentMode = safeEnum(ex.paymentMode, PaymentMode.CASH),
        credit = 0L,
        debit = ex.amountPaise,
        isExpense = true,
        principalNote = 0L,
      )
    }

    val sorted = combined.sortedWith(compareBy<RawLine> { it.dateKey }.thenBy { it.timeKey }.thenBy { it.isExpense })
    val startBalance = openingBalancePaise
    var running = startBalance
    var totalCredit = 0L
    var totalDebit = 0L

    val rows = sorted.map { line ->
      totalCredit += line.credit
      totalDebit += line.debit
      running += line.credit - line.debit
      StatementRow(
        id = line.id,
        dateKey = line.dateKey,
        timeKey = line.timeKey,
        particulars = line.particulars,
        referenceNumber = line.ref,
        category = line.category,
        paymentMode = line.paymentMode,
        creditPaise = line.credit,
        debitPaise = line.debit,
        runningBalancePaise = running,
        isExpense = line.isExpense,
        principalNotePaise = line.principalNote,
      )
    }

    return MonthlyStatement(
      monthKey = monthKey,
      mode = ReportBalanceMode.MODE_B,
      includePersonalExpenses = includePersonalExpenses,
      openingBalancePaise = startBalance,
      totalCreditPaise = totalCredit,
      totalDebitPaise = totalDebit,
      netMovementPaise = totalCredit - totalDebit,
      closingBalancePaise = calculateClosingBalance(openingBalancePaise, totalCredit, totalDebit),
      rows = rows,
    )
  }

  // --- SHORT MONTHLY REPORT ---

  fun buildShortMonthlyReport(
    monthKey: String,
    transactions: List<TransactionEntry>,
    expenses: List<ExpenseEntry>,
    openingBalancePaise: Long,
    mode: ReportBalanceMode,
  ): ShortMonthlyReport {
    val activeTx = transactions.filter { it.isActive() && it.monthKey == monthKey }
    val activeEx = expenses.filter { it.isActive() && it.monthKey == monthKey }
    val businessEx = activeEx.filter { safeEnum(it.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.BUSINESS }
    val personalEx = activeEx.filter { safeEnum(it.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.PERSONAL }

    var cashIn = 0L
    var upiIn = 0L
    var bankIn = 0L
    var otherIn = 0L
    for (tx in activeTx) {
      if (safeEnum(tx.paymentStatus, PaymentStatus.RECEIVED) == PaymentStatus.RECEIVED) {
        when (safeEnum(tx.paymentMode, PaymentMode.CASH)) {
          PaymentMode.CASH -> cashIn += tx.businessIncomePaise
          PaymentMode.UPI -> upiIn += tx.businessIncomePaise
          PaymentMode.BANK -> bankIn += tx.businessIncomePaise
          PaymentMode.OTHER -> otherIn += tx.businessIncomePaise
        }
      }
    }

    val totalIncome = activeTx.sumOf { it.businessIncomePaise }
    val totalBizEx = businessEx.sumOf { it.amountPaise }
    val totalPersEx = personalEx.sumOf { it.amountPaise }

    val dailyIncome = activeTx.groupBy { it.dateKey }.map { (dk, list) ->
      DailySeriesPoint(dk, DateUtils.formatShortDay(dk), list.sumOf { it.businessIncomePaise }, 0L)
    }
    val dailyExpense = businessEx.groupBy { it.dateKey }.map { (dk, list) ->
      DailySeriesPoint(dk, DateUtils.formatShortDay(dk), 0L, list.sumOf { it.amountPaise })
    }

    return ShortMonthlyReport(
      monthKey = monthKey,
      mode = ReportBalanceMode.MODE_B,
      totalTransactions = activeTx.size,
      totalIncomePaise = totalIncome,
      totalBusinessExpensePaise = totalBizEx,
      totalPersonalExpensePaise = totalPersEx,
      netProfitPaise = calculateNetProfit(totalIncome, totalBizEx),
      openingBalancePaise = openingBalancePaise,
      closingBalancePaise = calculateClosingBalance(openingBalancePaise, totalIncome, totalBizEx),
      cashIncomePaise = cashIn,
      upiIncomePaise = upiIn,
      bankIncomePaise = bankIn,
      otherIncomePaise = otherIn,
      topService = computeServicePerformance(activeTx).firstOrNull(),
      highestIncomeDay = dailyIncome.maxByOrNull { it.incomePaise },
      highestExpenseDay = dailyExpense.maxByOrNull { it.expensePaise },
    )
  }

  // --- DETAILED MONTHLY REPORT ---

  fun buildDetailedMonthlyReport(
    monthKey: String,
    transactions: List<TransactionEntry>,
    expenses: List<ExpenseEntry>,
    openingBalancePaise: Long,
    mode: ReportBalanceMode,
    includePersonalExpenses: Boolean = false,
    filterServiceId: String? = null,
    filterCategoryId: String? = null,
    filterPaymentMode: PaymentMode? = null,
    filterCustomerQuery: String = "",
    startDate: String? = null,
    endDate: String? = null,
  ): DetailedMonthlyReport {
    val q = filterCustomerQuery.trim().lowercase()
    val filteredTx = transactions.filter { tx ->
      tx.isActive() &&
        (if (startDate != null && endDate != null) tx.dateKey in startDate..endDate else tx.monthKey == monthKey) &&
        (filterServiceId.isNullOrBlank() || tx.serviceId == filterServiceId) &&
        (filterPaymentMode == null || safeEnum(tx.paymentMode, PaymentMode.CASH) == filterPaymentMode) &&
        (q.isEmpty() || tx.customerName.lowercase().contains(q) || tx.mobileNumber.contains(q) || tx.serviceNameSnapshot.lowercase().contains(q))
    }
    val filteredEx = expenses.filter { ex ->
      ex.isActive() &&
        (if (startDate != null && endDate != null) ex.dateKey in startDate..endDate else ex.monthKey == monthKey) &&
        (filterCategoryId.isNullOrBlank() || ex.categoryId == filterCategoryId) &&
        (filterPaymentMode == null || safeEnum(ex.paymentMode, PaymentMode.CASH) == filterPaymentMode) &&
        (includePersonalExpenses || safeEnum(ex.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.BUSINESS)
    }

    val statement = buildMonthlyStatement(
      monthKey = monthKey,
      transactions = filteredTx.map { if (startDate != null) it.copy(monthKey = monthKey) else it },
      expenses = filteredEx.map { if (startDate != null) it.copy(monthKey = monthKey) else it },
      openingBalancePaise = openingBalancePaise,
      mode = mode,
      includePersonalExpenses = includePersonalExpenses,
    )
    val shortReport = buildShortMonthlyReport(
      monthKey = monthKey,
      transactions = filteredTx.map { if (startDate != null) it.copy(monthKey = monthKey) else it },
      expenses = filteredEx.map { if (startDate != null) it.copy(monthKey = monthKey) else it },
      openingBalancePaise = openingBalancePaise,
      mode = mode,
    )

    val allDates = (filteredTx.map { it.dateKey } + filteredEx.map { it.dateKey }).distinct().sorted()
    val txByDate = filteredTx.groupBy { it.dateKey }
    val exByDate = filteredEx.groupBy { it.dateKey }
    val daily = allDates.map { dk ->
      DailySeriesPoint(
        dateKey = dk,
        label = DateUtils.formatDisplayDate(dk),
        incomePaise = txByDate[dk]?.sumOf { it.businessIncomePaise } ?: 0L,
        expensePaise = exByDate[dk]?.sumOf { it.amountPaise } ?: 0L,
      )
    }

    val paymentSummary = PaymentMode.entries.map { pm ->
      val inAmt = filteredTx.filter { safeEnum(it.paymentMode, PaymentMode.CASH) == pm && safeEnum(it.paymentStatus, PaymentStatus.RECEIVED) == PaymentStatus.RECEIVED }.sumOf { it.businessIncomePaise }
      val outAmt = filteredEx.filter { safeEnum(it.paymentMode, PaymentMode.CASH) == pm }.sumOf { it.amountPaise }
      PaymentModeSummary(pm, inAmt, outAmt, inAmt - outAmt)
    }

    return DetailedMonthlyReport(
      monthKey = monthKey,
      statement = statement,
      shortReport = shortReport,
      servicePerformance = computeServicePerformance(filteredTx),
      categoryExpenses = computeCategoryExpenseSummary(filteredEx),
      paymentModeSummary = paymentSummary,
      dailySummaries = daily,
      transactions = filteredTx.sortedWith(compareByDescending<TransactionEntry> { it.dateKey }.thenByDescending { it.timeKey }),
      expenses = filteredEx.sortedWith(compareByDescending<ExpenseEntry> { it.dateKey }.thenByDescending { it.timeKey }),
    )
  }

  // --- SERVICE, CATEGORY, CUSTOMER, ACCOUNTS ---

  fun computeServicePerformance(transactions: List<TransactionEntry>): List<ServicePerformance> =
    transactions.filter { it.isActive() }
      .groupBy { it.serviceId.ifBlank { it.serviceNameSnapshot } }
      .map { (key, list) ->
        val sample = list.first()
        ServicePerformance(
          serviceId = key,
          serviceName = sample.serviceNameSnapshot.ifBlank { "Other" },
          category = sample.serviceCategorySnapshot.ifBlank { "General" },
          transactionCount = list.size,
          totalPrincipalPaise = list.sumOf { it.transactionAmountPaise },
          totalIncomePaise = list.sumOf { it.businessIncomePaise },
        )
      }
      .sortedByDescending { it.totalIncomePaise }

  fun computeCategoryExpenseSummary(expenses: List<ExpenseEntry>): List<CategoryExpenseSummary> =
    expenses.filter { it.isActive() }
      .groupBy { it.categoryId.ifBlank { it.categoryNameSnapshot } }
      .map { (key, list) ->
        val sample = list.first()
        CategoryExpenseSummary(
          categoryId = key,
          categoryName = sample.categoryNameSnapshot.ifBlank { "Other" },
          scope = safeEnum(sample.expenseScope, ExpenseScope.BUSINESS),
          entryCount = list.size,
          totalPaise = list.sumOf { it.amountPaise },
        )
      }
      .sortedByDescending { it.totalPaise }

  fun computeCustomerSummaries(
    customers: List<CustomerRecord>,
    transactions: List<TransactionEntry>,
  ): List<CustomerSummary> {
    val activeTx = transactions.filter { it.isActive() }
    val map = linkedMapOf<String, CustomerSummary>()

    for (c in customers) {
      val key = c.id.ifBlank { c.name.lowercase() }
      map[key] = CustomerSummary(
        key = key,
        customerId = c.id,
        name = c.name,
        mobileNumber = c.mobileNumber,
        notes = c.notes,
        totalTransactions = 0,
        totalServiceChargesPaise = 0L,
        totalBusinessIncomePaise = 0L,
        pendingPaise = 0L,
        lastTransactionDate = "",
      )
    }

    for (tx in activeTx) {
      if (tx.customerName.isBlank() && tx.mobileNumber.isBlank() && tx.customerId.isBlank()) continue
      val key = tx.customerId.takeIf { it.isNotBlank() }
        ?: map.values.firstOrNull {
          (tx.mobileNumber.isNotBlank() && it.mobileNumber == tx.mobileNumber) ||
            (tx.customerName.isNotBlank() && it.name.equals(tx.customerName, ignoreCase = true))
        }?.key
        ?: "anon_${tx.mobileNumber.ifBlank { tx.customerName.lowercase() }}"

      val existing = map[key]
      val pendingAdd = tx.balanceDuePaise()
      val lastDate = if (existing == null || tx.dateKey > existing.lastTransactionDate) tx.dateKey else existing.lastTransactionDate
      map[key] = CustomerSummary(
        key = key,
        customerId = existing?.customerId ?: tx.customerId,
        name = existing?.name?.ifBlank { tx.customerName } ?: tx.customerName.ifBlank { tx.mobileNumber },
        mobileNumber = existing?.mobileNumber?.ifBlank { tx.mobileNumber } ?: tx.mobileNumber,
        notes = existing?.notes.orEmpty(),
        totalTransactions = (existing?.totalTransactions ?: 0) + 1,
        totalServiceChargesPaise = (existing?.totalServiceChargesPaise ?: 0L) + tx.transactionAmountPaise,
        totalBusinessIncomePaise = (existing?.totalBusinessIncomePaise ?: 0L) + tx.businessIncomePaise,
        pendingPaise = (existing?.pendingPaise ?: 0L) + pendingAdd,
        lastTransactionDate = lastDate,
      )
    }

    return map.values.sortedWith(compareByDescending<CustomerSummary> { it.lastTransactionDate }.thenBy { it.name.lowercase() })
  }

  fun computeAccountBalances(
    opening: OpeningBalance?,
    transactions: List<TransactionEntry>,
    expenses: List<ExpenseEntry>,
    monthKey: String,
    paymentCollections: List<PaymentCollection> = emptyList(),
  ): List<AccountBalanceSnapshot> {
    val activeTxAll = transactions.filter { it.isActive() }
    val activeTxIds = activeTxAll.map { it.id }.toSet()
    val collectedByTxId = paymentCollections
      .filter { it.transactionId in activeTxIds }
      .groupBy { it.transactionId }
      .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

    val activeTx = activeTxAll.filter { it.monthKey == monthKey }
    val activeEx = expenses.filter { it.isActive() && it.monthKey == monthKey }

    var cashIn = 0L
    var cashOut = 0L
    var upiIn = 0L
    var upiOut = 0L
    var bankIn = 0L
    var bankOut = 0L
    var otherIn = 0L
    var otherOut = 0L

    for (tx in activeTx) {
      val collectedLater = collectedByTxId[tx.id] ?: 0L
      val mode = safeEnum(tx.paymentMode, PaymentMode.CASH)
      val mv = calculateServiceDateMovement(tx, collectedLater)
      cashIn += mv.cashInPaise
      cashOut += mv.cashOutPaise
      if (mode == PaymentMode.UPI) {
        upiIn += mv.bankInPaise
        upiOut += mv.bankOutPaise
      } else {
        bankIn += mv.bankInPaise
        bankOut += mv.bankOutPaise
      }
      val paidOnServiceDate = (tx.resolvedPaidAmountPaise() - collectedLater)
        .coerceIn(0L, tx.businessIncomePaise.coerceAtLeast(0L))
      if (mode == PaymentMode.OTHER && tx.resolvedFlowType() == TransactionFlowType.STANDARD) {
        otherIn += paidOnServiceDate
      }
    }

    for (col in paymentCollections) {
      if (col.transactionId !in activeTxIds || col.monthKey != monthKey) continue
      when (safeEnum(col.paymentMode, PaymentMode.CASH)) {
        PaymentMode.CASH -> cashIn += col.amountPaise
        PaymentMode.UPI -> upiIn += col.amountPaise
        PaymentMode.BANK -> bankIn += col.amountPaise
        PaymentMode.OTHER -> otherIn += col.amountPaise
      }
    }

    // All active expenses (business and personal) reduce cash/bank balances
    for (ex in activeEx) {
      when (safeEnum(ex.paymentMode, PaymentMode.CASH)) {
        PaymentMode.CASH -> cashOut += ex.amountPaise
        PaymentMode.UPI -> upiOut += ex.amountPaise
        PaymentMode.BANK -> bankOut += ex.amountPaise
        PaymentMode.OTHER -> otherOut += ex.amountPaise
      }
    }

    val openCash = opening?.cashPaise ?: 0L
    val openUpi = opening?.upiPaise ?: 0L
    val openBank = opening?.bankPaise ?: 0L

    return listOf(
      AccountBalanceSnapshot(PaymentMode.CASH, openCash, cashIn, cashOut, calculateClosingBalance(openCash, cashIn, cashOut)),
      AccountBalanceSnapshot(PaymentMode.UPI, openUpi, upiIn, upiOut, calculateClosingBalance(openUpi, upiIn, upiOut)),
      AccountBalanceSnapshot(PaymentMode.BANK, openBank, bankIn, bankOut, calculateClosingBalance(openBank, bankIn, bankOut)),
      AccountBalanceSnapshot(PaymentMode.OTHER, 0L, otherIn, otherOut, calculateClosingBalance(0L, otherIn, otherOut)),
    )
  }
}
