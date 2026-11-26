package com.example.data

import com.example.hedera.HbarSafethTransactionLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class PokerRepository(
    private val dao: PokerDao,
    private val transactionDao: HbarSafethTransactionDao? = null,
) : HbarSafethTransactionLogger {

    val profile: Flow<PlayerProfileEntity> = dao.observeProfile().map { existing ->
        existing ?: PlayerProfileEntity()
    }

    val recentSettlements: Flow<List<HandSettlementEntity>> = dao.observeRecentSettlements()

    val hbarSafethTransactions: Flow<List<HbarSafethTransactionEntity>> =
        transactionDao?.observeAllTransactions() ?: flowOf(emptyList())

    fun observeTransactionsByDirection(direction: HbarSafethDirection): Flow<List<HbarSafethTransactionEntity>> {
        return transactionDao?.observeTransactionsByDirection(direction.name) ?: flowOf(emptyList())
    }

    fun observeTransactionsByStatus(status: HbarSafethTxStatus): Flow<List<HbarSafethTransactionEntity>> {
        return transactionDao?.observeTransactionsByStatus(status.name) ?: flowOf(emptyList())
    }

    suspend fun ensureInitialized(): PlayerProfileEntity {
        val existing = dao.getProfileOnce()
        if (existing != null) return existing
        val initial = PlayerProfileEntity()
        dao.upsertProfile(initial)
        return initial
    }

    suspend fun updateAlias(newAlias: String) {
        val current = ensureInitialized()
        val sanitized = newAlias.trim().take(18).ifEmpty { "Player One" }
        dao.upsertProfile(current.copy(alias = sanitized))
    }

    suspend fun claimFreePracticeRefill(amount: Long = 2_500L) {
        val current = ensureInitialized()
        dao.upsertProfile(
            current.copy(
                practiceChips = current.practiceChips + amount,
                refillsClaimed = current.refillsClaimed + 1,
            )
        )
    }

    suspend fun creditSafethCashDeposit(amount: Long) {
        if (amount <= 0L) return
        val current = ensureInitialized()
        dao.upsertProfile(
            current.copy(
                practiceChips = current.practiceChips + amount,
            )
        )
    }

    suspend fun deductSafethCashForHbarConversion(amount: Long): Boolean {
        if (amount <= 0L) return false
        val current = ensureInitialized()
        if (current.practiceChips < amount) return false
        dao.upsertProfile(
            current.copy(
                practiceChips = current.practiceChips - amount,
            )
        )
        return true
    }

    override suspend fun logPendingConversion(
        direction: String,
        hbarAmountTinybars: Long,
        safethCashAmount: Long,
        hbarUsdPriceMicros: Long,
        network: String,
        accountId: String,
        details: String,
    ): Long {
        val daoRef = transactionDao ?: return 0L
        return daoRef.insertTransaction(
            HbarSafethTransactionEntity(
                timestamp = System.currentTimeMillis(),
                direction = direction,
                status = HbarSafethTxStatus.PENDING.name,
                transactionId = "",
                hbarAmountTinybars = hbarAmountTinybars,
                safethCashAmount = safethCashAmount,
                hbarUsdPriceMicros = hbarUsdPriceMicros,
                network = network,
                accountId = accountId,
                details = details,
            )
        )
    }

    override suspend fun completeConversionLog(
        rowId: Long,
        status: String,
        transactionId: String,
        hbarAmountTinybars: Long,
        safethCashAmount: Long,
        hbarUsdPriceMicros: Long,
        details: String,
    ) {
        val daoRef = transactionDao ?: return
        if (rowId > 0L) {
            daoRef.updateTransactionOutcome(
                rowId = rowId,
                status = status,
                transactionId = transactionId,
                hbarAmountTinybars = hbarAmountTinybars,
                safethCashAmount = safethCashAmount,
                hbarUsdPriceMicros = hbarUsdPriceMicros,
                details = details,
            )
        }
    }

    suspend fun deductBuyIn(buyInAmount: Long): Boolean {
        val current = ensureInitialized()
        if (current.practiceChips < buyInAmount) return false
        dao.upsertProfile(current.copy(practiceChips = current.practiceChips - buyInAmount))
        return true
    }

    suspend fun returnTableStack(remainingStack: Long) {
        if (remainingStack <= 0L) return
        val current = ensureInitialized()
        dao.upsertProfile(current.copy(practiceChips = current.practiceChips + remainingStack))
    }

    suspend fun recordHandResult(
        tableName: String,
        blindsLabel: String,
        totalPot: Long,
        playerWonAmount: Long,
        playerNetDelta: Long,
        winnerSummary: String,
        winningHand: String,
        breakdownLines: String,
    ) {
        val current = ensureInitialized()
        val wonHand = playerWonAmount > 0L
        dao.upsertProfile(
            current.copy(
                handsPlayed = current.handsPlayed + 1,
                handsWon = current.handsWon + if (wonHand) 1 else 0,
                biggestPotWon = maxOf(current.biggestPotWon, if (wonHand) totalPot else 0L),
            )
        )
        dao.insertSettlement(
            HandSettlementEntity(
                tableName = tableName,
                blindsLabel = blindsLabel,
                totalPot = totalPot,
                playerNetDelta = playerNetDelta,
                winnerSummary = winnerSummary,
                winningHand = winningHand,
                breakdownLines = breakdownLines,
            )
        )
    }

    suspend fun clearHistory() {
        dao.clearSettlements()
    }

    suspend fun clearConversionHistory() {
        transactionDao?.clearTransactions()
    }
}
