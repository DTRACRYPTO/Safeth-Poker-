package com.example.poker.engine

import kotlin.random.Random

enum class AiPersona(
    val displayName: String,
    val styleTag: String,
    val looseness: Double,
    val aggression: Double,
) {
    ARIA("Aria", "Tight-Aggressive", 0.30, 0.72),
    MARCUS("Marcus", "Loose-Aggressive", 0.58, 0.80),
    ELENA("Elena", "Curious Caller", 0.65, 0.32),
    VIKTOR("Viktor", "Balanced Pro", 0.44, 0.58),
}

sealed interface PokerDecision {
    data object Fold : PokerDecision
    data object Check : PokerDecision
    data object Call : PokerDecision
    data class RaiseTo(val targetTotalStreetBet: Long) : PokerDecision
    data object AllIn : PokerDecision
}

object PokerAiPolicy {

    fun decideAction(
        persona: AiPersona,
        holeCards: List<Card>,
        communityCards: List<Card>,
        seatStack: Long,
        seatStreetBet: Long,
        currentHighBet: Long,
        minRaiseTo: Long,
        potTotal: Long,
        bigBlind: Long,
        random: Random = Random.Default,
        roomLoosenessOffset: Double = 0.0,
        roomAggressionMultiplier: Double = 1.0,
    ): PokerDecision {
        val toCall = (currentHighBet - seatStreetBet).coerceAtLeast(0L)
        if (seatStack <= 0L) return PokerDecision.Check

        val effectiveLooseness = (persona.looseness + roomLoosenessOffset).coerceIn(0.15, 0.90)
        val effectiveAggression = (persona.aggression * roomAggressionMultiplier).coerceIn(0.20, 0.98)

        val strength = estimateHandStrength(holeCards, communityCards)
        val noise = (random.nextDouble() - 0.5) * 0.16
        val perceivedStrength = (strength + noise + (effectiveLooseness - 0.45) * 0.15).coerceIn(0.0, 1.0)

        val potOdds = if (toCall == 0L) 0.0 else toCall.toDouble() / (potTotal + toCall).coerceAtLeast(1L)

        // When facing no bet (can check)
        if (toCall == 0L) {
            val shouldBet = perceivedStrength > (0.62 - effectiveAggression * 0.18)
            if (!shouldBet) return PokerDecision.Check

            val desiredRaise = currentHighBet + maxOf(bigBlind, (potTotal * (0.45 + effectiveAggression * 0.35)).toLong())
            val snapped = roundToStep(desiredRaise, bigBlind / 2)
            return buildRaiseOrAllIn(
                desiredTotalBet = maxOf(minRaiseTo, snapped),
                seatStack = seatStack,
                seatStreetBet = seatStreetBet,
                currentHighBet = currentHighBet,
                fallback = PokerDecision.Check,
            )
        }

        // Facing a bet
        if (toCall >= seatStack) {
            val callThreshold = 0.54 - effectiveLooseness * 0.12
            return if (perceivedStrength >= callThreshold || potOdds < 0.20 && perceivedStrength > 0.35) {
                PokerDecision.AllIn
            } else {
                PokerDecision.Fold
            }
        }

        // Strong hand -> raise or call
        if (perceivedStrength > 0.74 && random.nextDouble() < effectiveAggression) {
            val raiseAmt = currentHighBet + maxOf(bigBlind * 2, (potTotal * 0.65).toLong())
            val snapped = roundToStep(raiseAmt, bigBlind / 2)
            return buildRaiseOrAllIn(
                desiredTotalBet = maxOf(minRaiseTo, snapped),
                seatStack = seatStack,
                seatStreetBet = seatStreetBet,
                currentHighBet = currentHighBet,
                fallback = PokerDecision.Call,
            )
        }

        // Pot-odds aware call vs fold
        val requiredEquity = (potOdds * (1.15 - roomLoosenessOffset * 0.4)).coerceIn(0.05, 0.55)
        return if (perceivedStrength >= requiredEquity || (toCall <= bigBlind && perceivedStrength > 0.24)) {
            PokerDecision.Call
        } else {
            PokerDecision.Fold
        }
    }

    private fun buildRaiseOrAllIn(
        desiredTotalBet: Long,
        seatStack: Long,
        seatStreetBet: Long,
        currentHighBet: Long,
        fallback: PokerDecision,
    ): PokerDecision {
        val maxTotal = seatStreetBet + seatStack
        if (maxTotal <= currentHighBet) return fallback
        return if (desiredTotalBet >= maxTotal) {
            PokerDecision.AllIn
        } else {
            PokerDecision.RaiseTo(desiredTotalBet)
        }
    }

    private fun roundToStep(value: Long, step: Long): Long {
        val safeStep = step.coerceAtLeast(1L)
        return ((value + safeStep / 2) / safeStep) * safeStep
    }

    private fun estimateHandStrength(holeCards: List<Card>, communityCards: List<Card>): Double {
        if (holeCards.size < 2) return 0.3
        if (communityCards.isEmpty()) {
            val r1 = holeCards[0].rank.value
            val r2 = holeCards[1].rank.value
            val high = maxOf(r1, r2)
            val low = minOf(r1, r2)
            val isPair = r1 == r2
            val isSuited = holeCards[0].suit == holeCards[1].suit
            val gap = high - low

            var score = (high / 14.0) * 0.42 + (low / 14.0) * 0.18
            if (isPair) score += 0.30 + (high / 14.0) * 0.15
            if (isSuited) score += 0.07
            if (!isPair && gap <= 2) score += 0.05
            if (!isPair && gap >= 5) score -= 0.06
            return score.coerceIn(0.1, 0.98)
        }

        val eval = HandEvaluator.evaluateBestHand(holeCards + communityCards)
        val base = when (eval.category) {
            HandCategory.HIGH_CARD -> 0.24 + (eval.tieBreakers.firstOrNull() ?: 7) / 70.0
            HandCategory.ONE_PAIR -> 0.48 + (eval.tieBreakers.firstOrNull() ?: 7) / 55.0
            HandCategory.TWO_PAIR -> 0.70 + (eval.tieBreakers.firstOrNull() ?: 7) / 90.0
            HandCategory.THREE_OF_A_KIND -> 0.80
            HandCategory.STRAIGHT -> 0.86
            HandCategory.FLUSH -> 0.90
            HandCategory.FULL_HOUSE -> 0.95
            HandCategory.FOUR_OF_A_KIND -> 0.98
            HandCategory.STRAIGHT_FLUSH -> 0.99
            HandCategory.ROYAL_FLUSH -> 1.0
        }
        return base.coerceIn(0.1, 1.0)
    }
}
