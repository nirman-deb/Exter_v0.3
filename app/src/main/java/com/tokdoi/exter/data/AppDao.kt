package com.tokdoi.exter.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {

    // --- Accounts ---
    @Query("SELECT * FROM accounts")
    fun getAllAccounts(): Flow<List<Account>>

    @Query("SELECT * FROM accounts WHERE id = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: String): Account?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(account: Account)

    @Update
    suspend fun updateAccount(account: Account)

    @Delete
    suspend fun deleteAccount(account: Account)

    @Query("UPDATE accounts SET balance = balance + :amount WHERE id = :accountId")
    suspend fun increaseAccountBalance(accountId: String, amount: Double)

    @Query("UPDATE accounts SET balance = balance - :amount WHERE id = :accountId")
    suspend fun decreaseAccountBalance(accountId: String, amount: Double)

    @Query("UPDATE accounts SET balance = balance + :amount WHERE id = :friendId")
    suspend fun increaseDebtBalance(friendId: String, amount: Double)

    @Query("UPDATE accounts SET balance = balance - :amount WHERE id = :friendId")
    suspend fun decreaseDebtBalance(friendId: String, amount: Double)

    // --- Transactions ---
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun getAllTransactions(): Flow<List<Transaction>>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC LIMIT 50")
    fun getRecentTransactions(): Flow<List<Transaction>>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM transactions WHERE type = :type")
    fun getTotalAmountByType(type: TransactionType): Flow<Double>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: Transaction)

    @Update
    suspend fun updateTransaction(transaction: Transaction)

    @Delete
    suspend fun deleteTransaction(transaction: Transaction)

    // --- SMS Queue ---
    @Query("SELECT * FROM pending_sms ORDER BY id DESC")
    fun getPendingSms(): Flow<List<PendingSms>>

    // Synchronous call explicitly for the Widget to prevent Deadlocks
    @Query("SELECT * FROM pending_sms ORDER BY id DESC")
    fun getPendingSmsSync(): List<PendingSms>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingSms(pendingSms: PendingSms)

    @Query("DELETE FROM pending_sms WHERE id = :smsId")
    suspend fun deletePendingSms(smsId: Int)

    // --- Loans & Schedules ---
    @Query("SELECT * FROM loans")
    fun getAllLoans(): Flow<List<Loan>>

    @Query("SELECT * FROM loans")
    suspend fun getAllLoansForBackup(): List<Loan>

    @Query("SELECT * FROM loans WHERE id = :loanId LIMIT 1")
    suspend fun getLoanById(loanId: String): Loan?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoan(loan: Loan)

    @Update
    suspend fun updateLoan(loan: Loan)

    @Delete
    suspend fun deleteLoan(loan: Loan)

    @Query("UPDATE loans SET status = :status, remainingPrincipal = :remaining WHERE id = :loanId")
    suspend fun updateLoanStatus(loanId: String, status: LoanStatus, remaining: Double)

    @Query("SELECT * FROM loan_schedules WHERE loanId = :loanId ORDER BY installmentNumber ASC")
    fun getSchedulesForLoan(loanId: String): Flow<List<LoanSchedule>>

    @Query("SELECT * FROM loan_schedules")
    suspend fun getAllSchedulesForBackup(): List<LoanSchedule>

    @Query("SELECT * FROM loan_schedules WHERE isPaid = 0 ORDER BY dueDate ASC")
    fun getAllUnpaidSchedules(): Flow<List<LoanSchedule>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoanSchedules(schedules: List<LoanSchedule>)

    @Query("UPDATE loan_schedules SET isPaid = :isPaid WHERE id = :scheduleId")
    suspend fun updateSchedulePaidStatus(scheduleId: String, isPaid: Boolean)

    @Query("DELETE FROM loan_schedules WHERE loanId = :loanId AND isPaid = 0")
    suspend fun deleteUnpaidSchedules(loanId: String)

    @Query("DELETE FROM loan_schedules WHERE loanId = :loanId")
    suspend fun deleteAllSchedulesForLoan(loanId: String)

    @Query("DELETE FROM loan_schedules WHERE id = :scheduleId")
    suspend fun deleteScheduleById(scheduleId: String)

    // --- Reward Rules ---
    @Query("SELECT * FROM reward_rules")
    fun getAllRewardRules(): Flow<List<RewardRule>>

    @Query("SELECT * FROM reward_rules")
    suspend fun getAllRewardRulesForBackup(): List<RewardRule>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRewardRule(rule: RewardRule)

    @Update
    suspend fun updateRewardRule(rule: RewardRule)

    @Delete
    suspend fun deleteRewardRule(rule: RewardRule)

    // --- Safe Local Wipe (Used ONLY after verified logout/account switch) ---
    @Query("DELETE FROM accounts")
    suspend fun wipeAccounts()

    @Query("DELETE FROM transactions")
    suspend fun wipeTransactions()

    @Query("DELETE FROM pending_sms")
    suspend fun wipePendingSms()

    @Query("DELETE FROM loans")
    suspend fun wipeLoans()

    @Query("DELETE FROM loan_schedules")
    suspend fun wipeLoanSchedules()

    @Query("DELETE FROM reward_rules")
    suspend fun wipeRewardRules()
}