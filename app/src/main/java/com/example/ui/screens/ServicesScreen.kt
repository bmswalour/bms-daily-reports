package com.example.ui.screens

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ToggleOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.domain.ServiceItem
import com.example.domain.TransactionEntry
import com.example.ui.components.AmountText
import com.example.ui.components.ConfirmReasonDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LedgerCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.BmsTheme

@Composable
fun ServicesScreen(
  services: List<ServiceItem>,
  transactions: List<TransactionEntry>,
  onSaveService: (ServiceItem, () -> Unit) -> Unit,
  onToggleActive: (String, Boolean) -> Unit,
  onDeleteOrArchive: (String, Boolean) -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) }
  var searchQuery by remember { mutableStateOf("") }
  var showDialog by remember { mutableStateOf(false) }
  var editingService by remember { mutableStateOf<ServiceItem?>(null) }
  var pendingDelete by remember { mutableStateOf<ServiceItem?>(null) }

  val performance = remember(transactions) { AccountingEngine.computeServicePerformance(transactions) }
  val txCountByService = remember(performance) { performance.associate { it.serviceId to it.transactionCount } }

  val filteredServices = remember(services, searchQuery) {
    val q = searchQuery.trim().lowercase()
    services.filter {
      q.isEmpty() || it.name.lowercase().contains(q) || it.category.lowercase().contains(q)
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
          Text("Service Catalogue", style = MaterialTheme.typography.headlineSmall)
          Text(
            "${services.count { it.activeStatus }} active • ${services.size} total services",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(
          onClick = {
            editingService = null
            showDialog = true
          },
          modifier = Modifier.testTag("add_service_button"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Add Service")
        }
      }
    }

    item {
      PrimaryTabRow(selectedTabIndex = selectedTab) {
        Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Catalogue") })
        Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Performance") })
      }
    }

    if (selectedTab == 0) {
      item {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("Search services or categories") },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      if (filteredServices.isEmpty()) {
        item {
          LedgerCard(modifier = Modifier.fillMaxWidth()) {
            EmptyStateView(
              title = "No matching services",
              message = "Add unlimited custom services with default charges and income.",
            )
          }
        }
      } else {
        items(filteredServices, key = { it.id }) { svc ->
          val usedCount = txCountByService[svc.id] ?: 0
          LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(svc.name, style = MaterialTheme.typography.titleSmall)
                  StatusPill(
                    text = if (svc.activeStatus) "Active" else "Disabled",
                    textColor = if (svc.activeStatus) BmsTheme.colors.credit else MaterialTheme.colorScheme.onSurfaceVariant,
                    bgColor = if (svc.activeStatus) BmsTheme.colors.creditBg else BmsTheme.colors.subtleSurface,
                  )
                }
                Text(
                  "${svc.category} • Charge: ${CurrencyUtils.formatPaise(svc.defaultChargePaise)} • Income: ${CurrencyUtils.formatPaise(svc.defaultIncomePaise)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (usedCount > 0) {
                  Text("$usedCount historical transaction(s)", style = MaterialTheme.typography.labelSmall, color = BmsTheme.colors.info)
                }
              }
              Row {
                IconButton(onClick = { editingService = svc; showDialog = true }) {
                  Icon(Icons.Outlined.Edit, contentDescription = "Edit service", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onToggleActive(svc.id, !svc.activeStatus) }) {
                  Icon(
                    imageVector = if (svc.activeStatus) Icons.Outlined.ToggleOff else Icons.Outlined.Restore,
                    contentDescription = if (svc.activeStatus) "Disable service" else "Restore service",
                    modifier = Modifier.size(20.dp),
                  )
                }
                IconButton(onClick = { pendingDelete = svc }) {
                  Icon(Icons.Outlined.DeleteOutline, contentDescription = "Archive or delete service", tint = BmsTheme.colors.debit, modifier = Modifier.size(18.dp))
                }
              }
            }
          }
        }
      }
    } else {
      if (performance.isEmpty()) {
        item {
          LedgerCard(modifier = Modifier.fillMaxWidth()) {
            EmptyStateView(
              title = "No service reports yet",
              message = "Service-wise transactions and recognized income will appear once entries are recorded.",
            )
          }
        }
      } else {
        items(performance, key = { it.serviceId }) { perf ->
          LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(perf.serviceName, style = MaterialTheme.typography.titleSmall)
                Text(
                  "${perf.category} • ${perf.transactionCount} txn • Principal: ${CurrencyUtils.formatPaise(perf.totalPrincipalPaise)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              AmountText(paise = perf.totalIncomePaise, color = BmsTheme.colors.credit)
            }
          }
        }
      }
    }
  }

  if (showDialog) {
    ServiceEditorDialog(
      existing = editingService,
      onDismiss = { showDialog = false },
      onSave = { svc ->
        onSaveService(svc) { showDialog = false }
      },
    )
  }

  pendingDelete?.let { svc ->
    val usedCount = txCountByService[svc.id] ?: 0
    ConfirmReasonDialog(
      title = if (usedCount > 0) "Archive Service" else "Delete Service",
      message = if (usedCount > 0) {
        "${svc.name} is used in $usedCount historical record(s). To protect financial integrity, it will be disabled/archived instead of permanently deleted."
      } else {
        "Delete unused service ${svc.name} from the catalogue?"
      },
      confirmLabel = if (usedCount > 0) "Archive" else "Delete",
      reasonLabel = "Notes (optional)",
      onDismiss = { pendingDelete = null },
      onConfirm = {
        onDeleteOrArchive(svc.id, usedCount > 0)
        pendingDelete = null
      },
    )
  }
}

@Composable
private fun ServiceEditorDialog(
  existing: ServiceItem?,
  onDismiss: () -> Unit,
  onSave: (ServiceItem) -> Unit,
) {
  var name by remember { mutableStateOf(existing?.name.orEmpty()) }
  var category by remember { mutableStateOf(existing?.category ?: "General") }
  var chargeText by remember { mutableStateOf(existing?.let { CurrencyUtils.paiseToInputString(it.defaultChargePaise) }.orEmpty()) }
  var incomeText by remember { mutableStateOf(existing?.let { CurrencyUtils.paiseToInputString(it.defaultIncomePaise) }.orEmpty()) }
  var description by remember { mutableStateOf(existing?.description.orEmpty()) }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) "Add Service" else "Edit Service") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = chargeText,
            onValueChange = { chargeText = it },
            label = { Text("Default Charge (₹)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = incomeText,
            onValueChange = { incomeText = it },
            label = { Text("Default Income (₹)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
        if (error != null) Text(error.orEmpty(), color = BmsTheme.colors.debit, style = MaterialTheme.typography.bodySmall)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    confirmButton = {
      Button(onClick = {
        val c = CurrencyUtils.parseRupeesToPaise(chargeText)
        val inc = CurrencyUtils.parseRupeesToPaise(incomeText)
        if (name.isBlank()) { error = "Service name is required."; return@Button }
        if (c == null || inc == null) { error = "Enter valid non-negative INR amounts."; return@Button }
        onSave(
          ServiceItem(
            id = existing?.id.orEmpty(),
            name = name.trim(),
            category = category.trim().ifBlank { "General" },
            defaultChargePaise = c,
            defaultIncomePaise = inc,
            description = description.trim(),
            activeStatus = existing?.activeStatus ?: true,
            archived = existing?.archived ?: false,
          )
        )
      }) { Text("Save") }
    },
  )
}
