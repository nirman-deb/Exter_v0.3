package com.tokdoi.exter.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LoanType { PERSONAL, HOME, CAR, EDUCATION, OTHER }
enum class LoanStatus { ACTIVE, CLOSED, PRECLOSED }

@Entity(tableName = "loans")
data class Loan(
    @PrimaryKey val id: String,
    val lenderName: String,
    val totalPrincipal: Double,
    val remainingPrincipal: Double,
    val interestRate: Double?,
    val loanType: LoanType,
    val emiDayOfMonth: Int,
    val status: LoanStatus,
    val startDate: Long,
    val loanReferenceId: String = "",
    val isCreditCardLoan: Boolean = false,
    val preclosurePenaltyPercent: Double = 0.0
)