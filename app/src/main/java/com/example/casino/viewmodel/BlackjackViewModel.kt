package com.example.casino.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.casino.engine.BlackjackEngine
import com.example.casino.engine.BlackjackOutcome
import com.example.casino.engine.BlackjackRoomMode
import com.example.data.PokerRepository
import com.example.hedera.HederaWalletManager
import com.example.hedera.HederaWalletState
import com.example.poker.audio.NoOpSoundPlayer
import com.example.poker.audio.PokerSoundPlayer
import com.example.poker.engine.Card
import com.example.poker.engine.Deck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BlackjackUiState(
    val mode: BlackjackRoomMode = BlackjackRoomMode.CLASSIC_3_2,
    val safethCashBalance: Long = 0L,
    val selectedBet: Long = 50L,
    val activeWager: Long = 0L,
    val playerCards: List<Card> = emptyList(),
    val dealerCards: List<Card> = emptyList(),
    val dealerHoleHidden: Boolean = true,
    val isRoundActive: Boolean = false,
    val outcome: BlackjackOutcome? = null,
    val lastPayout: Long = 0L,
    val statusBanner: String = "Select Safeth Cash stake and tap Deal.",
    val hederaWallet: HederaWalletState = HederaWalletState(),
) {
    val playerScore: Int get() = BlackjackEngine.handValue(playerCards).first
    val playerIsSoft: Boolean get() = BlackjackEngine.handValue(playerCards).second
    val visibleDealerCards: List<Card>
        get() = if (dealerHoleHidden && dealerCards.size > 1) listOf(dealerCards.first()) else dealerCards
    val visibleDealerScore: Int
        get() = BlackjackEngine.handValue(visibleDealerCards).first
    val canDoubleDown: Boolean
        get() = isRoundActive && playerCards.size == 2 && safethCashBalance >= activeWager
}

class BlackjackViewModel(
    private val repository: PokerRepository,
    private val hederaWalletManager: HederaWalletManager,
    private val soundManager: PokerSoundPlayer = NoOpSoundPlayer,
    private val deckProvider: () -> Deck = { Deck() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(BlackjackUiState())
    val uiState: StateFlow<BlackjackUiState> = _uiState.asStateFlow()
    val isAudioMuted: StateFlow<Boolean> = soundManager.isMuted

    private var deck: Deck = deckProvider()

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

    fun selectRoomMode(mode: BlackjackRoomMode) {
        if (_uiState.value.isRoundActive) return
        soundManager.playCheckTap()
        _uiState.update {
            it.copy(
                mode = mode,
                statusBanner = "${mode.title} active (${mode.oddsBadge}).",
            )
        }
    }

    fun selectBet(amount: Long) {
        if (_uiState.value.isRoundActive) return
        soundManager.playCheckTap()
        _uiState.update { it.copy(selectedBet = amount.coerceAtLeast(10L)) }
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

    fun dealNewHand() {
        val state = _uiState.value
        if (state.isRoundActive) return
        val bet = state.selectedBet

        viewModelScope.launch {
            val ok = repository.deductBuyIn(bet)
            if (!ok) {
                _uiState.update {
                    it.copy(statusBanner = "Insufficient Safeth Cash ($bet required). Refill or deposit HBAR.")
                }
                return@launch
            }

            deck = deckProvider()
            soundManager.playShuffle()
            soundManager.playBetChips()

            val pCards = listOf(deck.draw(), deck.draw())
            val dCards = listOf(deck.draw(), deck.draw())
            soundManager.playDealCard()

            val naturalEnd = BlackjackEngine.isBlackjack(pCards) || BlackjackEngine.isBlackjack(dCards)
            if (naturalEnd) {
                settleRound(pCards = pCards, dCards = dCards, wager = bet, mode = state.mode)
            } else {
                _uiState.update {
                    it.copy(
                        activeWager = bet,
                        playerCards = pCards,
                        dealerCards = dCards,
                        dealerHoleHidden = true,
                        isRoundActive = true,
                        outcome = null,
                        lastPayout = 0L,
                        statusBanner = "Your turn — Hit, Stand, or Double Down.",
                    )
                }
            }
        }
    }

    fun hit() {
        val state = _uiState.value
        if (!state.isRoundActive) return

        soundManager.playDealCard()
        val updatedPlayer = state.playerCards + deck.draw()
        val (score, _) = BlackjackEngine.handValue(updatedPlayer)

        if (score > 21) {
            soundManager.playBlackjackBust()
            viewModelScope.launch {
                settleRound(updatedPlayer, state.dealerCards, state.activeWager, state.mode)
            }
        } else if (state.mode.charlieBonusActive && updatedPlayer.size >= 5) {
            viewModelScope.launch {
                settleRound(updatedPlayer, state.dealerCards, state.activeWager, state.mode)
            }
        } else {
            _uiState.update {
                it.copy(
                    playerCards = updatedPlayer,
                    statusBanner = "Hand total: $score",
                )
            }
        }
    }

    fun stand() {
        val state = _uiState.value
        if (!state.isRoundActive) return
        viewModelScope.launch {
            finishDealerTurnAndSettle(state.playerCards, state.dealerCards, state.activeWager, state.mode)
        }
    }

    fun doubleDown() {
        val state = _uiState.value
        if (!state.canDoubleDown) return
        val extraWager = state.activeWager

        viewModelScope.launch {
            if (!repository.deductBuyIn(extraWager)) return@launch
            soundManager.playBetChips()
            soundManager.playDealCard()
            val doubledWager = state.activeWager + extraWager
            val updatedPlayer = state.playerCards + deck.draw()
            val (score, _) = BlackjackEngine.handValue(updatedPlayer)
            if (score > 21) {
                soundManager.playBlackjackBust()
                settleRound(updatedPlayer, state.dealerCards, doubledWager, state.mode)
            } else {
                finishDealerTurnAndSettle(updatedPlayer, state.dealerCards, doubledWager, state.mode)
            }
        }
    }

    private suspend fun finishDealerTurnAndSettle(
        pCards: List<Card>,
        initialDealer: List<Card>,
        wager: Long,
        mode: BlackjackRoomMode,
    ) {
        val dCards = initialDealer.toMutableList()
        while (BlackjackEngine.handValue(dCards).first < 17) {
            dCards += deck.draw()
            soundManager.playDealCard()
        }
        settleRound(pCards, dCards, wager, mode)
    }

    private suspend fun settleRound(
        pCards: List<Card>,
        dCards: List<Card>,
        wager: Long,
        mode: BlackjackRoomMode,
    ) {
        val outcome = BlackjackEngine.resolveOutcome(pCards, dCards, mode)
        val payout = BlackjackEngine.calculatePayout(wager, outcome, mode)
        if (payout > 0L) {
            repository.returnTableStack(payout)
            if (payout > wager) {
                soundManager.playWinHand()
            } else {
                soundManager.playCheckTap()
            }
        }

        val net = payout - wager
        val pTotal = BlackjackEngine.handValue(pCards).first
        val dTotal = BlackjackEngine.handValue(dCards).first
        repository.recordHandResult(
            tableName = "Blackjack • ${mode.title}",
            blindsLabel = mode.oddsBadge,
            totalPot = maxOf(wager, payout),
            playerWonAmount = if (net > 0L) payout else 0L,
            playerNetDelta = net,
            winnerSummary = outcome.label,
            winningHand = "You $pTotal vs Dealer $dTotal",
            breakdownLines = "Wager $wager SAFETH -> Payout $payout SAFETH (${outcome.label})",
        )

        val banner = when {
            payout > wager -> "${outcome.label} Won +$payout Safeth Cash!"
            payout == wager -> "Push — $wager Safeth Cash returned."
            else -> "${outcome.label} (Dealer $dTotal)"
        }

        _uiState.update {
            it.copy(
                activeWager = wager,
                playerCards = pCards,
                dealerCards = dCards,
                dealerHoleHidden = false,
                isRoundActive = false,
                outcome = outcome,
                lastPayout = payout,
                statusBanner = banner,
            )
        }
    }

    class Factory(
        private val repository: PokerRepository,
        private val hederaWalletManager: HederaWalletManager,
        private val soundManager: PokerSoundPlayer = NoOpSoundPlayer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BlackjackViewModel(repository, hederaWalletManager, soundManager) as T
        }
    }
}
