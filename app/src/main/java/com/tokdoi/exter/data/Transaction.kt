package com.tokdoi.exter.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class TransactionType {
    INCOME, EXPENSE
}

@Entity(tableName = "transactions")
data class Transaction(
    @PrimaryKey val id: String,
    val amount: Double,
    val type: TransactionType,
    val fromAccountId: String,
    val toAccountId: String,
    val category: String,
    val timestamp: Long,
    val paymentModeId: String? = null,
    val comment: String = "" // Added new property
)