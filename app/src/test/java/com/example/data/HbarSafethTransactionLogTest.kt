package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HbarSafethTransactionLogTest {

    @Test
    fun `logs pending deposit and withdrawal conversions and updates status and transaction IDs`() = runBlocking {
        val fakePokerDao = FakePokerDao()
        val fakeTxDao = FakeHbarSafethTransactionDao()
        val repository = PokerRepository(dao = fakePokerDao, transactionDao = fakeTxDao)

        // 1. Log pending HBAR deposit -> Safeth Cash
        val depositRowId = repository.logPendingConversion(
            direction = HbarSafethDirection.DEPOSIT.name,
            hbarAmountTinybars = 1_000_000_000L, // 10 HBAR
            safethCashAmount = 150L,
            hbarUsdPriceMicros = 150_000L, // $0.15/HBAR
            network = "TESTNET",
            accountId = "0.0.12345",
            details = "Pending deposit",
        )
        assertTrue(depositRowId > 0L)

        val pendingList = repository.hbarSafethTransactions.first()
        assertEquals(1, pendingList.size)
        assertEquals(HbarSafethTxStatus.PENDING.name, pendingList.first().status)
        assertTrue(pendingList.first().timestamp > 0L)

        // 2. Confirm deposit with Hedera transaction ID
        repository.completeConversionLog(
            rowId = depositRowId,
            status = HbarSafethTxStatus.CONFIRMED.name,
            transactionId = "0.0.12345@1732550000.000000001",
            hbarAmountTinybars = 1_000_000_000L,
            safethCashAmount = 150L,
            hbarUsdPriceMicros = 150_000L,
            details = "Deposited 10 ℏ → +150 Safeth Cash",
        )

        val confirmed = fakeTxDao.getByTransactionId("0.0.12345@1732550000.000000001")
        assertNotNull(confirmed)
        assertEquals(HbarSafethTxStatus.CONFIRMED.name, confirmed?.status)
        assertEquals(HbarSafethDirection.DEPOSIT.name, confirmed?.direction)

        // 3. Log a withdrawal conversion and verify FAILED outcome tracking
        val withdrawRowId = repository.logPendingConversion(
            direction = HbarSafethDirection.WITHDRAWAL.name,
            hbarAmountTinybars = 2_000_000_000L,
            safethCashAmount = 100L,
            hbarUsdPriceMicros = 50_000L,
            network = "TESTNET",
            accountId = "0.0.12345",
            details = "Pending withdrawal",
        )
        repository.completeConversionLog(
            rowId = withdrawRowId,
            status = HbarSafethTxStatus.FAILED.name,
            transactionId = "0.0.12345@1732550005.000000002",
            hbarAmountTinybars = 2_000_000_000L,
            safethCashAmount = 100L,
            hbarUsdPriceMicros = 50_000L,
            details = "Insufficient HBAR peg reserve",
        )

        val withdrawals = repository.observeTransactionsByDirection(HbarSafethDirection.WITHDRAWAL).first()
        assertEquals(1, withdrawals.size)
        assertEquals(HbarSafethTxStatus.FAILED.name, withdrawals.first().status)
        assertEquals("0.0.12345@1732550005.000000002", withdrawals.first().transactionId)

        // 4. Clear conversion history
        repository.clearConversionHistory()
        assertTrue(repository.hbarSafethTransactions.first().isEmpty())
    }

    private class FakePokerDao : PokerDao {
        private val profileFlow = MutableStateFlow<PlayerProfileEntity?>(PlayerProfileEntity())
        private val settlementsFlow = MutableStateFlow<List<HandSettlementEntity>>(emptyList())

        override fun observeProfile(): Flow<PlayerProfileEntity?> = profileFlow
        override suspend fun getProfileOnce(): PlayerProfileEntity? = profileFlow.value
        override suspend fun upsertProfile(profile: PlayerProfileEntity) {
            profileFlow.value = profile
        }
        override fun observeRecentSettlements(): Flow<List<HandSettlementEntity>> = settlementsFlow
        override suspend fun insertSettlement(settlement: HandSettlementEntity) {
            settlementsFlow.value = listOf(settlement) + settlementsFlow.value
        }
        override suspend fun clearSettlements() {
            settlementsFlow.value = emptyList()
        }
    }

    private class FakeHbarSafethTransactionDao : HbarSafethTransactionDao {
        private var nextId = 1L
        private val rowsFlow = MutableStateFlow<List<HbarSafethTransactionEntity>>(emptyList())

        override fun observeAllTransactions(): Flow<List<HbarSafethTransactionEntity>> = rowsFlow

        override fun observeTransactionsByDirection(direction: String): Flow<List<HbarSafethTransactionEntity>> =
            rowsFlow.map { list -> list.filter { it.direction == direction } }

        override fun observeTransactionsByStatus(status: String): Flow<List<HbarSafethTransactionEntity>> =
            rowsFlow.map { list -> list.filter { it.status == status } }

        override suspend fun getByTransactionId(transactionId: String): HbarSafethTransactionEntity? =
            rowsFlow.value.firstOrNull { it.transactionId == transactionId }

        override suspend fun insertTransaction(transaction: HbarSafethTransactionEntity): Long {
            val id = if (transaction.id == 0L) nextId++ else transaction.id
            val stored = transaction.copy(id = id)
            rowsFlow.value = (listOf(stored) + rowsFlow.value.filterNot { it.id == id })
                .sortedByDescending { it.timestamp }
            return id
        }

        override suspend fun updateTransactionOutcome(
            rowId: Long,
            status: String,
            transactionId: String,
            hbarAmountTinybars: Long,
            safethCashAmount: Long,
            hbarUsdPriceMicros: Long,
            details: String,
        ) {
            rowsFlow.value = rowsFlow.value.map { row ->
                if (row.id == rowId) {
                    row.copy(
                        status = status,
                        transactionId = transactionId,
                        hbarAmountTinybars = hbarAmountTinybars,
                        safethCashAmount = safethCashAmount,
                        hbarUsdPriceMicros = hbarUsdPriceMicros,
                        details = details,
                    )
                } else {
                    row
                }
            }
        }

        override suspend fun clearTransactions() {
            rowsFlow.value = emptyList()
        }
    }
}
