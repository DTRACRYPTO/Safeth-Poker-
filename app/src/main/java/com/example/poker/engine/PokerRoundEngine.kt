package com.example.poker.engine

import com.example.poker.ui.viewmodel.SeatState
import com.example.poker.ui.viewmodel.Street

data class HandDistributionResult(
    val seats: List<SeatState>,
    val dealerSeatIndex: Int,
    val firstActorSeatIndex: Int?,
    val pendingActors: Set<Int>,
    val currentHighBet: Long,
    val minRaiseDelta: Long,
    val potTotal: Long,
    val potSlicesPreview: List<Pair<String, Long>>,
    val heroBestHandLabel: String,
)

sealed interface BettingActionResult {
    data class ContinueRound(
        val seats: List<SeatState>,
        val currentHighBet: Long,
        val minRaiseDelta: Long,
        val potTotal: Long,
        val potSlicesPreview: List<Pair<String, Long>>,
        val pendingActors: Set<Int>,
        val nextActorSeatIndex: Int?,
    ) : BettingActionResult

    data class StreetCompleted(
        val seats: List<SeatState>,
        val currentHighBet: Long,
        val minRaiseDelta: Long,
        val potTotal: Long,
        val potSlicesPreview: List<Pair<String, Long>>,
    ) : BettingActionResult

    data class HandWonByFold(
        val seats: List<SeatState>,
        val currentHighBet: Long,
        val minRaiseDelta: Long,
        val potTotal: Long,
        val potSlicesPreview: List<Pair<String, Long>>,
    ) : BettingActionResult
}

data class StreetAdvanceResult(
    val nextStreet: Street,
    val seats: List<SeatState>,
    val communityCards: List<Card>,
    val pendingActors: Set<Int>,
    val firstActorSeatIndex: Int?,
    val heroBestHandLabel: String,
    val isAllInRunout: Boolean,
)

data class ShowdownSettlementResult(
    val seats: List<SeatState>,
    val isShowdown: Boolean,
    val breakdown: SettlementBreakdown,
    val heroPayout: Long,
    val heroNetDelta: Long,
    val heroBestHandLabel: String,
    val breakdownLines: String,
)

object PokerRoundEngine {

    fun createInitialSeats(tier: TableTier, buyIn: Long, playerAlias: String): List<SeatState> {
        return listOf(
            SeatState(0, playerAlias.ifBlank { "You" }, isHuman = true, persona = null, stack = buyIn),
            SeatState(1, AiPersona.ARIA.displayName, isHuman = false, persona = AiPersona.ARIA, stack = tier.defaultBuyIn),
            SeatState(2, AiPersona.MARCUS.displayName, isHuman = false, persona = AiPersona.MARCUS, stack = tier.defaultBuyIn),
            SeatState(3, AiPersona.ELENA.displayName, isHuman = false, persona = AiPersona.ELENA, stack = tier.defaultBuyIn),
            SeatState(4, AiPersona.VIKTOR.displayName, isHuman = false, persona = AiPersona.VIKTOR, stack = tier.defaultBuyIn),
        )
    }

    fun prepareSeatsForNewHand(seats: List<SeatState>, tier: TableTier): List<SeatState> {
        return seats.map { seat ->
            val updatedStack = if (!seat.isHuman && seat.stack < tier.bigBlind) {
                tier.defaultBuyIn
            } else {
                seat.stack
            }
            seat.copy(
                stack = updatedStack,
                holeCards = emptyList(),
                streetBet = 0L,
                totalHandContribution = 0L,
                folded = updatedStack <= 0L,
                isAllIn = false,
                sittingInHand = updatedStack > 0L,
                lastActionLabel = null,
                blindTag = null,
                showdownEvaluation = null,
                isWinner = false,
                lastPayout = 0L,
            )
        }
    }

    fun distributeHand(
        preparedSeats: List<SeatState>,
        previousDealerIndex: Int,
        tier: TableTier,
        deck: Deck,
    ): HandDistributionResult {
        val mutableSeats = preparedSeats.toMutableList()
        val activeIndices = mutableSeats.filter { it.sittingInHand }.map { it.seatIndex }
        require(activeIndices.size >= 2) { "At least two active seats are required to deal a hand" }

        val nextDealer = nextActiveSeatAfter(previousDealerIndex, mutableSeats)
        val isHeadsUp = activeIndices.size == 2
        val sbSeat = if (isHeadsUp) nextDealer else nextActiveSeatAfter(nextDealer, mutableSeats)
        val bbSeat = nextActiveSeatAfter(sbSeat, mutableSeats)

        // Deal 2 hole cards per active player starting left of the dealer
        val dealOrder = buildDealOrder(nextDealer, mutableSeats)
        for (round in 0 until 2) {
            for (seatIdx in dealOrder) {
                val existing = mutableSeats[seatIdx].holeCards
                mutableSeats[seatIdx] = mutableSeats[seatIdx].copy(
                    holeCards = existing + deck.draw(),
                )
            }
        }

        fun postBlind(seatIdx: Int, amount: Long, tag: String): Long {
            val seat = mutableSeats[seatIdx]
            val posted = minOf(seat.stack, amount)
            val newStack = seat.stack - posted
            mutableSeats[seatIdx] = seat.copy(
                stack = newStack,
                streetBet = posted,
                totalHandContribution = posted,
                isAllIn = newStack == 0L,
                blindTag = tag,
                lastActionLabel = "$tag $posted",
            )
            return posted
        }

        val sbPosted = postBlind(sbSeat, tier.smallBlind, "SB")
        val bbPosted = postBlind(bbSeat, tier.bigBlind, "BB")
        val highBet = maxOf(sbPosted, bbPosted)

        val canBetSeats = mutableSeats
            .filter { it.sittingInHand && !it.folded && !it.isAllIn }
        val isBlindAllInRunout = canBetSeats.size <= 1 && canBetSeats.all { it.streetBet >= highBet }
        val pendingActors = if (isBlindAllInRunout) {
            emptySet()
        } else {
            canBetSeats.map { it.seatIndex }.toSet()
        }

        val firstActor = if (isBlindAllInRunout) null else nextCanBetSeatAfter(bbSeat, mutableSeats)
        val heroCards = mutableSeats.firstOrNull { it.isHuman }?.holeCards.orEmpty()
        val heroDesc = HandEvaluator.describeCurrentHand(heroCards, emptyList())
        val potTotal = mutableSeats.sumOf { it.totalHandContribution }

        return HandDistributionResult(
            seats = mutableSeats,
            dealerSeatIndex = nextDealer,
            firstActorSeatIndex = firstActor,
            pendingActors = pendingActors,
            currentHighBet = highBet,
            minRaiseDelta = tier.bigBlind,
            potTotal = potTotal,
            potSlicesPreview = buildPotSlicesPreview(mutableSeats),
            heroBestHandLabel = heroDesc,
        )
    }

    fun applyBettingDecision(
        seats: List<SeatState>,
        seatIndex: Int,
        decision: PokerDecision,
        currentHighBet: Long,
        minRaiseDelta: Long,
        pendingActors: Set<Int>,
    ): BettingActionResult {
        val updatedSeats = seats.toMutableList()
        val seat = updatedSeats[seatIndex]
        val nextPending = pendingActors.toMutableSet()

        var newHighBet = currentHighBet
        var newMinRaiseDelta = minRaiseDelta

        when (decision) {
            PokerDecision.Fold -> {
                updatedSeats[seatIndex] = seat.copy(
                    folded = true,
                    lastActionLabel = "Fold",
                )
                nextPending.remove(seatIndex)
            }

            PokerDecision.Check -> {
                updatedSeats[seatIndex] = seat.copy(
                    lastActionLabel = "Check",
                )
                nextPending.remove(seatIndex)
            }

            PokerDecision.Call -> {
                val needed = (currentHighBet - seat.streetBet).coerceAtLeast(0L)
                val paid = minOf(needed, seat.stack)
                val newStack = seat.stack - paid
                val allIn = newStack == 0L
                updatedSeats[seatIndex] = seat.copy(
                    stack = newStack,
                    streetBet = seat.streetBet + paid,
                    totalHandContribution = seat.totalHandContribution + paid,
                    isAllIn = allIn,
                    lastActionLabel = if (allIn) "All-In $paid" else "Call $paid",
                )
                nextPending.remove(seatIndex)
            }

            is PokerDecision.RaiseTo -> {
                val added = (decision.targetTotalStreetBet - seat.streetBet).coerceIn(0L, seat.stack)
                val newStreetBet = seat.streetBet + added
                val newStack = seat.stack - added
                val allIn = newStack == 0L
                val isFullRaise = newStreetBet >= currentHighBet + minRaiseDelta
                if (newStreetBet > currentHighBet) {
                    if (isFullRaise) {
                        newMinRaiseDelta = newStreetBet - currentHighBet
                    }
                    newHighBet = newStreetBet
                    nextPending.clear()
                    nextPending.addAll(
                        updatedSeats
                            .filter { it.seatIndex != seatIndex && it.sittingInHand && !it.folded && !it.isAllIn }
                            .map { it.seatIndex },
                    )
                } else {
                    nextPending.remove(seatIndex)
                }
                val verb = if (currentHighBet == 0L) "Bet" else "Raise"
                updatedSeats[seatIndex] = seat.copy(
                    stack = newStack,
                    streetBet = newStreetBet,
                    totalHandContribution = seat.totalHandContribution + added,
                    isAllIn = allIn,
                    lastActionLabel = if (allIn) "All-In $newStreetBet" else "$verb $newStreetBet",
                )
            }

            PokerDecision.AllIn -> {
                val added = seat.stack
                val newStreetBet = seat.streetBet + added
                if (newStreetBet > currentHighBet) {
                    val raiseDelta = newStreetBet - currentHighBet
                    if (raiseDelta >= minRaiseDelta) {
                        newMinRaiseDelta = raiseDelta
                    }
                    newHighBet = newStreetBet
                    nextPending.clear()
                    nextPending.addAll(
                        updatedSeats
                            .filter { it.seatIndex != seatIndex && it.sittingInHand && !it.folded && !it.isAllIn }
                            .map { it.seatIndex },
                    )
                } else {
                    nextPending.remove(seatIndex)
                }
                updatedSeats[seatIndex] = seat.copy(
                    stack = 0L,
                    streetBet = newStreetBet,
                    totalHandContribution = seat.totalHandContribution + added,
                    isAllIn = true,
                    lastActionLabel = "All-In $newStreetBet",
                )
            }
        }

        val nonFolded = updatedSeats.filter { it.sittingInHand && !it.folded }
        val potTotal = updatedSeats.sumOf { it.totalHandContribution }
        val potSlices = buildPotSlicesPreview(updatedSeats)

        if (nonFolded.size <= 1) {
            return BettingActionResult.HandWonByFold(
                seats = updatedSeats,
                currentHighBet = newHighBet,
                minRaiseDelta = newMinRaiseDelta,
                potTotal = potTotal,
                potSlicesPreview = potSlices,
            )
        }

        if (nextPending.isEmpty()) {
            return BettingActionResult.StreetCompleted(
                seats = updatedSeats,
                currentHighBet = newHighBet,
                minRaiseDelta = newMinRaiseDelta,
                potTotal = potTotal,
                potSlicesPreview = potSlices,
            )
        }

        val nextActor = nextPendingSeatAfter(seatIndex, updatedSeats, nextPending)
        return BettingActionResult.ContinueRound(
            seats = updatedSeats,
            currentHighBet = newHighBet,
            minRaiseDelta = newMinRaiseDelta,
            potTotal = potTotal,
            potSlicesPreview = potSlices,
            pendingActors = nextPending,
            nextActorSeatIndex = nextActor,
        )
    }

    fun advanceCommunityStreet(
        currentStreet: Street,
        currentBoard: List<Card>,
        seats: List<SeatState>,
        dealerSeatIndex: Int,
        deck: Deck,
    ): StreetAdvanceResult {
        val resetSeats = seats.map { seat ->
            seat.copy(
                streetBet = 0L,
                blindTag = null,
                lastActionLabel = when {
                    seat.folded -> "Fold"
                    seat.isAllIn -> "All-In"
                    else -> null
                },
            )
        }

        // Burn 1 card before each community street, matching official Hold'em dealing rules
        deck.burn()
        val (nextStreet, newCards) = when (currentStreet) {
            Street.PREFLOP -> Street.FLOP to deck.deal(3)
            Street.FLOP -> Street.TURN to deck.deal(1)
            Street.TURN -> Street.RIVER to deck.deal(1)
            Street.RIVER, Street.SHOWDOWN -> error("Cannot advance beyond $currentStreet")
        }

        val updatedBoard = currentBoard + newCards
        val hero = resetSeats.firstOrNull { it.isHuman }
        val heroDesc = if (hero != null && !hero.folded) {
            HandEvaluator.describeCurrentHand(hero.holeCards, updatedBoard)
        } else {
            "Folded"
        }

        val canBetSeats = resetSeats.filter { it.sittingInHand && !it.folded && !it.isAllIn }
        val isAllInRunout = canBetSeats.size <= 1
        val pendingActors = if (isAllInRunout) emptySet() else canBetSeats.map { it.seatIndex }.toSet()
        val firstPostflop = if (isAllInRunout) null else nextCanBetSeatAfter(dealerSeatIndex, resetSeats)

        return StreetAdvanceResult(
            nextStreet = nextStreet,
            seats = resetSeats,
            communityCards = updatedBoard,
            pendingActors = pendingActors,
            firstActorSeatIndex = firstPostflop,
            heroBestHandLabel = heroDesc,
            isAllInRunout = isAllInRunout,
        )
    }

    fun evaluateAndSettleHand(
        seats: List<SeatState>,
        communityCards: List<Card>,
        dealerSeatIndex: Int,
        fallbackHeroLabel: String,
    ): ShowdownSettlementResult {
        val nonFolded = seats.filter { it.sittingInHand && !it.folded }
        val isShowdown = nonFolded.size > 1

        val contenders = seats.filter { it.sittingInHand }.map { seat ->
            val eval = if (!seat.folded && communityCards.size >= 5) {
                HandEvaluator.evaluateBestHand(seat.holeCards + communityCards)
            } else {
                null
            }
            PotContender(
                seatIndex = seat.seatIndex,
                name = seat.name,
                totalContributed = seat.totalHandContribution,
                folded = seat.folded,
                evaluation = eval,
            )
        }

        val breakdown = PotManager.settlePots(
            contenders = contenders,
            dealerSeatIndex = dealerSeatIndex,
            seatCount = seats.size,
        )

        val finalSeats = seats.map { seat ->
            val payout = breakdown.payoutsBySeat[seat.seatIndex] ?: 0L
            val eval = contenders.firstOrNull { it.seatIndex == seat.seatIndex }?.evaluation
            seat.copy(
                stack = seat.stack + payout,
                streetBet = 0L,
                showdownEvaluation = eval,
                isWinner = payout > 0L,
                lastPayout = payout,
                lastActionLabel = when {
                    payout > 0L -> "+$payout"
                    seat.folded -> "Fold"
                    else -> seat.lastActionLabel
                },
            )
        }

        val hero = finalSeats.first { it.isHuman }
        val heroPayout = breakdown.payoutsBySeat[hero.seatIndex] ?: 0L
        val heroNet = heroPayout - hero.totalHandContribution
        val breakdownText = breakdown.potSlices.joinToString("\n") { slice ->
            val winnersText = slice.payoutPerSeat.entries.joinToString(", ") { (idx, amt) ->
                "${finalSeats[idx].name} +$amt"
            }
            "${slice.potLabel} (${slice.potAmount}): $winnersText • ${slice.winningHandLabel}"
        }

        return ShowdownSettlementResult(
            seats = finalSeats,
            isShowdown = isShowdown,
            breakdown = breakdown,
            heroPayout = heroPayout,
            heroNetDelta = heroNet,
            heroBestHandLabel = hero.showdownEvaluation?.displayName ?: fallbackHeroLabel,
            breakdownLines = breakdownText,
        )
    }

    fun buildPotSlicesPreview(seats: List<SeatState>): List<Pair<String, Long>> {
        val contenders = seats.filter { it.sittingInHand }.map {
            PotContender(
                seatIndex = it.seatIndex,
                name = it.name,
                totalContributed = it.totalHandContribution,
                folded = it.folded,
                evaluation = null,
            )
        }
        return PotManager.computeCurrentPotSlices(contenders)
    }

    private fun buildDealOrder(dealerSeatIndex: Int, seats: List<SeatState>): List<Int> {
        val order = mutableListOf<Int>()
        val count = seats.size
        for (offset in 1..count) {
            val idx = (dealerSeatIndex + offset) % count
            if (seats[idx].sittingInHand) order += idx
        }
        return order
    }

    private fun nextActiveSeatAfter(startIndex: Int, seats: List<SeatState>): Int {
        val count = seats.size
        for (offset in 1..count) {
            val idx = (startIndex + offset) % count
            if (seats[idx].sittingInHand) return idx
        }
        return startIndex
    }

    private fun nextCanBetSeatAfter(startIndex: Int, seats: List<SeatState>): Int? {
        val count = seats.size
        for (offset in 1..count) {
            val idx = (startIndex + offset) % count
            val seat = seats[idx]
            if (seat.sittingInHand && !seat.folded && !seat.isAllIn) return idx
        }
        return null
    }

    private fun nextPendingSeatAfter(
        startIndex: Int,
        seats: List<SeatState>,
        pending: Set<Int>,
    ): Int? {
        val count = seats.size
        for (offset in 1..count) {
            val idx = (startIndex + offset) % count
            if (idx in pending) return idx
        }
        return null
    }
}
