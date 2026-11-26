package com.example.poker.ui.viewmodel

import com.example.hedera.HederaWalletState
import com.example.poker.engine.AiPersona
import com.example.poker.engine.Card
import com.example.poker.engine.HandEvaluation
import com.example.poker.engine.SettlementBreakdown
import com.example.poker.engine.TableTier

enum class Street(val label: String) {
    PREFLOP("Pre-Flop"),
    FLOP("Flop"),
    TURN("Turn"),
    RIVER("River"),
    SHOWDOWN("Showdown"),
}

sealed interface BettingRoundPhase {
    data object Idle : BettingRoundPhase
    data class PlayerTurn(val seatIndex: Int, val isHuman: Boolean) : BettingRoundPhase
    data class AllInRunout(val street: Street) : BettingRoundPhase
    data object ShowdownSettled : BettingRoundPhase
    data object NeedsRebuy : BettingRoundPhase
}

data class SeatState(
    val seatIndex: Int,
    val name: String,
    val isHuman: Boolean,
    val persona: AiPersona?,
    val stack: Long,
    val holeCards: List<Card> = emptyList(),
    val streetBet: Long = 0L,
    val totalHandContribution: Long = 0L,
    val folded: Boolean = false,
    val isAllIn: Boolean = false,
    val sittingInHand: Boolean = true,
    val lastActionLabel: String? = null,
    val blindTag: String? = null,
    val showdownEvaluation: HandEvaluation? = null,
    val isWinner: Boolean = false,
    val lastPayout: Long = 0L,
)

data class PokerGameUiState(
    val phase: BettingRoundPhase = BettingRoundPhase.Idle,
    val tier: TableTier = TableTier.MICRO_VELVET,
    val handNumber: Int = 0,
    val street: Street = Street.PREFLOP,
    val seats: List<SeatState> = emptyList(),
    val communityCards: List<Card> = emptyList(),
    val dealerSeatIndex: Int = 0,
    val activeTurnSeatIndex: Int? = null,
    val currentHighBet: Long = 0L,
    val minRaiseDelta: Long = 10L,
    val potTotal: Long = 0L,
    val potSlicesPreview: List<Pair<String, Long>> = emptyList(),
    val isHandComplete: Boolean = false,
    val revealOpponentCards: Boolean = false,
    val settlementBreakdown: SettlementBreakdown? = null,
    val heroBestHandLabel: String = "",
    val heroNeedsRebuy: Boolean = false,
    val bankrollChips: Long = 0L,
    val cashedOut: Boolean = false,
    val hederaWallet: HederaWalletState = HederaWalletState(),
) {
    val heroSeat: SeatState? get() = seats.firstOrNull { it.isHuman }
    val isHeroTurn: Boolean get() = !isHandComplete && activeTurnSeatIndex == 0
    val activeContenderCount: Int get() = seats.count { it.sittingInHand && !it.folded }
    val heroToCall: Long
        get() {
            val hero = heroSeat ?: return 0L
            return (currentHighBet - hero.streetBet).coerceAtLeast(0L)
        }
    val heroMinRaiseTo: Long
        get() = currentHighBet + minRaiseDelta
    val heroMaxTotalStreetBet: Long
        get() {
            val hero = heroSeat ?: return 0L
            return hero.streetBet + hero.stack
        }
}
