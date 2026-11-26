package com.example.poker.ui.viewmodel

import com.example.data.HandSettlementEntity
import com.example.data.HbarSafethDirection
import com.example.data.HbarSafethTransactionDao
import com.example.data.HbarSafethTransactionEntity
import com.example.data.HbarSafethTxStatus
import com.example.data.PlayerProfileEntity
import com.example.data.PokerDao
import com.example.data.PokerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionHistoryViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `filters Room conversion transactions by direction and status and tracks counts`() = runTest(testDispatcher) {
        val fakeTxDao = FakeTransactionDao()
        val repository = PokerRepository(dao = FakePokerDao(), transactionDao = fakeTxDao)
        val viewModel = TransactionHistoryViewModel(repository)

        val collectJob = backgroundScope.launch(testDispatcher) { viewModel.uiState.collect() }

        // Seed 3 transactions: 1 confirmed deposit, 1 pending deposit, 1 failed withdrawal
        val confirmedId = repository.logPendingConversion(
            direction = HbarSafethDirection.DEPOSIT.name,
            hbarAmountTinybars = 1_000_000_000L,
            safethCashAmount = 150L,
            hbarUsdPriceMicros = 150_000L,
            network = "TESTNET",
            accountId = "0.0.1001",
            details = "Pending deposit",
        )
        repository.completeConversionLog(
            rowId = confirmedId,
            status = HbarSafethTxStatus.CONFIRMED.name,
            transactionId = "0.0.1001@1732550000.000000001",
            hbarAmountTinybars = 1_000_000_000L,
            safethCashAmount = 150L,
            hbarUsdPriceMicros = 150_000L,
            details = "Confirmed deposit",
        )

        repository.logPendingConversion(
            direction = HbarSafethDirection.DEPOSIT.name,
            hbarAmountTinybars = 500_000_000L,
            safethCashAmount = 75L,
            hbarUsdPriceMicros = 150_000L,
            network = "TESTNET",
            accountId = "0.0.1001",
            details = "Pending deposit 2",
        )

        val failedId = repository.logPendingConversion(
            direction = HbarSafethDirection.WITHDRAWAL.name,
            hbarAmountTinybars = 2_000_000_000L,
            safethCashAmount = 200L,
            hbarUsdPriceMicros = 100_000L,
            network = "TESTNET",
            accountId = "0.0.1001",
            details = "Pending withdrawal",
        )
        repository.completeConversionLog(
            rowId = failedId,
            status = HbarSafethTxStatus.FAILED.name,
            transactionId = "0.0.1001@1732550005.000000002",
            hbarAmountTinybars = 2_000_000_000L,
            safethCashAmount = 200L,
            hbarUsdPriceMicros = 100_000L,
            details = "Pool reserve insufficient",
        )

        val allState = viewModel.uiState.value
        assertEquals(3, allState.totalCount)
        assertEquals(1, allState.completedCount)
        assertEquals(1, allState.pendingCount)
        assertEquals(1, allState.failedCount)
        assertEquals(3, allState.transactions.size)

        viewModel.selectFilter(TransactionHistoryFilter.DEPOSITS)
        assertEquals(2, viewModel.uiState.value.transactions.size)

        viewModel.selectFilter(TransactionHistoryFilter.WITHDRAWALS)
        assertEquals(1, viewModel.uiState.value.transactions.size)
        assertEquals(HbarSafethTxStatus.FAILED.name, viewModel.uiState.value.transactions.first().status)

        viewModel.selectFilter(TransactionHistoryFilter.COMPLETED)
        assertEquals(1, viewModel.uiState.value.transactions.size)
        assertEquals("0.0.1001@1732550000.000000001", viewModel.uiState.value.transactions.first().transactionId)

        viewModel.selectFilter(TransactionHistoryFilter.PENDING)
        assertEquals(1, viewModel.uiState.value.transactions.size)

        viewModel.selectFilter(TransactionHistoryFilter.FAILED)
        assertEquals(1, viewModel.uiState.value.transactions.size)

        viewModel.clearHistory()
        assertTrue(viewModel.uiState.value.transactions.isEmpty())
        assertEquals(0, viewModel.uiState.value.totalCount)

        collectJob.cancel()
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
        override suspend fun insertSettlement(settlement: HandSettlementEntity) {}
        override suspend fun clearSettlements() {}
    }

    private class FakeTransactionDao : HbarSafethTransactionDao {
        private var nextId = 1L
        private val rows = MutableStateFlow<List<HbarSafethTransactionEntity>>(emptyList())

        override fun observeAllTransactions(): Flow<List<HbarSafethTransactionEntity>> = rows
        override fun observeTransactionsByDirection(direction: String): Flow<List<HbarSafethTransactionEntity>> =
            rows.map { list -> list.filter { it.direction == direction } }
        override fun observeTransactionsByStatus(status: String): Flow<List<HbarSafethTransactionEntity>> =
            rows.map { list -> list.filter { it.status == status } }
        override suspend fun getByTransactionId(transactionId: String): HbarSafethTransactionEntity? =
            rows.value.firstOrNull { it.transactionId == transactionId }
        override suspend fun insertTransaction(transaction: HbarSafethTransactionEntity): Long {
            val id = if (transaction.id == 0L) nextId++ else transaction.id
            val stored = transaction.copy(id = id)
            rows.value = (listOf(stored) + rows.value.filterNot { it.id == id })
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
            rows.value = rows.value.map {
                if (it.id == rowId) {
                    it.copy(
                        status = status,
                        transactionId = transactionId,
                        hbarAmountTinybars = hbarAmountTinybars,
                        safethCashAmount = safethCashAmount,
                        hbarUsdPriceMicros = hbarUsdPriceMicros,
                        details = details,
                    )
                } else {
                    it
                }
            }
        }
        override suspend fun clearTransactions() {
            rows.value = emptyList()
        }
    }
}
