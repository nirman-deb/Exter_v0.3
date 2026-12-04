package com.tokdoi.exter.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.tokdoi.exter.data.*
import com.tokdoi.exter.notification.EmiScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

class AppViewModel(private val dao: AppDao) : ViewModel() {

    private var isSyncing = false

    // Stored listener handles so they can be cleanly detached on logout/destroy
    private var accListener: ListenerRegistration? = null
    private var txListener: ListenerRegistration? = null
    private var loanListener: ListenerRegistration? = null
    private var schListener: ListenerRegistration? = null
    private var ruleListener: ListenerRegistration? = null

    // Tracks in-flight Firestore writes until the server explicitly confirms them
    private val _pendingWrites = MutableStateFlow(0)

    // Surfaces any cloud read/write/permission error immediately to the UI
    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    fun clearSyncError() {
        _syncError.value = null
    }

    private fun getUid() = FirebaseAuth.getInstance().currentUser?.uid
    private fun db() = FirebaseFirestore.getInstance()
    private fun userDoc(uid: String) = db().collection("users").document(uid)

    // --- Document Serialization Helpers ---
    private fun accountToMap(acc: Account) = hashMapOf(
        "id" to acc.id,
        "name" to acc.name,
        "type" to acc.type.name,
        "balance" to acc.balance
    )

    private fun txToMap(tx: Transaction) = hashMapOf(
        "id" to tx.id,
        "amount" to tx.amount,
        "type" to tx.type.name,
        "fromAccountId" to tx.fromAccountId,
        "toAccountId" to tx.toAccountId,
        "category" to tx.category,
        "timestamp" to tx.timestamp,
        "paymentModeId" to tx.paymentModeId,
        "comment" to tx.comment
    )

    private fun loanToMap(loan: Loan) = hashMapOf(
        "id" to loan.id,
        "lenderName" to loan.lenderName,
        "totalPrincipal" to loan.totalPrincipal,
        "remainingPrincipal" to loan.remainingPrincipal,
        "interestRate" to loan.interestRate,
        "loanType" to loan.loanType.name,
        "emiDayOfMonth" to loan.emiDayOfMonth,
        "status" to loan.status.name,
        "startDate" to loan.startDate,
        "loanReferenceId" to loan.loanReferenceId,
        "isCreditCardLoan" to loan.isCreditCardLoan,
        "preclosurePenaltyPercent" to loan.preclosurePenaltyPercent
    )

    private fun scheduleToMap(sch: LoanSchedule) = hashMapOf(
        "id" to sch.id,
        "loanId" to sch.loanId,
        "installmentNumber" to sch.installmentNumber,
        "dueDate" to sch.dueDate,
        "emiAmount" to sch.emiAmount,
        "isPaid" to sch.isPaid,
        "principalPart" to sch.principalPart,
        "interestPart" to sch.interestPart,
        "gstAmount" to sch.gstAmount
    )

    private fun ruleToMap(rule: RewardRule) = hashMapOf(
        "id" to rule.id,
        "cardName" to rule.cardName,
        "cashbackRate" to rule.cashbackRate,
        "limitAmount" to rule.limitAmount,
        "limitCycle" to rule.limitCycle.name,
        "requiredCategory" to rule.requiredCategory,
        "isCreditCard" to rule.isCreditCard,
        "statementDate" to rule.statementDate,
        "dueDateOffset" to rule.dueDateOffset
    )

    // --- Single-Document Delta Sync Helpers (1 write per changed doc) ---
    private fun syncAccount(acc: Account) {
        val uid = getUid() ?: return
        _pendingWrites.update { it + 1 }
        userDoc(uid).collection("accounts").document(acc.id)
            .set(accountToMap(acc), SetOptions.merge())
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _syncError.value = null
                } else {
                    _syncError.value = "Cloud sync failed (Account): ${task.exception?.message}"
                }
                _pendingWrites.update { (it - 1).coerceAtLeast(0) }
            }
    }

    private suspend fun syncAccountById(accountId: String) {
        if (accountId == "main_wallet" || accountId == "external" || accountId.isBlank()) return
        dao.getAccountById(accountId)?.let { syncAccount(it) }
    }

    private fun syncTx(tx: Transaction) {
        val uid = getUid() ?: return
        _pendingWrites.update { it + 1 }
        userDoc(uid).collection("transactions").document(tx.id)
            .set(txToMap(tx), SetOptions.merge())
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _syncError.value = null
                } else {
                    _syncError.value = "Cloud sync failed (Transaction): ${task.exception?.message}"
                }
                _pendingWrites.update { (it - 1).coerceAtLeast(0) }
            }
    }

    private fun syncLoan(loan: Loan) {
        val uid = getUid() ?: return
        _pendingWrites.update { it + 1 }
        userDoc(uid).collection("loans").document(loan.id)
            .set(loanToMap(loan), SetOptions.merge())
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _syncError.value = null
                } else {
                    _syncError.value = "Cloud sync failed (Loan): ${task.exception?.message}"
                }
                _pendingWrites.update { (it - 1).coerceAtLeast(0) }
            }
    }

    private fun syncRule(rule: RewardRule) {
        val uid = getUid() ?: return
        _pendingWrites.update { it + 1 }
        userDoc(uid).collection("reward_rules").document(rule.id)
            .set(ruleToMap(rule), SetOptions.merge())
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _syncError.value = null
                } else {
                    _syncError.value = "Cloud sync failed (Reward Rule): ${task.exception?.message}"
                }
                _pendingWrites.update { (it - 1).coerceAtLeast(0) }
            }
    }

    private fun deleteCloudDoc(collection: String, docId: String) {
        val uid = getUid() ?: return
        _pendingWrites.update { it + 1 }
        userDoc(uid).collection(collection).document(docId)
            .delete()
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    _syncError.value = null
                } else {
                    _syncError.value = "Cloud delete failed ($collection): ${task.exception?.message}"
                }
                _pendingWrites.update { (it - 1).coerceAtLeast(0) }
            }
    }

    // --- 1. Live Data Streams ---
    val accounts: StateFlow<List<Account>> = dao.getAllAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transactions: StateFlow<List<Transaction>> = dao.getAllTransactions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTransactions: StateFlow<List<Transaction>> = dao.getRecentTransactions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalIncome: StateFlow<Double> = dao.getTotalAmountByType(TransactionType.INCOME)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val totalExpense: StateFlow<Double> = dao.getTotalAmountByType(TransactionType.EXPENSE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val pendingSms: StateFlow<List<PendingSms>> = dao.getPendingSms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val loans: StateFlow<List<Loan>> = dao.getAllLoans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rewardRules: StateFlow<List<RewardRule>> = dao.getAllRewardRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allUnpaidSchedules: StateFlow<List<LoanSchedule>> = dao.getAllUnpaidSchedules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- 2. Accounts & Transactions Engine (Targeted Delta Sync) ---
    fun insertAccount(account: Account) {
        viewModelScope.launch {
            dao.insertAccount(account)
            syncAccount(account)
        }
    }

    fun updateAccount(account: Account) {
        viewModelScope.launch {
            dao.updateAccount(account)
            syncAccount(account)
        }
    }

    fun deleteAccount(account: Account) {
        viewModelScope.launch {
            dao.deleteAccount(account)
            deleteCloudDoc("accounts", account.id)
        }
    }

    private suspend fun applyBalanceDelta(tx: Transaction, isReversing: Boolean) {
        if (tx.fromAccountId == "main_wallet" || tx.fromAccountId.isBlank()) return
        val targetAccount = dao.getAccountById(tx.fromAccountId) ?: return

        if (targetAccount.type == AccountType.FRIEND) {
            val shouldIncrease = if (isReversing) tx.type == TransactionType.INCOME else tx.type == TransactionType.EXPENSE
            if (shouldIncrease) {
                dao.increaseDebtBalance(tx.fromAccountId, tx.amount)
            } else {
                dao.decreaseDebtBalance(tx.fromAccountId, tx.amount)
            }
        } else {
            val shouldIncrease = if (isReversing) tx.type == TransactionType.EXPENSE else tx.type == TransactionType.INCOME
            if (shouldIncrease) {
                dao.increaseAccountBalance(tx.fromAccountId, tx.amount)
            } else {
                dao.decreaseAccountBalance(tx.fromAccountId, tx.amount)
            }
        }
    }

    fun insertTransaction(transaction: Transaction) {
        viewModelScope.launch {
            dao.insertTransaction(transaction)
            applyBalanceDelta(transaction, isReversing = false)

            // Sync ONLY this transaction + the single affected account (if any)
            syncTx(transaction)
            syncAccountById(transaction.fromAccountId)
        }
    }

    fun updateTransaction(transaction: Transaction) {
        viewModelScope.launch {
            val oldTx = transactions.value.find { it.id == transaction.id }

            if (oldTx != null) {
                applyBalanceDelta(oldTx, isReversing = true)
            }

            dao.updateTransaction(transaction)
            applyBalanceDelta(transaction, isReversing = false)

            // Sync ONLY this transaction + affected account(s)
            syncTx(transaction)
            if (oldTx != null && oldTx.fromAccountId != transaction.fromAccountId) {
                syncAccountById(oldTx.fromAccountId)
            }
            syncAccountById(transaction.fromAccountId)
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            applyBalanceDelta(transaction, isReversing = true)
            dao.deleteTransaction(transaction)

            // Delete ONLY this transaction + sync the single affected account's restored balance
            deleteCloudDoc("transactions", transaction.id)
            syncAccountById(transaction.fromAccountId)
        }
    }

    fun dismissSms(smsId: Int) {
        viewModelScope.launch { dao.deletePendingSms(smsId) }
    }

    // --- 3. Loan & EMI Engine (Targeted Delta Sync) ---
    fun getSchedulesForLoan(loanId: String) = dao.getSchedulesForLoan(loanId)

    fun insertLoanWithSchedules(context: Context, loan: Loan, schedules: List<LoanSchedule>) {
        viewModelScope.launch {
            dao.insertLoan(loan)
            if (schedules.isNotEmpty()) {
                dao.insertLoanSchedules(schedules)
            }
            val nextSchedule = schedules.firstOrNull { !it.isPaid }
            EmiScheduler.scheduleNextEmiAlarm(context, loan, nextSchedule)

            // Sync ONLY this new loan + its own schedules in chunked batches
            val uid = getUid() ?: return@launch
            val ops = mutableListOf<Pair<DocumentReference, Map<String, Any?>>>()
            ops.add(userDoc(uid).collection("loans").document(loan.id) to loanToMap(loan))
            schedules.forEach { sch ->
                ops.add(userDoc(uid).collection("loan_schedules").document(sch.id) to scheduleToMap(sch))
            }
            _pendingWrites.update { it + 1 }
            commitSetChunks(
                chunks = ops.chunked(400),
                index = 0,
                onSuccess = {
                    _syncError.value = null
                    _pendingWrites.update { (it - 1).coerceAtLeast(0) }
                },
                onFailure = { err ->
                    _syncError.value = "Cloud sync failed (Loan): $err"
                    _pendingWrites.update { (it - 1).coerceAtLeast(0) }
                }
            )
        }
    }

    fun updateLoan(loan: Loan) {
        viewModelScope.launch {
            dao.updateLoan(loan)
            syncLoan(loan)
        }
    }

    fun deleteLoan(loan: Loan) {
        viewModelScope.launch {
            val schedulesToDelete = dao.getSchedulesForLoan(loan.id).first()
            dao.deleteAllSchedulesForLoan(loan.id)
            dao.deleteLoan(loan)

            val uid = getUid() ?: return@launch
            val refsToDelete = mutableListOf<DocumentReference>()
            refsToDelete.add(userDoc(uid).collection("loans").document(loan.id))
            schedulesToDelete.forEach { sch ->
                refsToDelete.add(userDoc(uid).collection("loan_schedules").document(sch.id))
            }
            _pendingWrites.update { it + 1 }
            commitDeleteChunks(
                chunks = refsToDelete.chunked(400),
                index = 0,
                onSuccess = {
                    _syncError.value = null
                    _pendingWrites.update { (it - 1).coerceAtLeast(0) }
                },
                onFailure = { err ->
                    _syncError.value = "Cloud delete failed (Loan): $err"
                    _pendingWrites.update { (it - 1).coerceAtLeast(0) }
                }
            )
        }
    }

    fun markEmiPaid(context: Context, schedule: LoanSchedule, loan: Loan) {
        viewModelScope.launch {
            dao.updateSchedulePaidStatus(schedule.id, isPaid = true)
            val updatedRemaining = (loan.remainingPrincipal - schedule.emiAmount).coerceAtLeast(0.0)
            val updatedStatus = if (updatedRemaining == 0.0) LoanStatus.CLOSED else LoanStatus.ACTIVE
            dao.updateLoanStatus(loan.id, updatedStatus, updatedRemaining)

            val allSchedules = dao.getSchedulesForLoan(loan.id).first()
            val nextUnpaid = allSchedules.firstOrNull { !it.isPaid && it.id != schedule.id }
            EmiScheduler.scheduleNextEmiAlarm(context, loan, nextUnpaid)

            // Sync ONLY this 1 schedule + this 1 loan (2 writes total)
            val uid = getUid() ?: return@launch
            val batch = db().batch()
            val schRef = userDoc(uid).collection("loan_schedules").document(schedule.id)
            val loanRef = userDoc(uid).collection("loans").document(loan.id)
            batch.set(schRef, scheduleToMap(schedule.copy(isPaid = true)), SetOptions.merge())
            batch.set(
                loanRef,
                loanToMap(loan.copy(status = updatedStatus, remainingPrincipal = updatedRemaining)),
                SetOptions.merge()
            )
            _pendingWrites.update { it + 1 }
            batch.commit()
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        _syncError.value = null
                    } else {
                        _syncError.value = "Cloud sync failed (EMI): ${task.exception?.message}"
                    }
                    _pendingWrites.update { (it - 1).coerceAtLeast(0) }
                }
        }
    }

    fun precloseLoan(context: Context, loan: Loan, settlementAmount: Double) {
        viewModelScope.launch {
            val unpaidSchedules = dao.getSchedulesForLoan(loan.id).first().filter { !it.isPaid }

            dao.deleteUnpaidSchedules(loan.id)
            dao.updateLoanStatus(loan.id, LoanStatus.PRECLOSED, remaining = 0.0)
            EmiScheduler.cancelAlarm(context, loan.id)

            val uid = getUid() ?: return@launch
            syncLoan(loan.copy(status = LoanStatus.PRECLOSED, remainingPrincipal = 0.0))

            if (unpaidSchedules.isNotEmpty()) {
                val refs = unpaidSchedules.map { sch ->
                    userDoc(uid).collection("loan_schedules").document(sch.id)
                }
                _pendingWrites.update { it + 1 }
                commitDeleteChunks(
                    chunks = refs.chunked(400),
                    index = 0,
                    onSuccess = {
                        _syncError.value = null
                        _pendingWrites.update { (it - 1).coerceAtLeast(0) }
                    },
                    onFailure = { err ->
                        _syncError.value = "Cloud sync failed (Preclose): $err"
                        _pendingWrites.update { (it - 1).coerceAtLeast(0) }
                    }
                )
            }
        }
    }

    // --- 4. Rewards Engine (Targeted Delta Sync) ---
    fun insertRewardRule(rule: RewardRule) {
        viewModelScope.launch {
            dao.insertRewardRule(rule)
            syncRule(rule)
        }
    }

    fun updateRewardRule(rule: RewardRule) {
        viewModelScope.launch {
            dao.updateRewardRule(rule)
            syncRule(rule)
        }
    }

    fun deleteRewardRule(rule: RewardRule) {
        viewModelScope.launch {
            dao.deleteRewardRule(rule)
            deleteCloudDoc("reward_rules", rule.id)
        }
    }

    // --- 5. Firebase Real-Time Cloud Engine ---
    fun startCloudSync() {
        val uid = getUid() ?: return
        if (isSyncing) return
        isSyncing = true

        val userRef = userDoc(uid)

        accListener = userRef.collection("accounts")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _syncError.value = "Cloud listener error (Accounts): ${error.message}"
                    return@addSnapshotListener
                }
                snapshot?.documentChanges?.forEach { change ->
                    val doc = change.document
                    val account = Account(
                        id = doc.getString("id") ?: return@forEach,
                        name = doc.getString("name") ?: "",
                        type = try { AccountType.valueOf(doc.getString("type") ?: "BANK") } catch (e: Exception) { AccountType.BANK },
                        balance = doc.getDouble("balance") ?: 0.0
                    )
                    viewModelScope.launch {
                        if (change.type == DocumentChange.Type.REMOVED) dao.deleteAccount(account) else dao.insertAccount(account)
                    }
                }
            }

        txListener = userRef.collection("transactions")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _syncError.value = "Cloud listener error (Transactions): ${error.message}"
                    return@addSnapshotListener
                }
                snapshot?.documentChanges?.forEach { change ->
                    val doc = change.document
                    val tx = Transaction(
                        id = doc.getString("id") ?: return@forEach,
                        amount = doc.getDouble("amount") ?: 0.0,
                        type = try { TransactionType.valueOf(doc.getString("type") ?: "EXPENSE") } catch (e: Exception) { TransactionType.EXPENSE },
                        fromAccountId = doc.getString("fromAccountId") ?: "",
                        toAccountId = doc.getString("toAccountId") ?: "",
                        category = doc.getString("category") ?: "",
                        timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
                        paymentModeId = doc.getString("paymentModeId"),
                        comment = doc.getString("comment") ?: ""
                    )
                    viewModelScope.launch {
                        if (change.type == DocumentChange.Type.REMOVED) dao.deleteTransaction(tx) else dao.insertTransaction(tx)
                    }
                }
            }

        loanListener = userRef.collection("loans")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _syncError.value = "Cloud listener error (Loans): ${error.message}"
                    return@addSnapshotListener
                }
                snapshot?.documentChanges?.forEach { change ->
                    val doc = change.document
                    val loan = Loan(
                        id = doc.getString("id") ?: return@forEach,
                        lenderName = doc.getString("lenderName") ?: "",
                        totalPrincipal = doc.getDouble("totalPrincipal") ?: 0.0,
                        remainingPrincipal = doc.getDouble("remainingPrincipal") ?: 0.0,
                        interestRate = doc.getDouble("interestRate"),
                        loanType = try { LoanType.valueOf(doc.getString("loanType") ?: "PERSONAL") } catch (e: Exception) { LoanType.PERSONAL },
                        emiDayOfMonth = doc.getLong("emiDayOfMonth")?.toInt() ?: 5,
                        status = try { LoanStatus.valueOf(doc.getString("status") ?: "ACTIVE") } catch (e: Exception) { LoanStatus.ACTIVE },
                        startDate = doc.getLong("startDate") ?: System.currentTimeMillis(),
                        loanReferenceId = doc.getString("loanReferenceId") ?: "",
                        isCreditCardLoan = doc.getBoolean("isCreditCardLoan") ?: false,
                        preclosurePenaltyPercent = doc.getDouble("preclosurePenaltyPercent") ?: 0.0
                    )
                    viewModelScope.launch {
                        if (change.type == DocumentChange.Type.REMOVED) dao.deleteLoan(loan) else dao.insertLoan(loan)
                    }
                }
            }

        schListener = userRef.collection("loan_schedules")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _syncError.value = "Cloud listener error (Schedules): ${error.message}"
                    return@addSnapshotListener
                }
                val schedulesToAdd = mutableListOf<LoanSchedule>()
                val scheduleIdsToDelete = mutableListOf<String>()
                snapshot?.documentChanges?.forEach { change ->
                    val doc = change.document
                    val id = doc.getString("id") ?: return@forEach
                    if (change.type == DocumentChange.Type.REMOVED) {
                        scheduleIdsToDelete.add(id)
                    } else {
                        val loanId = doc.getString("loanId") ?: return@forEach
                        schedulesToAdd.add(
                            LoanSchedule(
                                id = id,
                                loanId = loanId,
                                installmentNumber = doc.getLong("installmentNumber")?.toInt() ?: 1,
                                dueDate = doc.getLong("dueDate") ?: System.currentTimeMillis(),
                                emiAmount = doc.getDouble("emiAmount") ?: 0.0,
                                isPaid = doc.getBoolean("isPaid") ?: false,
                                principalPart = doc.getDouble("principalPart") ?: 0.0,
                                interestPart = doc.getDouble("interestPart") ?: 0.0,
                                gstAmount = doc.getDouble("gstAmount") ?: 0.0
                            )
                        )
                    }
                }
                if (schedulesToAdd.isNotEmpty() || scheduleIdsToDelete.isNotEmpty()) {
                    viewModelScope.launch {
                        if (schedulesToAdd.isNotEmpty()) dao.insertLoanSchedules(schedulesToAdd)
                        scheduleIdsToDelete.forEach { dao.deleteScheduleById(it) }
                    }
                }
            }

        ruleListener = userRef.collection("reward_rules")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _syncError.value = "Cloud listener error (Rewards): ${error.message}"
                    return@addSnapshotListener
                }
                snapshot?.documentChanges?.forEach { change ->
                    val doc = change.document
                    val rule = RewardRule(
                        id = doc.getString("id") ?: return@forEach,
                        cardName = doc.getString("cardName") ?: "",
                        cashbackRate = doc.getDouble("cashbackRate") ?: 0.0,
                        limitAmount = doc.getDouble("limitAmount") ?: 0.0,
                        limitCycle = try { LimitCycle.valueOf(doc.getString("limitCycle") ?: "UNLIMITED") } catch (e: Exception) { LimitCycle.UNLIMITED },
                        requiredCategory = doc.getString("requiredCategory") ?: "",
                        isCreditCard = doc.getBoolean("isCreditCard") ?: false,
                        statementDate = doc.getLong("statementDate")?.toInt() ?: 1,
                        dueDateOffset = doc.getLong("dueDateOffset")?.toInt() ?: 20
                    )
                    viewModelScope.launch {
                        if (change.type == DocumentChange.Type.REMOVED) dao.deleteRewardRule(rule) else dao.insertRewardRule(rule)
                    }
                }
            }
    }

    fun stopCloudSync() {
        accListener?.remove(); accListener = null
        txListener?.remove(); txListener = null
        loanListener?.remove(); loanListener = null
        schListener?.remove(); schListener = null
        ruleListener?.remove(); ruleListener = null
        isSyncing = false
    }

    override fun onCleared() {
        super.onCleared()
        stopCloudSync()
    }

    // --- Chunked Batch Helpers (Prevents oversized single-batch failures) ---
    private fun commitSetChunks(
        chunks: List<List<Pair<DocumentReference, Map<String, Any?>>>>,
        index: Int,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (index >= chunks.size) {
            onSuccess()
            return
        }
        val batch = db().batch()
        chunks[index].forEach { (ref, data) ->
            batch.set(ref, data, SetOptions.merge())
        }
        batch.commit()
            .addOnSuccessListener { commitSetChunks(chunks, index + 1, onSuccess, onFailure) }
            .addOnFailureListener { e -> onFailure(e.message ?: "Unknown Firestore error") }
    }

    private fun commitDeleteChunks(
        chunks: List<List<DocumentReference>>,
        index: Int,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        if (index >= chunks.size) {
            onSuccess()
            return
        }
        val batch = db().batch()
        chunks[index].forEach { ref -> batch.delete(ref) }
        batch.commit()
            .addOnSuccessListener { commitDeleteChunks(chunks, index + 1, onSuccess, onFailure) }
            .addOnFailureListener { e -> onFailure(e.message ?: "Unknown Firestore error") }
    }

    // --- Manual Full Backup (Use ONLY via Backup button or error recovery) ---
    fun backupToCloud(onMessage: (String) -> Unit) {
        backupToCloudWithResult(
            onSuccess = { onMessage("Backup Successful! All data secured in cloud.") },
            onFailure = { err -> onMessage("Backup Failed: $err") }
        )
    }

    private fun backupToCloudWithResult(onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        val uid = getUid()
        if (uid == null) {
            onFailure("Not logged in")
            return
        }

        viewModelScope.launch {
            try {
                val userRef = userDoc(uid)
                val operations = mutableListOf<Pair<DocumentReference, Map<String, Any?>>>()

                dao.getAllAccounts().first().forEach { acc ->
                    operations.add(userRef.collection("accounts").document(acc.id) to accountToMap(acc))
                }
                dao.getAllTransactions().first().forEach { tx ->
                    operations.add(userRef.collection("transactions").document(tx.id) to txToMap(tx))
                }
                dao.getAllLoansForBackup().forEach { loan ->
                    operations.add(userRef.collection("loans").document(loan.id) to loanToMap(loan))
                }
                dao.getAllSchedulesForBackup().forEach { sch ->
                    operations.add(userRef.collection("loan_schedules").document(sch.id) to scheduleToMap(sch))
                }
                dao.getAllRewardRulesForBackup().forEach { rule ->
                    operations.add(userRef.collection("reward_rules").document(rule.id) to ruleToMap(rule))
                }

                if (operations.isEmpty()) {
                    _syncError.value = null
                    onSuccess()
                    return@launch
                }

                commitSetChunks(
                    chunks = operations.chunked(400),
                    index = 0,
                    onSuccess = {
                        _syncError.value = null
                        onSuccess()
                    },
                    onFailure = { err ->
                        _syncError.value = "Backup failed: $err"
                        onFailure(err)
                    }
                )
            } catch (e: Exception) {
                val msg = e.message ?: "Local database error"
                _syncError.value = "Database Error: $msg"
                onFailure(msg)
            }
        }
    }

    // --- Safe Zero-Write Logout ---
    // Uses our exact in-flight write counter instead of waitForPendingWrites().
    // Instant & 0 extra writes when already synced; protects unsynced offline edits.
    fun logoutAndWipeLocalData(
        forceWipe: Boolean = false,
        onComplete: () -> Unit,
        onBackupFailed: (String) -> Unit = {}
    ) {
        val performWipe = {
            stopCloudSync()
            _syncError.value = null
            _pendingWrites.value = 0
            viewModelScope.launch(Dispatchers.IO) {
                dao.wipeAccounts()
                dao.wipeTransactions()
                dao.wipePendingSms()
                dao.wipeLoans()
                dao.wipeLoanSchedules()
                dao.wipeRewardRules()
                withContext(Dispatchers.Main) {
                    onComplete()
                }
            }
        }

        if (forceWipe) {
            performWipe()
            return
        }

        // If a prior sync error happened, retry full backup first so nothing is lost
        if (_syncError.value != null) {
            backupToCloudWithResult(
                onSuccess = { performWipe() },
                onFailure = { err -> onBackupFailed(err) }
            )
            return
        }

        // All writes already confirmed by Firebase server -> instant 0-write logout
        if (_pendingWrites.value == 0) {
            performWipe()
            return
        }

        // Wait up to 8s for active in-flight write(s) to receive server confirmation
        viewModelScope.launch {
            val allConfirmed = withTimeoutOrNull(8_000L) {
                _pendingWrites.first { it == 0 }
                true
            } ?: false

            if (allConfirmed && _syncError.value == null) {
                performWipe()
            } else if (_syncError.value != null) {
                onBackupFailed(_syncError.value!!)
            } else {
                val remaining = _pendingWrites.value
                onBackupFailed("$remaining change(s) haven't finished syncing to Firebase yet. Check your internet connection.")
            }
        }
    }

    // Explicit manual restore (for fresh logins/reinstalls)
    fun restoreFromCloud(onMessage: (String) -> Unit) {
        val uid = getUid()
        if (uid == null) {
            onMessage("Error: Not logged in")
            return
        }

        val userRef = userDoc(uid)
        var restoreCount = 0
        var hasFailed = false
        val targetCount = 5

        fun checkRestoreComplete() {
            restoreCount++
            if (restoreCount == targetCount && !hasFailed) {
                _syncError.value = null
                onMessage("Restore Complete! Data synced to device.")
            }
        }

        fun handleFailure(collection: String, e: Exception) {
            if (!hasFailed) {
                hasFailed = true
                val msg = "Restore Failed ($collection): ${e.message}"
                _syncError.value = msg
                onMessage(msg)
            }
        }

        userRef.collection("reward_rules").get()
            .addOnSuccessListener { snapshot ->
                viewModelScope.launch {
                    snapshot.documents.forEach { doc ->
                        val cycleStr = doc.getString("limitCycle") ?: "UNLIMITED"
                        dao.insertRewardRule(
                            RewardRule(
                                id = doc.getString("id") ?: return@forEach,
                                cardName = doc.getString("cardName") ?: "",
                                cashbackRate = doc.getDouble("cashbackRate") ?: 0.0,
                                limitAmount = doc.getDouble("limitAmount") ?: 0.0,
                                limitCycle = try { LimitCycle.valueOf(cycleStr) } catch (e: Exception) { LimitCycle.UNLIMITED },
                                requiredCategory = doc.getString("requiredCategory") ?: "",
                                isCreditCard = doc.getBoolean("isCreditCard") ?: false,
                                statementDate = doc.getLong("statementDate")?.toInt() ?: 1,
                                dueDateOffset = doc.getLong("dueDateOffset")?.toInt() ?: 20
                            )
                        )
                    }
                    checkRestoreComplete()
                }
            }
            .addOnFailureListener { e -> handleFailure("Rewards", e) }

        userRef.collection("transactions").get()
            .addOnSuccessListener { snapshot ->
                viewModelScope.launch {
                    snapshot.documents.forEach { doc ->
                        val typeStr = doc.getString("type") ?: "EXPENSE"
                        dao.insertTransaction(
                            Transaction(
                                id = doc.getString("id") ?: return@forEach,
                                amount = doc.getDouble("amount") ?: 0.0,
                                type = try { TransactionType.valueOf(typeStr) } catch (e: Exception) { TransactionType.EXPENSE },
                                fromAccountId = doc.getString("fromAccountId") ?: "",
                                toAccountId = doc.getString("toAccountId") ?: "",
                                category = doc.getString("category") ?: "",
                                timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
                                paymentModeId = doc.getString("paymentModeId"),
                                comment = doc.getString("comment") ?: ""
                            )
                        )
                    }
                    checkRestoreComplete()
                }
            }
            .addOnFailureListener { e -> handleFailure("Transactions", e) }

        userRef.collection("accounts").get()
            .addOnSuccessListener { snapshot ->
                viewModelScope.launch {
                    snapshot.documents.forEach { doc ->
                        val typeStr = doc.getString("type") ?: "BANK"
                        dao.insertAccount(
                            Account(
                                id = doc.getString("id") ?: return@forEach,
                                name = doc.getString("name") ?: "",
                                type = try { AccountType.valueOf(typeStr) } catch (e: Exception) { AccountType.BANK },
                                balance = doc.getDouble("balance") ?: 0.0
                            )
                        )
                    }
                    checkRestoreComplete()
                }
            }
            .addOnFailureListener { e -> handleFailure("Accounts", e) }

        userRef.collection("loans").get()
            .addOnSuccessListener { snapshot ->
                viewModelScope.launch {
                    snapshot.documents.forEach { doc ->
                        val typeStr = doc.getString("loanType") ?: "PERSONAL"
                        val statusStr = doc.getString("status") ?: "ACTIVE"
                        dao.insertLoan(
                            Loan(
                                id = doc.getString("id") ?: return@forEach,
                                lenderName = doc.getString("lenderName") ?: "",
                                totalPrincipal = doc.getDouble("totalPrincipal") ?: 0.0,
                                remainingPrincipal = doc.getDouble("remainingPrincipal") ?: 0.0,
                                interestRate = doc.getDouble("interestRate"),
                                loanType = try { LoanType.valueOf(typeStr) } catch (e: Exception) { LoanType.PERSONAL },
                                emiDayOfMonth = doc.getLong("emiDayOfMonth")?.toInt() ?: 5,
                                status = try { LoanStatus.valueOf(statusStr) } catch (e: Exception) { LoanStatus.ACTIVE },
                                startDate = doc.getLong("startDate") ?: System.currentTimeMillis(),
                                loanReferenceId = doc.getString("loanReferenceId") ?: "",
                                isCreditCardLoan = doc.getBoolean("isCreditCardLoan") ?: false,
                                preclosurePenaltyPercent = doc.getDouble("preclosurePenaltyPercent") ?: 0.0
                            )
                        )
                    }
                    checkRestoreComplete()
                }
            }
            .addOnFailureListener { e -> handleFailure("Loans", e) }

        userRef.collection("loan_schedules").get()
            .addOnSuccessListener { snapshot ->
                viewModelScope.launch {
                    val schedules = snapshot.documents.mapNotNull { doc ->
                        LoanSchedule(
                            id = doc.getString("id") ?: return@mapNotNull null,
                            loanId = doc.getString("loanId") ?: return@mapNotNull null,
                            installmentNumber = doc.getLong("installmentNumber")?.toInt() ?: 1,
                            dueDate = doc.getLong("dueDate") ?: System.currentTimeMillis(),
                            emiAmount = doc.getDouble("emiAmount") ?: 0.0,
                            isPaid = doc.getBoolean("isPaid") ?: false,
                            principalPart = doc.getDouble("principalPart") ?: 0.0,
                            interestPart = doc.getDouble("interestPart") ?: 0.0,
                            gstAmount = doc.getDouble("gstAmount") ?: 0.0
                        )
                    }
                    if (schedules.isNotEmpty()) dao.insertLoanSchedules(schedules)
                    checkRestoreComplete()
                }
            }
            .addOnFailureListener { e -> handleFailure("Schedules", e) }
    }
}

class AppViewModelFactory(private val dao: AppDao) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AppViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return AppViewModel(dao) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}