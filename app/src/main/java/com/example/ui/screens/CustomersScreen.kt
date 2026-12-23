package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.AccountingEngine
import com.example.domain.CurrencyUtils
import com.example.domain.CustomerRecord
import com.example.domain.DateUtils
import com.example.domain.TransactionEntry
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LedgerCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.BmsTheme

@Composable
fun CustomersScreen(
  customers: List<CustomerRecord>,
  transactions: List<TransactionEntry>,
  dateFormat: String,
  onSaveCustomer: (CustomerRecord, () -> Unit) -> Unit,
) {
  var searchQuery by remember { mutableStateOf("") }
  var showDialog by remember { mutableStateOf(false) }
  var editing by remember { mutableStateOf<CustomerRecord?>(null) }

  val summaries = remember(customers, transactions) {
    AccountingEngine.computeCustomerSummaries(customers, transactions)
  }
  val filtered = remember(summaries, searchQuery) {
    val q = searchQuery.trim().lowercase()
    summaries.filter {
      q.isEmpty() || it.name.lowercase().contains(q) || it.mobileNumber.contains(q)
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
          Text("Customers", style = MaterialTheme.typography.headlineSmall)
          Text(
            "Lightweight optional history • ${summaries.size} customers",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Button(onClick = { editing = null; showDialog = true }) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text("Add")
        }
      }
    }

    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Search customer name or mobile") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }

    if (filtered.isEmpty()) {
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          EmptyStateView(
            title = "No customers yet",
            message = "Customer details are optional on quick entries. Any named transaction or directory record appears here automatically.",
          )
        }
      }
    } else {
      items(filtered, key = { it.key }) { c ->
        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(c.name, style = MaterialTheme.typography.titleSmall)
                if (c.pendingPaise > 0L) {
                  StatusPill("Due ${CurrencyUtils.formatPaise(c.pendingPaise)}", BmsTheme.colors.pending, BmsTheme.colors.pendingBg)
                }
              }
              Text(
                buildString {
                  if (c.mobileNumber.isNotBlank()) append("${c.mobileNumber} • ")
                  append("${c.totalTransactions} txn")
                  if (c.lastTransactionDate.isNotBlank()) append(" • Last: ${DateUtils.formatDisplayDate(c.lastTransactionDate, dateFormat)}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                "Charges: ${CurrencyUtils.formatPaise(c.totalServiceChargesPaise)} • Income: ${CurrencyUtils.formatPaise(c.totalBusinessIncomePaise)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (c.customerId.isNotBlank()) {
              IconButton(onClick = {
                editing = CustomerRecord(id = c.customerId, name = c.name, mobileNumber = c.mobileNumber, notes = c.notes)
                showDialog = true
              }) {
                Icon(Icons.Outlined.Edit, contentDescription = "Edit customer", modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }
    }
  }

  if (showDialog) {
    var name by remember { mutableStateOf(editing?.name.orEmpty()) }
    var mobile by remember { mutableStateOf(editing?.mobileNumber.orEmpty()) }
    var notes by remember { mutableStateOf(editing?.notes.orEmpty()) }
    AlertDialog(
      onDismissRequest = { showDialog = false },
      title = { Text(if (editing == null) "Add Customer" else "Edit Customer") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(
            value = mobile,
            onValueChange = { if (it.length <= 15) mobile = it },
            label = { Text("Mobile Number") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
        }
      },
      dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } },
      confirmButton = {
        Button(
          onClick = {
            onSaveCustomer(
              CustomerRecord(id = editing?.id.orEmpty(), name = name.trim(), mobileNumber = mobile.trim(), notes = notes.trim())
            ) { showDialog = false }
          },
          enabled = name.isNotBlank(),
        ) { Text("Save") }
      },
    )
  }
}
