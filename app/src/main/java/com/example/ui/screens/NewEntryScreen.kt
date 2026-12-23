package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AccountingEngine
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.PaymentMode
import com.example.domain.PaymentStatus
import com.example.domain.RecordStatus
import com.example.domain.ServiceItem
import com.example.domain.TransactionEntry
import com.example.domain.TransactionFlowType
import com.example.domain.inferFlowTypeFromName
import com.example.domain.safeEnum
import com.example.ui.components.LedgerCard
import com.example.ui.theme.BmsTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewEntryScreen(
  services: List<ServiceItem>,
  defaultPaymentMode: PaymentMode,
  editingEntry: TransactionEntry?,
  isSaving: Boolean,
  isDateClosed: (String) -> Boolean,
  onSave: (TransactionEntry, Boolean, () -> Unit) -> Unit,
  onCancel: () -> Unit,
) {
  val activeServices = remember(services) { services.filter { it.activeStatus && !it.archived } }

  var dateKey by remember(editingEntry) { mutableStateOf(editingEntry?.dateKey ?: DateUtils.todayDateKey()) }
  var timeKey by remember(editingEntry) { mutableStateOf(editingEntry?.timeKey ?: DateUtils.currentTimeKey()) }
  var customerName by remember(editingEntry) { mutableStateOf(editingEntry?.customerName.orEmpty()) }
  var mobileNumber by remember(editingEntry) { mutableStateOf(editingEntry?.mobileNumber.orEmpty()) }
  var selectedService by remember(editingEntry, activeServices) {
    mutableStateOf(
      if (editingEntry != null) {
        services.firstOrNull { it.id == editingEntry.serviceId }
          ?: ServiceItem(
            id = editingEntry.serviceId,
            name = editingEntry.serviceNameSnapshot,
            category = editingEntry.serviceCategorySnapshot,
          )
      } else {
        activeServices.firstOrNull()
      }
    )
  }
  var transactionAmountText by remember(editingEntry) {
    mutableStateOf(
      editingEntry?.let { CurrencyUtils.paiseToInputString(it.transactionAmountPaise) }
        ?: activeServices.firstOrNull()?.let { CurrencyUtils.paiseToInputString(it.defaultChargePaise) }
        ?: ""
    )
  }
  var businessIncomeText by remember(editingEntry) {
    mutableStateOf(
      editingEntry?.let { CurrencyUtils.paiseToInputString(it.businessIncomePaise) }
        ?: activeServices.firstOrNull()?.let { CurrencyUtils.paiseToInputString(it.defaultIncomePaise) }
        ?: ""
    )
  }
  var paymentMode by remember(editingEntry, defaultPaymentMode) {
    mutableStateOf(safeEnum(editingEntry?.paymentMode, defaultPaymentMode))
  }
  var paymentStatus by remember(editingEntry) {
    mutableStateOf(safeEnum(editingEntry?.paymentStatus, PaymentStatus.RECEIVED))
  }
  var paidAmountText by remember(editingEntry) {
    mutableStateOf(
      editingEntry?.let { CurrencyUtils.paiseToInputString(it.resolvedPaidAmountPaise()) } ?: ""
    )
  }
  var flowType by remember(editingEntry, activeServices) {
    mutableStateOf(
      editingEntry?.resolvedFlowType()
        ?: activeServices.firstOrNull()?.let { inferFlowTypeFromName(it.name) }
        ?: TransactionFlowType.STANDARD
    )
  }
  var notes by remember(editingEntry) { mutableStateOf(editingEntry?.notes.orEmpty()) }
  var referenceNumber by remember(editingEntry) { mutableStateOf(editingEntry?.referenceNumber.orEmpty()) }
  var formError by remember { mutableStateOf<String?>(null) }
  var serviceMenuExpanded by remember { mutableStateOf(false) }

  LaunchedEffect(activeServices) {
    if (editingEntry == null && selectedService == null && activeServices.isNotEmpty()) {
      val first = activeServices.first()
      selectedService = first
      flowType = inferFlowTypeFromName(first.name)
      if (transactionAmountText.isBlank()) transactionAmountText = CurrencyUtils.paiseToInputString(first.defaultChargePaise)
      if (businessIncomeText.isBlank()) businessIncomeText = CurrencyUtils.paiseToInputString(first.defaultIncomePaise)
    }
  }

  val parsedTxPaise = CurrencyUtils.parseRupeesToPaise(transactionAmountText) ?: 0L
  val parsedIncomePaise = CurrencyUtils.parseRupeesToPaise(businessIncomeText) ?: 0L
  val parsedPaidPaise = if (paymentStatus == PaymentStatus.RECEIVED) {
    parsedIncomePaise
  } else {
    (CurrencyUtils.parseRupeesToPaise(paidAmountText) ?: 0L).coerceIn(0L, parsedIncomePaise)
  }
  val previewBalanceDuePaise = (parsedIncomePaise - parsedPaidPaise).coerceAtLeast(0L)
  val previewMovement = AccountingEngine.calculateServiceDateMovement(
    TransactionEntry(
      transactionAmountPaise = parsedTxPaise,
      businessIncomePaise = parsedIncomePaise,
      paidAmountPaise = parsedPaidPaise,
      flowType = flowType.name,
      paymentMode = paymentMode.name,
      paymentStatus = paymentStatus.name,
    )
  )
  val dayLocked = isDateClosed(dateKey)

  fun resetForAnother() {
    timeKey = DateUtils.currentTimeKey()
    customerName = ""
    mobileNumber = ""
    notes = ""
    referenceNumber = ""
    paidAmountText = ""
    paymentStatus = PaymentStatus.RECEIVED
    formError = null
    selectedService?.let {
      transactionAmountText = CurrencyUtils.paiseToInputString(it.defaultChargePaise)
      businessIncomeText = CurrencyUtils.paiseToInputString(it.defaultIncomePaise)
    }
  }

  fun submit(addAnother: Boolean) {
    formError = null
    if (!DateUtils.isValidDateKey(dateKey.trim())) {
      formError = "Enter date in YYYY-MM-DD format."
      return
    }
    if (!DateUtils.isValidTimeKey(timeKey.trim())) {
      formError = "Enter time in HH:mm (24-hour) format."
      return
    }
    if (dayLocked && editingEntry == null) {
      formError = "This date is closed. Reopen it from Daily Closing before adding entries."
      return
    }
    val svc = selectedService
    if (svc == null || svc.name.isBlank()) {
      formError = "Please select a service from the Service Catalogue."
      return
    }
    val txPaise = CurrencyUtils.parseRupeesToPaise(transactionAmountText)
    val incPaise = CurrencyUtils.parseRupeesToPaise(businessIncomeText)
    if (txPaise == null || incPaise == null) {
      formError = "Enter valid non-negative INR amounts (up to 2 decimal places)."
      return
    }

    val paidPaise = if (paymentStatus == PaymentStatus.RECEIVED) {
      incPaise
    } else {
      val rawPaid = if (paidAmountText.isBlank()) 0L else CurrencyUtils.parseRupeesToPaise(paidAmountText)
      if (rawPaid == null || rawPaid > incPaise) {
        formError = "Paid Amount must be between ₹0 and ${CurrencyUtils.formatPaise(incPaise)}."
        return
      }
      rawPaid
    }
    val resolvedStatus = if (paidPaise >= incPaise) PaymentStatus.RECEIVED else PaymentStatus.PENDING

    val entry = TransactionEntry(
      id = editingEntry?.id.orEmpty(),
      dateKey = dateKey.trim(),
      timeKey = timeKey.trim(),
      monthKey = DateUtils.monthKeyFromDateKey(dateKey.trim()),
      customerId = editingEntry?.customerId.orEmpty(),
      customerName = customerName.trim(),
      mobileNumber = mobileNumber.trim(),
      serviceId = svc.id.ifBlank { "custom" },
      serviceNameSnapshot = svc.name,
      serviceCategorySnapshot = svc.category.ifBlank { "General" },
      transactionAmountPaise = txPaise,
      businessIncomePaise = incPaise,
      paidAmountPaise = paidPaise,
      flowType = flowType.name,
      paymentMode = paymentMode.name,
      paymentStatus = resolvedStatus.name,
      notes = notes.trim(),
      referenceNumber = referenceNumber.trim(),
      voidReason = editingEntry?.voidReason.orEmpty(),
      recordStatus = editingEntry?.recordStatus ?: RecordStatus.ACTIVE.name,
    )
    onSave(entry, editingEntry != null) {
      if (addAnother) resetForAnother() else onCancel()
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
        modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text = if (editingEntry == null) "New Customer / Service Entry" else "Edit Entry",
          style = MaterialTheme.typography.headlineSmall,
        )

        if (dayLocked) {
          Surface(
            modifier = Modifier.fillMaxWidth().border(1.dp, BmsTheme.colors.pending, MaterialTheme.shapes.small),
            shape = MaterialTheme.shapes.small,
            color = BmsTheme.colors.pendingBg,
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Outlined.Lock, contentDescription = null, tint = BmsTheme.colors.pending, modifier = Modifier.size(18.dp))
              Text(
                text = "Books for $dateKey are closed. Reopen in Daily Closing to record authorized corrections.",
                style = MaterialTheme.typography.bodySmall,
                color = BmsTheme.colors.pending,
              )
            }
          }
        }

        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          // Date & Time
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = dateKey,
              onValueChange = { dateKey = it },
              label = { Text("Date (YYYY-MM-DD)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("entry_date_input"),
            )
            OutlinedTextField(
              value = timeKey,
              onValueChange = { timeKey = it },
              label = { Text("Time (HH:mm)") },
              singleLine = true,
              modifier = Modifier.weight(0.8f).testTag("entry_time_input"),
            )
          }

          Spacer(Modifier.height(12.dp))

          // Service Selector Dropdown
          ExposedDropdownMenuBox(
            expanded = serviceMenuExpanded,
            onExpandedChange = { serviceMenuExpanded = it },
          ) {
            OutlinedTextField(
              value = selectedService?.let { "${it.name} (${it.category})" } ?: "Select a service",
              onValueChange = {},
              readOnly = true,
              label = { Text("Service Name *") },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = serviceMenuExpanded) },
              modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .testTag("entry_service_dropdown"),
            )
            ExposedDropdownMenu(
              expanded = serviceMenuExpanded,
              onDismissRequest = { serviceMenuExpanded = false },
            ) {
              activeServices.forEach { svc ->
                DropdownMenuItem(
                  text = {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text("${svc.name} (${svc.category})")
                      Text(
                        CurrencyUtils.formatPaise(svc.defaultIncomePaise),
                        color = BmsTheme.colors.credit,
                        style = MaterialTheme.typography.labelMedium,
                      )
                    }
                  },
                  onClick = {
                    selectedService = svc
                    flowType = inferFlowTypeFromName(svc.name)
                    transactionAmountText = CurrencyUtils.paiseToInputString(svc.defaultChargePaise)
                    businessIncomeText = CurrencyUtils.paiseToInputString(svc.defaultIncomePaise)
                    serviceMenuExpanded = false
                  },
                )
              }
            }
          }

          Spacer(Modifier.height(12.dp))

          // Quick Service Chips for one-tap mobile entry
          if (activeServices.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              activeServices.take(8).forEach { svc ->
                FilterChip(
                  selected = selectedService?.id == svc.id,
                  onClick = {
                    selectedService = svc
                    flowType = inferFlowTypeFromName(svc.name)
                    transactionAmountText = CurrencyUtils.paiseToInputString(svc.defaultChargePaise)
                    businessIncomeText = CurrencyUtils.paiseToInputString(svc.defaultIncomePaise)
                  },
                  label = { Text(svc.name, style = MaterialTheme.typography.labelMedium) },
                )
              }
            }
            Spacer(Modifier.height(12.dp))
          }

          // Transaction Flow Type selector (determines Cash vs Bank/UPI movement)
          Text("Cash / Bank Movement Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TransactionFlowType.entries.forEach { ft ->
              FilterChip(
                selected = flowType == ft,
                onClick = { flowType = ft },
                label = { Text(ft.label, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("entry_flow_${ft.name.lowercase()}"),
              )
            }
          }
          Spacer(Modifier.height(10.dp))

          // Principal vs Business Income
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = transactionAmountText,
              onValueChange = { transactionAmountText = it },
              label = { Text("Transaction Amt (₹)") },
              supportingText = { Text("Customer / Principal") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f).testTag("entry_principal_input"),
            )
            OutlinedTextField(
              value = businessIncomeText,
              onValueChange = { businessIncomeText = it },
              label = { Text("Business Income (₹) *") },
              supportingText = { Text("Counted as profit") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f).testTag("entry_income_input"),
            )
          }

          // Clear accounting rule callout
          Spacer(Modifier.height(6.dp))
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .background(BmsTheme.colors.infoBg, MaterialTheme.shapes.small)
              .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = BmsTheme.colors.info, modifier = Modifier.size(16.dp))
            val cashDelta = previewMovement.cashNetPaise
            val bankDelta = previewMovement.bankNetPaise
            val cashText = if (cashDelta >= 0L) "+${CurrencyUtils.formatPaise(cashDelta)}" else CurrencyUtils.formatPaise(cashDelta)
            val bankText = if (bankDelta >= 0L) "+${CurrencyUtils.formatPaise(bankDelta)}" else CurrencyUtils.formatPaise(bankDelta)
            val movementLine = if (paymentStatus == PaymentStatus.PENDING) {
              "Pending: no Cash/Bank movement until received."
            } else {
              "Cash: $cashText  •  Bank/UPI: $bankText"
            }
            Text(
              text = "Profit (Income): ${CurrencyUtils.formatPaise(parsedIncomePaise)} (principal never counts as profit)\n$movementLine",
              style = MaterialTheme.typography.bodySmall,
              color = BmsTheme.colors.info,
            )
          }

          Spacer(Modifier.height(14.dp))

          // Payment Mode & Status
          Text("Payment Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(6.dp))
          Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMode.entries.forEach { mode ->
              FilterChip(
                selected = paymentMode == mode,
                onClick = { paymentMode = mode },
                label = { Text(mode.label) },
              )
            }
            Spacer(Modifier.width(4.dp))
            FilterChip(
              selected = paymentStatus == PaymentStatus.PENDING,
              onClick = {
                if (paymentStatus == PaymentStatus.PENDING) {
                  paymentStatus = PaymentStatus.RECEIVED
                  paidAmountText = CurrencyUtils.paiseToInputString(parsedIncomePaise)
                } else {
                  paymentStatus = PaymentStatus.PENDING
                  if (paidAmountText.isBlank()) paidAmountText = "0"
                }
              },
              label = { Text(if (paymentStatus == PaymentStatus.PENDING) "Udhaar / Partial" else "Mark Udhaar") },
            )
          }

          if (paymentStatus == PaymentStatus.PENDING) {
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(
                value = paidAmountText,
                onValueChange = { paidAmountText = it },
                label = { Text("Paid Now (₹)") },
                supportingText = { Text("0 if fully on Udhaar") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f).testTag("entry_paid_input"),
              )
              Column(modifier = Modifier.weight(0.9f)) {
                Text("Balance Due", style = MaterialTheme.typography.labelSmall, color = BmsTheme.colors.pending)
                Text(
                  CurrencyUtils.formatPaise(previewBalanceDuePaise),
                  style = MaterialTheme.typography.titleMedium,
                  color = BmsTheme.colors.pending,
                )
              }
            }
          }

          Spacer(Modifier.height(12.dp))

          // Optional Customer Fields
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = customerName,
              onValueChange = { customerName = it },
              label = { Text("Customer Name (Optional)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("entry_customer_input"),
            )
            OutlinedTextField(
              value = mobileNumber,
              onValueChange = { if (it.length <= 15) mobileNumber = it },
              label = { Text("Mobile (Optional)") },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
              modifier = Modifier.weight(0.9f),
            )
          }

          Spacer(Modifier.height(10.dp))

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = referenceNumber,
              onValueChange = { referenceNumber = it },
              label = { Text("Reference No. (Optional)") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = notes,
              onValueChange = { notes = it },
              label = { Text("Notes (Optional)") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }

          if (formError != null) {
            Spacer(Modifier.height(10.dp))
            Text(formError.orEmpty(), color = BmsTheme.colors.debit, style = MaterialTheme.typography.bodySmall)
          }

          Spacer(Modifier.height(18.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = { submit(addAnother = false) },
              enabled = !isSaving && (!dayLocked || editingEntry != null),
              modifier = Modifier.weight(1f).height(48.dp).testTag("save_entry_button"),
            ) {
              if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
              } else {
                Text(if (editingEntry == null) "Save Entry" else "Update Entry")
              }
            }
            if (editingEntry == null) {
              OutlinedButton(
                onClick = { submit(addAnother = true) },
                enabled = !isSaving && !dayLocked,
                modifier = Modifier.height(48.dp).testTag("save_and_another_button"),
              ) {
                Text("Save & Add")
              }
            }
            OutlinedButton(
              onClick = onCancel,
              modifier = Modifier.height(48.dp),
            ) {
              Text("Cancel")
            }
          }
        }
      }
    }
  }
}
