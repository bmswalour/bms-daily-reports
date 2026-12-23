package com.example.ui.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LedgerRepository
import com.example.data.NetworkMonitor
import com.example.data.ReportExporter
import com.example.data.userFriendlyFirestoreMessage
import com.example.domain.AccountingEngine
import com.example.domain.AuditLog
import com.example.domain.BackupRecord
import com.example.domain.BackupType
import com.example.domain.BusinessSettings
import com.example.domain.ClosingStatus
import com.example.domain.CustomerRecord
import com.example.domain.DailyClosing
import com.example.domain.DateRangeFilter
import com.example.domain.DateUtils
import com.example.domain.ExpenseCategory
import com.example.domain.ExpenseEntry
import com.example.domain.OpeningBalance
import com.example.domain.PaymentCollection
import com.example.domain.PaymentMode
import com.example.domain.RecurringExpense
import com.example.domain.ServiceItem
import com.example.domain.TransactionEntry
import com.example.domain.safeEnum
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

data class SnackbarEvent(val message: String, val isError: Boolean = false)

class MainViewModel(
  private val repository: LedgerRepository,
  networkMonitor: NetworkMonitor,
  val currentUserId: String,
  private val userDisplayName: String,
  private val userEmail: String,
) : ViewModel() {

  private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
    map<T, UiState<T>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Stream error for $label", root)
        emit(UiState.Error(userFriendlyFirestoreMessage(root, "Failed to load $label")))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading,
      )

  val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), networkMonitor.isCurrentlyOnline())

  val hasPendingWrites: StateFlow<Boolean> = repository.hasPendingWrites
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

  val settingsState: StateFlow<UiState<BusinessSettings>> =
    repository.observeSettings(currentUserId).toUiState("settings")

  val servicesState: StateFlow<UiState<List<ServiceItem>>> =
    repository.observeServices(currentUserId).toUiState("services")

  val transactionsState: StateFlow<UiState<List<TransactionEntry>>> =
    repository.observeTransactions(currentUserId).toUiState("transactions")

  val paymentCollectionsState: StateFlow<UiState<List<PaymentCollection>>> =
    repository.observePaymentCollections(currentUserId).toUiState("payment collections")

  val expensesState: StateFlow<UiState<List<ExpenseEntry>>> =
    repository.observeExpenses(currentUserId).toUiState("expenses")

  val categoriesState: StateFlow<UiState<List<ExpenseCategory>>> =
    repository.observeExpenseCategories(currentUserId).toUiState("expense categories")

  val customersState: StateFlow<UiState<List<CustomerRecord>>> =
    repository.observeCustomers(currentUserId).toUiState("customers")

  val closingsState: StateFlow<UiState<List<DailyClosing>>> =
    repository.observeDailyClosings(currentUserId).toUiState("daily closings")

  val openingBalancesState: StateFlow<UiState<List<OpeningBalance>>> =
    repository.observeOpeningBalances(currentUserId).toUiState("opening balances")

  val recurringExpensesState: StateFlow<UiState<List<RecurringExpense>>> =
    repository.observeRecurringExpenses(currentUserId).toUiState("recurring expenses")

  val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
    repository.observeAuditLogs(currentUserId).toUiState("audit logs")

  val backupsState: StateFlow<UiState<List<BackupRecord>>> =
    repository.observeBackups(currentUserId).toUiState("backups")

  private val _events = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
  val events: SharedFlow<SnackbarEvent> = _events.asSharedFlow()

  private val _isSaving = MutableStateFlow(false)
  val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

  private val _globalSearchQuery = MutableStateFlow("")
  val globalSearchQuery: StateFlow<String> = _globalSearchQuery.asStateFlow()

  private val _dashboardFilter = MutableStateFlow(DateRangeFilter.TODAY)
  val dashboardFilter: StateFlow<DateRangeFilter> = _dashboardFilter.asStateFlow()

  private val _customStartDate = MutableStateFlow(DateUtils.startOfMonthDateKey())
  val customStartDate: StateFlow<String> = _customStartDate.asStateFlow()

  private val _customEndDate = MutableStateFlow(DateUtils.todayDateKey())
  val customEndDate: StateFlow<String> = _customEndDate.asStateFlow()

  private val _selectedMonthKey = MutableStateFlow(DateUtils.currentMonthKey())
  val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

  private val _selectedClosingDate = MutableStateFlow(DateUtils.todayDateKey())
  val selectedClosingDate: StateFlow<String> = _selectedClosingDate.asStateFlow()

  private val _editingTransaction = MutableStateFlow<TransactionEntry?>(null)
  val editingTransaction: StateFlow<TransactionEntry?> = _editingTransaction.asStateFlow()

  private val _isSessionUnlocked = MutableStateFlow(true)
  val isSessionUnlocked: StateFlow<Boolean> = _isSessionUnlocked.asStateFlow()

  private var pinCheckedOnce = false

  init {
    viewModelScope.launch {
      repository.ensureUserInitialized(currentUserId, userDisplayName, userEmail)
        .onFailure { emitEvent(userFriendlyFirestoreMessage(it, "Could not initialize workspace."), true) }
    }
    viewModelScope.launch {
      settingsState.collect { st ->
        if (!pinCheckedOnce && st is UiState.Success) {
          pinCheckedOnce = true
          if (st.data.pinEnabled && st.data.pinHash.isNotBlank()) {
            _isSessionUnlocked.value = false
          }
        }
      }
    }
  }

  fun unlockSession() { _isSessionUnlocked.value = true }
  fun lockSession() { _isSessionUnlocked.value = false }
  fun setGlobalSearchQuery(q: String) { _globalSearchQuery.value = q }
  fun setDashboardFilter(f: DateRangeFilter) { _dashboardFilter.value = f }
  fun setCustomDateRange(start: String, end: String) {
    _customStartDate.value = start
    _customEndDate.value = end
    _dashboardFilter.value = DateRangeFilter.CUSTOM
  }
  fun setSelectedMonthKey(monthKey: String) { _selectedMonthKey.value = monthKey }
  fun shiftSelectedMonth(delta: Int) { _selectedMonthKey.value = DateUtils.shiftMonth(_selectedMonthKey.value, delta) }
  fun setSelectedClosingDate(dateKey: String) { _selectedClosingDate.value = dateKey }
  fun startEditingTransaction(tx: TransactionEntry?) { _editingTransaction.value = tx }

  fun isDateClosed(dateKey: String): Boolean {
    val closings = (closingsState.value as? UiState.Success)?.data ?: return false
    val record = closings.firstOrNull { it.dateKey == dateKey } ?: return false
    return safeEnum(record.closingStatus, ClosingStatus.REOPENED) == ClosingStatus.CLOSED
  }

  fun emitEvent(message: String, isError: Boolean = false) {
    _events.tryEmit(SnackbarEvent(message, isError))
  }

  private fun runMutation(
    successMessage: String,
    fallbackError: String,
    onSuccess: (() -> Unit)? = null,
    block: suspend () -> Result<*>,
  ) {
    if (_isSaving.value) return
    viewModelScope.launch {
      _isSaving.value = true
      try {
        val result = block()
        result.onSuccess {
          if (successMessage.isNotBlank()) emitEvent(successMessage, false)
          onSuccess?.invoke()
        }.onFailure { err ->
          emitEvent(userFriendlyFirestoreMessage(err, fallbackError), true)
        }
      } finally {
        _isSaving.value = false
      }
    }
  }

  // --- MUTATIONS ---

  private fun offlineSuffix(): String = if (isOnline.value) "" else " (Saved offline — will sync)"

  fun saveTransaction(entry: TransactionEntry, isCorrection: Boolean = false, onSaved: () -> Unit = {}) {
    runMutation(
      successMessage = (if (entry.id.isBlank()) "Income entry saved." else "Entry updated.") + offlineSuffix(),
      fallbackError = "Failed to save transaction.",
      onSuccess = {
        _editingTransaction.value = null
        onSaved()
      },
    ) { repository.saveTransaction(currentUserId, entry, isCorrection) }
  }

  fun saveQuickTransaction(entry: TransactionEntry, onSaved: (TransactionEntry) -> Unit) {
    runMutation(
      successMessage = "Quick entry saved." + offlineSuffix(),
      fallbackError = "Failed to save quick entry.",
    ) {
      repository.saveTransaction(currentUserId, entry, isCorrection = false)
        .onSuccess { docId -> onSaved(entry.copy(id = docId)) }
    }
  }

  fun collectPayment(
    tx: TransactionEntry,
    amountPaise: Long,
    paymentMode: PaymentMode,
    dateKey: String,
    timeKey: String,
    notes: String = "",
    onSaved: () -> Unit = {},
  ) {
    runMutation(
      successMessage = "Payment collected." + offlineSuffix(),
      fallbackError = "Failed to record payment collection.",
      onSuccess = onSaved,
    ) { repository.collectPayment(currentUserId, tx, amountPaise, paymentMode, dateKey, timeKey, notes) }
  }

  fun voidTransaction(tx: TransactionEntry, reason: String) {
    runMutation("Transaction voided and logged." + offlineSuffix(), "Failed to void transaction.") {
      repository.voidTransaction(currentUserId, tx, reason)
    }
  }

  fun saveService(service: ServiceItem, onSaved: () -> Unit = {}) {
    runMutation(
      successMessage = if (service.id.isBlank()) "Service added to catalogue." else "Service updated.",
      fallbackError = "Failed to save service.",
      onSuccess = onSaved,
    ) { repository.saveService(currentUserId, service) }
  }

  fun toggleServiceActive(serviceId: String, active: Boolean) {
    runMutation(
      successMessage = if (active) "Service restored." else "Service disabled.",
      fallbackError = "Failed to update service status.",
    ) { repository.toggleServiceActive(currentUserId, serviceId, active) }
  }

  fun deleteOrArchiveService(serviceId: String, hasTransactions: Boolean) {
    runMutation(
      successMessage = if (hasTransactions) "Service archived to preserve historical records." else "Service deleted.",
      fallbackError = "Failed to remove service.",
    ) { repository.deleteOrArchiveService(currentUserId, serviceId, hasTransactions) }
  }

  fun saveExpense(entry: ExpenseEntry, onSaved: () -> Unit = {}) {
    runMutation(
      successMessage = if (entry.id.isBlank()) "Expense saved." else "Expense updated.",
      fallbackError = "Failed to save expense.",
      onSuccess = onSaved,
    ) { repository.saveExpense(currentUserId, entry) }
  }

  fun voidExpense(expense: ExpenseEntry, reason: String) {
    runMutation("Expense voided and logged.", "Failed to void expense.") {
      repository.voidExpense(currentUserId, expense, reason)
    }
  }

  fun saveExpenseCategory(cat: ExpenseCategory, onSaved: () -> Unit = {}) {
    runMutation("Expense category saved.", "Failed to save category.", onSuccess = onSaved) {
      repository.saveExpenseCategory(currentUserId, cat)
    }
  }

  fun saveRecurringExpense(item: RecurringExpense, onSaved: () -> Unit = {}) {
    runMutation("Recurring expense saved.", "Failed to save recurring expense.", onSuccess = onSaved) {
      repository.saveRecurringExpense(currentUserId, item)
    }
  }

  fun postRecurringExpense(item: RecurringExpense, periodKey: String, dateKey: String) {
    runMutation("Recurring expense posted for $periodKey.", "Could not post recurring expense.") {
      repository.postRecurringExpenseForPeriod(currentUserId, item, periodKey, dateKey)
    }
  }

  fun saveCustomer(customer: CustomerRecord, onSaved: () -> Unit = {}) {
    runMutation("Customer saved.", "Failed to save customer.", onSuccess = onSaved) {
      repository.saveCustomer(currentUserId, customer)
    }
  }

  fun closeDay(
    summary: AccountingEngine.DailyClosingSummary,
    notes: String,
    openingCashPaise: Long? = null,
    countedCashPaise: Long? = null,
    cashVariancePaise: Long? = null,
  ) {
    val existing = (closingsState.value as? UiState.Success)?.data
      ?.any { it.dateKey == summary.dateKey } == true
    val closing = DailyClosing(
      dateKey = summary.dateKey,
      totalTransactions = summary.totalTransactions.toLong(),
      totalIncomePaise = summary.totalIncomePaise,
      totalExpensePaise = summary.totalBusinessExpensePaise,
      personalExpensePaise = summary.totalPersonalExpensePaise,
      netProfitPaise = summary.netProfitPaise,
      cashInPaise = summary.cashInPaise,
      upiInPaise = summary.upiInPaise,
      bankInPaise = summary.bankInPaise,
      otherInPaise = summary.otherInPaise,
      cashOutPaise = summary.cashOutPaise,
      upiOutPaise = summary.upiOutPaise,
      bankOutPaise = summary.bankOutPaise,
      otherOutPaise = summary.otherOutPaise,
      pendingReceivablesPaise = summary.pendingReceivablesPaise,
      closingCashBalancePaise = summary.closingCashBalancePaise,
      openingCashPaise = openingCashPaise,
      countedCashPaise = countedCashPaise,
      cashVariancePaise = cashVariancePaise,
      bankUpiMovementPaise = summary.bankUpiMovementPaise,
      closingStatus = ClosingStatus.CLOSED.name,
      notes = notes,
    )
    runMutation("Books closed for ${summary.dateKey}." + offlineSuffix(), "Failed to close day.") {
      repository.closeDay(currentUserId, closing, notes, hasExisting = existing)
    }
  }

  fun reopenDay(dateKey: String, reason: String) {
    runMutation("Books reopened for $dateKey (audited)." + offlineSuffix(), "Failed to reopen day.") {
      repository.reopenDay(currentUserId, dateKey, reason)
    }
  }

  fun saveOpeningBalance(balance: OpeningBalance, onSaved: () -> Unit = {}) {
    val existing = (openingBalancesState.value as? UiState.Success)?.data
      ?.any { it.monthKey == balance.monthKey } == true
    runMutation("Opening balance saved for ${balance.monthKey}." + offlineSuffix(), "Failed to save opening balance.", onSuccess = onSaved) {
      repository.saveOpeningBalance(currentUserId, balance, hasExisting = existing)
    }
  }

  fun saveSettings(settings: BusinessSettings, message: String = "Settings saved.") {
    val hasExisting = (settingsState.value as? UiState.Success)?.data?.id?.isNotBlank() == true
    runMutation(message + offlineSuffix(), "Failed to save settings.") {
      repository.saveSettings(currentUserId, settings, hasExisting = hasExisting)
    }
  }

  fun buildBackupJson(): String {
    val settings = (settingsState.value as? UiState.Success)?.data ?: BusinessSettings()
    val services = (servicesState.value as? UiState.Success)?.data.orEmpty()
    val categories = (categoriesState.value as? UiState.Success)?.data.orEmpty()
    val customers = (customersState.value as? UiState.Success)?.data.orEmpty()
    val transactions = (transactionsState.value as? UiState.Success)?.data.orEmpty()
    val expenses = (expensesState.value as? UiState.Success)?.data.orEmpty()
    val openings = (openingBalancesState.value as? UiState.Success)?.data.orEmpty()
    return ReportExporter.buildBackupJson(settings, services, categories, customers, transactions, expenses, openings)
  }

  fun recordBackup(label: String, fileName: String, type: BackupType, count: Long, notes: String = "") {
    runMutation("Backup recorded.", "Failed to record backup metadata.") {
      repository.recordBackupMetadata(currentUserId, label, fileName, count, type, notes)
    }
  }

  fun restoreBackupJson(jsonText: String) {
    viewModelScope.launch {
      _isSaving.value = true
      try {
        repository.restoreFromBackupJson(currentUserId, jsonText)
          .onSuccess { count -> emitEvent("Restored $count records safely.", false) }
          .onFailure { err -> emitEvent(userFriendlyFirestoreMessage(err, "Restore failed. Check backup file."), true) }
      } finally {
        _isSaving.value = false
      }
    }
  }

  companion object {
    private const val TAG = "MainViewModel"
    private const val STOP_TIMEOUT_MS = 5000L
  }
}
