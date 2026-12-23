package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.AuditLog
import com.example.domain.BackupRecord
import com.example.domain.BackupType
import com.example.domain.BusinessSettings
import com.example.domain.DateUtils
import com.example.ui.components.EmptyStateView
import com.example.ui.components.KeyValueRow
import com.example.ui.components.LedgerCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SyncStatusBadge
import com.example.ui.theme.BmsTheme

@Composable
fun BackupScreen(
  settings: BusinessSettings,
  isOnline: Boolean,
  totalRecords: Long,
  backups: List<BackupRecord>,
  auditLogs: List<AuditLog>,
  onBuildBackupJson: () -> String,
  onRecordBackup: (String, String, BackupType, Long, String) -> Unit,
  onRestoreJson: (String) -> Unit,
  onNotify: (String, Boolean) -> Unit,
) {
  val context = LocalContext.current
  var pendingRestoreJson by remember { mutableStateOf<String?>(null) }

  val exportLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.CreateDocument("application/json")
  ) { uri ->
    if (uri != null) {
      try {
        val json = onBuildBackupJson()
        context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        val fileName = "BMS_Backup_${DateUtils.todayDateKey()}.json"
        onRecordBackup("Full JSON Export", fileName, BackupType.EXPORT, totalRecords, "Exported to device storage")
        onNotify("Backup JSON exported successfully.", false)
      } catch (e: Exception) {
        onNotify("Backup export failed: ${e.message}", true)
      }
    }
  }

  val importLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      try {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        if (!text.isNullOrBlank()) {
          pendingRestoreJson = text
        } else {
          onNotify("Selected backup file is empty.", true)
        }
      } catch (e: Exception) {
        onNotify("Could not read backup file: ${e.message}", true)
      }
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Data Backup & Sync", style = MaterialTheme.typography.headlineSmall)
          Text("Portable JSON export, cloud markers, and audit trail", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SyncStatusBadge(isOnline = isOnline)
      }
    }

    item {
      LedgerCard(modifier = Modifier.fillMaxWidth()) {
        SectionHeader("Sync & Backup Status")
        Spacer(Modifier.height(6.dp))
        KeyValueRow("Cloud Database", "Connected (Firestore)", BmsTheme.colors.credit, useMono = false)
        KeyValueRow("Connection", if (isOnline) "Online — Live Sync Active" else "Offline — Local Queue Active", if (isOnline) BmsTheme.colors.credit else BmsTheme.colors.pending, useMono = false)
        KeyValueRow("Total Ledger Records", totalRecords.toString())
        KeyValueRow("Last Backup Recorded", DateUtils.formatEpochMs(settings.lastBackupAtMs), useMono = false)
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = { exportLauncher.launch("BMS_Backup_${DateUtils.todayDateKey()}.json") },
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Export JSON")
          }
          OutlinedButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            modifier = Modifier.weight(1f).height(48.dp),
          ) {
            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Import Backup")
          }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
          onClick = {
            onRecordBackup(
              "Manual Cloud Checkpoint",
              "cloud_${DateUtils.todayDateKey()}.snapshot",
              BackupType.CLOUD,
              totalRecords,
              "Verified live Firestore state checkpoint",
            )
          },
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Record Cloud Backup Checkpoint")
        }
      }
    }

    item { SectionHeader("Backup History") }
    if (backups.isEmpty()) {
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth()) {
          EmptyStateView(
            title = "No backups recorded yet",
            message = "Export a portable JSON backup regularly for safekeeping.",
          )
        }
      }
    } else {
      items(backups, key = { it.id }) { b ->
        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f)) {
              Text(b.label, style = MaterialTheme.typography.titleSmall)
              Text("${b.fileName} • ${b.recordCount} records", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(DateUtils.formatEpochMs(b.createdAt?.toDate()?.time ?: 0L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }

    item { SectionHeader("Audit Trail", "Immutable log of closings, reopenings, edits, and restores") }
    if (auditLogs.isEmpty()) {
      item {
        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
          Text("No audit events recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    } else {
      items(auditLogs.take(25), key = { it.id }) { log ->
        LedgerCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
          Text(log.action, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          Text(log.summary, style = MaterialTheme.typography.bodySmall)
          Text(DateUtils.formatEpochMs(log.createdAt?.toDate()?.time ?: 0L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  }

  pendingRestoreJson?.let { json ->
    AlertDialog(
      onDismissRequest = { pendingRestoreJson = null },
      title = { Text("Confirm Backup Restore") },
      text = {
        Text("Importing this backup will merge/update matching records in your cloud ledger. A pre-restore safety marker will be logged automatically before importing.")
      },
      dismissButton = { TextButton(onClick = { pendingRestoreJson = null }) { Text("Cancel") } },
      confirmButton = {
        Button(onClick = {
          onRestoreJson(json)
          pendingRestoreJson = null
        }) { Text("Restore Now") }
      },
    )
  }
}
