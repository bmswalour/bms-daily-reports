package com.example.ui.state

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.MiscellaneousServices
import androidx.compose.material.icons.outlined.MoneyOff
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppRoute(
  val title: String,
  val shortLabel: String,
  val icon: ImageVector,
  val group: String,
) {
  DASHBOARD("Dashboard", "Home", Icons.Outlined.Dashboard, "Overview"),
  NEW_ENTRY("New Entry", "Entry", Icons.Outlined.AddCircleOutline, "Overview"),
  TRANSACTIONS("All Transactions", "Ledger", Icons.AutoMirrored.Outlined.ReceiptLong, "Overview"),
  SERVICES("Service Catalogue", "Services", Icons.Outlined.MiscellaneousServices, "Operations"),
  EXPENSES("Expense Management", "Expenses", Icons.Outlined.MoneyOff, "Operations"),
  DAILY_CLOSING("Daily Closing", "Closing", Icons.Outlined.EventAvailable, "Operations"),
  MONTHLY_REPORTS("Monthly Reports", "Reports", Icons.Outlined.Assessment, "Reports"),
  SHORT_REPORTS("Short Reports", "Summary", Icons.Outlined.Description, "Reports"),
  CUSTOMERS("Customers", "Customers", Icons.Outlined.PeopleOutline, "Records"),
  UDHAAR("Udhaar Reminders", "Udhaar", Icons.Outlined.AccountBalanceWallet, "Records"),
  ACCOUNTS("Accounts & Balances", "Accounts", Icons.Outlined.AccountBalance, "Records"),
  BACKUP("Data Backup", "Backup", Icons.Outlined.CloudUpload, "System"),
  SETTINGS("Settings", "Settings", Icons.Outlined.Settings, "System"),
}
