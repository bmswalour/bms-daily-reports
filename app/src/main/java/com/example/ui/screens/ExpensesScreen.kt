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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.unit.dp
import com.example.domain.AccountingEngine
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.ExpenseCategory
import com.example.domain.ExpenseEntry
import com.example.domain.ExpenseEntryMode
import com.example.domain.ExpenseScope
import com.example.domain.PaymentMode
import com.example.domain.RecordStatus
import com.example.domain.RecurringExpense
import com.example.domain.RecurringFrequency
import com.example.domain.safeEnum
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmReasonDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LedgerCard
import com.example.ui.components.PaymentModeBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.BmsTheme

@Composable
fun ExpensesScreen(
  expenses: List<ExpenseEntry>,
  categories: List<ExpenseCategory>,
  recurringExpenses: List<RecurringExpense>,
  defaultPaymentMode: PaymentMode,
  dateFormat: String,
  onSaveExpense: (ExpenseEntry, () -> Unit) -> Unit,
  onVoidExpense: (ExpenseEntry, String) -> Unit,
  onSaveCategory: (ExpenseCategory, () -> Unit) -> Unit,
  onSaveRecurring: (RecurringExpense, () -> Unit) -> Unit,
  onPostRecurring: (RecurringExpense, String, String) -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var scopeFilter by remember { mutableStateOf<ExpenseScope?>(null) }
  var showVoided by remember { mutableStateOf(false) }
  var showExpenseDialog by remember { mutableStateOf(false) }
  var initialEntryMode by remember { mutableStateOf(ExpenseEntryMode.INDIVIDUAL) }
  var editingExpense by remember { mutableStateOf<ExpenseEntry?>(null) }
  var pendingVoid by remember { mutableStateOf<ExpenseEntry?>(null) }
  var showCategoryDialog by remember { mutableStateOf(false) }
  var showRecurringDialog by remember { mutableStateOf(false) }

  val activeExpenses = remember(expenses, scopeFilter, showVoided) {
    expenses.filter {
      (showVoided || safeEnum(it.recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE) &&
        (scopeFilter == null || safeEnum(it.expenseScope, ExpenseScope.BUSINESS) == scopeFilter)
    }
  }
  val bizTotal = remember(expenses) {
    expenses.filter { safeEnum(it.recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE && safeEnum(it.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.BUSINESS }
      .sumOf { it.amountPaise }
  }
  val personalTotal = remember(expenses) {
    expenses.filter { safeEnum(it.recordStatus, RecordStatus.ACTIVE) == RecordStatus.ACTIVE && safeEnum(it.expenseScope, ExpenseScope.BUSINESS) == ExpenseScope.PERSONAL }
      .sumOf { it.amountPaise }
  }
  val categorySummary = remember(activeExpenses) { AccountingEngine.computeCategoryExpenseSummary(activeExpenses) }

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
          Text("Expense Management", style = MaterialTheme.typography.headlineSmall)
          Text(
            "Business ${CurrencyUtils.formatPaise(bizTotal)} • Personal ${CurrencyUtils.formatPaise(personalTotal)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(
          onClick = {
            editingExpense = null
            initialEntryMode = ExpenseEntryMode.INDIVIDUAL
            showExpenseDialog = true
          },
          modifier = Modifier.testTag("add_expense_btn"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Add")
        }
      }
    }

    item {
      Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
          editingExpense = null
          initialEntryMode = ExpenseEntryMode.DAILY_TOTAL
          showExpenseDialog = true
        }) { Text("Quick Daily Total") }
        OutlinedButton(onClick = { showCategoryDialog = true }) { Text("New Category") }
        OutlinedButton(onClick = { showRecurringDialog = true }) {
          Icon(Icons.Outlined.EventRepeat, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("New Recurring")
        }
      }
    }

    item {
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("History") })
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Categories") })
        Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Recurring") })
      }
    }

    when (selectedTab) {
      0 -> {
        item {
          Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = scopeFilter == null, onClick = { scopeFilter = null }, label = { Text("All") })
            FilterChip(selected = scopeFilter == ExpenseScope.BUSINESS, onClick = { scopeFilter = ExpenseScope.BUSINESS }, label = { Text("Business") })
            FilterChip(selected = scopeFilter == ExpenseScope.PERSONAL, onClick = { scopeFilter = ExpenseScope.PERSONAL }, label = { Text("Personal") })
            FilterChip(selected = showVoided, onClick = { showVoided = !showVoided }, label = { Text("Show Voided") })
          }
        }
        if (activeExpenses.isEmpty()) {
          item {
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
              EmptyStateView(
                title = "No expenses recorded",
                message = "Track business and personal expenses separately for accurate net profit.",
              )
            }
          }
        } else {
          items(activeExpenses, key = { it.id }) { ex ->
            val scope = safeEnum(ex.expenseScope, ExpenseScope.BUSINESS)
            val isVoid = safeEnum(ex.recordStatus, RecordStatus.ACTIVE) == RecordStatus.VOIDED
            LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(ex.expenseName, style = MaterialTheme.typography.titleSmall)
                    if (isVoid) StatusPill("Voided", BmsTheme.colors.debit, BmsTheme.colors.debitBg)
                    StatusPill(
                      text = scope.label,
                      textColor = if (scope == ExpenseScope.BUSINESS) MaterialTheme.colorScheme.primary else BmsTheme.colors.info,
                      bgColor = if (scope == ExpenseScope.BUSINESS) MaterialTheme.colorScheme.primaryContainer else BmsTheme.colors.infoBg,
                    )
                    if (ex.entryMode == ExpenseEntryMode.DAILY_TOTAL.name) {
                      StatusPill("Daily Total", BmsTheme.colors.pending, BmsTheme.colors.pendingBg)
                    }
                  }
                  Text(
                    "${DateUtils.formatDisplayDate(ex.dateKey, dateFormat)} • ${ex.categoryNameSnapshot}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  if (isVoid && ex.voidReason.isNotBlank()) {
                    Text(
                      text = "Void reason: ${ex.voidReason}",
                      style = MaterialTheme.typography.labelSmall,
                      color = BmsTheme.colors.debit,
                    )
                  }
                  Spacer(Modifier.height(4.dp))
                  PaymentModeBadge(safeEnum(ex.paymentMode, PaymentMode.CASH))
                }
                Column(horizontalAlignment = Alignment.End) {
                  AmountText(paise = ex.amountPaise, color = if (isVoid) MaterialTheme.colorScheme.onSurfaceVariant else BmsTheme.colors.debit)
                  if (!isVoid) {
                    Row {
                      IconButton(onClick = { editingExpense = ex; showExpenseDialog = true }) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit expense", modifier = Modifier.size(18.dp))
                      }
                      IconButton(onClick = { pendingVoid = ex }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Void expense", tint = BmsTheme.colors.debit, modifier = Modifier.size(18.dp))
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      1 -> {
        items(categorySummary, key = { it.categoryId }) { cat ->
          LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Column {
                Text(cat.categoryName, style = MaterialTheme.typography.titleSmall)
                Text("${cat.scope.label} • ${cat.entryCount} entries", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              AmountText(paise = cat.totalPaise, color = BmsTheme.colors.debit)
            }
          }
        }
        items(categories.filter { c -> categorySummary.none { it.categoryId == c.id } }, key = { "empty_${it.id}" }) { cat ->
          LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text(cat.name, style = MaterialTheme.typography.titleSmall)
              StatusPill(safeEnum(cat.expenseScope, ExpenseScope.BUSINESS).label, MaterialTheme.colorScheme.onSurfaceVariant, BmsTheme.colors.subtleSurface)
            }
          }
        }
      }

      2 -> {
        if (recurringExpenses.isEmpty()) {
          item {
            LedgerCard(modifier = Modifier.fillMaxWidth()) {
              EmptyStateView(
                title = "No recurring expenses",
                message = "Configure monthly rent, EMI, or electricity bills to post cleanly without duplicates.",
                actionLabel = "Add Recurring",
                onAction = { showRecurringDialog = true },
              )
            }
          }
        } else {
          val currentMonth = DateUtils.currentMonthKey()
          items(recurringExpenses, key = { it.id }) { rec ->
            val alreadyPosted = rec.lastPostedPeriodKey == currentMonth
            LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(rec.expenseName, style = MaterialTheme.typography.titleSmall)
                  Text(
                    "${rec.categoryNameSnapshot} • ${rec.frequency} (Day ${rec.dayOfMonth}) • ${CurrencyUtils.formatPaise(rec.amountPaise)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    if (alreadyPosted) "Posted for $currentMonth" else "Pending for $currentMonth",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (alreadyPosted) BmsTheme.colors.credit else BmsTheme.colors.pending,
                  )
                }
                Button(
                  onClick = { onPostRecurring(rec, currentMonth, DateUtils.todayDateKey()) },
                  enabled = !alreadyPosted,
                ) {
                  Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(if (alreadyPosted) "Posted" else "Post")
                }
              }
            }
          }
        }
      }
    }
  }

  if (showExpenseDialog) {
    ExpenseEditorDialog(
      existing = editingExpense,
      initialMode = initialEntryMode,
      categories = categories,
      defaultPaymentMode = defaultPaymentMode,
      onDismiss = { showExpenseDialog = false },
      onSave = { ex -> onSaveExpense(ex) { showExpenseDialog = false } },
    )
  }

  if (showCategoryDialog) {
    CategoryEditorDialog(
      onDismiss = { showCategoryDialog = false },
      onSave = { cat -> onSaveCategory(cat) { showCategoryDialog = false } },
    )
  }

  if (showRecurringDialog) {
    RecurringEditorDialog(
      categories = categories,
      defaultPaymentMode = defaultPaymentMode,
      onDismiss = { showRecurringDialog = false },
      onSave = { rec -> onSaveRecurring(rec) { showRecurringDialog = false } },
    )
  }

  pendingVoid?.let { ex ->
    ConfirmReasonDialog(
      title = "Void Expense",
      message = "Void ${ex.expenseName} (${CurrencyUtils.formatPaise(ex.amountPaise)}) on ${ex.dateKey}?",
      confirmLabel = "Void",
      requireReason = true,
      onDismiss = { pendingVoid = null },
      onConfirm = { reason ->
        onVoidExpense(ex, reason)
        pendingVoid = null
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseEditorDialog(
  existing: ExpenseEntry?,
  initialMode: ExpenseEntryMode,
  categories: List<ExpenseCategory>,
  defaultPaymentMode: PaymentMode,
  onDismiss: () -> Unit,
  onSave: (ExpenseEntry) -> Unit,
) {
  val mode = safeEnum(existing?.entryMode, initialMode)
  var dateKey by remember { mutableStateOf(existing?.dateKey ?: DateUtils.todayDateKey()) }
  var selectedCat by remember {
    mutableStateOf(
      categories.firstOrNull { it.id == existing?.categoryId } ?: categories.firstOrNull()
    )
  }
  var name by remember {
    mutableStateOf(
      existing?.expenseName ?: if (mode == ExpenseEntryMode.DAILY_TOTAL) "Daily Total Expenses" else ""
    )
  }
  var amountText by remember { mutableStateOf(existing?.let { CurrencyUtils.paiseToInputString(it.amountPaise) }.orEmpty()) }
  var scope by remember {
    mutableStateOf(safeEnum(existing?.expenseScope ?: selectedCat?.expenseScope, ExpenseScope.BUSINESS))
  }
  var paymentMode by remember { mutableStateOf(safeEnum(existing?.paymentMode, defaultPaymentMode)) }
  var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
  var catExpanded by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        when {
          existing != null -> "Edit Expense"
          mode == ExpenseEntryMode.DAILY_TOTAL -> "Quick Daily Total Expense"
          else -> "Add Expense"
        }
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = dateKey, onValueChange = { dateKey = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
          OutlinedTextField(
            value = selectedCat?.name ?: "Select Category",
            onValueChange = {},
            readOnly = true,
            label = { Text("Category") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
          )
          ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
            categories.forEach { c ->
              DropdownMenuItem(
                text = { Text("${c.name} (${safeEnum(c.expenseScope, ExpenseScope.BUSINESS).label})") },
                onClick = {
                  selectedCat = c
                  scope = safeEnum(c.expenseScope, ExpenseScope.BUSINESS)
                  catExpanded = false
                },
              )
            }
          }
        }
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Expense Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
          value = amountText,
          onValueChange = { amountText = it },
          label = { Text("Amount (₹) *") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ExpenseScope.entries.forEach { s ->
            FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(s.label) })
          }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PaymentMode.entries.forEach { pm ->
            FilterChip(selected = paymentMode == pm, onClick = { paymentMode = pm }, label = { Text(pm.label) })
          }
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (error != null) Text(error.orEmpty(), color = BmsTheme.colors.debit, style = MaterialTheme.typography.bodySmall)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    confirmButton = {
      Button(onClick = {
        val paise = CurrencyUtils.parseRupeesToPaise(amountText)
        if (!DateUtils.isValidDateKey(dateKey.trim())) { error = "Invalid date format."; return@Button }
        if (name.isBlank()) { error = "Expense name is required."; return@Button }
        if (paise == null || paise <= 0L) { error = "Enter an amount greater than 0."; return@Button }
        onSave(
          ExpenseEntry(
            id = existing?.id.orEmpty(),
            dateKey = dateKey.trim(),
            timeKey = existing?.timeKey ?: DateUtils.currentTimeKey(),
            monthKey = DateUtils.monthKeyFromDateKey(dateKey.trim()),
            categoryId = selectedCat?.id ?: "cat_other",
            categoryNameSnapshot = selectedCat?.name ?: "Other Expenses",
            expenseName = name.trim(),
            amountPaise = paise,
            paymentMode = paymentMode.name,
            expenseScope = scope.name,
            entryMode = mode.name,
            notes = notes.trim(),
          )
        )
      }) { Text("Save") }
    },
  )
}

@Composable
private fun CategoryEditorDialog(
  onDismiss: () -> Unit,
  onSave: (ExpenseCategory) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var scope by remember { mutableStateOf(ExpenseScope.BUSINESS) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("New Expense Category") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Category Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ExpenseScope.entries.forEach { s ->
            FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(s.label) })
          }
        }
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    confirmButton = {
      Button(
        onClick = { onSave(ExpenseCategory(name = name.trim(), expenseScope = scope.name, activeStatus = true)) },
        enabled = name.isNotBlank(),
      ) { Text("Save") }
    },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringEditorDialog(
  categories: List<ExpenseCategory>,
  defaultPaymentMode: PaymentMode,
  onDismiss: () -> Unit,
  onSave: (RecurringExpense) -> Unit,
) {
  var name by remember { mutableStateOf("") }
  var amountText by remember { mutableStateOf("") }
  var dayText by remember { mutableStateOf("1") }
  var selectedCat by remember { mutableStateOf(categories.firstOrNull()) }
  var scope by remember { mutableStateOf(ExpenseScope.BUSINESS) }
  var paymentMode by remember { mutableStateOf(defaultPaymentMode) }
  var catExpanded by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Add Recurring Expense") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (e.g., Shop Rent)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
          OutlinedTextField(
            value = selectedCat?.name ?: "Select Category",
            onValueChange = {},
            readOnly = true,
            label = { Text("Category") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
          )
          ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
            categories.forEach { c ->
              DropdownMenuItem(text = { Text(c.name) }, onClick = { selectedCat = c; catExpanded = false })
            }
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = it },
            label = { Text("Amount (₹)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = dayText,
            onValueChange = { if (it.length <= 2) dayText = it },
            label = { Text("Day (1-31)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.6f),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ExpenseScope.entries.forEach { s -> FilterChip(selected = scope == s, onClick = { scope = s }, label = { Text(s.label) }) }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PaymentMode.entries.forEach { pm -> FilterChip(selected = paymentMode == pm, onClick = { paymentMode = pm }, label = { Text(pm.label) }) }
        }
        if (error != null) Text(error.orEmpty(), color = BmsTheme.colors.debit, style = MaterialTheme.typography.bodySmall)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    confirmButton = {
      Button(onClick = {
        val amt = CurrencyUtils.parseRupeesToPaise(amountText)
        val day = dayText.toLongOrNull()?.coerceIn(1L, 31L) ?: 1L
        if (name.isBlank() || amt == null || amt <= 0L) { error = "Provide valid name and positive amount."; return@Button }
        onSave(
          RecurringExpense(
            expenseName = name.trim(),
            categoryId = selectedCat?.id ?: "cat_other",
            categoryNameSnapshot = selectedCat?.name ?: "Other Expenses",
            amountPaise = amt,
            paymentMode = paymentMode.name,
            expenseScope = scope.name,
            frequency = RecurringFrequency.MONTHLY.name,
            dayOfMonth = day,
            autoConfirm = false,
            activeStatus = true,
          )
        )
      }) { Text("Save") }
    },
  )
}
