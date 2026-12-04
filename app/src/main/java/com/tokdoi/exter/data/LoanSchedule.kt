package com.tokdoi.exter.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "loan_schedules")
data class LoanSchedule(
    @PrimaryKey val id: String,
    val loanId: String,
    val installmentNumber: Int,
    val dueDate: Long,
    val principalPart: Double = 0.0,
    val interestPart: Double = 0.0,
    val gstAmount: Double = 0.0,
    val emiAmount: Double, // This is now Principal + Interest + GST
    val isPaid: Boolean
)