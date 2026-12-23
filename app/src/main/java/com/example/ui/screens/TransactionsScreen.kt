package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.BusinessSettings
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.PaymentMode
import com.example.domain.PaymentStatus
import com.example.domain.RecordStatus
import com.example.domain.TransactionEntry
import com.example.domain.safeEnum
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmReasonDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LedgerCard
import com.example.ui.components.PaymentModeBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.BmsTheme

@Composable
fun TransactionsScreen(
  transactions: List<TransactionEntry>,
  globalSearchQuery: String,
  dateFormat: String,
  settings: BusinessSettings = BusinessSettings(),
  isDateClosed: (String) -> Boolean,
  onAddNew: () -> Unit,
  onEdit: (TransactionEntry) -> Unit,
  onCollectPayment: (TransactionEntry, Long, PaymentMode, String, String, String, () -> Unit) -> Unit = { _, _, _, _, _, _, done -> done() },
  onVoid: (TransactionEntry, String) -> Unit,
  onNotify: (String, Boolean) -> Unit = { _, _ -> },
) {
  var localQuery by remember { mutableStateOf("") }
  var selectedMode by remember { mutableStateOf<PaymentMode?>(null) }
  var showVoided by remember { mutableStateOf(false) }
  var onlyPending by remember { mutableStateOf(false) }
  var pageLimit by remember { mutableIntStateOf(30) }
  var pendingVoid by remember { mutableStateOf<TransactionEntry?>(null) }
  var collectingFor by remember { mutableStateOf<TransactionEntry?>(null) }
  var invoiceFor by remember { mutableStateOf<TransactionEntry?>(null) }

  val effectiveQuery = (localQuery.ifBlank { globalSearchQuery }).trim().lowercase()

  val filtered = remember(transactions, effectiveQuery, selectedMode, showVoided, onlyPending) {
    transactions.filter { tx ->
      val status = safeEnum(tx.recordStatus, RecordStatus.ACTIVE)
      val hasDue = tx.balanceDuePaise() > 0L
      (showVoided || status == RecordStatus.ACTIVE) &&
        (!onlyPending || hasDue) &&
        (selectedMode == null || safeEnum(tx.paymentMode, PaymentMode.CASH) == selectedMode) &&
        (effectiveQuery.isEmpty() ||
          tx.serviceNameSnapshot.lowercase().contains(effectiveQuery) ||
          tx.customerName.lowercase().contains(effectiveQuery) ||
          tx.mobileNumber.contains(effectiveQuery) ||
          tx.referenceNumber.lowercase().contains(effectiveQuery) ||
          tx.dateKey.contains(effectiveQuery))
    }
  }

  val totalIncome = remember(filtered) {
    filtered.filter { safeEnum(it.recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE }.sumOf { it.businessIncomePaise }
  }
  val totalPrincipal = remember(filtered) {
    filtered.filter { safeEnum(it.recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE }.sumOf { it.transactionAmountPaise }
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
          Text("All Transactions", style = MaterialTheme.typography.headlineSmall)
          Text(
            "${filtered.size} records • Income ${CurrencyUtils.formatPaise(totalIncome)} • Principal ${CurrencyUtils.formatPaise(totalPrincipal)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(onClick = onAddNew, modifier = Modifier.testTag("tx_add_new_btn")) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("New")
        }
      }
    }

    item {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = localQuery,
          onValueChange = { localQuery = it },
          label = { Text("Search service, customer, mobile, ref, or date") },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = selectedMode == null,
            onClick = { selectedMode = null },
            label = { Text("All Modes") },
          )
          PaymentMode.entries.forEach { m ->
            FilterChip(
              selected = selectedMode == m,
              onClick = { selectedMode = if (selectedMode == m) null else m },
              label = { Text(m.label) },
            )
          }
          FilterChip(
            selected = onlyPending,
            onClick = { onlyPending = !onlyPending },
            label = { Text("Pending") },
          )
          FilterChip(
            selected = showVoided,
            onClick = { showVoided = !showVoided },
            label = { Text("Show Voided") },
          )
        }
      }
    }

    if (filtered.isEmpty()) {
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          EmptyStateView(
            title = "No transactions found",
            message = "Add a new customer service entry or adjust your search filters.",
            actionLabel = "Add Entry",
            onAction = onAddNew,
          )
        }
      }
    } else {
      items(filtered.take(pageLimit), key = { it.id }) { tx ->
        val isVoid = safeEnum(tx.recordStatus, RecordStatus.ACTIVE) == RecordStatus.VOIDED
        val locked = isDateClosed(tx.dateKey)
        val paidPaise = tx.resolvedPaidAmountPaise()
        val duePaise = tx.balanceDuePaise()
        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = tx.serviceNameSnapshot,
                  style = MaterialTheme.typography.titleSmall,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (isVoid) StatusPill("Voided", BmsTheme.colors.debit, BmsTheme.colors.debitBg)
                if (locked) Icon(Icons.Outlined.Lock, contentDescription = "Closed day", tint = BmsTheme.colors.pending, modifier = Modifier.size(14.dp))
                if (!isVoid && duePaise > 0L) {
                  StatusPill("Due ${CurrencyUtils.formatPaise(duePaise)}", BmsTheme.colors.pending, BmsTheme.colors.pendingBg)
                }
              }
              Text(
                text = buildString {
                  append(DateUtils.formatDisplayDate(tx.dateKey, dateFormat))
                  append(" ${tx.timeKey}")
                  if (tx.customerName.isNotBlank()) append(" • ${tx.customerName}")
                  if (tx.referenceNumber.isNotBlank()) append(" • #${tx.referenceNumber}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
              )
              if (isVoid && tx.voidReason.isNotBlank()) {
                Text(
                  text = "Void reason: ${tx.voidReason}",
                  style = MaterialTheme.typography.labelSmall,
                  color = BmsTheme.colors.debit,
                )
              }
              Spacer(Modifier.height(4.dp))
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentModeBadge(safeEnum(tx.paymentMode, PaymentMode.CASH))
                Text(
                  text = if (duePaise > 0L && !isVoid) {
                    "Paid ${CurrencyUtils.formatPaise(paidPaise)} • Due ${CurrencyUtils.formatPaise(duePaise)}"
                  } else {
                    "Principal: ${CurrencyUtils.formatPaise(tx.transactionAmountPaise)}"
                  },
                  style = AmountSmallStyle,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            Column(horizontalAlignment = Alignment.End) {
              AmountText(
                paise = tx.businessIncomePaise,
                color = if (isVoid) MaterialTheme.colorScheme.onSurfaceVariant else BmsTheme.colors.credit,
                showPlus = !isVoid,
              )
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = { invoiceFor = tx },
                  modifier = Modifier.testTag("invoice_btn_${tx.id}"),
                ) {
                  Icon(
                    Icons.Outlined.Receipt,
                    contentDescription = "Invoice",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                }
                if (!isVoid) {
                  if (duePaise > 0L) {
                    OutlinedButton(
                      onClick = { collectingFor = tx },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      modifier = Modifier.height(48.dp).testTag("collect_payment_btn_${tx.id}"),
                    ) {
                      Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Collect", style = MaterialTheme.typography.labelSmall)
                    }
                  }
                  IconButton(
                    onClick = { onEdit(tx) },
                    enabled = !locked,
                  ) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit transaction", modifier = Modifier.size(18.dp))
                  }
                  IconButton(
                    onClick = { pendingVoid = tx },
                    enabled = !locked,
                  ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Void transaction", tint = if (locked) MaterialTheme.colorScheme.outline else BmsTheme.colors.debit, modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }
        }
      }

      if (filtered.size > pageLimit) {
        item {
          OutlinedButton(
            onClick = { pageLimit += 30 },
            modifier = Modifier.fillMaxWidth().height(48.dp),
          ) {
            Text("Load more (${filtered.size - pageLimit} remaining)")
          }
        }
      }
    }
  }

  invoiceFor?.let { target ->
    InvoicePreviewDialog(
      settings = settings,
      tx = target,
      onDismiss = { invoiceFor = null },
      onNotify = onNotify,
    )
  }

  collectingFor?.let { target ->
    CollectPaymentDialog(
      tx = target,
      onDismiss = { collectingFor = null },
      onConfirm = { amountPaise, mode, dateKey, timeKey, notes ->
        onCollectPayment(target, amountPaise, mode, dateKey, timeKey, notes) {
          collectingFor = null
        }
      },
    )
  }

  pendingVoid?.let { target ->
    ConfirmReasonDialog(
      title = "Void Transaction",
      message = "Void ${target.serviceNameSnapshot} (${CurrencyUtils.formatPaise(target.businessIncomePaise)}) on ${target.dateKey}? The record stays archived with an audit entry instead of being silently erased.",
      confirmLabel = "Void Entry",
      requireReason = true,
      onDismiss = { pendingVoid = null },
      onConfirm = { reason ->
        onVoid(target, reason)
        pendingVoid = null
      },
    )
  }
}

@Composable
internal fun CollectPaymentDialog(
  tx: TransactionEntry,
  onDismiss: () -> Unit,
  onConfirm: (Long, PaymentMode, String, String, String) -> Unit,
) {
  val due = tx.balanceDuePaise()
  var amountText by remember(tx.id) { mutableStateOf(CurrencyUtils.paiseToInputString(due)) }
  var mode by remember(tx.id) { mutableStateOf(PaymentMode.CASH) }
  var dateKey by remember(tx.id) { mutableStateOf(DateUtils.todayDateKey()) }
  var notes by remember(tx.id) { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Collect Payment", style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = buildString {
            append(tx.serviceNameSnapshot)
            if (tx.customerName.isNotBlank()) append(" • ${tx.customerName}")
            append("\nBalance Due: ${CurrencyUtils.formatPaise(due)} (Paid: ${CurrencyUtils.formatPaise(tx.resolvedPaidAmountPaise())})")
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it; error = null },
          label = { Text("Amount Received (₹) *") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("collect_amount_input"),
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          PaymentMode.entries.filter { it != PaymentMode.OTHER }.forEach { pm ->
            FilterChip(selected = mode == pm, onClick = { mode = pm }, label = { Text(pm.label) })
          }
        }
        OutlinedTextField(
          value = dateKey,
          onValueChange = { dateKey = it; error = null },
          label = { Text("Received Date (YYYY-MM-DD)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Notes (Optional)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (error != null) {
          Text(error.orEmpty(), color = BmsTheme.colors.debit, style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    confirmButton = {
      Button(
        onClick = {
          val paise = CurrencyUtils.parseRupeesToPaise(amountText)
          when {
            !DateUtils.isValidDateKey(dateKey.trim()) -> error = "Enter date in YYYY-MM-DD format."
            paise == null || paise <= 0L -> error = "Enter an amount greater than ₹0."
            paise > due -> error = "Amount cannot exceed ${CurrencyUtils.formatPaise(due)}."
            else -> onConfirm(paise, mode, dateKey.trim(), DateUtils.currentTimeKey(), notes.trim())
          }
        },
        modifier = Modifier.testTag("confirm_collect_btn"),
      ) {
        Text("Save Collection")
      }
    },
  )
}
