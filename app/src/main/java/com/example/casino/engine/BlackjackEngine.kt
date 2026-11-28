package com.example.casino.engine

import com.example.poker.engine.Card
import com.example.poker.engine.Rank

enum class BlackjackRoomMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val oddsBadge: String,
    val blackjackNumerator: Int,
    val blackjackDenominator: Int,
    val charlieBonusActive: Boolean,
    val feltCenterArgb: Long,
    val feltMidArgb: Long,
    val feltEdgeArgb: Long,
    val accentArgb: Long,
) {
    CLASSIC_3_2(
        id = "bj_classic",
        title = "Teal Classic 3:2",
        subtitle = "Natural Blackjack pays 3:2 • Dealer stands on all 17",
        oddsBadge = "3:2 Odds",
        blackjackNumerator = 3,
        blackjackDenominator = 2,
        charlieBonusActive = false,
        feltCenterArgb = 0xFF0E5E5B,
        feltMidArgb = 0xFF093E3C,
        feltEdgeArgb = 0xFF042221,
        accentArgb = 0xFF5AD2A0,
    ),
    VIP_2_1(
        id = "bj_vip",
        title = "Gold Boosted 2:1",
        subtitle = "Natural Blackjack pays 2:1 • 5-Card Charlie pays 2:1",
        oddsBadge = "2:1 VIP Odds",
        blackjackNumerator = 2,
        blackjackDenominator = 1,
        charlieBonusActive = true,
        feltCenterArgb = 0xFF1A4B6E,
        feltMidArgb = 0xFF11324B,
        feltEdgeArgb = 0xFF081B2B,
        accentArgb = 0xFFE3C16E,
    );
}

enum class BlackjackOutcome(val label: String) {
    PLAYER_BLACKJACK("Blackjack!"),
    PLAYER_CHARLIE("5-Card Charlie!"),
    PLAYER_WIN("You Win!"),
    PUSH("Push (Bet Returned)"),
    DEALER_WIN("Dealer Wins"),
    PLAYER_BUST("Bust"),
}

object BlackjackEngine {

    fun handValue(cards: List<Card>): Pair<Int, Boolean> {
        var total = 0
        var aces = 0
        for (card in cards) {
            when (card.rank) {
                Rank.ACE -> {
                    aces++
                    total += 11
                }
                Rank.KING, Rank.QUEEN, Rank.JACK, Rank.TEN -> total += 10
                else -> total += card.rank.value
            }
        }
        while (total > 21 && aces > 0) {
            total -= 10
            aces--
        }
        return total to (aces > 0)
    }

    fun isBlackjack(cards: List<Card>): Boolean =
        cards.size == 2 && handValue(cards).first == 21

    fun resolveOutcome(
        playerCards: List<Card>,
        dealerCards: List<Card>,
        mode: BlackjackRoomMode,
    ): BlackjackOutcome {
        val (playerTotal, _) = handValue(playerCards)
        if (playerTotal > 21) return BlackjackOutcome.PLAYER_BUST

        val playerBj = isBlackjack(playerCards)
        val dealerBj = isBlackjack(dealerCards)
        if (playerBj && dealerBj) return BlackjackOutcome.PUSH
        if (playerBj) return BlackjackOutcome.PLAYER_BLACKJACK
        if (dealerBj) return BlackjackOutcome.DEALER_WIN

        if (mode.charlieBonusActive && playerCards.size >= 5) {
            return BlackjackOutcome.PLAYER_CHARLIE
        }

        val (dealerTotal, _) = handValue(dealerCards)
        return when {
            dealerTotal > 21 -> BlackjackOutcome.PLAYER_WIN
            playerTotal > dealerTotal -> BlackjackOutcome.PLAYER_WIN
            playerTotal == dealerTotal -> BlackjackOutcome.PUSH
            else -> BlackjackOutcome.DEALER_WIN
        }
    }

    fun calculatePayout(
        wager: Long,
        outcome: BlackjackOutcome,
        mode: BlackjackRoomMode,
    ): Long {
        if (wager <= 0L) return 0L
        return when (outcome) {
            BlackjackOutcome.PLAYER_BLACKJACK ->
                wager + (wager * mode.blackjackNumerator) / mode.blackjackDenominator
            BlackjackOutcome.PLAYER_CHARLIE -> wager * 3L // stake + 2:1 bonus
            BlackjackOutcome.PLAYER_WIN -> wager * 2L
            BlackjackOutcome.PUSH -> wager
            BlackjackOutcome.DEALER_WIN, BlackjackOutcome.PLAYER_BUST -> 0L
        }
    }
}
