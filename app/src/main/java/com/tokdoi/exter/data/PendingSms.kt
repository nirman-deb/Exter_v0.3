package com.tokdoi.exter.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_sms")
data class PendingSms(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val rawMessage: String,
    val extractedAmount: Double,
    val merchant: String,
    val timestamp: Long
)