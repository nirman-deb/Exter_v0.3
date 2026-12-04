package com.tokdoi.exter.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey val id: String, // E.g., UUID string
    val name: String,           // E.g., "SBI Savings", "Sabyasachi"
    val type: AccountType,      // E.g., BANK, CASH, FRIEND
    val balance: Double
)

enum class AccountType {
    BANK, CREDIT_CARD, CASH, FRIEND
}