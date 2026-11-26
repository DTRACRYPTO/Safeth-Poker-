package com.example.poker.ui.viewmodel

import com.example.data.HandSettlementEntity
import com.example.data.PlayerProfileEntity
import com.example.data.PokerDao
import com.example.data.PokerRepository
import com.example.hedera.CoinGeckoAssetQuote
import com.example.hedera.CoinGeckoMarketApi
import com.example.hedera.CoinGeckoSimplePriceResponse
import com.example.hedera.HederaMirrorAccountApi
import com.example.hedera.HederaMirrorAccountBalance
import com.example.hedera.HederaMirrorAccountResponse
import com.example.hedera.HederaPriceOracle
import com.example.hedera.HederaWalletManager
import com.example.poker.audio.PokerSoundPlayer
import com.example.poker.engine.BettingActionResult
import com.example.poker.engine.Card
import com.example.poker.engine.Deck
import com.example.poker.engine.PokerDecision
import com.example.poker.engine.PokerRoundEngine
import com.example.poker.engine.Rank
import com.example.poker.engine.Suit
import com.example.poker.engine.TableTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class PokerGameViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakePokerDao : PokerDao {
        private val profileFlow = MutableStateFlow<PlayerProfileEntity?>(PlayerProfileEntity())
        val settlements = mutableListOf<HandSettlementEntity>()
        private val settlementsFlow = MutableStateFlow<List<HandSettlementEntity>>(emptyList())

        override fun observeProfile(): Flow<PlayerProfileEntity?> = profileFlow
        override suspend fun getProfileOnce(): PlayerProfileEntity? = profileFlow.value
        override suspend fun upsertProfile(profile: PlayerProfileEntity) {
            profileFlow.value = profile
        }

        override fun observeRecentSettlements(): Flow<List<HandSettlementEntity>> = settlementsFlow
        override suspend fun insertSettlement(settlement: HandSettlementEntity) {
            settlements += settlement
            settlementsFlow.value = settlements.toList()
        }

        override suspend fun clearSettlements() {
            settlements.clear()
            settlementsFlow.value = emptyList()
        }
    }

    private lateinit var fakeDao: FakePokerDao
    private lateinit var repository: PokerRepository
    private lateinit var walletManager: HederaWalletManager

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakePokerDao()
        repository = PokerRepository(fakeDao)
        walletManager = HederaWalletManager()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initializeTableIfNeeded distributes 2 hole cards per seat and posts blinds`() = runTest {
        val viewModel = PokerGameViewModel(
            repository = repository,
            hederaWalletManager = walletManager,
            deckProvider = { Deck(Random(101)) },
            aiThinkDelayMs = 0L,
            runoutDelayMs = 0L,
        )

        val tier = TableTier.MICRO_VELVET
        viewModel.initializeTableIfNeeded(tier, tier.defaultBuyIn, "Alex")

        // Before AI coroutines advance, verify initial deal state
        val state = viewModel.uiState.value
        assertEquals(1, state.handNumber)
        assertEquals(Street.PREFLOP, state.street)
        assertEquals(5, state.seats.size)
        assertTrue(state.communityCards.isEmpty())
        assertEquals(tier.smallBlind + tier.bigBlind, state.potTotal)

        val allDealtCards = state.seats.flatMap { it.holeCards }
        assertEquals(10, allDealtCards.size)
        assertEquals(10, allDealtCards.toSet().size)
        assertTrue(viewModel.evaluateHeroHand().isNotBlank())
    }

    @Test
    fun `betting rounds advance through flop turn river and settle showdown`() {
        val tier = TableTier.MICRO_VELVET
        val deck = Deck(Random(7))
        val initialSeats = PokerRoundEngine.prepareSeatsForNewHand(
            PokerRoundEngine.createInitialSeats(tier, 1_000L, "Hero"),
            tier,
        )
        val dealt = PokerRoundEngine.distributeHand(
            preparedSeats = initialSeats,
            previousDealerIndex = 4,
            tier = tier,
            deck = deck,
        )

        // Complete pre-flop betting round with calls/checks
        var seats = dealt.seats
        var highBet = dealt.currentHighBet
        var minDelta = dealt.minRaiseDelta
        var pending = dealt.pendingActors
        var actor = dealt.firstActorSeatIndex

        while (actor != null) {
            val needed = highBet - seats[actor].streetBet
            val decision = if (needed == 0L) PokerDecision.Check else PokerDecision.Call
            when (
                val res = PokerRoundEngine.applyBettingDecision(
                    seats = seats,
                    seatIndex = actor,
                    decision = decision,
                    currentHighBet = highBet,
                    minRaiseDelta = minDelta,
                    pendingActors = pending,
                )
            ) {
                is BettingActionResult.ContinueRound -> {
                    seats = res.seats
                    highBet = res.currentHighBet
                    minDelta = res.minRaiseDelta
                    pending = res.pendingActors
                    actor = res.nextActorSeatIndex
                }
                is BettingActionResult.StreetCompleted -> {
                    seats = res.seats
                    actor = null
                }
                is BettingActionResult.HandWonByFold -> error("Unexpected fold win")
            }
        }

        // Flop (3 cards)
        val flop = PokerRoundEngine.advanceCommunityStreet(Street.PREFLOP, emptyList(), seats, dealt.dealerSeatIndex, deck)
        assertEquals(Street.FLOP, flop.nextStreet)
        assertEquals(3, flop.communityCards.size)

        // Turn (4 cards)
        val turn = PokerRoundEngine.advanceCommunityStreet(Street.FLOP, flop.communityCards, flop.seats, dealt.dealerSeatIndex, deck)
        assertEquals(Street.TURN, turn.nextStreet)
        assertEquals(4, turn.communityCards.size)

        // River (5 cards)
        val river = PokerRoundEngine.advanceCommunityStreet(Street.TURN, turn.communityCards, turn.seats, dealt.dealerSeatIndex, deck)
        assertEquals(Street.RIVER, river.nextStreet)
        assertEquals(5, river.communityCards.size)

        // Ensure all 10 hole cards + 5 community cards are unique
        val allTableCards = river.seats.flatMap { it.holeCards } + river.communityCards
        assertEquals(15, allTableCards.toSet().size)

        // Showdown hand evaluation & settlement
        val settled = PokerRoundEngine.evaluateAndSettleHand(
            seats = river.seats,
            communityCards = river.communityCards,
            dealerSeatIndex = dealt.dealerSeatIndex,
            fallbackHeroLabel = river.heroBestHandLabel,
        )
        assertTrue(settled.isShowdown)
        assertEquals(tier.bigBlind * 5, settled.breakdown.totalPot)
        assertTrue(settled.seats.any { it.isWinner })
        assertTrue(settled.seats.all { !it.folded && it.showdownEvaluation != null })
    }

    @Test
    fun `human all-in completes hand and records settlement in repository`() = runTest(testDispatcher) {
        val viewModel = PokerGameViewModel(
            repository = repository,
            hederaWalletManager = walletManager,
            deckProvider = { Deck(Random(99)) },
            aiThinkDelayMs = 0L,
            runoutDelayMs = 0L,
        )

        viewModel.initializeTableIfNeeded(TableTier.MICRO_VELVET, 500L, "Hero")
        advanceUntilIdle()

        // If hero turn is active, go all-in and let remaining AI/runout complete
        if (viewModel.uiState.value.isHeroTurn) {
            viewModel.onHumanAllIn()
            advanceUntilIdle()
        }

        // Complete any remaining human turns if multi-street occurred
        var guard = 0
        while (!viewModel.uiState.value.isHandComplete && guard++ < 10) {
            if (viewModel.uiState.value.isHeroTurn) {
                viewModel.onHumanCheckOrCall()
            }
            advanceUntilIdle()
        }

        val finalState = viewModel.uiState.value
        assertTrue(finalState.isHandComplete)
        assertEquals(Street.SHOWDOWN, finalState.street)
        assertNotNull(finalState.settlementBreakdown)
        assertFalse(fakeDao.settlements.isEmpty())
    }

    @Test
    fun `raise re-opens action for other players in betting round`() {
        val tier = TableTier.MICRO_VELVET
        val seats = PokerRoundEngine.prepareSeatsForNewHand(
            PokerRoundEngine.createInitialSeats(tier, 1_000L, "Hero"),
            tier,
        )
        val withCards = seats.mapIndexed { idx, seat ->
            seat.copy(
                holeCards = listOf(
                    Card(Rank.fromValue(2 + idx), Suit.SPADES),
                    Card(Rank.fromValue(8 + idx), Suit.HEARTS),
                ),
                streetBet = 10L,
                totalHandContribution = 10L,
                stack = seat.stack - 10L,
            )
        }

        val result = PokerRoundEngine.applyBettingDecision(
            seats = withCards,
            seatIndex = 2,
            decision = PokerDecision.RaiseTo(40L),
            currentHighBet = 10L,
            minRaiseDelta = 10L,
            pendingActors = setOf(2, 3),
        )

        assertTrue(result is BettingActionResult.ContinueRound)
        val cont = result as BettingActionResult.ContinueRound
        assertEquals(40L, cont.currentHighBet)
        assertEquals(30L, cont.minRaiseDelta)
        assertEquals(setOf(0, 1, 3, 4), cont.pendingActors)
        assertEquals(3, cont.nextActorSeatIndex)
    }

    @Test
    fun `sound manager cues trigger on shuffle deal bet win and mute toggle works`() = runTest(testDispatcher) {
        val recorder = object : PokerSoundPlayer {
            private val _muted = MutableStateFlow(false)
            override val isMuted: StateFlow<Boolean> = _muted.asStateFlow()
            var shuffles = 0
            var deals = 0
            var bets = 0
            var checks = 0
            var folds = 0
            var wins = 0

            override fun toggleMute() { _muted.value = !_muted.value }
            override fun setMuted(muted: Boolean) { _muted.value = muted }
            override fun playShuffle() { shuffles++ }
            override fun playDealCard() { deals++ }
            override fun playBetChips() { bets++ }
            override fun playCheckTap() { checks++ }
            override fun playFold() { folds++ }
            override fun playWinHand() { wins++ }
            override fun release() = Unit
        }

        val viewModel = PokerGameViewModel(
            repository = repository,
            hederaWalletManager = walletManager,
            soundManager = recorder,
            deckProvider = { Deck(Random(55)) },
            aiThinkDelayMs = 0L,
            runoutDelayMs = 0L,
        )

        assertFalse(viewModel.isAudioMuted.value)
        viewModel.toggleAudioMute()
        assertTrue(viewModel.isAudioMuted.value)

        viewModel.initializeTableIfNeeded(TableTier.MICRO_VELVET, 500L, "Hero")
        advanceUntilIdle()

        var guard = 0
        while (!viewModel.uiState.value.isHandComplete && guard++ < 12) {
            if (viewModel.uiState.value.isHeroTurn) {
                viewModel.onHumanAllIn()
            }
            advanceUntilIdle()
        }

        assertTrue(recorder.shuffles > 0)
        assertTrue(recorder.deals > 0)
        assertTrue((recorder.bets + recorder.checks + recorder.folds) > 0)
        assertTrue(recorder.wins > 0)
    }

    @Test
    fun `in-game WalletConnect HBAR deposit signing credits hero table stack on verification`() = runTest(testDispatcher) {
        val stubOracle = HederaPriceOracle(
            coinGeckoApi = object : CoinGeckoMarketApi {
                override suspend fun getHbarUsdPrice(
                    ids: String,
                    vsCurrencies: String,
                    includeLastUpdatedAt: Boolean,
                ): CoinGeckoSimplePriceResponse =
                    CoinGeckoSimplePriceResponse(hederaHashgraph = CoinGeckoAssetQuote(usd = 0.20))
            },
        )
        val stubMirrorApi = object : HederaMirrorAccountApi {
            override suspend fun getAccountInfo(idOrAddress: String): HederaMirrorAccountResponse {
                return HederaMirrorAccountResponse(
                    account = "0.0.998877",
                    evmAddress = idOrAddress,
                    balance = HederaMirrorAccountBalance(balanceTinybars = 500_000_000L), // 5 HBAR -> 100 SAFETH
                )
            }
        }
        val stubWalletManager = HederaWalletManager(
            priceOracle = stubOracle,
            testnetMirrorAccountApi = stubMirrorApi,
            mainnetMirrorAccountApi = stubMirrorApi,
        )

        val viewModel = PokerGameViewModel(
            repository = repository,
            hederaWalletManager = stubWalletManager,
            deckProvider = { Deck(Random(33)) },
            aiThinkDelayMs = 0L,
            runoutDelayMs = 0L,
        )

        viewModel.initializeTableIfNeeded(TableTier.MICRO_VELVET, 500L, "Hero")
        advanceUntilIdle()
        val initialHeroStack = viewModel.uiState.value.heroSeat!!.stack

        viewModel.initiateWalletConnectSession()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.hederaWallet.hashPackPairingUri)

        viewModel.requestHbarDepositSigning(5.0)
        advanceUntilIdle()
        val signReq = viewModel.uiState.value.hederaWallet.pendingSignRequest
        assertNotNull(signReq)
        assertTrue(signReq!!.walletConnectRequestJson.contains("hedera_signAndExecuteTransaction"))
        assertNotNull(viewModel.uiState.value.hederaWallet.activeDepositAddress)

        viewModel.verifyHbarDepositAndCreditTable(autoTopUpHeroStack = true)
        repeat(60) {
            advanceUntilIdle()
            if (viewModel.uiState.value.heroSeat!!.stack >= initialHeroStack + 100L) {
                return@repeat
            }
            Thread.sleep(20L)
        }
        advanceUntilIdle()

        val updatedStack = viewModel.uiState.value.heroSeat!!.stack
        assertEquals(initialHeroStack + 100L, updatedStack)

        viewModel.dismissPendingSignRequest()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hederaWallet.pendingSignRequest == null)
    }
}

