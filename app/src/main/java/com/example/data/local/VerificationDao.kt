package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VerificationDao {
    @Query("SELECT * FROM verification_transactions ORDER BY timestampMillis DESC")
    fun observeAllTransactions(): Flow<List<VerificationTransactionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(entity: VerificationTransactionEntity)

    @Query(
        "UPDATE verification_transactions " +
            "SET status = :status, attemptsUsed = :attemptsUsed, errorCode = :errorCode, errorMessage = :errorMessage " +
            "WHERE transactionId = :transactionId"
    )
    suspend fun updateTransactionStatus(
        transactionId: String,
        status: String,
        attemptsUsed: Int,
        errorCode: String?,
        errorMessage: String?
    )

    @Query("DELETE FROM verification_transactions")
    suspend fun clearAllTransactions()

    @Insert
    suspend fun insertRateLimitEvent(event: RateLimitEventEntity)

    @Query(
        "SELECT timestampMillis FROM rate_limit_events " +
            "WHERE contactHash = :contactHash AND timestampMillis >= :sinceMillis " +
            "ORDER BY timestampMillis DESC"
    )
    suspend fun getRecentEventTimestamps(contactHash: String, sinceMillis: Long): List<Long>

    @Query("DELETE FROM rate_limit_events WHERE timestampMillis < :olderThanMillis")
    suspend fun pruneOldRateLimitEvents(olderThanMillis: Long)

    @Query("SELECT COUNT(*) FROM rate_limit_events WHERE timestampMillis >= :sinceMillis")
    fun observeGlobalRecentCount(sinceMillis: Long): Flow<Int>
}
