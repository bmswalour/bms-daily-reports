package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AccountingEngine
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.ExpenseEntry
import com.example.domain.OpeningBalance
import com.example.domain.PaymentCollection
import com.example.domain.TransactionEntry
import com.example.ui.components.KeyValueRow
import com.example.ui.components.LedgerCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BmsTheme

@Composable
fun AccountsScreen(
  monthKey: String,
  openingBalances: List<OpeningBalance>,
  transactions: List<TransactionEntry>,
  paymentCollections: List<PaymentCollection> = emptyList(),
  expenses: List<ExpenseEntry>,
  onShiftMonth: (Int) -> Unit,
  onSaveOpeningBalance: (OpeningBalance, () -> Unit) -> Unit,
) {
  val currentOpening = remember(openingBalances, monthKey) {
    openingBalances.firstOrNull { it.monthKey == monthKey }
  }
  val balances = remember(currentOpening, transactions, paymentCollections, expenses, monthKey) {
    AccountingEngine.computeAccountBalances(currentOpening, transactions, expenses, monthKey, paymentCollections)
  }

  var cashText by remember(currentOpening, monthKey) {
    mutableStateOf(currentOpening?.let { CurrencyUtils.paiseToInputString(it.cashPaise) }.orEmpty())
  }
  var upiText by remember(currentOpening, monthKey) {
    mutableStateOf(currentOpening?.let { CurrencyUtils.paiseToInputString(it.upiPaise) }.orEmpty())
  }
  var bankText by remember(currentOpening, monthKey) {
    mutableStateOf(currentOpening?.let { CurrencyUtils.paiseToInputString(it.bankPaise) }.orEmpty())
  }
  var notes by remember(currentOpening, monthKey) { mutableStateOf(currentOpening?.notes.orEmpty()) }
  var error by remember { mutableStateOf<String?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Column(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column {
          Text("Accounts & Balances", style = MaterialTheme.typography.headlineSmall)
          Text(
            "Opening balances are tracked separately from business profit",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onShiftMonth(-1) }) { Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month") }
            Text(DateUtils.formatMonthLabel(monthKey), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = { onShiftMonth(1) }) { Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month") }
          }
        }

        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("Set Opening Balance", "Applies to ${DateUtils.formatMonthLabel(monthKey)} (Closing = Opening + Money In − Money Out)")
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = cashText,
              onValueChange = { cashText = it },
              label = { Text("Cash (₹)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = upiText,
              onValueChange = { upiText = it },
              label = { Text("UPI (₹)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = bankText,
              onValueChange = { bankText = it },
              label = { Text("Bank (₹)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Notes (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error.orEmpty(), color = BmsTheme.colors.debit, style = MaterialTheme.typography.bodySmall)
          }
          Spacer(Modifier.height(12.dp))
          Button(
            onClick = {
              val c = CurrencyUtils.parseRupeesToPaise(cashText, allowNegative = true)
              val u = CurrencyUtils.parseRupeesToPaise(upiText, allowNegative = true)
              val b = CurrencyUtils.parseRupeesToPaise(bankText, allowNegative = true)
              if (c == null || u == null || b == null) {
                error = "Enter valid INR numbers."
                return@Button
              }
              error = null
              onSaveOpeningBalance(
                OpeningBalance(monthKey = monthKey, cashPaise = c, upiPaise = u, bankPaise = b, totalPaise = c + u + b, notes = notes.trim())
              ) {}
            },
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Text("Save Opening Balance")
          }
        }

        SectionHeader(
          "Account Breakdown",
          "Principal transfers shift between Cash & Bank/UPI without counting as profit; personal expenses reduce balances only.",
        )
        balances.forEach { acc ->
          LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            Text("${acc.mode.label} Account", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            KeyValueRow("Opening Balance", CurrencyUtils.formatPaise(acc.openingPaise))
            KeyValueRow("Money In", CurrencyUtils.formatPaise(acc.totalInPaise), BmsTheme.colors.credit)
            KeyValueRow("Money Out", CurrencyUtils.formatPaise(acc.totalOutPaise), BmsTheme.colors.debit)
            HorizontalDivider(color = BmsTheme.colors.border, modifier = Modifier.padding(vertical = 4.dp))
            KeyValueRow("Closing Balance", CurrencyUtils.formatPaise(acc.closingPaise), MaterialTheme.colorScheme.primary)
          }
        }
      }
    }
  }
}
