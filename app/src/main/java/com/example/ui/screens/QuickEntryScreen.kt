package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LedgerCard
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.BmsTheme

private enum class QuickPayChoice(val label: String) {
  CASH("Cash"),
  UPI("UPI"),
  BANK("Bank"),
  UDHAAR("Udhaar"),
}

@Composable
fun QuickEntryScreen(
  services: List<ServiceItem>,
  transactions: List<TransactionEntry>,
  defaultPaymentMode: PaymentMode,
  isSaving: Boolean,
  isDateClosed: (String) -> Boolean,
  onSaveQuickEntry: (TransactionEntry, (TransactionEntry) -> Unit) -> Unit,
  onUndoEntry: (TransactionEntry) -> Unit,
  onOpenServices: () -> Unit,
  onClose: () -> Unit,
) {
  // Rank active services by usage count (most used first)
  val rankedServices = remember(services, transactions) {
    val active = services.filter { it.activeStatus && !it.archived }
    val countById = mutableMapOf<String, Int>()
    val countByName = mutableMapOf<String, Int>()
    transactions.forEach { tx ->
      if (safeEnum(tx.recordStatus, RecordStatus.ACTIVE) != RecordStatus.ACTIVE) return@forEach
      if (tx.serviceId.isNotBlank()) countById[tx.serviceId] = (countById[tx.serviceId] ?: 0) + 1
      val key = tx.serviceNameSnapshot.trim().lowercase()
      if (key.isNotBlank()) countByName[key] = (countByName[key] ?: 0) + 1
    }
    active.sortedWith(
      compareByDescending<ServiceItem> { svc ->
        (countById[svc.id] ?: 0) + if (countById[svc.id] == null) (countByName[svc.name.trim().lowercase()] ?: 0) else 0
      }.thenBy { it.name.lowercase() }
    )
  }

  val defaultChoice = remember(defaultPaymentMode) {
    when (defaultPaymentMode) {
      PaymentMode.UPI -> QuickPayChoice.UPI
      PaymentMode.BANK -> QuickPayChoice.BANK
      else -> QuickPayChoice.CASH
    }
  }

  var selectedService by remember(rankedServices) {
    mutableStateOf(rankedServices.firstOrNull())
  }
  var quantity by remember { mutableIntStateOf(1) }
  var principalText by remember { mutableStateOf("") }
  var totalText by remember { mutableStateOf("") }
  var paidText by remember { mutableStateOf("") }
  var paidManuallyEdited by remember { mutableStateOf(false) }
  var payChoice by remember(defaultChoice) { mutableStateOf(defaultChoice) }
  var showMore by remember { mutableStateOf(false) }
  var customerName by remember { mutableStateOf("") }
  var mobileNumber by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf("") }
  var referenceNumber by remember { mutableStateOf("") }
  var validationError by remember { mutableStateOf<String?>(null) }
  var lastSaved by remember { mutableStateOf<TransactionEntry?>(null) }
  var undoDone by remember { mutableStateOf(false) }

  // Helper to compute auto-fee for a service and quantity
  fun defaultFeeFor(svc: ServiceItem?, qty: Int): Long {
    if (svc == null) return 0L
    val unit = if (svc.defaultIncomePaise > 0L) svc.defaultIncomePaise else svc.defaultChargePaise
    return unit * qty.coerceAtLeast(1)
  }

  fun resetForm(keepService: Boolean = true) {
    val svc = if (keepService) selectedService ?: rankedServices.firstOrNull() else rankedServices.firstOrNull()
    selectedService = svc
    quantity = 1
    val flow = svc?.let { inferFlowTypeFromName(it.name) } ?: TransactionFlowType.STANDARD
    val autoFee = defaultFeeFor(svc, 1)
    val autoFeeStr = if (autoFee > 0L) CurrencyUtils.paiseToInputString(autoFee) else ""
    principalText = if (flow != TransactionFlowType.STANDARD && (svc?.defaultChargePaise ?: 0L) > 0L) {
      CurrencyUtils.paiseToInputString(svc!!.defaultChargePaise)
    } else ""
    totalText = autoFeeStr
    payChoice = defaultChoice
    paidText = autoFeeStr
    paidManuallyEdited = false
    showMore = false
    customerName = ""
    mobileNumber = ""
    notes = ""
    referenceNumber = ""
    validationError = null
  }

  // Initialize form once when services load
  var initialized by remember { mutableStateOf(false) }
  if (!initialized && rankedServices.isNotEmpty()) {
    initialized = true
    val first = rankedServices.first()
    selectedService = first
    val flow = inferFlowTypeFromName(first.name)
    val autoFee = defaultFeeFor(first, 1)
    val autoFeeStr = if (autoFee > 0L) CurrencyUtils.paiseToInputString(autoFee) else ""
    if (flow != TransactionFlowType.STANDARD && first.defaultChargePaise > 0L) {
      principalText = CurrencyUtils.paiseToInputString(first.defaultChargePaise)
    }
    totalText = autoFeeStr
    paidText = autoFeeStr
  }

  val flowType = remember(selectedService) {
    selectedService?.let { inferFlowTypeFromName(it.name) } ?: TransactionFlowType.STANDARD
  }
  val isTransferFlow = flowType != TransactionFlowType.STANDARD

  val parsedTotalPaise = CurrencyUtils.parseRupeesToPaise(totalText) ?: 0L
  val parsedPrincipalPaise = CurrencyUtils.parseRupeesToPaise(principalText) ?: 0L
  val parsedPaidPaise = CurrencyUtils.parseRupeesToPaise(paidText) ?: 0L
  val balanceDuePaise = (parsedTotalPaise - parsedPaidPaise).coerceAtLeast(0L)
  val todayKey = DateUtils.todayDateKey()
  val nowTime = DateUtils.currentTimeKey()
  val dayClosed = isDateClosed(todayKey)

  fun applyServiceSelection(svc: ServiceItem) {
    selectedService = svc
    quantity = 1
    val flow = inferFlowTypeFromName(svc.name)
    val autoFee = defaultFeeFor(svc, 1)
    val feeStr = if (autoFee > 0L) CurrencyUtils.paiseToInputString(autoFee) else ""
    principalText = if (flow != TransactionFlowType.STANDARD && svc.defaultChargePaise > 0L) {
      CurrencyUtils.paiseToInputString(svc.defaultChargePaise)
    } else ""
    totalText = feeStr
    paidManuallyEdited = false
    paidText = if (payChoice == QuickPayChoice.UDHAAR) "0" else feeStr
    validationError = null
  }

  fun updateQuantity(newQty: Int) {
    val safeQty = newQty.coerceAtLeast(1)
    quantity = safeQty
    val autoFee = defaultFeeFor(selectedService, safeQty)
    val feeStr = if (autoFee > 0L) CurrencyUtils.paiseToInputString(autoFee) else ""
    totalText = feeStr
    if (!paidManuallyEdited) {
      paidText = if (payChoice == QuickPayChoice.UDHAAR) "0" else feeStr
    }
    validationError = null
  }

  fun selectPayChoice(choice: QuickPayChoice) {
    payChoice = choice
    paidManuallyEdited = false
    if (choice == QuickPayChoice.UDHAAR) {
      paidText = "0"
      showMore = true
    } else {
      paidText = totalText
    }
    validationError = null
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val tileCols = if (maxWidth >= 600.dp) 3 else 2

    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 720.dp)
        .align(Alignment.TopCenter),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Compact Header with Auto Date/Time & Close
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Quick Entry",
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onBackground,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                Icons.Outlined.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = "Auto: ${DateUtils.formatDisplayDate(todayKey, "dd MMM yyyy")} • $nowTime",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconButton(onClick = onClose, modifier = Modifier.testTag("quick_entry_close_btn")) {
            Icon(Icons.Outlined.Close, contentDescription = "Close Quick Entry")
          }
        }
      }

      // Closed-day warning banner
      if (dayClosed) {
        item {
          LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Outlined.Lock, contentDescription = null, tint = BmsTheme.colors.pending)
              Text(
                text = "Today's books are closed. Reopen from Daily Closing before adding entries.",
                style = MaterialTheme.typography.bodySmall,
                color = BmsTheme.colors.pending,
              )
            }
          }
        }
      }

      // Undo banner after Save
      if (lastSaved != null && !undoDone) {
        val savedItem = lastSaved!!
        item {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = BmsTheme.colors.creditBg,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  Icons.Outlined.CheckCircle,
                  contentDescription = null,
                  tint = BmsTheme.colors.credit,
                  modifier = Modifier.size(20.dp),
                )
                Column {
                  Text(
                    text = "Saved: ${savedItem.serviceNameSnapshot}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = BmsTheme.colors.credit,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = CurrencyUtils.formatPaise(savedItem.businessIncomePaise),
                    style = MaterialTheme.typography.bodySmall,
                    color = BmsTheme.colors.credit,
                  )
                }
              }
              TextButton(
                onClick = {
                  onUndoEntry(savedItem)
                  undoDone = true
                  lastSaved = null
                },
                modifier = Modifier.testTag("quick_entry_undo_btn"),
              ) {
                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null, tint = BmsTheme.colors.debit, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Undo", color = BmsTheme.colors.debit, fontWeight = FontWeight.Bold)
              }
            }
          }
        }
      }

      // Empty services guard
      if (rankedServices.isEmpty()) {
        item {
          LedgerCard(modifier = Modifier.fillMaxWidth()) {
            EmptyStateView(
              title = "No active services yet",
              message = "Add services in your Service Catalogue to use Quick Entry tiles.",
              actionLabel = "Open Catalogue",
              onAction = onOpenServices,
            )
          }
        }
      } else {
        // Section label for service tiles
        item {
          Text(
            text = "Select Service (most used first)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        // Big Service Tiles in lazy rows
        val rows = rankedServices.chunked(tileCols)
        items(rows, key = { row -> row.joinToString("_") { it.id } }) { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            rowItems.forEach { svc ->
              val isSelected = selectedService?.id == svc.id
              val unitFee = if (svc.defaultIncomePaise > 0L) svc.defaultIncomePaise else svc.defaultChargePaise
              val isSvcTransfer = inferFlowTypeFromName(svc.name) != TransactionFlowType.STANDARD
              val tileShape = RoundedCornerShape(20.dp)
              Surface(
                modifier = Modifier
                  .weight(1f)
                  .shadow(
                    elevation = if (BmsTheme.colors.isDark) 0.dp else 4.dp,
                    shape = tileShape,
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                  )
                  .then(
                    if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, tileShape)
                    else Modifier
                  )
                  .clip(tileShape)
                  .clickable { applyServiceSelection(svc) }
                  .testTag("quick_service_tile_${svc.id}"),
                shape = tileShape,
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
              ) {
                Column(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Text(
                    text = svc.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = if (isSvcTransfer) {
                      "Fee ${CurrencyUtils.formatPaise(svc.defaultIncomePaise)}"
                    } else if (unitFee > 0L) {
                      CurrencyUtils.formatPaise(unitFee)
                    } else {
                      "Custom"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
            repeat(tileCols - rowItems.size) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }

        // Entry Card: Quantity, Amount/Charge or Total, Paid Amount, Payment Chips, More
        item {
          LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
              // Quantity Stepper
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column {
                  Text("Quantity", style = MaterialTheme.typography.titleSmall)
                  if (selectedService != null) {
                    Text(
                      text = selectedService!!.name,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  IconButton(
                    onClick = { updateQuantity(quantity - 1) },
                    enabled = quantity > 1,
                    modifier = Modifier.testTag("quick_qty_minus"),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(34.dp)
                        .background(BmsTheme.colors.subtleSurface, CircleShape),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(Icons.Outlined.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(18.dp))
                    }
                  }
                  Text(
                    text = quantity.toString(),
                    style = AmountMediumStyle.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(horizontal = 8.dp),
                  )
                  IconButton(
                    onClick = { updateQuantity(quantity + 1) },
                    modifier = Modifier.testTag("quick_qty_plus"),
                  ) {
                    Box(
                      modifier = Modifier
                        .size(34.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        Icons.Outlined.Add,
                        contentDescription = "Increase quantity",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }

              // AEPS / Transfer shows Amount (principal) AND Service Charge (profit)
              if (isTransferFlow) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  OutlinedTextField(
                    value = principalText,
                    onValueChange = { principalText = it; validationError = null },
                    label = { Text("Amount (₹)") },
                    supportingText = { Text("Principal (not profit)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                      .weight(1f)
                      .testTag("quick_principal_input"),
                  )
                  OutlinedTextField(
                    value = totalText,
                    onValueChange = {
                      totalText = it
                      if (!paidManuallyEdited) {
                        paidText = if (payChoice == QuickPayChoice.UDHAAR) "0" else it
                      }
                      validationError = null
                    },
                    label = { Text("Service Charge (₹)") },
                    supportingText = { Text("Your profit") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                      .weight(1f)
                      .testTag("quick_total_input"),
                  )
                }
              } else {
                OutlinedTextField(
                  value = totalText,
                  onValueChange = {
                    totalText = it
                    if (!paidManuallyEdited) {
                      paidText = if (payChoice == QuickPayChoice.UDHAAR) "0" else it
                    }
                    validationError = null
                  },
                  label = { Text("Total (₹)") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_total_input"),
                )
              }

              // Payment mode chips: Cash / UPI / Bank / Udhaar
              Text(
                text = "Payment",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                QuickPayChoice.entries.forEach { choice ->
                  val selected = payChoice == choice
                  val bgColor = when {
                    selected && choice == QuickPayChoice.UDHAAR -> BmsTheme.colors.pinkBg
                    selected -> MaterialTheme.colorScheme.primary
                    else -> BmsTheme.colors.subtleSurface
                  }
                  val fgColor = when {
                    selected && choice == QuickPayChoice.UDHAAR -> BmsTheme.colors.debit
                    selected -> Color.White
                    else -> MaterialTheme.colorScheme.onSurface
                  }
                  Box(
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .clip(RoundedCornerShape(14.dp))
                      .background(bgColor)
                      .then(
                        if (selected && choice == QuickPayChoice.UDHAAR) {
                          Modifier.border(1.dp, BmsTheme.colors.pinkAccent, RoundedCornerShape(14.dp))
                        } else {
                          Modifier
                        },
                      )
                      .clickable { selectPayChoice(choice) }
                      .padding(horizontal = 4.dp)
                      .testTag("quick_pay_chip_${choice.name.lowercase()}"),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = choice.label,
                      style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      ),
                      color = fgColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }

              // Paid Amount (prefilled with Total; editable for partial payment)
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                OutlinedTextField(
                  value = paidText,
                  onValueChange = {
                    paidText = it
                    paidManuallyEdited = true
                    if (CurrencyUtils.parseRupeesToPaise(it)?.let { p -> p < parsedTotalPaise } == true) {
                      showMore = true
                    }
                    validationError = null
                  },
                  label = { Text("Paid Amount (₹)") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  modifier = Modifier
                    .weight(1f)
                    .testTag("quick_paid_input"),
                )
                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    text = "Balance Due",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = CurrencyUtils.formatPaise(balanceDuePaise),
                    style = AmountMediumStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (balanceDuePaise > 0L) BmsTheme.colors.pending else BmsTheme.colors.credit,
                  )
                }
              }

              // Collapsible "More" section: Customer, Mobile, Notes, Reference
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(BmsTheme.colors.subtleSurface)
                  .clickable { showMore = !showMore }
                  .padding(horizontal = 14.dp)
                  .testTag("quick_more_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = if (payChoice == QuickPayChoice.UDHAAR || balanceDuePaise > 0L) {
                    "More (Name & mobile required for Udhaar)"
                  } else {
                    "More (customer, mobile, notes, ref)"
                  },
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                  imageVector = if (showMore) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                  contentDescription = if (showMore) "Hide details" else "Show details",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              if (showMore) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it; validationError = null },
                    label = { Text(if (payChoice == QuickPayChoice.UDHAAR || balanceDuePaise > 0L) "Customer Name *" else "Customer Name") },
                    singleLine = true,
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("quick_customer_input"),
                  )
                  OutlinedTextField(
                    value = mobileNumber,
                    onValueChange = { mobileNumber = it; validationError = null },
                    label = { Text(if (payChoice == QuickPayChoice.UDHAAR || balanceDuePaise > 0L) "Mobile Number *" else "Mobile Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("quick_mobile_input"),
                  )
                  OutlinedTextField(
                    value = referenceNumber,
                    onValueChange = { referenceNumber = it },
                    label = { Text("Reference / UTR (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                  )
                  OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
              }

              if (validationError != null) {
                Text(
                  text = validationError!!,
                  style = MaterialTheme.typography.bodySmall,
                  color = BmsTheme.colors.debit,
                )
              }

              // Primary Save Button
              Button(
                onClick = {
                  val svc = selectedService
                  if (svc == null) {
                    validationError = "Please select a service."
                    return@Button
                  }
                  if (dayClosed) {
                    validationError = "Today is closed. Reopen from Daily Closing first."
                    return@Button
                  }
                  val feePaise = CurrencyUtils.parseRupeesToPaise(totalText)
                  if (feePaise == null || feePaise < 0L) {
                    validationError = "Enter a valid total amount."
                    return@Button
                  }
                  val principalPaise = if (isTransferFlow) {
                    CurrencyUtils.parseRupeesToPaise(principalText) ?: -1L
                  } else {
                    feePaise
                  }
                  if (principalPaise < 0L) {
                    validationError = "Enter a valid transaction amount."
                    return@Button
                  }
                  val paidPaise = CurrencyUtils.parseRupeesToPaise(paidText)
                  if (paidPaise == null || paidPaise < 0L || paidPaise > feePaise) {
                    validationError = "Paid amount must be between ₹0 and Total."
                    return@Button
                  }
                  val isUdhaar = payChoice == QuickPayChoice.UDHAAR || paidPaise < feePaise
                  if (isUdhaar) {
                    if (customerName.isBlank()) {
                      showMore = true
                      validationError = "Customer name is required for Udhaar."
                      return@Button
                    }
                    val digits = mobileNumber.filter { it.isDigit() }
                    if (digits.length < 10) {
                      showMore = true
                      validationError = "Valid 10-digit mobile number is required for Udhaar."
                      return@Button
                    }
                  }

                  val resolvedMode = when (payChoice) {
                    QuickPayChoice.UPI -> PaymentMode.UPI
                    QuickPayChoice.BANK -> PaymentMode.BANK
                    QuickPayChoice.CASH, QuickPayChoice.UDHAAR -> PaymentMode.CASH
                  }
                  val resolvedStatus = if (paidPaise >= feePaise) PaymentStatus.RECEIVED else PaymentStatus.PENDING
                  val finalNotes = buildString {
                    if (quantity > 1) append("Qty: $quantity")
                    if (notes.isNotBlank()) {
                      if (isNotEmpty()) append(" • ")
                      append(notes.trim())
                    }
                  }
                  val entry = TransactionEntry(
                    dateKey = DateUtils.todayDateKey(),
                    timeKey = DateUtils.currentTimeKey(),
                    monthKey = DateUtils.monthKeyFromDateKey(DateUtils.todayDateKey()),
                    customerName = customerName.trim(),
                    mobileNumber = mobileNumber.trim(),
                    serviceId = svc.id,
                    serviceNameSnapshot = svc.name,
                    serviceCategorySnapshot = svc.category,
                    transactionAmountPaise = principalPaise,
                    businessIncomePaise = feePaise,
                    paidAmountPaise = paidPaise,
                    flowType = flowType.name,
                    paymentMode = resolvedMode.name,
                    paymentStatus = resolvedStatus.name,
                    referenceNumber = referenceNumber.trim(),
                    notes = finalNotes,
                    recordStatus = RecordStatus.ACTIVE.name,
                  )
                  onSaveQuickEntry(entry) { savedEntry ->
                    lastSaved = savedEntry
                    undoDone = false
                    resetForm(keepService = true)
                  }
                },
                enabled = !isSaving && !dayClosed,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(52.dp)
                  .testTag("quick_entry_save_btn"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = Color.White,
                ),
              ) {
                if (isSaving) {
                  CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = Color.White,
                    modifier = Modifier.size(20.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text("Saving...")
                } else {
                  Text(
                    text = if (payChoice == QuickPayChoice.UDHAAR || balanceDuePaise > 0L) {
                      "Save Udhaar (${CurrencyUtils.formatPaise(parsedTotalPaise)})"
                    } else {
                      "Save Entry (${CurrencyUtils.formatPaise(parsedTotalPaise)})"
                    },
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  )
                }
              }
            }
          }
        }
      }

      item { Spacer(Modifier.height(16.dp)) }
    }
  }
}
