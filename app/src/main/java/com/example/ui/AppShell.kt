package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.reminders.UdhaarReminderHelper
import com.example.domain.BusinessSettings
import com.example.domain.PaymentMode
import com.example.domain.safeEnum
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SyncStatusBadge
import com.example.ui.screens.AccountsScreen
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DailyClosingScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.MonthlyReportsScreen
import com.example.ui.screens.NewEntryScreen
import com.example.ui.screens.QuickEntryScreen
import com.example.ui.screens.ServicesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShortReportsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.UdhaarScreen
import com.example.ui.state.AppRoute
import com.example.ui.state.MainViewModel
import com.example.ui.state.UiState
import com.example.ui.theme.BmsTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(
  viewModel: MainViewModel,
  userEmail: String,
  openRouteSignal: String? = null,
  onOpenRouteConsumed: () -> Unit = {},
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
  val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
  val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()
  val servicesState by viewModel.servicesState.collectAsStateWithLifecycle()
  val txState by viewModel.transactionsState.collectAsStateWithLifecycle()
  val collectionsState by viewModel.paymentCollectionsState.collectAsStateWithLifecycle()
  val exState by viewModel.expensesState.collectAsStateWithLifecycle()
  val catState by viewModel.categoriesState.collectAsStateWithLifecycle()
  val custState by viewModel.customersState.collectAsStateWithLifecycle()
  val closingsState by viewModel.closingsState.collectAsStateWithLifecycle()
  val openingState by viewModel.openingBalancesState.collectAsStateWithLifecycle()
  val recState by viewModel.recurringExpensesState.collectAsStateWithLifecycle()
  val auditState by viewModel.auditLogsState.collectAsStateWithLifecycle()
  val backupsState by viewModel.backupsState.collectAsStateWithLifecycle()

  val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
  val searchQuery by viewModel.globalSearchQuery.collectAsStateWithLifecycle()
  val dashFilter by viewModel.dashboardFilter.collectAsStateWithLifecycle()
  val customStart by viewModel.customStartDate.collectAsStateWithLifecycle()
  val customEnd by viewModel.customEndDate.collectAsStateWithLifecycle()
  val selectedMonth by viewModel.selectedMonthKey.collectAsStateWithLifecycle()
  val closingDate by viewModel.selectedClosingDate.collectAsStateWithLifecycle()
  val editingTx by viewModel.editingTransaction.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(viewModel) {
    viewModel.events.collect { ev ->
      snackbarHostState.showSnackbar(ev.message)
    }
  }

  val backstack = remember { mutableStateListOf(AppRoute.DASHBOARD) }
  val currentRoute = backstack.last()
  var showMoreSheet by remember { mutableStateOf(false) }
  var showMobileSearch by remember { mutableStateOf(false) }
  var showQuickEntry by remember { mutableStateOf(false) }

  fun navigateTo(route: AppRoute) {
    showQuickEntry = false
    if (route != AppRoute.NEW_ENTRY) viewModel.startEditingTransaction(null)
    if (currentRoute != route) {
      if (route == AppRoute.DASHBOARD) {
        backstack.clear()
        backstack.add(AppRoute.DASHBOARD)
      } else {
        backstack.remove(route)
        backstack.add(route)
      }
    }
    showMoreSheet = false
  }

  BackHandler(enabled = showQuickEntry || backstack.size > 1) {
    if (showQuickEntry) {
      showQuickEntry = false
    } else {
      if (backstack.last() == AppRoute.NEW_ENTRY) viewModel.startEditingTransaction(null)
      backstack.removeAt(backstack.lastIndex)
    }
  }

  val settings = (settingsState as? UiState.Success)?.data ?: BusinessSettings()
  val services = (servicesState as? UiState.Success)?.data.orEmpty()
  val transactions = (txState as? UiState.Success)?.data.orEmpty()
  val paymentCollections = (collectionsState as? UiState.Success)?.data.orEmpty()
  val expenses = (exState as? UiState.Success)?.data.orEmpty()
  val categories = (catState as? UiState.Success)?.data.orEmpty()
  val customers = (custState as? UiState.Success)?.data.orEmpty()
  val closings = (closingsState as? UiState.Success)?.data.orEmpty()
  val openingBalances = (openingState as? UiState.Success)?.data.orEmpty()
  val recurring = (recState as? UiState.Success)?.data.orEmpty()
  val audits = (auditState as? UiState.Success)?.data.orEmpty()
  val backups = (backupsState as? UiState.Success)?.data.orEmpty()

  val isInitialLoading = settingsState is UiState.Loading && txState is UiState.Loading
  val fatalError = (txState as? UiState.Error)?.message ?: (exState as? UiState.Error)?.message

  // Keep local cached summary updated for daily 10 AM WorkManager notification
  LaunchedEffect(transactions, settings.businessName) {
    UdhaarReminderHelper.updateCachedSummary(context, transactions, settings.businessName)
    if (UdhaarReminderHelper.isNotificationPermissionGranted(context)) {
      UdhaarReminderHelper.scheduleDaily10AmReminder(context)
    }
  }

  // Deep link from daily 10 AM Udhaar notification tap
  LaunchedEffect(openRouteSignal) {
    if (openRouteSignal == UdhaarReminderHelper.ROUTE_UDHAAR) {
      navigateTo(AppRoute.UDHAAR)
      onOpenRouteConsumed()
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val isDesktop = maxWidth >= 840.dp

    if (isDesktop) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .windowInsetsPadding(WindowInsets.statusBars)
          .windowInsetsPadding(WindowInsets.navigationBars),
      ) {
        // Fixed Left Sidebar
        DesktopSidebar(
          appName = settings.appName,
          businessName = settings.businessName,
          currentRoute = currentRoute,
          onSelectRoute = ::navigateTo,
        )

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
          // Professional Top Header
          TopAppHeader(
            title = currentRoute.title,
            searchQuery = searchQuery,
            onSearchChange = {
              viewModel.setGlobalSearchQuery(it)
              if (it.isNotBlank() && currentRoute != AppRoute.TRANSACTIONS) {
                navigateTo(AppRoute.TRANSACTIONS)
              }
            },
            isOnline = isOnline,
            hasPendingWrites = hasPendingWrites,
            showLock = settings.pinEnabled && settings.pinHash.isNotBlank(),
            onLock = { viewModel.lockSession() },
            userEmail = userEmail,
            onQuickEntry = { showQuickEntry = true },
            onOpenSettings = { navigateTo(AppRoute.SETTINGS) },
          )
          HorizontalDivider(color = BmsTheme.colors.border)

          Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
          ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
              when {
                isInitialLoading -> LoadingStateView()
                fatalError != null -> Box(Modifier.padding(16.dp)) { ErrorStateView(fatalError) }
                showQuickEntry -> QuickEntryScreen(
                  services = services,
                  transactions = transactions,
                  defaultPaymentMode = safeEnum(settings.defaultPaymentMode, PaymentMode.CASH),
                  isSaving = isSaving,
                  isDateClosed = viewModel::isDateClosed,
                  onSaveQuickEntry = viewModel::saveQuickTransaction,
                  onUndoEntry = { saved -> viewModel.voidTransaction(saved, "Undone from Quick Entry") },
                  onOpenServices = { navigateTo(AppRoute.SERVICES) },
                  onClose = { showQuickEntry = false },
                )
                else -> RouteContent(
                  route = currentRoute,
                  settings = settings,
                  services = services,
                  transactions = transactions,
                  paymentCollections = paymentCollections,
                  expenses = expenses,
                  categories = categories,
                  customers = customers,
                  closings = closings,
                  openingBalances = openingBalances,
                  recurring = recurring,
                  audits = audits,
                  backups = backups,
                  isOnline = isOnline,
                  isSaving = isSaving,
                  userEmail = userEmail,
                  searchQuery = searchQuery,
                  dashFilter = dashFilter,
                  customStart = customStart,
                  customEnd = customEnd,
                  selectedMonth = selectedMonth,
                  closingDate = closingDate,
                  editingTx = editingTx,
                  viewModel = viewModel,
                  onNavigate = ::navigateTo,
                  onSignOut = onSignOut,
                )
              }
            }
          }
        }
      }
    } else {
      // Mobile Layout: Compact top header + bottom navigation + More drawer
      Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
          ) {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(56.dp)
                  .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                  IconButton(onClick = { showMoreSheet = true }, modifier = Modifier.testTag("mobile_menu_btn")) {
                    Icon(Icons.Outlined.Menu, contentDescription = "All modules")
                  }
                  Image(
                    painter = painterResource(R.drawable.ic_bms_logo_fg),
                    contentDescription = "Business logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                      .size(34.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .background(Color.White)
                      .padding(2.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Column {
                    Text(
                      text = if (currentRoute == AppRoute.DASHBOARD) settings.appName else currentRoute.title,
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (currentRoute == AppRoute.DASHBOARD) {
                      Text(
                        text = settings.businessName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                      )
                    }
                  }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                  SyncStatusBadge(isOnline = isOnline, hasPendingWrites = hasPendingWrites)
                  IconButton(onClick = { showMobileSearch = !showMobileSearch }) {
                    Icon(
                      imageVector = if (showMobileSearch) Icons.Outlined.Close else Icons.Outlined.Search,
                      contentDescription = "Search",
                    )
                  }
                }
              }
              if (showMobileSearch) {
                OutlinedTextField(
                  value = searchQuery,
                  onValueChange = {
                    viewModel.setGlobalSearchQuery(it)
                    if (it.isNotBlank() && currentRoute != AppRoute.TRANSACTIONS) {
                      navigateTo(AppRoute.TRANSACTIONS)
                    }
                  },
                  placeholder = { Text("Search transactions...") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
              }
              HorizontalDivider(color = BmsTheme.colors.border)
            }
          }
        },
        bottomBar = {
          Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier
              .fillMaxWidth()
              .shadow(
                elevation = 8.dp,
                ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
              ),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(68.dp)
                .padding(horizontal = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceAround,
            ) {
              BottomBarTab(
                route = AppRoute.DASHBOARD,
                selected = !showQuickEntry && currentRoute == AppRoute.DASHBOARD,
                onClick = { navigateTo(AppRoute.DASHBOARD) },
                modifier = Modifier.weight(1f),
              )
              BottomBarTab(
                route = AppRoute.TRANSACTIONS,
                selected = !showQuickEntry && currentRoute == AppRoute.TRANSACTIONS,
                onClick = { navigateTo(AppRoute.TRANSACTIONS) },
                modifier = Modifier.weight(1f),
              )

              // Centre + button for Quick Entry
              Box(
                modifier = Modifier
                  .padding(horizontal = 4.dp)
                  .size(54.dp)
                  .shadow(
                    elevation = 8.dp,
                    shape = CircleShape,
                    ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                    spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                  )
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primary)
                  .clickable { showQuickEntry = true }
                  .testTag("bottom_bar_quick_add_btn"),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Outlined.Add,
                  contentDescription = "Quick Entry",
                  tint = Color.White,
                  modifier = Modifier.size(28.dp),
                )
              }

              BottomBarTab(
                route = AppRoute.EXPENSES,
                selected = !showQuickEntry && currentRoute == AppRoute.EXPENSES,
                onClick = { navigateTo(AppRoute.EXPENSES) },
                modifier = Modifier.weight(1f),
              )
              BottomBarTab(
                route = AppRoute.MONTHLY_REPORTS,
                selected = !showQuickEntry && currentRoute == AppRoute.MONTHLY_REPORTS,
                onClick = { navigateTo(AppRoute.MONTHLY_REPORTS) },
                modifier = Modifier.weight(1f),
              )
            }
          }
        },
      ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          when {
            isInitialLoading -> LoadingStateView()
            fatalError != null -> Box(Modifier.padding(16.dp)) { ErrorStateView(fatalError) }
            showQuickEntry -> QuickEntryScreen(
              services = services,
              transactions = transactions,
              defaultPaymentMode = safeEnum(settings.defaultPaymentMode, PaymentMode.CASH),
              isSaving = isSaving,
              isDateClosed = viewModel::isDateClosed,
              onSaveQuickEntry = viewModel::saveQuickTransaction,
              onUndoEntry = { saved -> viewModel.voidTransaction(saved, "Undone from Quick Entry") },
              onOpenServices = { navigateTo(AppRoute.SERVICES) },
              onClose = { showQuickEntry = false },
            )
            else -> RouteContent(
              route = currentRoute,
              settings = settings,
              services = services,
              transactions = transactions,
              paymentCollections = paymentCollections,
              expenses = expenses,
              categories = categories,
              customers = customers,
              closings = closings,
              openingBalances = openingBalances,
              recurring = recurring,
              audits = audits,
              backups = backups,
              isOnline = isOnline,
              isSaving = isSaving,
              userEmail = userEmail,
              searchQuery = searchQuery,
              dashFilter = dashFilter,
              customStart = customStart,
              customEnd = customEnd,
              selectedMonth = selectedMonth,
              closingDate = closingDate,
              editingTx = editingTx,
              viewModel = viewModel,
              onNavigate = ::navigateTo,
              onSignOut = onSignOut,
            )
          }
        }
      }

      if (showMoreSheet) {
        ModalBottomSheet(onDismissRequest = { showMoreSheet = false }) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp)
              .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(settings.appName, style = MaterialTheme.typography.titleLarge)
            Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = BmsTheme.colors.border)
            Spacer(Modifier.height(8.dp))
            AppRoute.entries.forEach { route ->
              val selected = currentRoute == route
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(MaterialTheme.shapes.small)
                  .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                  .clickable { navigateTo(route) }
                  .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  route.icon,
                  contentDescription = null,
                  tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = route.title,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                  color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DesktopSidebar(
  appName: String,
  businessName: String,
  currentRoute: AppRoute,
  onSelectRoute: (AppRoute) -> Unit,
) {
  Column(
    modifier = Modifier
      .width(240.dp)
      .fillMaxHeight()
      .background(BmsTheme.colors.sidebarBg)
      .verticalScroll(rememberScrollState())
      .padding(vertical = 18.dp, horizontal = 12.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Image(
        painter = painterResource(R.drawable.ic_bms_logo_fg),
        contentDescription = "BMS logo",
        contentScale = ContentScale.Fit,
        modifier = Modifier
          .size(38.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(Color.White)
          .padding(3.dp),
      )
      Column {
        Text(appName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = BmsTheme.colors.sidebarText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(businessName, style = MaterialTheme.typography.labelSmall, color = BmsTheme.colors.sidebarMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }

    Spacer(Modifier.height(16.dp))
    val grouped = remember { AppRoute.entries.groupBy { it.group } }
    grouped.forEach { (group, routes) ->
      Text(
        text = group.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = BmsTheme.colors.sidebarMuted,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      )
      routes.forEach { route ->
        val selected = currentRoute == route
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) BmsTheme.colors.sidebarActiveBg else Color.Transparent)
            .clickable { onSelectRoute(route) }
            .padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            route.icon,
            contentDescription = null,
            tint = if (selected) BmsTheme.colors.sidebarText else BmsTheme.colors.sidebarMuted,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = route.title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) BmsTheme.colors.sidebarText else BmsTheme.colors.sidebarMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Spacer(Modifier.height(8.dp))
    }
  }
}

@Composable
private fun BottomBarTab(
  route: AppRoute,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val fg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
  Column(
    modifier = modifier
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Box(
      modifier = Modifier
        .clip(RoundedCornerShape(12.dp))
        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
        .padding(horizontal = 12.dp, vertical = 4.dp),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = route.icon,
        contentDescription = route.title,
        tint = fg,
        modifier = Modifier.size(22.dp),
      )
    }
    Text(
      text = route.shortLabel,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
      color = fg,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun TopAppHeader(
  title: String,
  searchQuery: String,
  onSearchChange: (String) -> Unit,
  isOnline: Boolean,
  hasPendingWrites: Boolean,
  showLock: Boolean,
  onLock: () -> Unit,
  userEmail: String,
  onQuickEntry: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(64.dp)
      .background(MaterialTheme.colorScheme.surface)
      .padding(horizontal = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(title, style = MaterialTheme.typography.titleLarge)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Button(
        onClick = onQuickEntry,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.testTag("desktop_quick_entry_btn"),
      ) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Quick Entry")
      }
      OutlinedTextField(
        value = searchQuery,
        onValueChange = onSearchChange,
        placeholder = { Text("Global search...", style = MaterialTheme.typography.bodySmall) },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        singleLine = true,
        modifier = Modifier.width(240.dp).height(48.dp),
      )
      SyncStatusBadge(isOnline = isOnline, hasPendingWrites = hasPendingWrites)
      if (showLock) {
        IconButton(onClick = onLock) {
          Icon(Icons.Outlined.Lock, contentDescription = "Lock session")
        }
      }
      Surface(
        modifier = Modifier
          .border(1.dp, BmsTheme.colors.border, RoundedCornerShape(20.dp))
          .clip(RoundedCornerShape(20.dp))
          .clickable { onOpenSettings() },
        color = BmsTheme.colors.subtleSurface,
      ) {
        Text(
          text = userEmail.substringBefore("@").ifBlank { "Owner" }.take(16),
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun RouteContent(
  route: AppRoute,
  settings: BusinessSettings,
  services: List<com.example.domain.ServiceItem>,
  transactions: List<com.example.domain.TransactionEntry>,
  paymentCollections: List<com.example.domain.PaymentCollection>,
  expenses: List<com.example.domain.ExpenseEntry>,
  categories: List<com.example.domain.ExpenseCategory>,
  customers: List<com.example.domain.CustomerRecord>,
  closings: List<com.example.domain.DailyClosing>,
  openingBalances: List<com.example.domain.OpeningBalance>,
  recurring: List<com.example.domain.RecurringExpense>,
  audits: List<com.example.domain.AuditLog>,
  backups: List<com.example.domain.BackupRecord>,
  isOnline: Boolean,
  isSaving: Boolean,
  userEmail: String,
  searchQuery: String,
  dashFilter: com.example.domain.DateRangeFilter,
  customStart: String,
  customEnd: String,
  selectedMonth: String,
  closingDate: String,
  editingTx: com.example.domain.TransactionEntry?,
  viewModel: MainViewModel,
  onNavigate: (AppRoute) -> Unit,
  onSignOut: () -> Unit,
) {
  when (route) {
    AppRoute.DASHBOARD -> DashboardScreen(
      businessName = settings.businessName,
      dateFormat = settings.dateFormat,
      transactions = transactions,
      paymentCollections = paymentCollections,
      expenses = expenses,
      openingBalances = openingBalances,
      filter = dashFilter,
      customStart = customStart,
      customEnd = customEnd,
      onSelectFilter = viewModel::setDashboardFilter,
      onApplyCustomRange = viewModel::setCustomDateRange,
      onNavigate = onNavigate,
    )
    AppRoute.NEW_ENTRY -> NewEntryScreen(
      services = services,
      defaultPaymentMode = safeEnum(settings.defaultPaymentMode, PaymentMode.CASH),
      editingEntry = editingTx,
      isSaving = isSaving,
      isDateClosed = viewModel::isDateClosed,
      onSave = viewModel::saveTransaction,
      onCancel = { onNavigate(AppRoute.DASHBOARD) },
    )
    AppRoute.TRANSACTIONS -> TransactionsScreen(
      transactions = transactions,
      globalSearchQuery = searchQuery,
      dateFormat = settings.dateFormat,
      settings = settings,
      isDateClosed = viewModel::isDateClosed,
      onAddNew = { onNavigate(AppRoute.NEW_ENTRY) },
      onEdit = { tx ->
        viewModel.startEditingTransaction(tx)
        onNavigate(AppRoute.NEW_ENTRY)
      },
      onCollectPayment = { tx, amt, mode, date, time, notes, onDone ->
        viewModel.collectPayment(tx, amt, mode, date, time, notes, onDone)
      },
      onVoid = viewModel::voidTransaction,
      onNotify = viewModel::emitEvent,
    )
    AppRoute.SERVICES -> ServicesScreen(
      services = services,
      transactions = transactions,
      onSaveService = viewModel::saveService,
      onToggleActive = viewModel::toggleServiceActive,
      onDeleteOrArchive = viewModel::deleteOrArchiveService,
    )
    AppRoute.EXPENSES -> ExpensesScreen(
      expenses = expenses,
      categories = categories,
      recurringExpenses = recurring,
      defaultPaymentMode = safeEnum(settings.defaultPaymentMode, PaymentMode.CASH),
      dateFormat = settings.dateFormat,
      onSaveExpense = viewModel::saveExpense,
      onVoidExpense = viewModel::voidExpense,
      onSaveCategory = viewModel::saveExpenseCategory,
      onSaveRecurring = viewModel::saveRecurringExpense,
      onPostRecurring = viewModel::postRecurringExpense,
    )
    AppRoute.DAILY_CLOSING -> DailyClosingScreen(
      settings = settings,
      selectedDate = closingDate,
      transactions = transactions,
      paymentCollections = paymentCollections,
      expenses = expenses,
      closings = closings,
      onChangeDate = viewModel::setSelectedClosingDate,
      onCloseDay = viewModel::closeDay,
      onReopenDay = viewModel::reopenDay,
      onNotify = viewModel::emitEvent,
    )
    AppRoute.MONTHLY_REPORTS -> MonthlyReportsScreen(
      settings = settings,
      monthKey = selectedMonth,
      transactions = transactions,
      expenses = expenses,
      openingBalances = openingBalances,
      onShiftMonth = viewModel::shiftSelectedMonth,
      onNotify = viewModel::emitEvent,
    )
    AppRoute.SHORT_REPORTS -> ShortReportsScreen(
      settings = settings,
      monthKey = selectedMonth,
      transactions = transactions,
      expenses = expenses,
      openingBalances = openingBalances,
      onShiftMonth = viewModel::shiftSelectedMonth,
      onNotify = viewModel::emitEvent,
    )
    AppRoute.CUSTOMERS -> CustomersScreen(
      customers = customers,
      transactions = transactions,
      dateFormat = settings.dateFormat,
      onSaveCustomer = viewModel::saveCustomer,
    )
    AppRoute.UDHAAR -> UdhaarScreen(
      transactions = transactions,
      shopName = settings.businessName,
      dateFormat = settings.dateFormat,
      onCollectPayment = { tx, amt, mode, date, time, notes, onDone ->
        viewModel.collectPayment(tx, amt, mode, date, time, notes, onDone)
      },
      onNotify = viewModel::emitEvent,
    )
    AppRoute.ACCOUNTS -> AccountsScreen(
      monthKey = selectedMonth,
      openingBalances = openingBalances,
      transactions = transactions,
      paymentCollections = paymentCollections,
      expenses = expenses,
      onShiftMonth = viewModel::shiftSelectedMonth,
      onSaveOpeningBalance = viewModel::saveOpeningBalance,
    )
    AppRoute.BACKUP -> BackupScreen(
      settings = settings,
      isOnline = isOnline,
      totalRecords = (services.size + transactions.size + expenses.size + customers.size + categories.size).toLong(),
      backups = backups,
      auditLogs = audits,
      onBuildBackupJson = viewModel::buildBackupJson,
      onRecordBackup = viewModel::recordBackup,
      onRestoreJson = viewModel::restoreBackupJson,
      onNotify = viewModel::emitEvent,
    )
    AppRoute.SETTINGS -> SettingsScreen(
      settings = settings,
      userEmail = userEmail,
      onSaveSettings = viewModel::saveSettings,
      onLockNow = viewModel::lockSession,
      onSignOut = onSignOut,
    )
  }
}
