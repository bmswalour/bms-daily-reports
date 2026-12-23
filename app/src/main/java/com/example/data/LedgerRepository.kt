package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.AuditLog
import com.example.domain.BackupRecord
import com.example.domain.BackupType
import com.example.domain.BusinessSettings
import com.example.domain.ClosingStatus
import com.example.domain.CustomerRecord
import com.example.domain.DailyClosing
import com.example.domain.DateUtils
import com.example.domain.ExpenseCategory
import com.example.domain.ExpenseEntry
import com.example.domain.ExpenseEntryMode
import com.example.domain.ExpenseScope
import com.example.domain.OpeningBalance
import com.example.domain.PaymentCollection
import com.example.domain.PaymentMode
import com.example.domain.PaymentStatus
import com.example.domain.RecordStatus
import com.example.domain.RecurringExpense
import com.example.domain.RecurringFrequency
import com.example.domain.ServiceItem
import com.example.domain.TransactionEntry
import com.example.domain.UserProfile
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class LedgerRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    createConfiguredFirestore(context.applicationContext)
  )

  private val _pendingWriteCollections = MutableStateFlow<Set<String>>(emptySet())
  val hasPendingWrites: Flow<Boolean> = _pendingWriteCollections.map { it.isNotEmpty() }

  private fun enqueueWrite(
    task: Task<Void>,
    op: OperationType,
    path: String,
  ) {
    task.addOnFailureListener { error ->
      handleFirestoreError(error, op, path)
    }
  }

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("Please sign in with Google before accessing accounting data.")

  private fun userDoc(uid: String) = db.collection("users").document(uid)

  private fun <T> observeSubcollection(
    userId: String,
    collectionName: String,
    clazz: Class<T>,
  ): Flow<List<T>> = flow {
    val path = "users/$userId/$collectionName"
    emitAll(
      userDoc(userId).collection(collectionName)
        .snapshots(MetadataChanges.INCLUDE)
        .map { snapshot ->
          val pending = snapshot.metadata.hasPendingWrites()
          _pendingWriteCollections.update { current ->
            if (pending) current + collectionName else current - collectionName
          }
          snapshot.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val toLog = firestoreError ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(toLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  // --- REALTIME STREAMS ---

  fun observeSettings(userId: String): Flow<BusinessSettings> = flow {
    val path = "users/$userId/settings/business"
    emitAll(
      userDoc(userId).collection("settings").document("business")
        .snapshots()
        .map { snapshot ->
          snapshot.toObject(BusinessSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: BusinessSettings()
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val toLog = firestoreError ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(toLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeServices(userId: String): Flow<List<ServiceItem>> =
    observeSubcollection(userId, "services", ServiceItem::class.java)
      .map { list -> list.sortedWith(compareByDescending<ServiceItem> { it.activeStatus }.thenBy { it.name.lowercase() }) }

  fun observeTransactions(userId: String): Flow<List<TransactionEntry>> =
    observeSubcollection(userId, "transactions", TransactionEntry::class.java)
      .map { list -> list.sortedWith(compareByDescending<TransactionEntry> { it.dateKey }.thenByDescending { it.timeKey }) }

  fun observePaymentCollections(userId: String): Flow<List<PaymentCollection>> =
    observeSubcollection(userId, "payment_collections", PaymentCollection::class.java)
      .map { list -> list.sortedWith(compareByDescending<PaymentCollection> { it.dateKey }.thenByDescending { it.timeKey }) }

  fun observeExpenses(userId: String): Flow<List<ExpenseEntry>> =
    observeSubcollection(userId, "expenses", ExpenseEntry::class.java)
      .map { list -> list.sortedWith(compareByDescending<ExpenseEntry> { it.dateKey }.thenByDescending { it.timeKey }) }

  fun observeExpenseCategories(userId: String): Flow<List<ExpenseCategory>> =
    observeSubcollection(userId, "expense_categories", ExpenseCategory::class.java)
      .map { list -> list.sortedBy { it.name.lowercase() } }

  fun observeCustomers(userId: String): Flow<List<CustomerRecord>> =
    observeSubcollection(userId, "customers", CustomerRecord::class.java)
      .map { list -> list.sortedBy { it.name.lowercase() } }

  fun observeDailyClosings(userId: String): Flow<List<DailyClosing>> =
    observeSubcollection(userId, "daily_closings", DailyClosing::class.java)
      .map { list -> list.sortedByDescending { it.dateKey } }

  fun observeOpeningBalances(userId: String): Flow<List<OpeningBalance>> =
    observeSubcollection(userId, "opening_balances", OpeningBalance::class.java)
      .map { list -> list.sortedByDescending { it.monthKey } }

  fun observeRecurringExpenses(userId: String): Flow<List<RecurringExpense>> =
    observeSubcollection(userId, "recurring_expenses", RecurringExpense::class.java)
      .map { list -> list.sortedBy { it.expenseName.lowercase() } }

  fun observeAuditLogs(userId: String): Flow<List<AuditLog>> =
    observeSubcollection(userId, "audit_logs", AuditLog::class.java)
      .map { list -> list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L } }

  fun observeBackups(userId: String): Flow<List<BackupRecord>> =
    observeSubcollection(userId, "backups", BackupRecord::class.java)
      .map { list -> list.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L } }

  // --- BOOTSTRAP PROFILE + CATALOGUE DEFAULTS (ZERO FAKE TRANSACTIONS) ---

  suspend fun ensureUserInitialized(
    userId: String,
    displayName: String,
    email: String,
  ): Result<Unit> {
    var path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user changed." }

      val profileRef = userDoc(uid)
      path = profileRef.path
      val profileSnap = profileRef.get().await()
      val safeName = displayName.trim().ifBlank { "Business Owner" }.take(100)
      val safeEmail = email.trim().take(200)
      if (!profileSnap.exists()) {
        val payload = buildMap<String, Any> {
          put("userId", uid)
          put("displayName", safeName)
          if (safeEmail.isNotEmpty()) put("email", safeEmail)
          put("createdAt", FieldValue.serverTimestamp())
          put("updatedAt", FieldValue.serverTimestamp())
        }
        profileRef.set(payload).await()
      }

      val settingsRef = userDoc(uid).collection("settings").document("business")
      path = settingsRef.path
      val settingsSnap = settingsRef.get().await()
      if (!settingsSnap.exists()) {
        val batch = db.batch()
        batch.set(settingsRef, defaultSettingsMap(safeName))
        seedDefaultServicesAndCategories(uid, batch)
        batch.commit().await()
      } else if (settingsSnap.getBoolean("seededDefaults") != true) {
        val existingServices = userDoc(uid).collection("services").limit(1).get().await()
        val existingCats = userDoc(uid).collection("expense_categories").limit(1).get().await()
        val batch = db.batch()
        if (existingServices.isEmpty || existingCats.isEmpty) {
          seedDefaultServicesAndCategories(uid, batch, seedServices = existingServices.isEmpty, seedCategories = existingCats.isEmpty)
        }
        batch.update(settingsRef, mapOf("seededDefaults" to true, "updatedAt" to FieldValue.serverTimestamp()))
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  private fun defaultSettingsMap(businessName: String): Map<String, Any> = mapOf(
    "appName" to "BMS Daily REPORT",
    "businessName" to businessName.ifBlank { "My Business" }.take(120),
    "currencyCode" to "INR",
    "dateFormat" to "dd MMM yyyy",
    "financialYear" to currentFinancialYear(),
    "defaultReportMode" to "MODE_B",
    "defaultOpeningBalancePaise" to 0L,
    "defaultPaymentMode" to PaymentMode.CASH.name,
    "themeMode" to "LIGHT",
    "primaryColorKey" to "NAVY",
    "layoutDensity" to "COMFORTABLE",
    "pinEnabled" to false,
    "seededDefaults" to true,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp(),
  )

  private fun seedDefaultServicesAndCategories(
    uid: String,
    batch: com.google.firebase.firestore.WriteBatch,
    seedServices: Boolean = true,
    seedCategories: Boolean = true,
  ) {
    if (seedServices) {
      val defaultServices = listOf(
        Triple("svc_aeps", "AEPS", "Banking") to (100000L to 1000L),
        Triple("svc_pan", "PAN Card", "Government") to (10700L to 10000L),
        Triple("svc_xerox", "Xerox", "Print & Copy") to (200L to 200L),
        Triple("svc_cash_deposit", "Cash Deposit", "Banking") to (100000L to 1000L),
        Triple("svc_cash_withdrawal", "Cash Withdrawal", "Banking") to (100000L to 1000L),
        Triple("svc_photo_print", "Photo Print", "Print & Copy") to (5000L to 4000L),
        Triple("svc_online_form", "Online Form", "Online Services") to (10000L to 8000L),
        Triple("svc_aadhaar", "Aadhaar Services", "Government") to (5000L to 3000L),
        Triple("svc_sbi", "SBI Services", "Banking") to (100000L to 1500L),
        Triple("svc_other", "Other Services", "General") to (0L to 0L),
      )
      for ((meta, amounts) in defaultServices) {
        val (id, name, cat) = meta
        val (charge, income) = amounts
        val ref = userDoc(uid).collection("services").document(id)
        batch.set(
          ref,
          mapOf(
            "name" to name,
            "category" to cat,
            "defaultChargePaise" to charge,
            "defaultIncomePaise" to income,
            "description" to "Default starter service — editable anytime",
            "activeStatus" to true,
            "archived" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
      }
    }

    if (seedCategories) {
      val defaultCategories = listOf(
        Triple("cat_shop_rent", "Shop Rent", ExpenseScope.BUSINESS.name),
        Triple("cat_home_rent", "Home Rent", ExpenseScope.PERSONAL.name),
        Triple("cat_electricity", "Electricity", ExpenseScope.BUSINESS.name),
        Triple("cat_petrol", "Petrol", ExpenseScope.BUSINESS.name),
        Triple("cat_emi", "EMI", ExpenseScope.BUSINESS.name),
        Triple("cat_internet", "Internet", ExpenseScope.BUSINESS.name),
        Triple("cat_mobile", "Mobile Recharge", ExpenseScope.BUSINESS.name),
        Triple("cat_food", "Food", ExpenseScope.PERSONAL.name),
        Triple("cat_personal", "Personal Expenses", ExpenseScope.PERSONAL.name),
        Triple("cat_maintenance", "Shop Maintenance", ExpenseScope.BUSINESS.name),
        Triple("cat_salary", "Staff Salary", ExpenseScope.BUSINESS.name),
        Triple("cat_other", "Other Expenses", ExpenseScope.BUSINESS.name),
      )
      for ((id, name, scope) in defaultCategories) {
        val ref = userDoc(uid).collection("expense_categories").document(id)
        batch.set(
          ref,
          mapOf(
            "name" to name,
            "expenseScope" to scope,
            "activeStatus" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
      }
    }
  }

  // --- SETTINGS ---

  suspend fun saveSettings(userId: String, settings: BusinessSettings, hasExisting: Boolean = true): Result<Unit> {
    var path = "users/$userId/settings/business"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val ref = userDoc(uid).collection("settings").document("business")
      path = ref.path
      val payload = buildMap<String, Any> {
        put("appName", settings.appName.trim().ifBlank { "BMS Daily REPORT" }.take(80))
        put("businessName", settings.businessName.trim().ifBlank { "My Business" }.take(120))
        if (settings.businessAddress.isNotBlank()) put("businessAddress", settings.businessAddress.trim().take(300))
        if (settings.contactNumber.isNotBlank()) put("contactNumber", settings.contactNumber.trim().take(30))
        put("currencyCode", "INR")
        put("dateFormat", settings.dateFormat.takeIf { it in listOf("dd MMM yyyy", "dd/MM/yyyy", "yyyy-MM-dd") } ?: "dd MMM yyyy")
        put("financialYear", settings.financialYear.trim().ifBlank { currentFinancialYear() }.take(20))
        put("defaultReportMode", "MODE_B")
        put("defaultOpeningBalancePaise", settings.defaultOpeningBalancePaise)
        put("defaultPaymentMode", settings.defaultPaymentMode)
        put("themeMode", settings.themeMode)
        put("primaryColorKey", settings.primaryColorKey)
        put("layoutDensity", settings.layoutDensity)
        put("pinEnabled", settings.pinEnabled)
        if (settings.pinHash.isNotBlank()) put("pinHash", settings.pinHash.take(128))
        put("seededDefaults", true)
        if (settings.lastBackupAtMs > 0L) put("lastBackupAtMs", settings.lastBackupAtMs)
        put("updatedAt", FieldValue.serverTimestamp())
      }
      if (hasExisting) {
        enqueueWrite(ref.update(payload), OperationType.UPDATE, path)
      } else {
        enqueueWrite(ref.set(payload + ("createdAt" to FieldValue.serverTimestamp())), OperationType.CREATE, path)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- SERVICE CATALOGUE ---

  suspend fun saveService(userId: String, service: ServiceItem): Result<Unit> {
    var path = "users/$userId/services"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val name = service.name.trim().take(100)
      require(name.isNotEmpty()) { "Service name is required." }
      val category = service.category.trim().ifBlank { "General" }.take(60)
      require(service.defaultChargePaise >= 0L && service.defaultIncomePaise >= 0L) { "Amounts cannot be negative." }

      val docRef = if (service.id.isBlank()) {
        userDoc(uid).collection("services").document()
      } else {
        userDoc(uid).collection("services").document(service.id)
      }
      path = docRef.path

      val fields = buildMap<String, Any> {
        put("name", name)
        put("category", category)
        put("defaultChargePaise", service.defaultChargePaise)
        put("defaultIncomePaise", service.defaultIncomePaise)
        if (service.description.isNotBlank()) put("description", service.description.trim().take(400))
        put("activeStatus", service.activeStatus)
        put("archived", service.archived)
        put("updatedAt", FieldValue.serverTimestamp())
      }

      if (service.id.isBlank()) {
        enqueueWrite(docRef.set(fields + ("createdAt" to FieldValue.serverTimestamp())), OperationType.CREATE, path)
      } else {
        enqueueWrite(docRef.update(fields), OperationType.UPDATE, path)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleServiceActive(userId: String, serviceId: String, active: Boolean): Result<Unit> {
    var path = "users/$userId/services/$serviceId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val ref = userDoc(uid).collection("services").document(serviceId)
      path = ref.path
      enqueueWrite(
        ref.update(mapOf("activeStatus" to active, "archived" to !active, "updatedAt" to FieldValue.serverTimestamp())),
        OperationType.UPDATE,
        path,
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteOrArchiveService(userId: String, serviceId: String, hasTransactions: Boolean): Result<Unit> {
    if (hasTransactions) {
      return toggleServiceActive(userId, serviceId, active = false)
    }
    var path = "users/$userId/services/$serviceId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val ref = userDoc(uid).collection("services").document(serviceId)
      path = ref.path
      ref.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- TRANSACTIONS ---

  suspend fun saveTransaction(
    userId: String,
    entry: TransactionEntry,
    isCorrection: Boolean = false,
  ): Result<String> {
    var path = "users/$userId/transactions"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(DateUtils.isValidDateKey(entry.dateKey)) { "Please enter a valid date (YYYY-MM-DD)." }
      require(DateUtils.isValidTimeKey(entry.timeKey)) { "Please enter a valid time (HH:mm)." }
      require(entry.serviceNameSnapshot.isNotBlank()) { "Please select a service." }
      require(entry.transactionAmountPaise >= 0L) { "Transaction amount cannot be negative." }
      require(entry.businessIncomePaise >= 0L) { "Business income cannot be negative." }

      val mutationId = entry.clientMutationId.ifBlank { UUID.randomUUID().toString().replace("-", "").take(24) }
      val docId = entry.id.ifBlank { "tx_$mutationId" }
      val docRef = userDoc(uid).collection("transactions").document(docId)
      path = docRef.path

      val monthKey = DateUtils.monthKeyFromDateKey(entry.dateKey)
      val resolvedPaid = entry.resolvedPaidAmountPaise()
      val resolvedStatus = if (resolvedPaid >= entry.businessIncomePaise) {
        PaymentStatus.RECEIVED.name
      } else {
        PaymentStatus.PENDING.name
      }
      val normalizedEntry = entry.copy(paidAmountPaise = resolvedPaid, paymentStatus = resolvedStatus)
      val mv = com.example.domain.AccountingEngine.calculateServiceDateMovement(normalizedEntry)
      val resolvedFlow = normalizedEntry.resolvedFlowType().name
      val fields = buildMap<String, Any> {
        put("dateKey", normalizedEntry.dateKey)
        put("timeKey", normalizedEntry.timeKey)
        put("monthKey", monthKey)
        if (normalizedEntry.customerId.isNotBlank()) put("customerId", normalizedEntry.customerId.take(128))
        if (normalizedEntry.customerName.isNotBlank()) put("customerName", normalizedEntry.customerName.trim().take(120))
        if (normalizedEntry.mobileNumber.isNotBlank()) put("mobileNumber", normalizedEntry.mobileNumber.trim().take(24))
        put("serviceId", normalizedEntry.serviceId.ifBlank { "custom" }.take(128))
        put("serviceNameSnapshot", normalizedEntry.serviceNameSnapshot.trim().take(100))
        put("serviceCategorySnapshot", normalizedEntry.serviceCategorySnapshot.trim().ifBlank { "General" }.take(60))
        put("transactionAmountPaise", normalizedEntry.transactionAmountPaise)
        put("businessIncomePaise", normalizedEntry.businessIncomePaise)
        put("paidAmountPaise", resolvedPaid)
        put("flowType", resolvedFlow)
        put("cashInPaise", mv.cashInPaise)
        put("cashOutPaise", mv.cashOutPaise)
        put("bankInPaise", mv.bankInPaise)
        put("bankOutPaise", mv.bankOutPaise)
        put("paymentMode", normalizedEntry.paymentMode)
        put("paymentStatus", resolvedStatus)
        if (normalizedEntry.notes.isNotBlank()) put("notes", normalizedEntry.notes.trim().take(500))
        if (normalizedEntry.referenceNumber.isNotBlank()) put("referenceNumber", normalizedEntry.referenceNumber.trim().take(80))
        if (normalizedEntry.voidReason.isNotBlank()) put("voidReason", normalizedEntry.voidReason.trim().take(300))
        put("recordStatus", normalizedEntry.recordStatus)
        put("updatedAt", FieldValue.serverTimestamp())
      }

      if (entry.id.isBlank()) {
        enqueueWrite(
          docRef.set(fields + mapOf("clientMutationId" to mutationId, "createdAt" to FieldValue.serverTimestamp())),
          OperationType.CREATE,
          path,
        )
      } else {
        val batch = db.batch()
        batch.update(docRef, fields)
        if (isCorrection) {
          addAuditToBatch(
            batch = batch,
            uid = uid,
            action = "EDIT_TRANSACTION",
            entityType = "transaction",
            entityId = docId,
            summary = "Updated ${entry.serviceNameSnapshot} entry on ${entry.dateKey}",
            dateKey = entry.dateKey,
          )
        }
        enqueueWrite(batch.commit(), OperationType.UPDATE, path)
      }
      Result.success(docId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  /**
   * Collects full or partial Udhaar payment against an existing transaction.
   * Updates paidAmountPaise/paymentStatus and records an append-only PaymentCollection
   * atomically in local persistent cache (works offline without waiting for network).
   */
  suspend fun collectPayment(
    userId: String,
    tx: TransactionEntry,
    amountPaise: Long,
    paymentMode: PaymentMode,
    dateKey: String,
    timeKey: String,
    notes: String = "",
  ): Result<Unit> {
    var path = "users/$userId/transactions/${tx.id}"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(tx.id.isNotBlank()) { "Invalid transaction." }
      require(DateUtils.isValidDateKey(dateKey)) { "Enter date in YYYY-MM-DD format." }
      require(DateUtils.isValidTimeKey(timeKey)) { "Enter time in HH:mm format." }
      val due = tx.balanceDuePaise()
      require(amountPaise > 0L) { "Collected amount must be greater than zero." }
      require(amountPaise <= due) { "Collected amount cannot exceed Balance Due." }

      val newPaid = (tx.resolvedPaidAmountPaise() + amountPaise).coerceAtMost(tx.businessIncomePaise)
      val newStatus = if (newPaid >= tx.businessIncomePaise) PaymentStatus.RECEIVED.name else PaymentStatus.PENDING.name
      val mutationId = UUID.randomUUID().toString().replace("-", "").take(24)
      val txRef = userDoc(uid).collection("transactions").document(tx.id)
      val colRef = userDoc(uid).collection("payment_collections").document("col_$mutationId")
      path = colRef.path

      val batch = db.batch()
      batch.set(
        colRef,
        buildMap {
          put("clientMutationId", mutationId)
          put("transactionId", tx.id)
          if (tx.customerName.isNotBlank()) put("customerName", tx.customerName.trim().take(120))
          put("dateKey", dateKey)
          put("timeKey", timeKey)
          put("monthKey", DateUtils.monthKeyFromDateKey(dateKey))
          put("amountPaise", amountPaise)
          put("paymentMode", paymentMode.name)
          if (notes.isNotBlank()) put("notes", notes.trim().take(400))
          put("createdAt", FieldValue.serverTimestamp())
          put("updatedAt", FieldValue.serverTimestamp())
        }
      )
      batch.update(
        txRef,
        mapOf(
          "paidAmountPaise" to newPaid,
          "paymentStatus" to newStatus,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      )
      addAuditToBatch(
        batch = batch,
        uid = uid,
        action = "COLLECT_PAYMENT",
        entityType = "transaction",
        entityId = tx.id,
        summary = "Collected ${amountPaise}p (${paymentMode.name}) for ${tx.serviceNameSnapshot}${if (tx.customerName.isNotBlank()) " — ${tx.customerName}" else ""}",
        dateKey = dateKey,
      )
      enqueueWrite(batch.commit(), OperationType.WRITE, path)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun voidTransaction(userId: String, tx: TransactionEntry, reason: String): Result<Unit> {
    var path = "users/$userId/transactions/${tx.id}"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(tx.id.isNotBlank())
      val cleanReason = reason.trim()
      require(cleanReason.isNotEmpty()) { "A reason is required to void a transaction." }
      val ref = userDoc(uid).collection("transactions").document(tx.id)
      path = ref.path
      val batch = db.batch()
      batch.update(
        ref,
        mapOf(
          "recordStatus" to RecordStatus.VOIDED.name,
          "voidReason" to cleanReason.take(300),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      )
      addAuditToBatch(
        batch = batch,
        uid = uid,
        action = "VOID_TRANSACTION",
        entityType = "transaction",
        entityId = tx.id,
        summary = "Voided ${tx.serviceNameSnapshot} (${tx.dateKey}): $cleanReason",
        dateKey = tx.dateKey,
      )
      enqueueWrite(batch.commit(), OperationType.UPDATE, path)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- EXPENSES ---

  suspend fun saveExpense(userId: String, entry: ExpenseEntry): Result<String> {
    var path = "users/$userId/expenses"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(DateUtils.isValidDateKey(entry.dateKey)) { "Please enter a valid date (YYYY-MM-DD)." }
      require(DateUtils.isValidTimeKey(entry.timeKey)) { "Please enter a valid time (HH:mm)." }
      require(entry.expenseName.isNotBlank()) { "Expense name is required." }
      require(entry.amountPaise > 0L) { "Expense amount must be greater than zero." }

      val mutationId = entry.clientMutationId.ifBlank { UUID.randomUUID().toString().replace("-", "").take(24) }
      val docId = entry.id.ifBlank { "ex_$mutationId" }
      val docRef = userDoc(uid).collection("expenses").document(docId)
      path = docRef.path

      val monthKey = DateUtils.monthKeyFromDateKey(entry.dateKey)
      val fields = buildMap<String, Any> {
        put("dateKey", entry.dateKey)
        put("timeKey", entry.timeKey)
        put("monthKey", monthKey)
        put("categoryId", entry.categoryId.ifBlank { "cat_other" }.take(128))
        put("categoryNameSnapshot", entry.categoryNameSnapshot.trim().ifBlank { "Other Expenses" }.take(80))
        put("expenseName", entry.expenseName.trim().take(120))
        put("amountPaise", entry.amountPaise)
        put("paymentMode", entry.paymentMode)
        put("expenseScope", entry.expenseScope)
        put("entryMode", entry.entryMode)
        if (entry.description.isNotBlank()) put("description", entry.description.trim().take(400))
        if (entry.notes.isNotBlank()) put("notes", entry.notes.trim().take(500))
        if (entry.voidReason.isNotBlank()) put("voidReason", entry.voidReason.trim().take(300))
        if (entry.recurringId.isNotBlank()) put("recurringId", entry.recurringId.take(128))
        put("recordStatus", entry.recordStatus)
        put("updatedAt", FieldValue.serverTimestamp())
      }

      if (entry.id.isBlank()) {
        enqueueWrite(
          docRef.set(fields + mapOf("clientMutationId" to mutationId, "createdAt" to FieldValue.serverTimestamp())),
          OperationType.CREATE,
          path,
        )
      } else {
        enqueueWrite(docRef.update(fields), OperationType.UPDATE, path)
      }
      Result.success(docId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun voidExpense(userId: String, expense: ExpenseEntry, reason: String): Result<Unit> {
    var path = "users/$userId/expenses/${expense.id}"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(expense.id.isNotBlank())
      val cleanReason = reason.trim()
      require(cleanReason.isNotEmpty()) { "A reason is required to void an expense." }
      val ref = userDoc(uid).collection("expenses").document(expense.id)
      path = ref.path
      val batch = db.batch()
      batch.update(
        ref,
        mapOf(
          "recordStatus" to RecordStatus.VOIDED.name,
          "voidReason" to cleanReason.take(300),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      )
      addAuditToBatch(
        batch = batch,
        uid = uid,
        action = "VOID_EXPENSE",
        entityType = "expense",
        entityId = expense.id,
        summary = "Voided expense ${expense.expenseName} (${expense.dateKey}): $cleanReason",
        dateKey = expense.dateKey,
      )
      enqueueWrite(batch.commit(), OperationType.UPDATE, path)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- EXPENSE CATEGORIES ---

  suspend fun saveExpenseCategory(userId: String, cat: ExpenseCategory): Result<Unit> {
    var path = "users/$userId/expense_categories"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val name = cat.name.trim().take(80)
      require(name.isNotEmpty()) { "Category name is required." }
      val ref = if (cat.id.isBlank()) {
        userDoc(uid).collection("expense_categories").document()
      } else {
        userDoc(uid).collection("expense_categories").document(cat.id)
      }
      path = ref.path
      val fields = mapOf(
        "name" to name,
        "expenseScope" to cat.expenseScope,
        "activeStatus" to cat.activeStatus,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (cat.id.isBlank()) {
        enqueueWrite(ref.set(fields + ("createdAt" to FieldValue.serverTimestamp())), OperationType.CREATE, path)
      } else {
        enqueueWrite(ref.update(fields), OperationType.UPDATE, path)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- RECURRING EXPENSES (DUPLICATE-SAFE) ---

  suspend fun saveRecurringExpense(userId: String, item: RecurringExpense): Result<Unit> {
    var path = "users/$userId/recurring_expenses"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(item.expenseName.isNotBlank()) { "Recurring expense name is required." }
      require(item.amountPaise > 0L) { "Amount must be greater than zero." }
      val ref = if (item.id.isBlank()) {
        userDoc(uid).collection("recurring_expenses").document()
      } else {
        userDoc(uid).collection("recurring_expenses").document(item.id)
      }
      path = ref.path
      val fields = buildMap<String, Any> {
        put("expenseName", item.expenseName.trim().take(120))
        put("categoryId", item.categoryId.ifBlank { "cat_other" }.take(128))
        put("categoryNameSnapshot", item.categoryNameSnapshot.ifBlank { "Other Expenses" }.take(80))
        put("amountPaise", item.amountPaise)
        put("paymentMode", item.paymentMode)
        put("expenseScope", item.expenseScope)
        put("frequency", item.frequency)
        put("dayOfMonth", item.dayOfMonth.coerceIn(1L, 31L))
        if (item.lastPostedPeriodKey.isNotBlank()) put("lastPostedPeriodKey", item.lastPostedPeriodKey.take(20))
        put("autoConfirm", item.autoConfirm)
        put("activeStatus", item.activeStatus)
        if (item.notes.isNotBlank()) put("notes", item.notes.trim().take(400))
        put("updatedAt", FieldValue.serverTimestamp())
      }
      if (item.id.isBlank()) {
        enqueueWrite(ref.set(fields + ("createdAt" to FieldValue.serverTimestamp())), OperationType.CREATE, path)
      } else {
        enqueueWrite(ref.update(fields), OperationType.UPDATE, path)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun postRecurringExpenseForPeriod(
    userId: String,
    recurring: RecurringExpense,
    periodKey: String,
    postingDateKey: String,
  ): Result<Unit> {
    if (recurring.lastPostedPeriodKey == periodKey) {
      return Result.failure(IllegalStateException("Already posted for $periodKey (duplicate prevented)."))
    }
    var path = "users/$userId/expenses"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val safePeriod = periodKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
      val deterministicId = "rec_${recurring.id.take(40)}_$safePeriod"
      val expenseRef = userDoc(uid).collection("expenses").document(deterministicId)
      path = expenseRef.path

      val existing = expenseRef.get().await()
      if (existing.exists()) {
        return Result.failure(IllegalStateException("Already posted for $periodKey (duplicate prevented)."))
      }

      val recRef = userDoc(uid).collection("recurring_expenses").document(recurring.id)
      val batch = db.batch()
      batch.set(
        expenseRef,
        buildMap {
          put("clientMutationId", deterministicId)
          put("dateKey", postingDateKey)
          put("timeKey", DateUtils.currentTimeKey())
          put("monthKey", DateUtils.monthKeyFromDateKey(postingDateKey))
          put("categoryId", recurring.categoryId)
          put("categoryNameSnapshot", recurring.categoryNameSnapshot)
          put("expenseName", recurring.expenseName)
          put("amountPaise", recurring.amountPaise)
          put("paymentMode", recurring.paymentMode)
          put("expenseScope", recurring.expenseScope)
          put("entryMode", ExpenseEntryMode.INDIVIDUAL.name)
          put("description", "Recurring expense ($periodKey)")
          put("recurringId", recurring.id)
          put("recordStatus", RecordStatus.ACTIVE.name)
          put("createdAt", FieldValue.serverTimestamp())
          put("updatedAt", FieldValue.serverTimestamp())
        }
      )
      batch.update(recRef, mapOf("lastPostedPeriodKey" to periodKey, "updatedAt" to FieldValue.serverTimestamp()))
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- CUSTOMERS ---

  suspend fun saveCustomer(userId: String, customer: CustomerRecord): Result<Unit> {
    var path = "users/$userId/customers"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(customer.name.isNotBlank()) { "Customer name is required." }
      val ref = if (customer.id.isBlank()) {
        userDoc(uid).collection("customers").document()
      } else {
        userDoc(uid).collection("customers").document(customer.id)
      }
      path = ref.path
      val fields = buildMap<String, Any> {
        put("name", customer.name.trim().take(120))
        if (customer.mobileNumber.isNotBlank()) put("mobileNumber", customer.mobileNumber.trim().take(24))
        if (customer.notes.isNotBlank()) put("notes", customer.notes.trim().take(500))
        put("updatedAt", FieldValue.serverTimestamp())
      }
      if (customer.id.isBlank()) {
        enqueueWrite(ref.set(fields + ("createdAt" to FieldValue.serverTimestamp())), OperationType.CREATE, path)
      } else {
        enqueueWrite(ref.update(fields), OperationType.UPDATE, path)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- DAILY CLOSING ---

  suspend fun closeDay(
    userId: String,
    closing: DailyClosing,
    notes: String,
    hasExisting: Boolean = false,
  ): Result<Unit> {
    var path = "users/$userId/daily_closings/${closing.dateKey}"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(DateUtils.isValidDateKey(closing.dateKey))
      val docId = closing.dateKey
      val ref = userDoc(uid).collection("daily_closings").document(docId)
      path = ref.path
      val fields = buildMap<String, Any> {
        put("totalTransactions", closing.totalTransactions)
        put("totalIncomePaise", closing.totalIncomePaise)
        put("totalExpensePaise", closing.totalExpensePaise)
        put("personalExpensePaise", closing.personalExpensePaise)
        put("netProfitPaise", closing.netProfitPaise)
        put("cashInPaise", closing.cashInPaise)
        put("upiInPaise", closing.upiInPaise)
        put("bankInPaise", closing.bankInPaise)
        put("otherInPaise", closing.otherInPaise)
        put("cashOutPaise", closing.cashOutPaise)
        put("upiOutPaise", closing.upiOutPaise)
        put("bankOutPaise", closing.bankOutPaise)
        put("otherOutPaise", closing.otherOutPaise)
        put("pendingReceivablesPaise", closing.pendingReceivablesPaise)
        put("closingCashBalancePaise", closing.closingCashBalancePaise)
        closing.openingCashPaise?.let { put("openingCashPaise", it) }
        closing.countedCashPaise?.let { put("countedCashPaise", it) }
        closing.cashVariancePaise?.let { put("cashVariancePaise", it) }
        put("bankUpiMovementPaise", closing.bankUpiMovementPaise)
        put("closingStatus", ClosingStatus.CLOSED.name)
        if (notes.isNotBlank()) put("notes", notes.trim().take(500))
        put("updatedAt", FieldValue.serverTimestamp())
      }
      val batch = db.batch()
      if (hasExisting) {
        batch.update(ref, fields)
      } else {
        batch.set(ref, fields + mapOf("dateKey" to closing.dateKey, "createdAt" to FieldValue.serverTimestamp()))
      }
      addAuditToBatch(
        batch = batch,
        uid = uid,
        action = "CLOSE_DAY",
        entityType = "daily_closing",
        entityId = docId,
        summary = "Closed books for ${closing.dateKey} (Income ${closing.totalIncomePaise}p, Expense ${closing.totalExpensePaise}p, Profit ${closing.netProfitPaise}p${closing.cashVariancePaise?.let { ", Variance ${it}p" }.orEmpty()})",
        dateKey = closing.dateKey,
      )
      enqueueWrite(batch.commit(), OperationType.WRITE, path)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun reopenDay(userId: String, dateKey: String, reason: String): Result<Unit> {
    var path = "users/$userId/daily_closings/$dateKey"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(reason.isNotBlank()) { "Authorization reason is required to reopen a closed day." }
      val ref = userDoc(uid).collection("daily_closings").document(dateKey)
      path = ref.path
      val batch = db.batch()
      batch.update(
        ref,
        mapOf(
          "closingStatus" to ClosingStatus.REOPENED.name,
          "notes" to "REOPENED: ${reason.trim()}".take(500),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      )
      addAuditToBatch(
        batch = batch,
        uid = uid,
        action = "REOPEN_DAY",
        entityType = "daily_closing",
        entityId = dateKey,
        summary = "Reopened $dateKey: ${reason.trim()}",
        dateKey = dateKey,
      )
      enqueueWrite(batch.commit(), OperationType.UPDATE, path)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- OPENING BALANCE ---

  suspend fun saveOpeningBalance(userId: String, balance: OpeningBalance, hasExisting: Boolean = false): Result<Unit> {
    var path = "users/$userId/opening_balances/${balance.monthKey}"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(Regex("^\\d{4}-\\d{2}$").matches(balance.monthKey)) { "Invalid month key." }
      val ref = userDoc(uid).collection("opening_balances").document(balance.monthKey)
      path = ref.path
      val total = balance.cashPaise + balance.bankPaise + balance.upiPaise
      val fields = buildMap<String, Any> {
        put("cashPaise", balance.cashPaise)
        put("bankPaise", balance.bankPaise)
        put("upiPaise", balance.upiPaise)
        put("totalPaise", total)
        if (balance.notes.isNotBlank()) put("notes", balance.notes.trim().take(300))
        put("updatedAt", FieldValue.serverTimestamp())
      }
      if (hasExisting) {
        enqueueWrite(ref.update(fields), OperationType.UPDATE, path)
      } else {
        enqueueWrite(ref.set(fields + mapOf("monthKey" to balance.monthKey, "createdAt" to FieldValue.serverTimestamp())), OperationType.CREATE, path)
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- BACKUP & RESTORE ---

  suspend fun recordBackupMetadata(
    userId: String,
    label: String,
    fileName: String,
    recordCount: Long,
    type: BackupType,
    notes: String = "",
  ): Result<Unit> {
    var path = "users/$userId/backups"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val ref = userDoc(uid).collection("backups").document()
      path = ref.path
      val batch = db.batch()
      batch.set(
        ref,
        buildMap {
          put("label", label.trim().take(120))
          put("fileName", fileName.trim().take(160))
          put("recordCount", recordCount)
          put("backupType", type.name)
          if (notes.isNotBlank()) put("notes", notes.trim().take(400))
          put("createdAt", FieldValue.serverTimestamp())
        }
      )
      batch.set(
        userDoc(uid).collection("settings").document("business"),
        mapOf("lastBackupAtMs" to System.currentTimeMillis(), "updatedAt" to FieldValue.serverTimestamp()),
        SetOptions.merge(),
      )
      enqueueWrite(batch.commit(), OperationType.CREATE, path)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun restoreFromBackupJson(userId: String, jsonText: String): Result<Int> {
    var path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val root = JSONObject(jsonText)
      require(root.optString("app") == "BMS Daily REPORT") { "Invalid backup file format." }

      // Always log a pre-restore safety entry first
      recordBackupMetadata(
        userId = uid,
        label = "Pre-Restore Safety Marker",
        fileName = "pre_restore_${DateUtils.todayDateKey()}.json",
        recordCount = 0L,
        type = BackupType.PRE_RESTORE,
        notes = "Automatic marker saved before importing backup.",
      )

      var count = 0
      val servicesArr = root.optJSONArray("services") ?: JSONArray()
      for (i in 0 until servicesArr.length()) {
        val o = servicesArr.getJSONObject(i)
        val id = o.optString("id").ifBlank { "svc_imp_$i" }
        val ref = userDoc(uid).collection("services").document(sanitizeDocId(id))
        path = ref.path
        val snap = ref.get().await()
        val data = buildMap<String, Any> {
          put("name", o.getString("name").take(100))
          put("category", o.optString("category", "General").take(60))
          put("defaultChargePaise", o.optLong("defaultChargePaise", 0L))
          put("defaultIncomePaise", o.optLong("defaultIncomePaise", 0L))
          val desc = o.optString("description")
          if (desc.isNotBlank()) put("description", desc.take(400))
          put("activeStatus", o.optBoolean("activeStatus", true))
          put("archived", o.optBoolean("archived", false))
          put("updatedAt", FieldValue.serverTimestamp())
        }
        if (snap.exists()) ref.update(data).await() else ref.set(data + ("createdAt" to FieldValue.serverTimestamp())).await()
        count++
      }

      val txArr = root.optJSONArray("transactions") ?: JSONArray()
      for (i in 0 until txArr.length()) {
        val o = txArr.getJSONObject(i)
        val id = o.optString("id").ifBlank { "tx_imp_$i" }
        val ref = userDoc(uid).collection("transactions").document(sanitizeDocId(id))
        path = ref.path
        val snap = ref.get().await()
        val dk = o.optString("dateKey", DateUtils.todayDateKey())
        val data = buildMap<String, Any> {
          put("dateKey", dk)
          put("timeKey", o.optString("timeKey", "00:00"))
          put("monthKey", DateUtils.monthKeyFromDateKey(dk))
          o.optString("customerName").takeIf { it.isNotBlank() }?.let { put("customerName", it.take(120)) }
          o.optString("mobileNumber").takeIf { it.isNotBlank() }?.let { put("mobileNumber", it.take(24)) }
          put("serviceId", o.optString("serviceId", "custom").take(128))
          put("serviceNameSnapshot", o.optString("serviceNameSnapshot", "Service").take(100))
          put("serviceCategorySnapshot", o.optString("serviceCategorySnapshot", "General").take(60))
          put("transactionAmountPaise", o.optLong("transactionAmountPaise", 0L).coerceAtLeast(0L))
          put("businessIncomePaise", o.optLong("businessIncomePaise", 0L).coerceAtLeast(0L))
          put("paymentMode", o.optString("paymentMode", PaymentMode.CASH.name))
          put("paymentStatus", o.optString("paymentStatus", PaymentStatus.RECEIVED.name))
          o.optString("notes").takeIf { it.isNotBlank() }?.let { put("notes", it.take(500)) }
          o.optString("referenceNumber").takeIf { it.isNotBlank() }?.let { put("referenceNumber", it.take(80)) }
          put("recordStatus", o.optString("recordStatus", RecordStatus.ACTIVE.name))
          put("updatedAt", FieldValue.serverTimestamp())
        }
        if (snap.exists()) ref.update(data).await() else ref.set(data + ("createdAt" to FieldValue.serverTimestamp())).await()
        count++
      }

      val exArr = root.optJSONArray("expenses") ?: JSONArray()
      for (i in 0 until exArr.length()) {
        val o = exArr.getJSONObject(i)
        val id = o.optString("id").ifBlank { "ex_imp_$i" }
        val ref = userDoc(uid).collection("expenses").document(sanitizeDocId(id))
        path = ref.path
        val snap = ref.get().await()
        val dk = o.optString("dateKey", DateUtils.todayDateKey())
        val amt = o.optLong("amountPaise", 0L)
        if (amt <= 0L) continue
        val data = buildMap<String, Any> {
          put("dateKey", dk)
          put("timeKey", o.optString("timeKey", "00:00"))
          put("monthKey", DateUtils.monthKeyFromDateKey(dk))
          put("categoryId", o.optString("categoryId", "cat_other").take(128))
          put("categoryNameSnapshot", o.optString("categoryNameSnapshot", "Other Expenses").take(80))
          put("expenseName", o.optString("expenseName", "Expense").take(120))
          put("amountPaise", amt)
          put("paymentMode", o.optString("paymentMode", PaymentMode.CASH.name))
          put("expenseScope", o.optString("expenseScope", ExpenseScope.BUSINESS.name))
          put("entryMode", o.optString("entryMode", ExpenseEntryMode.INDIVIDUAL.name))
          o.optString("description").takeIf { it.isNotBlank() }?.let { put("description", it.take(400)) }
          o.optString("notes").takeIf { it.isNotBlank() }?.let { put("notes", it.take(500)) }
          put("recordStatus", o.optString("recordStatus", RecordStatus.ACTIVE.name))
          put("updatedAt", FieldValue.serverTimestamp())
        }
        if (snap.exists()) ref.update(data).await() else ref.set(data + ("createdAt" to FieldValue.serverTimestamp())).await()
        count++
      }

      logAuditInternal(
        uid = uid,
        action = "RESTORE_BACKUP",
        entityType = "backup",
        entityId = "restore_${DateUtils.todayDateKey()}",
        summary = "Restored $count records from JSON backup",
        dateKey = DateUtils.todayDateKey(),
      )
      Result.success(count)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  private fun addAuditToBatch(
    batch: com.google.firebase.firestore.WriteBatch,
    uid: String,
    action: String,
    entityType: String,
    entityId: String,
    summary: String,
    dateKey: String? = null,
  ) {
    val ref = userDoc(uid).collection("audit_logs").document()
    batch.set(
      ref,
      buildMap {
        put("action", action.take(60))
        put("entityType", entityType.take(60))
        put("entityId", sanitizeDocId(entityId))
        put("summary", summary.take(500))
        if (!dateKey.isNullOrBlank()) put("dateKey", dateKey.take(20))
        put("actorUid", uid)
        put("createdAt", FieldValue.serverTimestamp())
      }
    )
  }

  private fun logAuditInternal(
    uid: String,
    action: String,
    entityType: String,
    entityId: String,
    summary: String,
    dateKey: String? = null,
  ) {
    val ref = userDoc(uid).collection("audit_logs").document()
    enqueueWrite(
      ref.set(
        buildMap {
          put("action", action.take(60))
          put("entityType", entityType.take(60))
          put("entityId", sanitizeDocId(entityId))
          put("summary", summary.take(500))
          if (!dateKey.isNullOrBlank()) put("dateKey", dateKey.take(20))
          put("actorUid", uid)
          put("createdAt", FieldValue.serverTimestamp())
        }
      ),
      OperationType.CREATE,
      ref.path,
    )
  }

  private fun sanitizeDocId(raw: String): String =
    raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100).ifBlank { "doc_item" }

  companion object {
    private fun createConfiguredFirestore(appContext: Context): FirebaseFirestore {
      val databaseId = appContext.getString(R.string.firestore_database_id)
      val instance = FirebaseFirestore.getInstance(databaseId)
      try {
        instance.firestoreSettings = firestoreSettings {
          setLocalCacheSettings(
            persistentCacheSettings {
              // Unlimited cache ensures unsynced offline records and history are never evicted
              setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
            }
          )
        }
      } catch (_: Exception) {
        // Already configured once during process lifetime
      }
      return instance
    }

    fun currentFinancialYear(): String {
      val cal = java.util.Calendar.getInstance()
      val year = cal.get(java.util.Calendar.YEAR)
      val month = cal.get(java.util.Calendar.MONTH) + 1
      return if (month >= 4) {
        "$year-${((year + 1) % 100).toString().padStart(2, '0')}"
      } else {
        "${year - 1}-${(year % 100).toString().padStart(2, '0')}"
      }
    }
  }
}
