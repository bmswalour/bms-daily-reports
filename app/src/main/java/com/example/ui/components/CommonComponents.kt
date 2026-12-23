package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.AccountingEngine
import com.example.domain.CurrencyUtils
import com.example.domain.DateRangeFilter
import com.example.domain.PaymentMode
import com.example.ui.theme.AmountLargeStyle
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.BmsTheme

@Composable
fun LedgerCard(
  modifier: Modifier = Modifier,
  padding: Dp = 16.dp,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(20.dp)
  val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
  Surface(
    modifier = modifier
      .shadow(
        elevation = if (BmsTheme.colors.isDark) 0.dp else 6.dp,
        shape = shape,
        ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
      )
      .then(
        if (BmsTheme.colors.isDark) Modifier.border(1.dp, BmsTheme.colors.border, shape)
        else Modifier,
      )
      .clip(shape)
      .then(clickMod),
    shape = shape,
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 0.dp,
  ) {
    Column(
      modifier = Modifier.padding(padding),
      content = content,
    )
  }
}

@Composable
fun KpiMetricTile(
  label: String,
  amountPaise: Long? = null,
  rawValue: String? = null,
  subtitle: String? = null,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
  icon: ImageVector? = null,
  iconTint: Color = MaterialTheme.colorScheme.primary,
  iconBg: Color = MaterialTheme.colorScheme.primaryContainer,
  modifier: Modifier = Modifier,
) {
  LedgerCard(modifier = modifier, padding = 14.dp) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (icon != null) {
        Box(
          modifier = Modifier
            .size(28.dp)
            .background(iconBg, MaterialTheme.shapes.small),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = rawValue ?: CurrencyUtils.formatPaise(amountPaise ?: 0L),
      style = AmountLargeStyle,
      color = valueColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (!subtitle.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun AmountText(
  paise: Long,
  modifier: Modifier = Modifier,
  style: TextStyle = AmountMediumStyle,
  color: Color = MaterialTheme.colorScheme.onSurface,
  showPlus: Boolean = false,
) {
  Text(
    text = CurrencyUtils.formatPaise(paise, showPlus = showPlus),
    style = style,
    color = color,
    modifier = modifier,
    maxLines = 1,
  )
}

@Composable
fun StatusPill(
  text: String,
  textColor: Color,
  bgColor: Color,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .background(bgColor, RoundedCornerShape(4.dp))
      .padding(horizontal = 8.dp, vertical = 3.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = textColor,
      maxLines = 1,
    )
  }
}

@Composable
fun PaymentModeBadge(mode: PaymentMode, modifier: Modifier = Modifier) {
  val (fg, bg) = when (mode) {
    PaymentMode.CASH -> BmsTheme.colors.credit to BmsTheme.colors.creditBg
    PaymentMode.UPI -> BmsTheme.colors.info to BmsTheme.colors.infoBg
    PaymentMode.BANK -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
    PaymentMode.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant to BmsTheme.colors.subtleSurface
  }
  StatusPill(text = mode.label, textColor = fg, bgColor = bg, modifier = modifier)
}

@Composable
fun SyncStatusBadge(
  isOnline: Boolean,
  hasPendingWrites: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val isSynced = isOnline && !hasPendingWrites
  val fg = if (isSynced) BmsTheme.colors.credit else BmsTheme.colors.pending
  val bg = if (isSynced) BmsTheme.colors.creditBg else BmsTheme.colors.pendingBg
  val label = when {
    !isOnline && hasPendingWrites -> "Offline • Saved"
    !isOnline -> "Offline"
    hasPendingWrites -> "Syncing…"
    else -> "Synced"
  }
  Row(
    modifier = modifier
      .background(bg, RoundedCornerShape(20.dp))
      .padding(horizontal = 10.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Icon(
      imageVector = if (isSynced) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
      contentDescription = label,
      tint = fg,
      modifier = Modifier.size(14.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
      color = fg,
    )
  }
}

@Composable
fun EmptyStateView(
  title: String,
  message: String,
  icon: ImageVector = Icons.Outlined.Inbox,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(
      modifier = Modifier
        .size(48.dp)
        .background(BmsTheme.colors.subtleSurface, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
      )
    }
    Spacer(modifier = Modifier.height(12.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    if (actionLabel != null && onAction != null) {
      Spacer(modifier = Modifier.height(16.dp))
      Button(onClick = onAction) {
        Text(actionLabel)
      }
    }
  }
}

@Composable
fun LoadingStateView(message: String = "Loading accounting records...") {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(32.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(32.dp))
      Spacer(modifier = Modifier.height(12.dp))
      Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

@Composable
fun ErrorStateView(message: String) {
  LedgerCard(modifier = Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = BmsTheme.colors.debit)
      Text(message, style = MaterialTheme.typography.bodyMedium, color = BmsTheme.colors.debit)
    }
  }
}

@Composable
fun DateRangeFilterBar(
  selected: DateRangeFilter,
  onSelect: (DateRangeFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    DateRangeFilter.entries.forEach { filter ->
      FilterChip(
        selected = selected == filter,
        onClick = { onSelect(filter) },
        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = MaterialTheme.colorScheme.primary,
          selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
      )
    }
  }
}

@Composable
fun IncomeExpenseChart(
  series: List<AccountingEngine.DailySeriesPoint>,
  modifier: Modifier = Modifier,
) {
  val creditColor = BmsTheme.colors.credit
  val debitColor = BmsTheme.colors.debit
  val gridColor = BmsTheme.colors.border
  val maxVal = remember(series) {
    series.maxOfOrNull { maxOf(it.incomePaise, it.expensePaise) }?.coerceAtLeast(100L) ?: 100L
  }

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ChartLegendDot(creditColor, "Income")
      ChartLegendDot(debitColor, "Business Expense")
    }
    Spacer(modifier = Modifier.height(12.dp))
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(160.dp),
    ) {
      val w = size.width
      val h = size.height
      // 3 crisp hairline horizontal grid lines
      for (i in 0..2) {
        val y = h * (i / 2f) * 0.92f + 4f
        drawLine(
          color = gridColor,
          start = Offset(0f, y),
          end = Offset(w, y),
          strokeWidth = 1.dp.toPx(),
        )
      }
      if (series.isEmpty()) return@Canvas
      val count = series.size
      val groupWidth = w / count
      val barWidth = (groupWidth * 0.3f).coerceIn(6.dp.toPx(), 24.dp.toPx())
      val gap = 3.dp.toPx()
      val bottomY = h - 4f
      val usableH = (h - 14f).coerceAtLeast(20f)

      series.forEachIndexed { idx, pt ->
        val center = groupWidth * idx + groupWidth / 2f
        val incH = (pt.incomePaise.toFloat() / maxVal.toFloat()) * usableH
        val expH = (pt.expensePaise.toFloat() / maxVal.toFloat()) * usableH
        if (pt.incomePaise > 0) {
          drawRoundRect(
            color = creditColor,
            topLeft = Offset(center - barWidth - gap / 2f, bottomY - incH.coerceAtLeast(4f)),
            size = Size(barWidth, incH.coerceAtLeast(4f)),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
        }
        if (pt.expensePaise > 0) {
          drawRoundRect(
            color = debitColor,
            topLeft = Offset(center + gap / 2f, bottomY - expH.coerceAtLeast(4f)),
            size = Size(barWidth, expH.coerceAtLeast(4f)),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
          )
        }
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      val shown = if (series.size <= 6) series else listOf(series.first(), series[series.size / 2], series.last())
      shown.forEach {
        Text(
          text = it.label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
fun ConfirmReasonDialog(
  title: String,
  message: String,
  confirmLabel: String,
  reasonLabel: String = "Reason (recorded in audit log)",
  isDestructive: Boolean = true,
  requireReason: Boolean = false,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var reason by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text(reasonLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(reason.trim()) },
        enabled = !requireReason || reason.isNotBlank(),
        colors = if (isDestructive) {
          ButtonDefaults.buttonColors(containerColor = BmsTheme.colors.debit, contentColor = Color.White)
        } else {
          ButtonDefaults.buttonColors()
        },
      ) {
        Text(confirmLabel)
      }
    },
  )
}

@Composable
fun SectionHeader(
  title: String,
  subtitle: String? = null,
  action: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
      if (!subtitle.isNullOrBlank()) {
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
    if (action != null) {
      Spacer(modifier = Modifier.width(8.dp))
      action()
    }
  }
}

@Composable
fun KeyValueRow(
  label: String,
  value: String,
  valueColor: Color = MaterialTheme.colorScheme.onSurface,
  useMono: Boolean = true,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = value,
      style = if (useMono) AmountMediumStyle else MaterialTheme.typography.titleSmall,
      color = valueColor,
    )
  }
}
