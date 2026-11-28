package com.example.poker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.PokerRepository
import com.example.hedera.HederaWalletManager
import com.example.poker.audio.NoOpSoundPlayer
import com.example.poker.audio.PokerSoundPlayer
import com.example.poker.engine.AiPersona
import com.example.poker.engine.BettingActionResult
import com.example.poker.engine.Deck
import com.example.poker.engine.HandEvaluator
import com.example.poker.engine.PokerAiPolicy
import com.example.poker.engine.PokerDecision
import com.example.poker.engine.PokerRoundEngine
import com.example.poker.engine.TableTier
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PokerGameViewModel(
    private val repository: PokerRepository,
    private val hederaWalletManager: HederaWalletManager,
    private val soundManager: PokerSoundPlayer = NoOpSoundPlayer,
    private val deckProvider: () -> Deck = { Deck() },
    private val aiThinkDelayMs: Long = 520L,
    private val runoutDelayMs: Long = 700L,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PokerGameUiState())
    val uiState: StateFlow<PokerGameUiState> = _uiState.asStateFlow()
    val isAudioMuted: StateFlow<Boolean> = soundManager.isMuted

    private var deck: Deck = deckProvider()
    private var pendingActors: Set<Int> = emptySet()
    private var turnJob: Job? = null
    private var tableInitialized = false

    init {
        viewModelScope.launch {
            repository.profile.collect { profile ->
                _uiState.update { it.copy(bankrollChips = profile.practiceChips) }
            }
        }
        viewModelScope.launch {
            hederaWalletManager.state.collect { walletState ->
                _uiState.update { it.copy(hederaWallet = walletState) }
            }
        }
    }

    fun initializeTableIfNeeded(tier: TableTier, buyIn: Long, playerAlias: String) {
        if (tableInitialized) return
        tableInitialized = true

        val initialSeats = PokerRoundEngine.createInitialSeats(
            tier = tier,
            buyIn = buyIn,
            playerAlias = playerAlias,
        )

        _uiState.update {
            it.copy(
                tier = tier,
                seats = initialSeats,
                dealerSeatIndex = 4,
                minRaiseDelta = tier.bigBlind,
                cashedOut = false,
            )
        }
        dealNextHand()
    }

    fun dealNextHand() {
        turnJob?.cancel()
        val current = _uiState.value
        val tier = current.tier

        val preparedSeats = PokerRoundEngine.prepareSeatsForNewHand(current.seats, tier)
        val hero = preparedSeats.firstOrNull { it.isHuman } ?: return
        if (hero.stack <= 0L) {
            _uiState.update {
                it.copy(
                    phase = BettingRoundPhase.NeedsRebuy,
                    seats = preparedSeats,
                    heroNeedsRebuy = true,
                    isHandComplete = true,
                    activeTurnSeatIndex = null,
                )
            }
            return
        }

        if (preparedSeats.count { it.sittingInHand } < 2) return

        deck = deckProvider()
        soundManager.playShuffle()
        val distributed = PokerRoundEngine.distributeHand(
            preparedSeats = preparedSeats,
            previousDealerIndex = current.dealerSeatIndex,
            tier = tier,
            deck = deck,
        )

        pendingActors = distributed.pendingActors
        val firstActor = distributed.firstActorSeatIndex
        val phase = if (firstActor != null) {
            BettingRoundPhase.PlayerTurn(
                seatIndex = firstActor,
                isHuman = distributed.seats[firstActor].isHuman,
            )
        } else {
            BettingRoundPhase.AllInRunout(Street.PREFLOP)
        }

        _uiState.update {
            it.copy(
                phase = phase,
                handNumber = it.handNumber + 1,
                street = Street.PREFLOP,
                seats = distributed.seats,
                communityCards = emptyList(),
                dealerSeatIndex = distributed.dealerSeatIndex,
                activeTurnSeatIndex = firstActor,
                currentHighBet = distributed.currentHighBet,
                minRaiseDelta = distributed.minRaiseDelta,
                potTotal = distributed.potTotal,
                potSlicesPreview = distributed.potSlicesPreview,
                isHandComplete = false,
                revealOpponentCards = false,
                settlementBreakdown = null,
                heroBestHandLabel = distributed.heroBestHandLabel,
                heroNeedsRebuy = false,
            )
        }

        soundManager.playDealCard()
        scheduleNextTurnIfNeeded()
    }

    fun toggleAudioMute() {
        soundManager.toggleMute()
    }

    fun evaluateHeroHand(): String {
        val state = _uiState.value
        val hero = state.heroSeat ?: return ""
        if (hero.folded) return "Folded"
        val description = HandEvaluator.describeCurrentHand(hero.holeCards, state.communityCards)
        _uiState.update { it.copy(heroBestHandLabel = description) }
        return description
    }

    fun onHumanFold() {
        val state = _uiState.value
        if (!state.isHeroTurn) return
        applyDecision(0, PokerDecision.Fold)
    }

    fun onHumanCheckOrCall() {
        val state = _uiState.value
        if (!state.isHeroTurn) return
        val decision = if (state.heroToCall == 0L) PokerDecision.Check else PokerDecision.Call
        applyDecision(0, decision)
    }

    fun onHumanRaiseTo(targetStreetBet: Long) {
        val state = _uiState.value
        if (!state.isHeroTurn) return
        val hero = state.heroSeat ?: return
        val maxTotal = hero.streetBet + hero.stack
        if (targetStreetBet >= maxTotal) {
            applyDecision(0, PokerDecision.AllIn)
        } else {
            val safeTarget = targetStreetBet.coerceAtLeast(minOf(state.heroMinRaiseTo, maxTotal))
            applyDecision(0, PokerDecision.RaiseTo(safeTarget))
        }
    }

    fun onHumanAllIn() {
        val state = _uiState.value
        if (!state.isHeroTurn) return
        applyDecision(0, PokerDecision.AllIn)
    }

    fun submitOnChainMicroBet(amount: Long) {
        viewModelScope.launch {
            hederaWalletManager.submitPoolMicroBet(
                amountUnits = amount,
                asset = _uiState.value.hederaWallet.activeAsset,
            )
        }
    }

    fun initiateWalletConnectSession() {
        hederaWalletManager.initiateHashPackWalletConnectSession()
    }

    fun requestHbarDepositSigning(hbarAmount: Double) {
        hederaWalletManager.prepareDepositSigningRequest(hbarAmount)
    }

    fun dismissPendingSignRequest() {
        hederaWalletManager.dismissPendingSignRequest()
    }

    fun verifyHbarDepositAndCreditTable(autoTopUpHeroStack: Boolean = true) {
        viewModelScope.launch {
            val creditedSafeth = hederaWalletManager.checkGeneratedDepositAndConvert()
            if (creditedSafeth != null && creditedSafeth > 0L) {
                repository.creditSafethCashDeposit(creditedSafeth)
                if (autoTopUpHeroStack) {
                    val deducted = repository.deductBuyIn(creditedSafeth)
                    if (deducted) {
                        val wasNeedingRebuy = _uiState.value.heroNeedsRebuy
                        _uiState.update { state ->
                            val updatedSeats = state.seats.map { seat ->
                                if (seat.isHuman) seat.copy(stack = seat.stack + creditedSafeth) else seat
                            }
                            state.copy(
                                seats = updatedSeats,
                                heroNeedsRebuy = false,
                            )
                        }
                        if (wasNeedingRebuy) {
                            dealNextHand()
                        }
                    }
                }
            }
        }
    }

    fun executeSmartContractPayout() {
        val state = _uiState.value
        val breakdown = state.settlementBreakdown ?: return
        val winnerAccount = state.hederaWallet.accountId
        viewModelScope.launch {
            hederaWalletManager.settlePotThroughContract(
                winnerAccountIdInput = winnerAccount,
                poolAmountUnits = breakdown.totalPot,
            )
        }
    }

    fun rebuyFromBankroll(amount: Long) {
        viewModelScope.launch {
            val ok = repository.deductBuyIn(amount)
            if (ok) {
                _uiState.update { state ->
                    val updated = state.seats.map {
                        if (it.isHuman) it.copy(stack = it.stack + amount) else it
                    }
                    state.copy(seats = updated, heroNeedsRebuy = false)
                }
                dealNextHand()
            }
        }
    }

    fun claimRefillAndRebuy(buyInAmount: Long) {
        viewModelScope.launch {
            repository.claimFreePracticeRefill(2_500L)
            val ok = repository.deductBuyIn(buyInAmount)
            if (ok) {
                _uiState.update { state ->
                    val updated = state.seats.map {
                        if (it.isHuman) it.copy(stack = it.stack + buyInAmount) else it
                    }
                    state.copy(seats = updated, heroNeedsRebuy = false)
                }
                dealNextHand()
            }
        }
    }

    fun cashOutAndLeave(onComplete: () -> Unit) {
        turnJob?.cancel()
        val state = _uiState.value
        if (state.cashedOut) {
            onComplete()
            return
        }
        val heroStack = state.heroSeat?.stack ?: 0L
        _uiState.update { it.copy(cashedOut = true) }
        viewModelScope.launch {
            repository.returnTableStack(heroStack)
            if (heroStack > 0L && hederaWalletManager.state.value.autoConvertCashOutToHbar) {
                val available = repository.ensureInitialized().practiceChips
                val redemption = hederaWalletManager.convertSafethCashToHbar(
                    safethAmount = heroStack,
                    availableCardroomBalance = available,
                )
                if (redemption != null && redemption.safethRedeemed > 0L) {
                    repository.deductSafethCashForHbarConversion(redemption.safethRedeemed)
                }
            }
            onComplete()
        }
    }

    private fun scheduleNextTurnIfNeeded() {
        turnJob?.cancel()
        val state = _uiState.value
        if (state.isHandComplete) return

        val turnSeatIdx = state.activeTurnSeatIndex
        if (turnSeatIdx == null) {
            advanceStreetOrSettle()
            return
        }

        val seat = state.seats[turnSeatIdx]
        if (seat.isHuman) return

        turnJob = viewModelScope.launch {
            if (aiThinkDelayMs > 0L) delay(aiThinkDelayMs)
            val latest = _uiState.value
            if (latest.isHandComplete || latest.activeTurnSeatIndex != turnSeatIdx) return@launch
            val currentSeat = latest.seats[turnSeatIdx]
            val persona = currentSeat.persona ?: AiPersona.VIKTOR
            val decision = PokerAiPolicy.decideAction(
                persona = persona,
                holeCards = currentSeat.holeCards,
                communityCards = latest.communityCards,
                seatStack = currentSeat.stack,
                seatStreetBet = currentSeat.streetBet,
                currentHighBet = latest.currentHighBet,
                minRaiseTo = latest.heroMinRaiseTo,
                potTotal = latest.potTotal,
                bigBlind = latest.tier.bigBlind,
                roomLoosenessOffset = latest.tier.aiLoosenessOffset,
                roomAggressionMultiplier = latest.tier.aiAggressionMultiplier,
            )
            applyDecision(turnSeatIdx, decision)
        }
    }

    private fun applyDecision(seatIndex: Int, decision: PokerDecision) {
        when (decision) {
            PokerDecision.Fold -> soundManager.playFold()
            PokerDecision.Check -> soundManager.playCheckTap()
            PokerDecision.Call,
            is PokerDecision.RaiseTo,
            PokerDecision.AllIn,
            -> soundManager.playBetChips()
        }
        val state = _uiState.value
        when (
            val outcome = PokerRoundEngine.applyBettingDecision(
                seats = state.seats,
                seatIndex = seatIndex,
                decision = decision,
                currentHighBet = state.currentHighBet,
                minRaiseDelta = state.minRaiseDelta,
                pendingActors = pendingActors,
            )
        ) {
            is BettingActionResult.HandWonByFold -> {
                pendingActors = emptySet()
                _uiState.update {
                    it.copy(
                        seats = outcome.seats,
                        currentHighBet = outcome.currentHighBet,
                        minRaiseDelta = outcome.minRaiseDelta,
                        potTotal = outcome.potTotal,
                        potSlicesPreview = outcome.potSlicesPreview,
                        activeTurnSeatIndex = null,
                    )
                }
                settleCurrentHand()
            }

            is BettingActionResult.StreetCompleted -> {
                pendingActors = emptySet()
                _uiState.update {
                    it.copy(
                        seats = outcome.seats,
                        currentHighBet = outcome.currentHighBet,
                        minRaiseDelta = outcome.minRaiseDelta,
                        potTotal = outcome.potTotal,
                        potSlicesPreview = outcome.potSlicesPreview,
                        activeTurnSeatIndex = null,
                    )
                }
                advanceStreetOrSettle()
            }

            is BettingActionResult.ContinueRound -> {
                pendingActors = outcome.pendingActors
                val nextIdx = outcome.nextActorSeatIndex
                val phase = if (nextIdx != null) {
                    BettingRoundPhase.PlayerTurn(nextIdx, outcome.seats[nextIdx].isHuman)
                } else {
                    BettingRoundPhase.AllInRunout(state.street)
                }
                _uiState.update {
                    it.copy(
                        phase = phase,
                        seats = outcome.seats,
                        currentHighBet = outcome.currentHighBet,
                        minRaiseDelta = outcome.minRaiseDelta,
                        potTotal = outcome.potTotal,
                        potSlicesPreview = outcome.potSlicesPreview,
                        activeTurnSeatIndex = nextIdx,
                    )
                }
                scheduleNextTurnIfNeeded()
            }
        }
    }

    private fun advanceStreetOrSettle() {
        val state = _uiState.value
        val nonFolded = state.seats.filter { it.sittingInHand && !it.folded }
        if (nonFolded.size <= 1 || state.street == Street.RIVER || state.street == Street.SHOWDOWN) {
            settleCurrentHand()
            return
        }

        val streetResult = PokerRoundEngine.advanceCommunityStreet(
            currentStreet = state.street,
            currentBoard = state.communityCards,
            seats = state.seats,
            dealerSeatIndex = state.dealerSeatIndex,
            deck = deck,
        )

        playStreetDealAudio(streetResult.nextStreet)
        pendingActors = streetResult.pendingActors
        if (streetResult.isAllInRunout) {
            _uiState.update {
                it.copy(
                    phase = BettingRoundPhase.AllInRunout(streetResult.nextStreet),
                    street = streetResult.nextStreet,
                    seats = streetResult.seats,
                    communityCards = streetResult.communityCards,
                    currentHighBet = 0L,
                    minRaiseDelta = it.tier.bigBlind,
                    activeTurnSeatIndex = null,
                    revealOpponentCards = true,
                    heroBestHandLabel = streetResult.heroBestHandLabel,
                )
            }
            turnJob = viewModelScope.launch {
                if (runoutDelayMs > 0L) delay(runoutDelayMs)
                advanceStreetOrSettle()
            }
            return
        }

        val firstActor = streetResult.firstActorSeatIndex
        val nextPhase = if (firstActor != null) {
            BettingRoundPhase.PlayerTurn(firstActor, streetResult.seats[firstActor].isHuman)
        } else {
            BettingRoundPhase.AllInRunout(streetResult.nextStreet)
        }

        _uiState.update {
            it.copy(
                phase = nextPhase,
                street = streetResult.nextStreet,
                seats = streetResult.seats,
                communityCards = streetResult.communityCards,
                currentHighBet = 0L,
                minRaiseDelta = it.tier.bigBlind,
                activeTurnSeatIndex = firstActor,
                heroBestHandLabel = streetResult.heroBestHandLabel,
            )
        }
        scheduleNextTurnIfNeeded()
    }

    private fun settleCurrentHand() {
        turnJob?.cancel()
        val state = _uiState.value
        val settlement = PokerRoundEngine.evaluateAndSettleHand(
            seats = state.seats,
            communityCards = state.communityCards,
            dealerSeatIndex = state.dealerSeatIndex,
            fallbackHeroLabel = state.heroBestHandLabel,
        )
        val hero = settlement.seats.first { it.isHuman }
        val needsRebuy = hero.stack <= 0L

        _uiState.update {
            it.copy(
                phase = if (needsRebuy) BettingRoundPhase.NeedsRebuy else BettingRoundPhase.ShowdownSettled,
                street = Street.SHOWDOWN,
                seats = settlement.seats,
                activeTurnSeatIndex = null,
                currentHighBet = 0L,
                isHandComplete = true,
                revealOpponentCards = settlement.isShowdown,
                settlementBreakdown = settlement.breakdown,
                heroNeedsRebuy = needsRebuy,
                heroBestHandLabel = settlement.heroBestHandLabel,
            )
        }

        if (settlement.breakdown.totalPot > 0L) {
            soundManager.playWinHand()
        }

        viewModelScope.launch {
            repository.recordHandResult(
                tableName = state.tier.title,
                blindsLabel = state.tier.blindsLabel,
                totalPot = settlement.breakdown.totalPot,
                playerWonAmount = settlement.heroPayout,
                playerNetDelta = settlement.heroNetDelta,
                winnerSummary = settlement.breakdown.primaryWinnerSummary,
                winningHand = settlement.breakdown.primaryWinningHand,
                breakdownLines = settlement.breakdownLines,
            )
        }
    }

    private fun playStreetDealAudio(street: Street) {
        soundManager.playDealCard()
        if (street == Street.FLOP && runoutDelayMs > 0L) {
            viewModelScope.launch {
                delay(80L)
                soundManager.playDealCard()
                delay(80L)
                soundManager.playDealCard()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        turnJob?.cancel()
    }

    class Factory(
        private val repository: PokerRepository,
        private val hederaWalletManager: HederaWalletManager,
        private val soundManager: PokerSoundPlayer = NoOpSoundPlayer,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PokerGameViewModel(repository, hederaWalletManager, soundManager) as T
        }
    }
}
