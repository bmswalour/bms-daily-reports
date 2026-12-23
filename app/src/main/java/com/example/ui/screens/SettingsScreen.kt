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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.PinLockManager
import com.example.domain.BusinessSettings
import com.example.domain.CurrencyUtils
import com.example.domain.LayoutDensity
import com.example.domain.PaymentMode
import com.example.domain.PrimaryColorKey
import com.example.domain.ReportBalanceMode
import com.example.domain.ThemeMode
import com.example.domain.safeEnum
import com.example.ui.components.LedgerCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BmsTheme

@Composable
fun SettingsScreen(
  settings: BusinessSettings,
  userEmail: String,
  onSaveSettings: (BusinessSettings, String) -> Unit,
  onLockNow: () -> Unit,
  onSignOut: () -> Unit,
) {
  var appName by remember(settings) { mutableStateOf(settings.appName) }
  var businessName by remember(settings) { mutableStateOf(settings.businessName) }
  var businessAddress by remember(settings) { mutableStateOf(settings.businessAddress) }
  var contactNumber by remember(settings) { mutableStateOf(settings.contactNumber) }
  var dateFormat by remember(settings) { mutableStateOf(settings.dateFormat) }
  var financialYear by remember(settings) { mutableStateOf(settings.financialYear) }
  val reportMode = ReportBalanceMode.MODE_B
  var openingText by remember(settings) { mutableStateOf(CurrencyUtils.paiseToInputString(settings.defaultOpeningBalancePaise)) }
  var defaultPayMode by remember(settings) { mutableStateOf(safeEnum(settings.defaultPaymentMode, PaymentMode.CASH)) }
  var themeMode by remember(settings) { mutableStateOf(safeEnum(settings.themeMode, ThemeMode.LIGHT)) }
  var primaryColor by remember(settings) { mutableStateOf(safeEnum(settings.primaryColorKey, PrimaryColorKey.NAVY)) }
  var density by remember(settings) { mutableStateOf(safeEnum(settings.layoutDensity, LayoutDensity.COMFORTABLE)) }
  var pinEnabled by remember(settings) { mutableStateOf(settings.pinEnabled) }
  var newPin by remember { mutableStateOf("") }
  var pinError by remember { mutableStateOf<String?>(null) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Column(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        // General Business Profile
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("General Business Profile")
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("Application Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(value = businessName, onValueChange = { businessName = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(value = businessAddress, onValueChange = { businessAddress = it }, label = { Text("Business Address") }, modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = contactNumber, onValueChange = { contactNumber = it }, label = { Text("Contact Number") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = financialYear, onValueChange = { financialYear = it }, label = { Text("Financial Year") }, singleLine = true, modifier = Modifier.weight(0.7f))
          }
          Spacer(Modifier.height(10.dp))
          Text("Date Format", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("dd MMM yyyy", "dd/MM/yyyy", "yyyy-MM-dd").forEach { fmt ->
              FilterChip(selected = dateFormat == fmt, onClick = { dateFormat = fmt }, label = { Text(fmt) })
            }
          }
        }

        // Appearance
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("Appearance")
          Spacer(Modifier.height(10.dp))
          Text("Theme", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { t -> FilterChip(selected = themeMode == t, onClick = { themeMode = t }, label = { Text(t.label) }) }
          }
          Spacer(Modifier.height(8.dp))
          Text("Primary Colour", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryColorKey.entries.forEach { p -> FilterChip(selected = primaryColor == p, onClick = { primaryColor = p }, label = { Text(p.label) }) }
          }
          Spacer(Modifier.height(8.dp))
          Text("Layout Density", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LayoutDensity.entries.forEach { d -> FilterChip(selected = density == d, onClick = { density = d }, label = { Text(d.label) }) }
          }
        }

        // Accounting Defaults
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("Accounting Settings")
          Spacer(Modifier.height(10.dp))
          Text("Balance Formula", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(4.dp))
          Text(
            ReportBalanceMode.MODE_B.formula,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            "Principal moves between Cash and Bank/UPI without counting as profit. Personal expenses reduce balances but not Net Profit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = openingText,
            onValueChange = { openingText = it },
            label = { Text("Default Opening Balance (₹ INR)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          Text("Default Payment Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaymentMode.entries.forEach { pm -> FilterChip(selected = defaultPayMode == pm, onClick = { defaultPayMode = pm }, label = { Text(pm.label) }) }
          }
        }

        // Security & PIN Lock
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          SectionHeader("Account & Session Security")
          Spacer(Modifier.height(8.dp))
          Text("Signed in as: ${userEmail.ifBlank { "Google Account" }}", style = MaterialTheme.typography.bodyMedium)
          Spacer(Modifier.height(10.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Enable App PIN Lock", style = MaterialTheme.typography.titleSmall)
              Text("Require a 4–6 digit PIN to open your ledger", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = pinEnabled, onCheckedChange = { pinEnabled = it })
          }
          if (pinEnabled) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
              value = newPin,
              onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { newPin = it; pinError = null } },
              label = { Text(if (settings.pinHash.isNotBlank()) "Change PIN (leave blank to keep)" else "Set 4–6 digit PIN *") },
              singleLine = true,
              visualTransformation = PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
              isError = pinError != null,
              supportingText = pinError?.let { msg -> { Text(msg) } },
              modifier = Modifier.fillMaxWidth(),
            )
          }
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (settings.pinEnabled && settings.pinHash.isNotBlank()) {
              OutlinedButton(onClick = onLockNow) { Text("Lock Session Now") }
            }
            Button(
              onClick = onSignOut,
              colors = ButtonDefaults.buttonColors(containerColor = BmsTheme.colors.debit, contentColor = Color.White),
            ) {
              Text("Sign Out")
            }
          }
        }

        // Save All Button
        Button(
          onClick = {
            val openPaise = CurrencyUtils.parseRupeesToPaise(openingText, allowNegative = true) ?: 0L
            val resolvedHash = when {
              !pinEnabled -> ""
              newPin.isNotBlank() -> {
                if (!PinLockManager.isValidPinFormat(newPin)) {
                  pinError = "PIN must be 4 to 6 digits."
                  return@Button
                }
                PinLockManager.hashPin(newPin)
              }
              settings.pinHash.isNotBlank() -> settings.pinHash
              else -> {
                pinError = "Please enter a 4–6 digit PIN."
                return@Button
              }
            }
            pinError = null
            onSaveSettings(
              settings.copy(
                appName = appName.trim().ifBlank { "BMS Daily REPORT" },
                businessName = businessName.trim().ifBlank { "My Business" },
                businessAddress = businessAddress.trim(),
                contactNumber = contactNumber.trim(),
                currencyCode = "INR",
                dateFormat = dateFormat,
                financialYear = financialYear.trim().ifBlank { "2026-27" },
                defaultReportMode = reportMode.name,
                defaultOpeningBalancePaise = openPaise,
                defaultPaymentMode = defaultPayMode.name,
                themeMode = themeMode.name,
                primaryColorKey = primaryColor.name,
                layoutDensity = density.name,
                pinEnabled = pinEnabled,
                pinHash = resolvedHash,
              ),
              "Settings saved and synced.",
            )
            newPin = ""
          },
          modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
          Text("Save All Settings")
        }
        Spacer(Modifier.height(16.dp))
      }
    }
  }
}
