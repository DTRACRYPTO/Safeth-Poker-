package com.example.casino

import com.example.casino.engine.BlackjackEngine
import com.example.casino.engine.BlackjackOutcome
import com.example.casino.engine.BlackjackRoomMode
import com.example.casino.engine.PocketColor
import com.example.casino.engine.RouletteBetType
import com.example.casino.engine.RouletteEngine
import com.example.casino.engine.RouletteRoomMode
import com.example.casino.engine.SlotSymbol
import com.example.casino.engine.SlotsEngine
import com.example.casino.engine.SlotsRoomMode
import com.example.casino.viewmodel.BlackjackViewModel
import com.example.casino.viewmodel.RouletteViewModel
import com.example.casino.viewmodel.SlotsViewModel
import com.example.data.HandSettlementEntity
import com.example.data.PlayerProfileEntity
import com.example.data.PokerDao
import com.example.data.PokerRepository
import com.example.hedera.HederaWalletManager
import com.example.poker.audio.PokerSoundPlayer
import com.example.poker.engine.Card
import com.example.poker.engine.Deck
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
class CasinoEnginesAndViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakePokerDao : PokerDao {
        private val profileFlow = MutableStateFlow<PlayerProfileEntity?>(PlayerProfileEntity(practiceChips = 5_000L))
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

    private class RecordingCasinoSoundPlayer : PokerSoundPlayer {
        private val _muted = MutableStateFlow(false)
        override val isMuted: StateFlow<Boolean> = _muted.asStateFlow()
        private val _music = MutableStateFlow(false)
        override val isSlotsMusicPlaying: StateFlow<Boolean> = _music.asStateFlow()

        var spinCalls = 0
        var reelStopCalls = 0
        var rouletteSpinCalls = 0
        var rouletteDropCalls = 0

        override fun toggleMute() { _muted.value = !_muted.value }
        override fun setMuted(muted: Boolean) { _muted.value = muted }
        override fun playShuffle() = Unit
        override fun playDealCard() = Unit
        override fun playBetChips() = Unit
        override fun playCheckTap() = Unit
        override fun playFold() = Unit
        override fun playWinHand() = Unit
        override fun playRouletteWheelSpin() { rouletteSpinCalls++ }
        override fun playRouletteBallDrop() { rouletteDropCalls++ }
        override fun playSlotSpin() { spinCalls++ }
        override fun playSlotReelStop() { reelStopCalls++ }
        override fun startSlotsMusic() { _music.value = true }
        override fun stopSlotsMusic() { _music.value = false }
        override fun toggleSlotsMusic() { _music.value = !_music.value }
        override fun release() = Unit
    }

    private lateinit var fakeDao: FakePokerDao
    private lateinit var repository: PokerRepository
    private lateinit var walletManager: HederaWalletManager
    private lateinit var soundPlayer: RecordingCasinoSoundPlayer

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeDao = FakePokerDao()
        repository = PokerRepository(fakeDao)
        walletManager = HederaWalletManager()
        soundPlayer = RecordingCasinoSoundPlayer()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `all 4 poker table tiers have distinct felt colors and distinct odds multipliers`() {
        val tiers = TableTier.entries
        assertEquals(4, tiers.size)
        assertEquals(4, tiers.map { it.feltCenterArgb }.toSet().size)
        assertEquals(4, tiers.map { it.oddsBadge }.toSet().size)
        assertEquals(4, tiers.map { it.highHandBonusMultiplier }.toSet().size)
        assertTrue(TableTier.MICRO_VELVET.aiLoosenessOffset < TableTier.CRIMSON_ROYALE.aiLoosenessOffset)
        assertTrue(TableTier.MICRO_VELVET.aiAggressionMultiplier < TableTier.CRIMSON_ROYALE.aiAggressionMultiplier)
    }

    @Test
    fun `blackjack engine calculates soft aces and distinct 3_2 vs 2_1 VIP payouts`() {
        val blackjackHand = listOf(Card(Rank.ACE, Suit.SPADES), Card(Rank.KING, Suit.HEARTS))
        val (bjTotal, isSoft) = BlackjackEngine.handValue(blackjackHand)
        assertEquals(21, bjTotal)
        assertTrue(isSoft)
        assertTrue(BlackjackEngine.isBlackjack(blackjackHand))

        val softTwentyOne = listOf(
            Card(Rank.ACE, Suit.CLUBS),
            Card(Rank.SIX, Suit.DIAMONDS),
            Card(Rank.KING, Suit.SPADES),
        )
        assertEquals(17 to false, BlackjackEngine.handValue(softTwentyOne))

        assertEquals(250L, BlackjackEngine.calculatePayout(100L, BlackjackOutcome.PLAYER_BLACKJACK, BlackjackRoomMode.CLASSIC_3_2))
        assertEquals(300L, BlackjackEngine.calculatePayout(100L, BlackjackOutcome.PLAYER_BLACKJACK, BlackjackRoomMode.VIP_2_1))
    }

    @Test
    fun `blackjack viewModel deals round and settles stand with repository logging`() = runTest(testDispatcher) {
        val vm = BlackjackViewModel(
            repository = repository,
            hederaWalletManager = walletManager,
            soundManager = soundPlayer,
            deckProvider = { Deck(Random(17)) },
        )
        advanceUntilIdle()
        assertEquals(5_000L, vm.uiState.value.safethCashBalance)

        vm.selectBet(100L)
        vm.dealNewHand()
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.playerCards.size)
        assertEquals(2, vm.uiState.value.dealerCards.size)

        if (vm.uiState.value.isRoundActive) {
            vm.stand()
            advanceUntilIdle()
        }

        assertFalse(vm.uiState.value.isRoundActive)
        assertNotNull(vm.uiState.value.outcome)
        assertFalse(fakeDao.settlements.isEmpty())
    }

    @Test
    fun `roulette engine resolves european wheel and 35_1 vs 40_1 room odds accurately`() {
        assertEquals(37, RouletteEngine.EUROPEAN_WHEEL_ORDER.size)
        assertEquals(37, RouletteEngine.EUROPEAN_WHEEL_ORDER.toSet().size)
        assertEquals(PocketColor.GREEN, RouletteEngine.colorOf(0))
        assertEquals(PocketColor.RED, RouletteEngine.colorOf(32))
        assertEquals(PocketColor.BLACK, RouletteEngine.colorOf(15))

        val bets = mapOf(
            RouletteBetType.Red to 20L,
            RouletteBetType.Straight(32) to 10L,
        )
        val classic = RouletteEngine.resolveSpin(32, bets, RouletteRoomMode.EUROPEAN_CLASSIC)
        val boosted = RouletteEngine.resolveSpin(32, bets, RouletteRoomMode.GOLDEN_BOOST)

        assertEquals(40L + 360L, classic.totalPayout)
        assertEquals(40L + 410L, boosted.totalPayout)
    }

    @Test
    fun `roulette viewModel places bet spins wheel and emits audio cues`() = runTest(testDispatcher) {
        val vm = RouletteViewModel(
            repository = repository,
            hederaWalletManager = walletManager,
            soundManager = soundPlayer,
            random = Random(99),
            spinAnimationDelayMs = 0L,
        )
        advanceUntilIdle()

        vm.selectChip(50L)
        vm.placeBet(RouletteBetType.Black)
        assertEquals(50L, vm.uiState.value.totalStaked)

        vm.spinWheel()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSpinning)
        assertNotNull(vm.uiState.value.lastOutcome)
        assertEquals(1, soundPlayer.rouletteSpinCalls)
        assertEquals(1, soundPlayer.rouletteDropCalls)
        assertEquals(1, vm.uiState.value.recentNumbers.size)
    }

    @Test
    fun `slots engine is calibrated to 96_5 percent RTP and evaluates 5 paylines with 2x vault jackpot boost`() {
        val classicRtp = SlotsEngine.theoreticalRtp(SlotsRoomMode.AMETHYST_LOUNGE)
        val vaultRtp = SlotsEngine.theoreticalRtp(SlotsRoomMode.SAFETH_777_JACKPOT)
        assertEquals(0.965, classicRtp, 0.001)
        assertEquals(0.980, vaultRtp, 0.001)

        val grid = listOf(
            listOf(SlotSymbol.CHERRY, SlotSymbol.BELL, SlotSymbol.CLOVER),
            listOf(SlotSymbol.SAFETH_GEM, SlotSymbol.SAFETH_GEM, SlotSymbol.SAFETH_GEM),
            listOf(SlotSymbol.CROWN, SlotSymbol.CHERRY, SlotSymbol.BELL),
        )
        val classic = SlotsEngine.evaluateGrid(grid, wager = 10L, mode = SlotsRoomMode.AMETHYST_LOUNGE)
        val vault = SlotsEngine.evaluateGrid(grid, wager = 10L, mode = SlotsRoomMode.SAFETH_777_JACKPOT)

        assertTrue(classic.isJackpot)
        assertEquals(500L, classic.totalPayout)
        assertEquals(490L, classic.netDelta)
        assertTrue(1 in classic.winningPaylineIndices)
        assertEquals(1_000L, vault.totalPayout)
    }

    @Test
    fun `slots viewModel manages background music lifecycle progressive reel stops and Safeth Cash state`() = runTest(testDispatcher) {
        val vm = SlotsViewModel(
            repository = repository,
            hederaWalletManager = walletManager,
            soundManager = soundPlayer,
            random = Random(42),
            reelStopIntervalMs = 0L,
        )
        advanceUntilIdle()
        val initialBalance = vm.uiState.value.safethCashBalance
        assertEquals(5_000L, initialBalance)
        assertEquals("96.5% RTP", vm.uiState.value.calibratedRtpText)

        assertFalse(vm.isSlotsMusicPlaying.value)
        vm.startBackgroundMusic()
        assertTrue(vm.isSlotsMusicPlaying.value)
        vm.toggleBackgroundMusic()
        assertFalse(vm.isSlotsMusicPlaying.value)
        vm.startBackgroundMusic()
        assertTrue(vm.isSlotsMusicPlaying.value)

        vm.selectBet(25L)
        vm.spin()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSpinning)
        val outcome = vm.uiState.value.lastOutcome
        assertNotNull(outcome)
        assertEquals(1, vm.uiState.value.totalSpins)
        assertEquals(outcome!!.netDelta, vm.uiState.value.sessionNetSafethCash)
        assertEquals(initialBalance + outcome.netDelta, vm.uiState.value.safethCashBalance)
        assertEquals(1, soundPlayer.spinCalls)
        assertEquals(3, soundPlayer.reelStopCalls)

        vm.stopBackgroundMusic()
        assertFalse(vm.isSlotsMusicPlaying.value)
    }
}
