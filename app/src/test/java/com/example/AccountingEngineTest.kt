package com.example

import com.example.domain.AccountingEngine
import com.example.domain.CurrencyUtils
import com.example.domain.ExpenseEntry
import com.example.domain.ExpenseScope
import com.example.domain.OpeningBalance
import com.example.domain.PaymentCollection
import com.example.domain.PaymentMode
import com.example.domain.PaymentStatus
import com.example.domain.RecordStatus
import com.example.domain.ReportBalanceMode
import com.example.domain.TransactionEntry
import com.example.domain.TransactionFlowType
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountingEngineTest {

  private fun tx(
    id: String,
    dateKey: String,
    timeKey: String,
    serviceName: String,
    principalRupees: String,
    incomeRupees: String,
    mode: PaymentMode = PaymentMode.CASH,
    status: PaymentStatus = PaymentStatus.RECEIVED,
    flowType: String = "",
  ) = TransactionEntry(
    id = id,
    dateKey = dateKey,
    timeKey = timeKey,
    monthKey = dateKey.substring(0, 7),
    serviceId = "svc_${serviceName.lowercase()}",
    serviceNameSnapshot = serviceName,
    serviceCategorySnapshot = "Services",
    transactionAmountPaise = CurrencyUtils.parseRupeesToPaise(principalRupees)!!,
    businessIncomePaise = CurrencyUtils.parseRupeesToPaise(incomeRupees)!!,
    flowType = flowType,
    paymentMode = mode.name,
    paymentStatus = status.name,
    recordStatus = RecordStatus.ACTIVE.name,
  )

  private fun ex(
    id: String,
    dateKey: String,
    timeKey: String,
    name: String,
    amountRupees: String,
    scope: ExpenseScope = ExpenseScope.BUSINESS,
  ) = ExpenseEntry(
    id = id,
    dateKey = dateKey,
    timeKey = timeKey,
    monthKey = dateKey.substring(0, 7),
    categoryId = "cat_${name.lowercase()}",
    categoryNameSnapshot = name,
    expenseName = name,
    amountPaise = CurrencyUtils.parseRupeesToPaise(amountRupees)!!,
    paymentMode = PaymentMode.CASH.name,
    expenseScope = scope.name,
    recordStatus = RecordStatus.ACTIVE.name,
  )

  @Test
  fun test1_customerIncome_excludesPrincipal() {
    val transactions = listOf(tx("t1", "2026-12-01", "10:00", "AEPS", "1000", "10"))
    val summary = AccountingEngine.calculateDashboardSummary(transactions, emptyList(), "2026-12-01", "2026-12-01")
    assertEquals(1000L, summary.totalIncomePaise) // ₹10.00 ONLY
    assertEquals(100000L, summary.totalPrincipalPaise) // ₹1,000.00 tracked separately
    assertEquals(1000L, summary.netProfitPaise)
  }

  @Test
  fun test2_expensesTotalAccurate() {
    val expenses = listOf(
      ex("e1", "2026-12-01", "11:00", "Petrol", "70"),
      ex("e2", "2026-12-01", "12:00", "EMI", "100"),
    )
    val summary = AccountingEngine.calculateDashboardSummary(emptyList(), expenses, "2026-12-01", "2026-12-01")
    assertEquals(17000L, summary.totalBusinessExpensePaise) // ₹170.00
  }

  @Test
  fun test3_netProfitCanBeNegative() {
    val transactions = listOf(
      tx("t1", "2026-12-01", "09:00", "AEPS", "1000", "10"),
      tx("t2", "2026-12-01", "09:30", "Xerox", "8", "8"),
      tx("t3", "2026-12-02", "10:00", "PAN", "100", "100"),
    )
    val expenses = listOf(
      ex("e1", "2026-12-01", "13:00", "Petrol", "70"),
      ex("e2", "2026-12-02", "14:00", "EMI", "100"),
    )
    val summary = AccountingEngine.calculateDashboardSummary(transactions, expenses, "2026-12-01", "2026-12-02")
    assertEquals(11800L, summary.totalIncomePaise)
    assertEquals(17000L, summary.totalBusinessExpensePaise)
    assertEquals(-5200L, summary.netProfitPaise) // -₹52.00
    assertEquals("-₹52.00", CurrencyUtils.formatPaise(summary.netProfitPaise))
  }

  @Test
  fun test4_closingBalance_openingPlusInMinusOut() {
    val closing = AccountingEngine.calculateClosingBalance(100000L, 50000L, 20000L)
    assertEquals(130000L, closing) // ₹1,300.00
  }

  @Test
  fun test_withdrawal_cashAndBankSeparateFromProfit() {
    val entry = tx("w1", "2026-12-01", "10:00", "AEPS Withdrawal", "1000", "10", PaymentMode.CASH, PaymentStatus.RECEIVED, TransactionFlowType.WITHDRAWAL.name)
    val mv = AccountingEngine.calculateTransactionMovement(entry)
    assertEquals(0L, mv.cashInPaise)
    assertEquals(99000L, mv.cashOutPaise) // fee(10) - amount(1000) = -990
    assertEquals(-99000L, mv.cashNetPaise)
    assertEquals(100000L, mv.bankInPaise) // +1000
    assertEquals(0L, mv.bankOutPaise)

    val daily = AccountingEngine.calculateDailyClosing("2026-12-01", listOf(entry), emptyList(), openingCashForDayPaise = 500000L)
    assertEquals(1000L, daily.totalIncomePaise) // only ₹10 fee is profit
    assertEquals(1000L, daily.netProfitPaise)
    assertEquals(401000L, daily.closingCashBalancePaise) // 5000 + 0 - 990 = 4010
    assertEquals(100000L, daily.bankUpiMovementPaise) // +1000
  }

  @Test
  fun test_depositTransfer_cashAndBankSeparateFromProfit() {
    val entry = tx("d1", "2026-12-01", "11:00", "Money Transfer", "1000", "10", PaymentMode.CASH, PaymentStatus.RECEIVED, TransactionFlowType.DEPOSIT_TRANSFER.name)
    val mv = AccountingEngine.calculateTransactionMovement(entry)
    assertEquals(101000L, mv.cashInPaise) // +amount(1000) + fee(10)
    assertEquals(0L, mv.cashOutPaise)
    assertEquals(0L, mv.bankInPaise)
    assertEquals(100000L, mv.bankOutPaise) // -amount(1000)

    val daily = AccountingEngine.calculateDailyClosing("2026-12-01", listOf(entry), emptyList(), openingCashForDayPaise = 100000L)
    assertEquals(1000L, daily.totalIncomePaise) // only ₹10 fee is profit
    assertEquals(1000L, daily.netProfitPaise)
    assertEquals(201000L, daily.closingCashBalancePaise) // 1000 + 1010 - 0 = 2010
    assertEquals(-100000L, daily.bankUpiMovementPaise) // -1000
  }

  @Test
  fun test_personalExpense_reducesBalanceNotNetProfit() {
    val income = tx("t1", "2026-12-01", "09:00", "Xerox", "50", "50", PaymentMode.CASH)
    val personal = ex("e1", "2026-12-01", "13:00", "Home Groceries", "200", ExpenseScope.PERSONAL)

    val daily = AccountingEngine.calculateDailyClosing("2026-12-01", listOf(income), listOf(personal), openingCashForDayPaise = 100000L)
    assertEquals(5000L, daily.netProfitPaise) // personal expense excluded from profit
    assertEquals(20000L, daily.totalPersonalExpensePaise)
    assertEquals(85000L, daily.closingCashBalancePaise) // 1000 + 50 - 200 = 850

    val opening = OpeningBalance(monthKey = "2026-12", cashPaise = 100000L, bankPaise = 500000L)
    val accounts = AccountingEngine.computeAccountBalances(opening, listOf(income), listOf(personal), "2026-12")
    val cash = accounts.first { it.mode == PaymentMode.CASH }
    assertEquals(85000L, cash.closingPaise)
  }

  @Test
  fun test_accountBalances_withdrawalDepositAndPersonalExpense() {
    val withdrawal = tx("w1", "2026-12-01", "10:00", "AEPS", "1000", "10", PaymentMode.CASH, PaymentStatus.RECEIVED, TransactionFlowType.WITHDRAWAL.name)
    val deposit = tx("d1", "2026-12-01", "11:00", "Cash Deposit", "500", "15", PaymentMode.BANK, PaymentStatus.RECEIVED, TransactionFlowType.DEPOSIT_TRANSFER.name)
    val personal = ex("e1", "2026-12-01", "12:00", "Snacks", "25", ExpenseScope.PERSONAL)

    val opening = OpeningBalance(monthKey = "2026-12", cashPaise = 200000L, bankPaise = 300000L)
    val accounts = AccountingEngine.computeAccountBalances(opening, listOf(withdrawal, deposit), listOf(personal), "2026-12")
    val cash = accounts.first { it.mode == PaymentMode.CASH }
    val bank = accounts.first { it.mode == PaymentMode.BANK }

    // Cash: open 2000 + deposit_in 515 - (withdrawal_out 990 + personal 25) = 1500
    assertEquals(51500L, cash.totalInPaise)
    assertEquals(101500L, cash.totalOutPaise)
    assertEquals(150000L, cash.closingPaise)

    // Bank: open 3000 + withdrawal_in 1000 - deposit_out 500 = 3500
    assertEquals(100000L, bank.totalInPaise)
    assertEquals(50000L, bank.totalOutPaise)
    assertEquals(350000L, bank.closingPaise)
  }

  @Test
  fun test5_monthlyStatement_runningBalanceAndTotals() {
    val transactions = listOf(
      tx("t1", "2026-12-01", "09:00", "AEPS", "1000", "10"),
      tx("t2", "2026-12-01", "09:10", "Xerox", "8", "8"),
      tx("t3", "2026-12-02", "10:00", "PAN", "100", "100"),
    )
    val expenses = listOf(
      ex("e1", "2026-12-01", "11:00", "Petrol", "70"),
      ex("e2", "2026-12-02", "12:00", "EMI", "100"),
    )
    val statement = AccountingEngine.buildMonthlyStatement(
      monthKey = "2026-12",
      transactions = transactions,
      expenses = expenses,
      openingBalancePaise = 100000L, // ₹1,000.00
      mode = ReportBalanceMode.MODE_B,
      includePersonalExpenses = false,
    )
    assertEquals(5, statement.rows.size)
    assertEquals(11800L, statement.totalCreditPaise)
    assertEquals(17000L, statement.totalDebitPaise)
    assertEquals(94800L, statement.closingBalancePaise) // ₹1,000 + ₹118 - ₹170 = ₹948
    assertEquals(101000L, statement.rows[0].runningBalancePaise) // 1000 + 10
    assertEquals(101800L, statement.rows[1].runningBalancePaise) // 1010 + 8
    assertEquals(94800L, statement.rows[2].runningBalancePaise) // 1018 - 70
    assertEquals(104800L, statement.rows[3].runningBalancePaise) // 948 + 100
    assertEquals(94800L, statement.rows[4].runningBalancePaise) // 1048 - 100
  }

  @Test
  fun test_indianCurrencyFormatting() {
    assertEquals("₹100.00", CurrencyUtils.formatPaise(10000L))
    assertEquals("₹1,000.00", CurrencyUtils.formatPaise(100000L))
    assertEquals("₹10,000.00", CurrencyUtils.formatPaise(1000000L))
    assertEquals("₹1,00,000.00", CurrencyUtils.formatPaise(10000000L))
    assertEquals("₹10,00,000.00", CurrencyUtils.formatPaise(100000000L))
  }

  @Test
  fun test_legacyPaidAmountResolution() {
    val legacyReceived = tx("lr1", "2026-12-01", "10:00", "PAN", "100", "100", PaymentMode.CASH, PaymentStatus.RECEIVED)
    val legacyPending = tx("lp1", "2026-12-01", "10:15", "Passport", "500", "200", PaymentMode.CASH, PaymentStatus.PENDING)

    assertEquals(10000L, legacyReceived.resolvedPaidAmountPaise())
    assertEquals(0L, legacyReceived.balanceDuePaise())

    assertEquals(0L, legacyPending.resolvedPaidAmountPaise())
    assertEquals(20000L, legacyPending.balanceDuePaise())
  }

  @Test
  fun test_partialUdhaar_incomeOnceOnServiceDate_cashOnCollectionDate() {
    val partialTx = TransactionEntry(
      id = "u1",
      dateKey = "2026-12-01",
      timeKey = "10:00",
      monthKey = "2026-12",
      customerId = "cust1",
      customerName = "Ramesh",
      mobileNumber = "9876543210",
      serviceId = "svc_pan",
      serviceNameSnapshot = "PAN Card",
      serviceCategorySnapshot = "Services",
      transactionAmountPaise = 10000L, // ₹100
      businessIncomePaise = 10000L, // ₹100
      paidAmountPaise = 10000L, // ₹40 paid on Day 1 + ₹60 collected on Day 3
      flowType = TransactionFlowType.STANDARD.name,
      paymentMode = PaymentMode.CASH.name,
      paymentStatus = PaymentStatus.RECEIVED.name,
      recordStatus = RecordStatus.ACTIVE.name,
    )
    val laterCollection = PaymentCollection(
      id = "pc1",
      transactionId = "u1",
      customerName = "Ramesh",
      dateKey = "2026-12-03",
      timeKey = "14:00",
      monthKey = "2026-12",
      amountPaise = 6000L, // ₹60 via UPI on Day 3
      paymentMode = PaymentMode.UPI.name,
    )

    val day1 = AccountingEngine.calculateDailyClosing(
      dateKey = "2026-12-01",
      transactions = listOf(partialTx),
      expenses = emptyList(),
      openingCashForDayPaise = 0L,
      paymentCollections = listOf(laterCollection),
    )
    assertEquals(10000L, day1.totalIncomePaise) // ₹100 income counted once on Day 1
    assertEquals(4000L, day1.cashInPaise) // ₹40 cash received on Day 1
    assertEquals(0L, day1.upiInPaise)

    val day3 = AccountingEngine.calculateDailyClosing(
      dateKey = "2026-12-03",
      transactions = listOf(partialTx),
      expenses = emptyList(),
      openingCashForDayPaise = 4000L,
      paymentCollections = listOf(laterCollection),
    )
    assertEquals(0L, day3.totalIncomePaise) // Income NOT double-counted on Day 3
    assertEquals(0L, day3.cashInPaise)
    assertEquals(6000L, day3.upiInPaise) // ₹60 UPI received on Day 3
    assertEquals(0L, partialTx.balanceDuePaise())

    val opening = OpeningBalance(monthKey = "2026-12", cashPaise = 0L, bankPaise = 0L)
    val accounts = AccountingEngine.computeAccountBalances(
      opening = opening,
      transactions = listOf(partialTx),
      expenses = emptyList(),
      monthKey = "2026-12",
      paymentCollections = listOf(laterCollection),
    )
    assertEquals(4000L, accounts.first { it.mode == PaymentMode.CASH }.closingPaise)
    assertEquals(6000L, accounts.first { it.mode == PaymentMode.UPI }.closingPaise)
  }

  @Test
  fun test_voidedTransactionAndCollection_excludedFromTotalsAndBalances() {
    val voidedTx = TransactionEntry(
      id = "v1",
      dateKey = "2026-12-01",
      timeKey = "10:00",
      monthKey = "2026-12",
      customerName = "Suresh",
      serviceId = "svc_xerox",
      serviceNameSnapshot = "Xerox",
      serviceCategorySnapshot = "Services",
      transactionAmountPaise = 5000L,
      businessIncomePaise = 5000L,
      paidAmountPaise = 5000L,
      flowType = TransactionFlowType.STANDARD.name,
      paymentMode = PaymentMode.CASH.name,
      paymentStatus = PaymentStatus.RECEIVED.name,
      voidReason = "Entered by mistake",
      recordStatus = RecordStatus.VOIDED.name,
    )
    val orphanCol = PaymentCollection(
      id = "pc_v1",
      transactionId = "v1",
      customerName = "Suresh",
      dateKey = "2026-12-02",
      timeKey = "11:00",
      monthKey = "2026-12",
      amountPaise = 3000L,
      paymentMode = PaymentMode.UPI.name,
    )

    val summary = AccountingEngine.calculateDashboardSummary(
      transactions = listOf(voidedTx),
      expenses = emptyList(),
      startDate = "2026-12-01",
      endDate = "2026-12-31",
      paymentCollections = listOf(orphanCol),
    )
    assertEquals(0L, summary.totalIncomePaise)
    assertEquals(0L, summary.cashIncomePaise)
    assertEquals(0L, summary.upiIncomePaise)
    assertEquals(0L, summary.pendingPaymentsPaise)

    val customers = AccountingEngine.computeCustomerSummaries(emptyList(), listOf(voidedTx))
    assertEquals(0L, customers.sumOf { it.pendingPaise })
  }

  @Test
  fun test_customerPendingMatchesBalanceDue() {
    val partial = TransactionEntry(
      id = "c1",
      dateKey = "2026-12-01",
      timeKey = "09:00",
      monthKey = "2026-12",
      customerName = "Anita",
      mobileNumber = "9000000001",
      serviceId = "svc_form",
      serviceNameSnapshot = "Online Form",
      serviceCategorySnapshot = "Services",
      transactionAmountPaise = 15000L, // ₹150
      businessIncomePaise = 15000L,
      paidAmountPaise = 5000L, // ₹50 paid -> ₹100 due
      flowType = TransactionFlowType.STANDARD.name,
      paymentMode = PaymentMode.CASH.name,
      paymentStatus = PaymentStatus.PENDING.name,
      recordStatus = RecordStatus.ACTIVE.name,
    )
    val fullPending = TransactionEntry(
      id = "c2",
      dateKey = "2026-12-02",
      timeKey = "10:00",
      monthKey = "2026-12",
      customerName = "Anita",
      mobileNumber = "9000000001",
      serviceId = "svc_print",
      serviceNameSnapshot = "Printing",
      serviceCategorySnapshot = "Services",
      transactionAmountPaise = 4000L, // ₹40
      businessIncomePaise = 4000L,
      paidAmountPaise = null, // legacy PENDING -> ₹40 due
      flowType = TransactionFlowType.STANDARD.name,
      paymentMode = PaymentMode.CASH.name,
      paymentStatus = PaymentStatus.PENDING.name,
      recordStatus = RecordStatus.ACTIVE.name,
    )

    val customers = AccountingEngine.computeCustomerSummaries(emptyList(), listOf(partial, fullPending))
    assertEquals(1, customers.size)
    assertEquals(14000L, customers.first().pendingPaise) // ₹100 + ₹40 = ₹140
  }
}
