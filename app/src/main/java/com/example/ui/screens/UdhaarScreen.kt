package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CurrencyUtils
import com.example.domain.DateUtils
import com.example.domain.PaymentMode
import com.example.domain.TransactionEntry
import com.example.reminders.UdhaarCustomerSummary
import com.example.reminders.UdhaarReminderHelper
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LedgerCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmountLargeStyle
import com.example.ui.theme.BmsTheme

@Composable
fun UdhaarScreen(
  transactions: List<TransactionEntry>,
  shopName: String,
  dateFormat: String,
  onCollectPayment: (TransactionEntry, Long, PaymentMode, String, String, String, () -> Unit) -> Unit,
  onNotify: (String, Boolean) -> Unit,
) {
  val context = LocalContext.current
  var searchQuery by remember { mutableStateOf("") }
  var collectingTx by remember { mutableStateOf<TransactionEntry?>(null) }
  var hasNotificationPermission by remember {
    mutableStateOf(UdhaarReminderHelper.isNotificationPermissionGranted(context))
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasNotificationPermission = granted
    if (granted) {
      UdhaarReminderHelper.scheduleDaily10AmReminder(context)
      onNotify("Daily 10:00 AM Udhaar reminder enabled.", false)
    } else {
      onNotify("Notification permission denied. You can enable alerts anytime.", true)
    }
  }

  LaunchedEffect(hasNotificationPermission) {
    if (hasNotificationPermission) {
      UdhaarReminderHelper.scheduleDaily10AmReminder(context)
    }
  }

  val summaries = remember(transactions) {
    UdhaarReminderHelper.buildUdhaarSummaries(transactions)
  }
  val filtered = remember(summaries, searchQuery) {
    val q = searchQuery.trim().lowercase()
    summaries.filter {
      q.isEmpty() ||
        it.customerName.lowercase().contains(q) ||
        it.mobileNumber.contains(q)
    }
  }
  val totalUdhaarPaise = remember(summaries) { summaries.sumOf { it.totalDuePaise } }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Summary & Daily 10 AM Reminder Status Card
    item {
      LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Total Pending Udhaar",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(Modifier.height(2.dp))
              Text(
                text = CurrencyUtils.formatPaise(totalUdhaarPaise),
                style = AmountLargeStyle.copy(fontWeight = FontWeight.Bold),
                color = BmsTheme.colors.pending,
              )
            }
            StatusPill(
              text = "${summaries.size} customer${if (summaries.size == 1) "" else "s"}",
              textColor = BmsTheme.colors.pending,
              bgColor = BmsTheme.colors.pendingBg,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                imageVector = if (hasNotificationPermission) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                contentDescription = null,
                tint = if (hasNotificationPermission) BmsTheme.colors.credit else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = if (hasNotificationPermission) {
                  "Daily 10:00 AM alert active"
                } else {
                  "Enable daily 10:00 AM alerts"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              OutlinedButton(
                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                modifier = Modifier.testTag("udhaar_enable_alerts_btn"),
              ) {
                Text("Allow")
              }
            }
          }
        }
      }
    }

    // Search
    item {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Search customer name or mobile") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("udhaar_search_input"),
      )
    }

    if (filtered.isEmpty()) {
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          EmptyStateView(
            title = "All clear — no pending Udhaar",
            message = if (searchQuery.isNotBlank()) {
              "No customers match \"$searchQuery\"."
            } else {
              "When you save an Udhaar or partial payment entry, customers appear here oldest first."
            },
          )
        }
      }
    } else {
      item {
        Text(
          text = "Oldest pending first",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      items(filtered, key = { it.key }) { item ->
        UdhaarCustomerCard(
          summary = item,
          dateFormat = dateFormat,
          onWhatsAppClick = {
            val uri = UdhaarReminderHelper.buildWhatsAppReminderUri(
              customerName = item.customerName,
              mobileNumber = item.mobileNumber,
              amountPaise = item.totalDuePaise,
              oldestDateKey = item.oldestDateKey,
              shopName = shopName,
              dateFormat = dateFormat,
            )
            if (uri == null) {
              onNotify("Add a valid 10-digit mobile number to send a WhatsApp reminder.", true)
            } else {
              try {
                val intent = Intent(Intent.ACTION_VIEW, uri)
                context.startActivity(intent)
              } catch (_: ActivityNotFoundException) {
                onNotify("WhatsApp or a browser is not available on this device.", true)
              }
            }
          },
          onCollectClick = {
            collectingTx = item.entries.firstOrNull()
          },
        )
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
  }

  val targetTx = collectingTx
  if (targetTx != null) {
    CollectPaymentDialog(
      tx = targetTx,
      onDismiss = { collectingTx = null },
      onConfirm = { amountPaise, mode, dateKey, timeKey, notes ->
        onCollectPayment(targetTx, amountPaise, mode, dateKey, timeKey, notes) {
          collectingTx = null
        }
      },
    )
  }
}

@Composable
private fun UdhaarCustomerCard(
  summary: UdhaarCustomerSummary,
  dateFormat: String,
  onWhatsAppClick: () -> Unit,
  onCollectClick: () -> Unit,
) {
  val hasMobile = summary.mobileNumber.length == 10
  LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = summary.customerName,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = buildString {
              if (hasMobile) append("+91 ${summary.mobileNumber}") else append("No mobile")
              append(" • Since ${DateUtils.formatDisplayDate(summary.oldestDateKey, dateFormat)}")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "${summary.entries.size} pending entr${if (summary.entries.size == 1) "y" else "ies"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.width(8.dp))
        Text(
          text = CurrencyUtils.formatPaise(summary.totalDuePaise),
          style = AmountLargeStyle.copy(fontWeight = FontWeight.Bold),
          color = BmsTheme.colors.pending,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onWhatsAppClick,
          enabled = hasMobile,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("udhaar_whatsapp_btn_${summary.key}"),
          shape = RoundedCornerShape(14.dp),
          colors = ButtonDefaults.buttonColors(
            containerColor = BmsTheme.colors.credit,
            contentColor = Color.White,
          ),
        ) {
          Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("WhatsApp", maxLines = 1)
        }
        OutlinedButton(
          onClick = onCollectClick,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("udhaar_collect_btn_${summary.key}"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Collect", maxLines = 1)
        }
      }
    }
  }
}
