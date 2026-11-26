package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HbarSafethTransactionDao {

    @Query("SELECT * FROM hbar_safeth_transactions ORDER BY timestamp DESC LIMIT 100")
    fun observeAllTransactions(): Flow<List<HbarSafethTransactionEntity>>

    @Query("SELECT * FROM hbar_safeth_transactions WHERE direction = :direction ORDER BY timestamp DESC LIMIT 100")
    fun observeTransactionsByDirection(direction: String): Flow<List<HbarSafethTransactionEntity>>

    @Query("SELECT * FROM hbar_safeth_transactions WHERE status = :status ORDER BY timestamp DESC LIMIT 100")
    fun observeTransactionsByStatus(status: String): Flow<List<HbarSafethTransactionEntity>>

    @Query("SELECT * FROM hbar_safeth_transactions WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getByTransactionId(transactionId: String): HbarSafethTransactionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(transaction: HbarSafethTransactionEntity): Long

    @Query(
        """
        UPDATE hbar_safeth_transactions
        SET status = :status,
            transactionId = :transactionId,
            hbarAmountTinybars = :hbarAmountTinybars,
            safethCashAmount = :safethCashAmount,
            hbarUsdPriceMicros = :hbarUsdPriceMicros,
            details = :details
        WHERE id = :rowId
        """
    )
    suspend fun updateTransactionOutcome(
        rowId: Long,
        status: String,
        transactionId: String,
        hbarAmountTinybars: Long,
        safethCashAmount: Long,
        hbarUsdPriceMicros: Long,
        details: String,
    )

    @Query("DELETE FROM hbar_safeth_transactions")
    suspend fun clearTransactions()
}
