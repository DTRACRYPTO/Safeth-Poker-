package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class HbarSafethDirection {
    DEPOSIT,
    WITHDRAWAL,
}

enum class HbarSafethTxStatus {
    PENDING,
    CONFIRMED,
    FAILED,
}

@Entity(tableName = "hbar_safeth_transactions")
data class HbarSafethTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val direction: String,
    val status: String,
    val transactionId: String,
    val hbarAmountTinybars: Long,
    val safethCashAmount: Long,
    val hbarUsdPriceMicros: Long,
    val network: String,
    val accountId: String,
    val details: String = "",
)
