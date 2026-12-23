package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.PrimaryColorKey
import com.example.domain.ThemeMode

@Immutable
data class BmsSemanticColors(
  val credit: Color,
  val creditBg: Color,
  val debit: Color,
  val debitBg: Color,
  val pending: Color,
  val pendingBg: Color,
  val info: Color,
  val infoBg: Color,
  val border: Color,
  val subtleSurface: Color,
  val sidebarBg: Color,
  val sidebarText: Color,
  val sidebarActiveBg: Color,
  val sidebarMuted: Color,
  val gradientStart: Color,
  val gradientEnd: Color,
  val pinkAccent: Color,
  val pinkBg: Color,
  val isDark: Boolean,
)

private val LightSemanticColors = BmsSemanticColors(
  credit = CreditGreenLight,
  creditBg = CreditGreenBgLight,
  debit = DebitRedLight,
  debitBg = DebitRedBgLight,
  pending = PendingAmberLight,
  pendingBg = PendingAmberBgLight,
  info = InfoBlueLight,
  infoBg = InfoBlueBgLight,
  border = BorderLight,
  subtleSurface = SurfaceMutedLight,
  sidebarBg = BmsPurplePrimary,
  sidebarText = Color(0xFFFFFFFF),
  sidebarActiveBg = Color(0xFF7754A2),
  sidebarMuted = Color(0xFFEADFF7),
  gradientStart = BmsPurplePrimary,
  gradientEnd = BmsPinkAccent,
  pinkAccent = BmsPinkAccent,
  pinkBg = BmsPinkContainer,
  isDark = false,
)

private val DarkSemanticColors = BmsSemanticColors(
  credit = CreditGreenDark,
  creditBg = CreditGreenBgDark.copy(alpha = 0.45f),
  debit = DebitRedDark,
  debitBg = DebitRedBgDark.copy(alpha = 0.45f),
  pending = PendingAmberDark,
  pendingBg = PendingAmberBgDark.copy(alpha = 0.45f),
  info = InfoBlueDark,
  infoBg = InfoBlueBgDark.copy(alpha = 0.45f),
  border = BorderDark,
  subtleSurface = SurfaceMutedDark,
  sidebarBg = Color(0xFF151022),
  sidebarText = Color(0xFFF5F2FA),
  sidebarActiveBg = Color(0xFF2B2142),
  sidebarMuted = Color(0xFFB4A5CE),
  gradientStart = BmsPurpleDark,
  gradientEnd = Color(0xFFB85C8B),
  pinkAccent = BmsPinkAccent,
  pinkBg = Color(0xFF472035),
  isDark = true,
)

val LocalBmsColors = staticCompositionLocalOf { LightSemanticColors }

val BmsShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(20.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun BmsDailyReportTheme(
  themeMode: ThemeMode = ThemeMode.LIGHT,
  primaryColorKey: PrimaryColorKey = PrimaryColorKey.NAVY,
  content: @Composable () -> Unit,
) {
  val useDark = when (themeMode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

  val (primaryLight, containerLight) = when (primaryColorKey) {
    PrimaryColorKey.NAVY -> BmsPurplePrimary to BmsPurpleContainer
    PrimaryColorKey.SLATE -> BmsSlatePrimary to BmsSlateContainer
    PrimaryColorKey.INDIGO -> BmsIndigoPrimary to BmsIndigoContainer
    PrimaryColorKey.TEAL -> BmsTealPrimary to BmsTealContainer
  }

  val colorScheme = if (useDark) {
    darkColorScheme(
      primary = when (primaryColorKey) {
        PrimaryColorKey.NAVY -> Color(0xFFB89AE0)
        PrimaryColorKey.SLATE -> Color(0xFF94A3B8)
        PrimaryColorKey.INDIGO -> Color(0xFF9FA8F6)
        PrimaryColorKey.TEAL -> Color(0xFF4FD1C5)
      },
      onPrimary = Color(0xFF231338),
      primaryContainer = Color(0xFF392954),
      onPrimaryContainer = Color(0xFFF2ECF9),
      secondary = BmsPinkAccent,
      onSecondary = Color(0xFF3E1228),
      secondaryContainer = Color(0xFF4A2337),
      onSecondaryContainer = Color(0xFFFCECF3),
      background = BackgroundDark,
      onBackground = TextPrimaryDark,
      surface = SurfaceDark,
      onSurface = TextPrimaryDark,
      surfaceVariant = SurfaceMutedDark,
      onSurfaceVariant = TextSecondaryDark,
      outline = BorderDark,
      outlineVariant = BorderDark.copy(alpha = 0.7f),
      error = DebitRedDark,
      onError = Color(0xFF450A18),
    )
  } else {
    lightColorScheme(
      primary = primaryLight,
      onPrimary = Color.White,
      primaryContainer = containerLight,
      onPrimaryContainer = BmsOnPurpleContainer,
      secondary = BmsPinkAccent,
      onSecondary = Color.White,
      secondaryContainer = BmsPinkContainer,
      onSecondaryContainer = BmsOnPinkContainer,
      background = BackgroundLight,
      onBackground = TextPrimaryLight,
      surface = SurfaceWhite,
      onSurface = TextPrimaryLight,
      surfaceVariant = SurfaceMutedLight,
      onSurfaceVariant = TextSecondaryLight,
      outline = BorderLight,
      outlineVariant = BorderLight.copy(alpha = 0.8f),
      error = DebitRedLight,
      onError = Color.White,
    )
  }

  val semantics = if (useDark) DarkSemanticColors else LightSemanticColors.copy(
    sidebarBg = primaryLight,
    sidebarActiveBg = primaryLight.copy(
      red = (primaryLight.red * 0.82f).coerceAtLeast(0f),
      green = (primaryLight.green * 0.82f).coerceAtLeast(0f),
      blue = (primaryLight.blue * 0.82f).coerceAtLeast(0f),
    ),
  )

  CompositionLocalProvider(LocalBmsColors provides semantics) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = BmsTypography,
      shapes = BmsShapes,
      content = content,
    )
  }
}

object BmsTheme {
  val colors: BmsSemanticColors
    @Composable get() = LocalBmsColors.current
}
