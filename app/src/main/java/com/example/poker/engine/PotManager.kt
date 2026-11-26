package com.example.poker.engine

data class PotContender(
    val seatIndex: Int,
    val name: String,
    val totalContributed: Long,
    val folded: Boolean,
    val evaluation: HandEvaluation?,
)

data class PotPayoutSlice(
    val potLabel: String,
    val potAmount: Long,
    val eligibleSeatIndices: List<Int>,
    val winnerSeatIndices: List<Int>,
    val payoutPerSeat: Map<Int, Long>,
    val winningHandLabel: String,
)

data class SettlementBreakdown(
    val totalPot: Long,
    val potSlices: List<PotPayoutSlice>,
    val payoutsBySeat: Map<Int, Long>,
    val primaryWinnerSummary: String,
    val primaryWinningHand: String,
)

object PotManager {

    /**
     * Builds main & side pots from total per-seat contributions and settles each pot
     * deterministically among eligible (non-folded) contenders.
     */
    fun settlePots(
        contenders: List<PotContender>,
        dealerSeatIndex: Int,
        seatCount: Int,
    ): SettlementBreakdown {
        val activeTotal = contenders.sumOf { it.totalContributed }
        if (activeTotal <= 0L) {
            return SettlementBreakdown(
                totalPot = 0L,
                potSlices = emptyList(),
                payoutsBySeat = emptyMap(),
                primaryWinnerSummary = "No Pot",
                primaryWinningHand = "",
            )
        }

        val nonFolded = contenders.filter { !it.folded }
        if (nonFolded.size == 1) {
            val soleWinner = nonFolded.first()
            val slice = PotPayoutSlice(
                potLabel = "Main Pot",
                potAmount = activeTotal,
                eligibleSeatIndices = listOf(soleWinner.seatIndex),
                winnerSeatIndices = listOf(soleWinner.seatIndex),
                payoutPerSeat = mapOf(soleWinner.seatIndex to activeTotal),
                winningHandLabel = "Uncontested (Opponents Folded)",
            )
            return SettlementBreakdown(
                totalPot = activeTotal,
                potSlices = listOf(slice),
                payoutsBySeat = mapOf(soleWinner.seatIndex to activeTotal),
                primaryWinnerSummary = "${soleWinner.name} wins $activeTotal Safeth Cash",
                primaryWinningHand = "Opponents Folded",
            )
        }

        val levels = contenders
            .filter { it.totalContributed > 0L }
            .map { it.totalContributed }
            .distinct()
            .sorted()

        val rawSlices = mutableListOf<Pair<Long, List<PotContender>>>()
        var previousCap = 0L
        for (cap in levels) {
            val delta = cap - previousCap
            if (delta <= 0L) continue
            val contributorsAtLevel = contenders.filter { it.totalContributed >= cap }
            val sliceAmount = delta * contributorsAtLevel.size
            val eligible = contributorsAtLevel.filter { !it.folded }
            if (sliceAmount > 0L && eligible.isNotEmpty()) {
                val last = rawSlices.lastOrNull()
                if (last != null && last.second.map { it.seatIndex } == eligible.map { it.seatIndex }) {
                    rawSlices[rawSlices.lastIndex] = (last.first + sliceAmount) to last.second
                } else {
                    rawSlices.add(sliceAmount to eligible)
                }
            }
            previousCap = cap
        }

        val payouts = mutableMapOf<Int, Long>()
        val settledSlices = mutableListOf<PotPayoutSlice>()

        rawSlices.forEachIndexed { index, (sliceAmount, eligible) ->
            val potLabel = if (index == 0) "Main Pot" else "Side Pot $index"
            val evaluated = eligible.filter { it.evaluation != null }
            val bestEval = evaluated.maxOfOrNull { it.evaluation!! }
            val winners = if (bestEval != null) {
                evaluated.filter { it.evaluation == bestEval }
            } else {
                eligible
            }

            // Order winners clockwise left of dealer for odd-chip assignment
            val orderedWinners = winners.sortedBy { contender ->
                ((contender.seatIndex - dealerSeatIndex - 1 + seatCount * 2) % seatCount)
            }
            val share = sliceAmount / orderedWinners.size
            var remainder = sliceAmount % orderedWinners.size
            val slicePayouts = mutableMapOf<Int, Long>()
            for (winner in orderedWinners) {
                val extra = if (remainder > 0L) {
                    remainder -= 1L
                    1L
                } else {
                    0L
                }
                val wonAmount = share + extra
                slicePayouts[winner.seatIndex] = wonAmount
                payouts[winner.seatIndex] = (payouts[winner.seatIndex] ?: 0L) + wonAmount
            }

            settledSlices.add(
                PotPayoutSlice(
                    potLabel = potLabel,
                    potAmount = sliceAmount,
                    eligibleSeatIndices = eligible.map { it.seatIndex },
                    winnerSeatIndices = orderedWinners.map { it.seatIndex },
                    payoutPerSeat = slicePayouts,
                    winningHandLabel = bestEval?.displayName ?: "Showdown",
                )
            )
        }

        val mainSlice = settledSlices.firstOrNull()
        val mainWinnerNames = mainSlice?.winnerSeatIndices
            ?.mapNotNull { seatIdx -> contenders.firstOrNull { it.seatIndex == seatIdx }?.name }
            .orEmpty()
        val winnerSummary = when {
            mainWinnerNames.isEmpty() -> "Pot Settled"
            mainWinnerNames.size == 1 -> "${mainWinnerNames.first()} wins ${payouts[mainSlice!!.winnerSeatIndices.first()] ?: 0} Safeth Cash"
            else -> "Split Pot (${mainWinnerNames.joinToString(" & ")})"
        }

        return SettlementBreakdown(
            totalPot = activeTotal,
            potSlices = settledSlices,
            payoutsBySeat = payouts,
            primaryWinnerSummary = winnerSummary,
            primaryWinningHand = mainSlice?.winningHandLabel.orEmpty(),
        )
    }

    /**
     * Computes live pot breakdown preview (Main Pot + Side Pots) before showdown.
     */
    fun computeCurrentPotSlices(contenders: List<PotContender>): List<Pair<String, Long>> {
        val levels = contenders
            .filter { it.totalContributed > 0L }
            .map { it.totalContributed }
            .distinct()
            .sorted()

        val rawSlices = mutableListOf<Pair<Long, List<Int>>>()
        var previousCap = 0L
        for (cap in levels) {
            val delta = cap - previousCap
            if (delta <= 0L) continue
            val contributorsAtLevel = contenders.filter { it.totalContributed >= cap }
            val sliceAmount = delta * contributorsAtLevel.size
            val eligibleIds = contributorsAtLevel.filter { !it.folded }.map { it.seatIndex }
            if (sliceAmount > 0L && eligibleIds.isNotEmpty()) {
                val last = rawSlices.lastOrNull()
                if (last != null && last.second == eligibleIds) {
                    rawSlices[rawSlices.lastIndex] = (last.first + sliceAmount) to last.second
                } else {
                    rawSlices.add(sliceAmount to eligibleIds)
                }
            }
            previousCap = cap
        }
        return rawSlices.mapIndexed { idx, (amt, _) ->
            (if (idx == 0) "Main Pot" else "Side Pot $idx") to amt
        }
    }
}
