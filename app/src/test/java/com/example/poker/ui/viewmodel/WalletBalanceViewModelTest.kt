package com.example.poker.ui.viewmodel

import com.example.data.HandSettlementEntity
import com.example.data.PlayerProfileEntity
import com.example.data.PokerDao
import com.example.data.PokerRepository
import com.example.hedera.CoinGeckoAssetQuote
import com.example.hedera.CoinGeckoMarketApi
import com.example.hedera.CoinGeckoSimplePriceResponse
import com.example.hedera.HederaPriceOracle
import com.example.hedera.HederaWalletManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletBalanceViewModelTest {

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
    fun `automatically updates Safeth Cash balance, USD peg value, and oracle price when balances change`() = runTest(testDispatcher) {
        val fakeDao = FakePokerDao()
        val repository = PokerRepository(dao = fakeDao)

        var oracleUsdPrice = 0.15
        val stubOracle = HederaPriceOracle(
            coinGeckoApi = object : CoinGeckoMarketApi {
                override suspend fun getHbarUsdPrice(
                    ids: String,
                    vsCurrencies: String,
                    includeLastUpdatedAt: Boolean,
                ): CoinGeckoSimplePriceResponse {
                    return CoinGeckoSimplePriceResponse(
                        hederaHashgraph = CoinGeckoAssetQuote(usd = oracleUsdPrice),
                    )
                }
            },
        )
        val walletManager = HederaWalletManager(priceOracle = stubOracle)
        val viewModel = WalletBalanceViewModel(repository, walletManager)

        val collectJob = backgroundScope.launch(testDispatcher) { viewModel.uiState.collect() }

        // Initial default balance: 5,000 Safeth Cash = $50.00 USD
        assertEquals(5_000L, viewModel.uiState.value.safethCashBalance)
        assertEquals(50.0, viewModel.uiState.value.safethCashUsdValue, 0.001)
        assertEquals("— ℏ", viewModel.uiState.value.hbarBalanceLabel)

        // Deposit credits +1,500 Safeth Cash -> 6,500 Safeth Cash ($65.00 USD)
        repository.creditSafethCashDeposit(1_500L)
        assertEquals(6_500L, viewModel.uiState.value.safethCashBalance)
        assertEquals(65.0, viewModel.uiState.value.safethCashUsdValue, 0.001)

        // Withdrawal deducts 1,000 Safeth Cash -> 5,500 Safeth Cash ($55.00 USD)
        repository.deductSafethCashForHbarConversion(1_000L)
        assertEquals(5_500L, viewModel.uiState.value.safethCashBalance)
        assertEquals(55.0, viewModel.uiState.value.safethCashUsdValue, 0.001)

        // Refresh oracle rate -> automatically updates hbarUsdPrice on WalletBalanceUiState
        oracleUsdPrice = 0.22
        viewModel.refreshBalances()
        val updatedState = withContext(Dispatchers.Default) {
            withTimeout(2_000L) {
                viewModel.uiState.first { it.hbarUsdPrice == 0.22 }
            }
        }
        assertEquals(0.22, updatedState.hbarUsdPrice ?: 0.0, 0.0001)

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
}
