package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.LedgerRepository
import com.example.data.NetworkMonitor
import com.example.domain.BusinessSettings
import com.example.domain.PrimaryColorKey
import com.example.domain.ThemeMode
import com.example.domain.safeEnum
import com.example.reminders.UdhaarReminderHelper
import com.example.ui.AppShell
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.PinLockOverlay
import com.example.ui.auth.signOutSafely
import com.example.ui.state.MainViewModel
import com.example.ui.state.UiState
import com.example.ui.theme.BmsDailyReportTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
  private val pendingRouteState = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    pendingRouteState.value = intent?.getStringExtra(UdhaarReminderHelper.EXTRA_OPEN_ROUTE)
    enableEdgeToEdge()
    setContent {
      val openRoute by pendingRouteState
      AppRoot(
        openRouteSignal = openRoute,
        onOpenRouteConsumed = { pendingRouteState.value = null },
      )
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    pendingRouteState.value = intent.getStringExtra(UdhaarReminderHelper.EXTRA_OPEN_ROUTE)
  }
}

@Composable
private fun AppRoot(
  openRouteSignal: String?,
  onOpenRouteConsumed: () -> Unit,
) {
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    BmsDailyReportTheme {
      AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    }
  } else {
    val uid = user.uid
    val displayName = user.displayName.orEmpty().ifBlank { user.email?.substringBefore("@").orEmpty() }
    val email = user.email.orEmpty()
    key(uid) {
      val vm: MainViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
            MainViewModel(
              repository = LedgerRepository(app.applicationContext),
              networkMonitor = NetworkMonitor(app.applicationContext),
              currentUserId = uid,
              userDisplayName = displayName,
              userEmail = email,
            )
          }
        },
      )
      AuthenticatedApp(
        viewModel = vm,
        userEmail = email,
        openRouteSignal = openRouteSignal,
        onOpenRouteConsumed = onOpenRouteConsumed,
      )
    }
  }
}

@Composable
private fun AuthenticatedApp(
  viewModel: MainViewModel,
  userEmail: String,
  openRouteSignal: String?,
  onOpenRouteConsumed: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
  val unlocked by viewModel.isSessionUnlocked.collectAsStateWithLifecycle()
  val settings = (settingsState as? UiState.Success)?.data ?: BusinessSettings()

  val themeMode = safeEnum(settings.themeMode, ThemeMode.LIGHT)
  val primaryColor = safeEnum(settings.primaryColorKey, PrimaryColorKey.NAVY)

  val handleSignOut: () -> Unit = {
    signOutSafely(credentialManager, scope)
  }

  BmsDailyReportTheme(themeMode = themeMode, primaryColorKey = primaryColor) {
    if (!unlocked && settings.pinEnabled && settings.pinHash.isNotBlank()) {
      PinLockOverlay(
        businessName = settings.businessName,
        pinHash = settings.pinHash,
        onUnlock = viewModel::unlockSession,
        onSignOut = handleSignOut,
      )
    } else {
      AppShell(
        viewModel = viewModel,
        userEmail = userEmail,
        openRouteSignal = openRouteSignal,
        onOpenRouteConsumed = onOpenRouteConsumed,
        onSignOut = handleSignOut,
      )
    }
  }
}
