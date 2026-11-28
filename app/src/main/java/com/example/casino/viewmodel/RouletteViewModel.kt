package com.example.casino.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.casino.engine.RouletteBetType
import com.example.casino.engine.RouletteEngine
import com.example.casino.engine.RouletteRoomMode
import com.example.casino.engine.RouletteSpinOutcome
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

data class RouletteUiState(
    val mode: RouletteRoomMode = RouletteRoomMode.EUROPEAN_CLASSIC,
    val safethCashBalance: Long = 0L,
    val selectedChip: Long = 25L,
    val placedBets: Map<RouletteBetType, Long> = emptyMap(),
    val lastBets: Map<RouletteBetType, Long> = emptyMap(),
    val isSpinning: Boolean = false,
    val currentWinningNumber: Int? = null,
    val spinSequenceId: Int = 0,
    val recentNumbers: List<Int> = emptyList(),
    val lastOutcome: RouletteSpinOutcome? = null,
    val statusBanner: String = "Place Safeth Cash chips on colors, dozens, or numbers.",
    val hederaWallet: HederaWalletState = HederaWalletState(),
) {
    val totalStaked: Long get() = placedBets.values.sum()
}

class RouletteViewModel(
    private val repository: PokerRepository,
    private val hederaWalletManager: HederaWalletManager,
    private val soundManager: PokerSoundPlayer = NoOpSoundPlayer,
    private val random: Random = Random.Default,
    private val spinAnimationDelayMs: Long = 1_550L,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RouletteUiState())
    val uiState: StateFlow<RouletteUiState> = _uiState.asStateFlow()
    val isAudioMuted: StateFlow<Boolean> = soundManager.isMuted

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

    fun selectRoomMode(mode: RouletteRoomMode) {
        if (_uiState.value.isSpinning) return
        soundManager.playCheckTap()
        _uiState.update {
            it.copy(
                mode = mode,
                statusBanner = "${mode.title} active (${mode.oddsBadge}).",
            )
        }
    }

    fun selectChip(amount: Long) {
        soundManager.playCheckTap()
        _uiState.update { it.copy(selectedChip = amount.coerceAtLeast(5L)) }
    }

    fun placeBet(betType: RouletteBetType) {
        val state = _uiState.value
        if (state.isSpinning) return
        val nextTotal = state.totalStaked + state.selectedChip
        if (nextTotal > state.safethCashBalance) {
            _uiState.update {
                it.copy(statusBanner = "Not enough Safeth Cash for another ${state.selectedChip} chip.")
            }
            return
        }
        soundManager.playBetChips()
        _uiState.update { current ->
            val updated = current.placedBets.toMutableMap()
            updated[betType] = (updated[betType] ?: 0L) + current.selectedChip
            current.copy(
                placedBets = updated,
                statusBanner = "Bet ${current.selectedChip} SAFETH on ${betType.label}.",
            )
        }
    }

    fun clearBets() {
        if (_uiState.value.isSpinning) return
        soundManager.playFold()
        _uiState.update { it.copy(placedBets = emptyMap(), statusBanner = "Table bets cleared.") }
    }

    fun rebetLast() {
        val state = _uiState.value
        if (state.isSpinning || state.lastBets.isEmpty()) return
        val needed = state.lastBets.values.sum()
        if (needed > state.safethCashBalance) {
            _uiState.update { it.copy(statusBanner = "Insufficient Safeth Cash to repeat last bets.") }
            return
        }
        soundManager.playBetChips()
        _uiState.update {
            it.copy(placedBets = state.lastBets, statusBanner = "Repeated $needed SAFETH across table.")
        }
    }

    fun spinWheel() {
        val state = _uiState.value
        if (state.isSpinning || state.placedBets.isEmpty()) return
        val totalBet = state.totalStaked
        val snapshotBets = state.placedBets
        val mode = state.mode

        viewModelScope.launch {
            if (!repository.deductBuyIn(totalBet)) {
                _uiState.update { it.copy(statusBanner = "Insufficient Safeth Cash balance.") }
                return@launch
            }

            val outcome = RouletteEngine.spinWheel(snapshotBets, mode, random)
            soundManager.playRouletteWheelSpin()
            _uiState.update {
                it.copy(
                    isSpinning = true,
                    currentWinningNumber = outcome.winningNumber,
                    spinSequenceId = it.spinSequenceId + 1,
                    lastBets = snapshotBets,
                    statusBanner = "No more bets — spinning European wheel...",
                )
            }

            if (spinAnimationDelayMs > 0L) {
                delay(spinAnimationDelayMs)
            }

            soundManager.playRouletteBallDrop()
            if (outcome.totalPayout > 0L) {
                repository.returnTableStack(outcome.totalPayout)
                soundManager.playWinHand()
            }

            val net = outcome.totalPayout - totalBet
            repository.recordHandResult(
                tableName = "Roulette • ${mode.title}",
                blindsLabel = mode.oddsBadge,
                totalPot = maxOf(totalBet, outcome.totalPayout),
                playerWonAmount = if (net > 0L) outcome.totalPayout else 0L,
                playerNetDelta = net,
                winnerSummary = "#${outcome.winningNumber} (${outcome.pocketColor.name})",
                winningHand = outcome.winningBetsSummary,
                breakdownLines = "Staked $totalBet SAFETH -> Payout ${outcome.totalPayout} SAFETH",
            )

            _uiState.update {
                it.copy(
                    isSpinning = false,
                    placedBets = emptyMap(),
                    lastOutcome = outcome,
                    recentNumbers = (listOf(outcome.winningNumber) + it.recentNumbers).take(10),
                    statusBanner = if (outcome.totalPayout > 0L) {
                        "Ball landed on #${outcome.winningNumber}! Won +${outcome.totalPayout} Safeth Cash."
                    } else {
                        "Ball landed on #${outcome.winningNumber} (${outcome.pocketColor.name})."
                    },
                )
            }
        }
    }

    fun toggleAudioMute() = soundManager.toggleMute()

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

    class Factory(
        private val repository: PokerRepository,
        private val hederaWalletManager: HederaWalletManager,
        private val soundManager: PokerSoundPlayer = NoOpSoundPlayer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RouletteViewModel(repository, hederaWalletManager, soundManager) as T
        }
    }
}
