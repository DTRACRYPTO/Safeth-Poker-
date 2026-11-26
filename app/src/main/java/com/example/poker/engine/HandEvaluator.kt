package com.example.poker.engine

enum class HandCategory(val rankOrder: Int, val title: String) {
    HIGH_CARD(0, "High Card"),
    ONE_PAIR(1, "One Pair"),
    TWO_PAIR(2, "Two Pair"),
    THREE_OF_A_KIND(3, "Three of a Kind"),
    STRAIGHT(4, "Straight"),
    FLUSH(5, "Flush"),
    FULL_HOUSE(6, "Full House"),
    FOUR_OF_A_KIND(7, "Four of a Kind"),
    STRAIGHT_FLUSH(8, "Straight Flush"),
    ROYAL_FLUSH(9, "Royal Flush"),
}

data class HandEvaluation(
    val category: HandCategory,
    val tieBreakers: List<Int>,
    val bestFive: List<Card>,
    val displayName: String,
) : Comparable<HandEvaluation> {
    override fun compareTo(other: HandEvaluation): Int {
        val catDiff = category.rankOrder.compareTo(other.category.rankOrder)
        if (catDiff != 0) return catDiff
        val maxLen = maxOf(tieBreakers.size, other.tieBreakers.size)
        for (i in 0 until maxLen) {
            val a = tieBreakers.getOrElse(i) { 0 }
            val b = other.tieBreakers.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }
}

object HandEvaluator {

    fun evaluateBestHand(cards: List<Card>): HandEvaluation {
        require(cards.size >= 5) { "Need at least 5 cards to evaluate, got ${cards.size}" }
        if (cards.size == 5) return evaluateFive(cards)

        var best: HandEvaluation? = null
        val n = cards.size
        for (a in 0 until n - 4) {
            for (b in a + 1 until n - 3) {
                for (c in b + 1 until n - 2) {
                    for (d in c + 1 until n - 1) {
                        for (e in d + 1 until n) {
                            val candidate = evaluateFive(listOf(cards[a], cards[b], cards[c], cards[d], cards[e]))
                            if (best == null || candidate > best) {
                                best = candidate
                            }
                        }
                    }
                }
            }
        }
        return best!!
    }

    fun describeCurrentHand(holeCards: List<Card>, communityCards: List<Card>): String {
        if (holeCards.size < 2) return ""
        val combined = holeCards + communityCards
        if (combined.size < 5) {
            val c1 = holeCards[0]
            val c2 = holeCards[1]
            return when {
                c1.rank == c2.rank -> "Pocket ${c1.rank.pluralName}"
                c1.suit == c2.suit -> "Suited ${maxOf(c1.rank, c2.rank).shortLabel}${minOf(c1.rank, c2.rank).shortLabel}"
                else -> "High Card • ${maxOf(c1.rank, c2.rank).singularName}"
            }
        }
        return evaluateBestHand(combined).displayName
    }

    fun evaluateFive(fiveCards: List<Card>): HandEvaluation {
        require(fiveCards.size == 5)
        val sorted = fiveCards.sortedByDescending { it.rank.value }
        val isFlush = sorted.all { it.suit == sorted.first().suit }
        val straightHigh = findStraightHigh(sorted.map { it.rank.value })

        if (isFlush && straightHigh != null) {
            return if (straightHigh == Rank.ACE.value) {
                HandEvaluation(
                    category = HandCategory.ROYAL_FLUSH,
                    tieBreakers = listOf(14),
                    bestFive = sorted,
                    displayName = "Royal Flush",
                )
            } else {
                HandEvaluation(
                    category = HandCategory.STRAIGHT_FLUSH,
                    tieBreakers = listOf(straightHigh),
                    bestFive = sorted,
                    displayName = "Straight Flush • ${Rank.fromValue(straightHigh).singularName} High",
                )
            }
        }

        val groups = sorted.groupBy { it.rank.value }
            .entries
            .sortedWith(compareByDescending<Map.Entry<Int, List<Card>>> { it.value.size }.thenByDescending { it.key })

        val counts = groups.map { it.value.size }
        val ranksByGroup = groups.map { it.key }

        if (counts[0] == 4) {
            return HandEvaluation(
                category = HandCategory.FOUR_OF_A_KIND,
                tieBreakers = ranksByGroup,
                bestFive = sorted,
                displayName = "Four ${Rank.fromValue(ranksByGroup[0]).pluralName}",
            )
        }

        if (counts[0] == 3 && counts[1] == 2) {
            return HandEvaluation(
                category = HandCategory.FULL_HOUSE,
                tieBreakers = ranksByGroup,
                bestFive = sorted,
                displayName = "Full House • ${Rank.fromValue(ranksByGroup[0]).pluralName} over ${Rank.fromValue(ranksByGroup[1]).pluralName}",
            )
        }

        if (isFlush) {
            return HandEvaluation(
                category = HandCategory.FLUSH,
                tieBreakers = sorted.map { it.rank.value },
                bestFive = sorted,
                displayName = "Flush • ${sorted.first().rank.singularName} High",
            )
        }

        if (straightHigh != null) {
            return HandEvaluation(
                category = HandCategory.STRAIGHT,
                tieBreakers = listOf(straightHigh),
                bestFive = sorted,
                displayName = "Straight • ${Rank.fromValue(straightHigh).singularName} High",
            )
        }

        if (counts[0] == 3) {
            return HandEvaluation(
                category = HandCategory.THREE_OF_A_KIND,
                tieBreakers = ranksByGroup,
                bestFive = sorted,
                displayName = "Three ${Rank.fromValue(ranksByGroup[0]).pluralName}",
            )
        }

        if (counts[0] == 2 && counts[1] == 2) {
            val highPair = maxOf(ranksByGroup[0], ranksByGroup[1])
            val lowPair = minOf(ranksByGroup[0], ranksByGroup[1])
            return HandEvaluation(
                category = HandCategory.TWO_PAIR,
                tieBreakers = listOf(highPair, lowPair, ranksByGroup[2]),
                bestFive = sorted,
                displayName = "Two Pair • ${Rank.fromValue(highPair).pluralName} & ${Rank.fromValue(lowPair).pluralName}",
            )
        }

        if (counts[0] == 2) {
            return HandEvaluation(
                category = HandCategory.ONE_PAIR,
                tieBreakers = ranksByGroup,
                bestFive = sorted,
                displayName = "Pair of ${Rank.fromValue(ranksByGroup[0]).pluralName}",
            )
        }

        return HandEvaluation(
            category = HandCategory.HIGH_CARD,
            tieBreakers = sorted.map { it.rank.value },
            bestFive = sorted,
            displayName = "High Card • ${sorted.first().rank.singularName}",
        )
    }

    private fun findStraightHigh(descValues: List<Int>): Int? {
        val unique = descValues.distinct()
        if (unique.size != 5) return null
        if (unique[0] - unique[4] == 4) return unique[0]
        // Wheel straight: A-5-4-3-2
        if (unique == listOf(14, 5, 4, 3, 2)) return 5
        return null
    }
}
