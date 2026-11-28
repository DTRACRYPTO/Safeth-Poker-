package com.example.casino.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.casino.engine.SlotSymbol
import com.example.casino.engine.SlotsEngine
import com.example.casino.engine.SlotsRoomMode
import com.example.casino.engine.SlotsSpinOutcome
import com.example.data.PokerRepository
import com.example.hedera.HederaWalletManager
import com.example.hedera.HederaWalletState
import com.example.poker.audio.NoOpSoundPlayer
import com.example.poker.audio.PokerSoundPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class SlotsUiState(
    val mode: SlotsRoomMode = SlotsRoomMode.AMETHYST_LOUNGE,
    val safethCashBalance: Long = 0L,
    val selectedBet: Long = 25L,
    val reels: List<List<SlotSymbol>> = listOf(
        listOf(SlotSymbol.CROWN, SlotSymbol.LUCKY_SEVEN, SlotSymbol.CLOVER),
        listOf(SlotSymbol.SAFETH_GEM, SlotSymbol.SAFETH_GEM, SlotSymbol.SAFETH_GEM),
        listOf(SlotSymbol.BELL, SlotSymbol.CHERRY, SlotSymbol.CROWN),
    ),
    val spinningColumns: Set<Int> = emptySet(),
    val lastOutcome: SlotsSpinOutcome? = null,
    val turboMode: Boolean = false,
    val totalSpins: Int = 0,
    val sessionNetSafethCash: Long = 0L,
    val statusBanner: String = "Tap SPIN to play 96.5% RTP Safeth Cash Slots!",
    val hederaWallet: HederaWalletState = HederaWalletState(),
) {
    val isSpinning: Boolean get() = spinningColumns.isNotEmpty()
    val calibratedRtpText: String get() = "%.1f%% RTP".format(SlotsEngine.theoreticalRtp(mode) * 100.0)
}

class SlotsViewModel(
    private val repository: PokerRepository,
    private val hederaWalletManager: HederaWalletManager,
    private val soundManager: PokerSoundPlayer = NoOpSoundPlayer,
    private val random: Random = Random.Default,
    private val reelStopIntervalMs: Long = 260L,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SlotsUiState())
    val uiState: StateFlow<SlotsUiState> = _uiState.asStateFlow()
    val isAudioMuted: StateFlow<Boolean> = soundManager.isMuted
    val isSlotsMusicPlaying: StateFlow<Boolean> = soundManager.isSlotsMusicPlaying

    init {
        viewModelScope.launch {
            repository.profile.collect { profile ->
                _uiState.update { it.copy(safethCashBalance = profile.practiceChips) }
            }
        }
        viewModelScope.launch {
            hederaWalletManager.state.collect { wallet ->
                _uiState.update { it.copy(hederaWallet = wallet) }
            }
        }
    }

    fun startBackgroundMusic() {
        soundManager.startSlotsMusic()
    }

    fun stopBackgroundMusic() {
        soundManager.stopSlotsMusic()
    }

    fun toggleBackgroundMusic() {
        soundManager.toggleSlotsMusic()
    }

    fun toggleAudioMute() = soundManager.toggleMute()

    fun selectRoomMode(mode: SlotsRoomMode) {
        if (_uiState.value.isSpinning) return
        soundManager.playCheckTap()
        _uiState.update {
            it.copy(
                mode = mode,
                statusBanner = "${mode.title} active (${mode.rtpBadge}).",
            )
        }
    }

    fun selectBet(bet: Long) {
        if (_uiState.value.isSpinning) return
        soundManager.playCheckTap()
        _uiState.update { it.copy(selectedBet = bet.coerceAtLeast(5L)) }
    }

    fun toggleTurboMode() {
        soundManager.playCheckTap()
        _uiState.update { it.copy(turboMode = !it.turboMode) }
    }

    fun spin() {
        val state = _uiState.value
        if (state.isSpinning) return
        val wager = state.selectedBet
        val mode = state.mode

        viewModelScope.launch {
            if (!repository.deductBuyIn(wager)) {
                _uiState.update {
                    it.copy(statusBanner = "Insufficient Safeth Cash ($wager needed). Deposit HBAR or refill!")
                }
                return@launch
            }

            soundManager.playSlotSpin()
            val outcome = SlotsEngine.spin(wager, mode, random)
            val stepDelay = if (state.turboMode) reelStopIntervalMs / 2L else reelStopIntervalMs

            _uiState.update {
                it.copy(
                    spinningColumns = setOf(0, 1, 2),
                    lastOutcome = null,
                    statusBanner = "Spinning reels...",
                )
            }

            if (stepDelay > 0L) delay(stepDelay)
            soundManager.playSlotReelStop()
            _uiState.update { current ->
                current.copy(
                    reels = updateReelColumn(current.reels, outcome.grid, col = 0),
                    spinningColumns = setOf(1, 2),
                )
            }

            if (stepDelay > 0L) delay(stepDelay)
            soundManager.playSlotReelStop()
            _uiState.update { current ->
                current.copy(
                    reels = updateReelColumn(current.reels, outcome.grid, col = 1),
                    spinningColumns = setOf(2),
                )
            }

            if (stepDelay > 0L) delay(stepDelay)
            soundManager.playSlotReelStop()

            if (outcome.totalPayout > 0L) {
                repository.returnTableStack(outcome.totalPayout)
                if (outcome.isJackpot) {
                    soundManager.playSlotJackpot()
                } else {
                    soundManager.playWinHand()
                }
            }

            val net = outcome.totalPayout - wager
            if (outcome.totalPayout > 0L) {
                repository.recordHandResult(
                    tableName = "Slots • ${mode.title}",
                    blindsLabel = mode.rtpBadge,
                    totalPot = outcome.totalPayout,
                    playerWonAmount = outcome.totalPayout,
                    playerNetDelta = net,
                    winnerSummary = if (outcome.isJackpot) "SAFETH JACKPOT!" else "Slots Line Win",
                    winningHand = outcome.winningLines.firstOrNull().orEmpty(),
                    breakdownLines = outcome.winningLines.joinToString(" • "),
                )
            }

            _uiState.update {
                it.copy(
                    reels = outcome.grid,
                    spinningColumns = emptySet(),
                    lastOutcome = outcome,
                    totalSpins = it.totalSpins + 1,
                    sessionNetSafethCash = it.sessionNetSafethCash + net,
                    statusBanner = when {
                        outcome.isJackpot -> "JACKPOT! Won +${outcome.totalPayout} Safeth Cash!"
                        outcome.totalPayout > 0L -> "Winner! +${outcome.totalPayout} Safeth Cash (${outcome.winningLines.first()})"
                        else -> "Spin again — try ${mode.title}!"
                    },
                )
            }
        }
    }

    private fun updateReelColumn(
        current: List<List<SlotSymbol>>,
        target: List<List<SlotSymbol>>,
        col: Int,
    ): List<List<SlotSymbol>> {
        return List(3) { row ->
            List(3) { c ->
                if (c == col) target[row][col] else current[row][c]
            }
        }
    }

    fun initiateWalletConnectSession() {
        hederaWalletManager.initiateHashPackWalletConnectSession()
    }

    fun requestHbarDepositSigning(hbarAmount: Double) {
        hederaWalletManager.prepareDepositSigningRequest(hbarAmount)
    }

    fun verifyHbarDepositAndCredit() {
        viewModelScope.launch {
            val credited = hederaWalletManager.checkGeneratedDepositAndConvert()
            if (credited != null && credited > 0L) {
                repository.creditSafethCashDeposit(credited)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        soundManager.stopSlotsMusic()
    }

    class Factory(
        private val repository: PokerRepository,
        private val hederaWalletManager: HederaWalletManager,
        private val soundManager: PokerSoundPlayer = NoOpSoundPlayer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SlotsViewModel(repository, hederaWalletManager, soundManager) as T
        }
    }
}
