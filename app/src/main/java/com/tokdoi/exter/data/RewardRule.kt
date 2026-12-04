package com.tokdoi.exter.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class LimitCycle {
    MONTHLY, QUARTERLY, UNLIMITED
}

@Entity(tableName = "reward_rules")
data class RewardRule(
    @PrimaryKey val id: String,
    val cardName: String,
    val cashbackRate: Double,
    val limitAmount: Double,
    val limitCycle: LimitCycle,
    val requiredCategory: String,
    val isCreditCard: Boolean = false, // Distinguishes CCs from Debit Cards
    val statementDate: Int = 1,        // Day of the month (1-28) the bill generates
    val dueDateOffset: Int = 20        // Grace period in days (e.g., 20 days after statement)
)