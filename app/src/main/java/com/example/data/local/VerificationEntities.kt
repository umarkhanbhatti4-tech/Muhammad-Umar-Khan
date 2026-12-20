package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "verification_transactions",
    indices = [Index(value = ["timestampMillis"])]
)
data class VerificationTransactionEntity(
    @PrimaryKey val transactionId: String,
    val channel: String,
    val maskedContact: String,
    val countryIso: String?,
    val providerName: String,
    val status: String,
    val isDemo: Boolean,
    val attemptsUsed: Int,
    val latencyMs: Long,
    val errorCode: String?,
    val errorMessage: String?,
    val timestampMillis: Long
)

@Entity(
    tableName = "rate_limit_events",
    indices = [Index(value = ["contactHash", "timestampMillis"])]
)
data class RateLimitEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactHash: String,
    val timestampMillis: Long
)
