package com.example.casino.engine

import kotlin.random.Random

enum class RouletteRoomMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val oddsBadge: String,
    val straightOdds: Int,
    val dozenOdds: Int,
    val feltCenterArgb: Long,
    val feltMidArgb: Long,
    val feltEdgeArgb: Long,
    val accentArgb: Long,
) {
    EUROPEAN_CLASSIC(
        id = "roul_euro",
        title = "Crimson European",
        subtitle = "Single Zero (0) • 35:1 Straight • 2:1 Dozen • 1:1 Color",
        oddsBadge = "35:1 Odds",
        straightOdds = 35,
        dozenOdds = 2,
        feltCenterArgb = 0xFF63182A,
        feltMidArgb = 0xFF420F1C,
        feltEdgeArgb = 0xFF24070E,
        accentArgb = 0xFFE3C16E,
    ),
    GOLDEN_BOOST(
        id = "roul_gold",
        title = "Royal 40× Wheel",
        subtitle = "Single Zero (0) • Boosted 40:1 Straight • 2:1 Dozen",
        oddsBadge = "40:1 Boost",
        straightOdds = 40,
        dozenOdds = 2,
        feltCenterArgb = 0xFF1D4D41,
        feltMidArgb = 0xFF11322A,
        feltEdgeArgb = 0xFF071B16,
        accentArgb = 0xFF5AD2A0,
    );
}

enum class PocketColor { RED, BLACK, GREEN }

sealed interface RouletteBetType {
    val label: String

    data object Red : RouletteBetType {
        override val label = "Red"
    }

    data object Black : RouletteBetType {
        override val label = "Black"
    }

    data object Even : RouletteBetType {
        override val label = "Even"
    }

    data object Odd : RouletteBetType {
        override val label = "Odd"
    }

    data object Low1To18 : RouletteBetType {
        override val label = "1–18"
    }

    data object High19To36 : RouletteBetType {
        override val label = "19–36"
    }

    data object Dozen1 : RouletteBetType {
        override val label = "1st 12"
    }

    data object Dozen2 : RouletteBetType {
        override val label = "2nd 12"
    }

    data object Dozen3 : RouletteBetType {
        override val label = "3rd 12"
    }

    data class Straight(val number: Int) : RouletteBetType {
        override val label = "#$number"
    }
}

data class RouletteSpinOutcome(
    val winningNumber: Int,
    val pocketColor: PocketColor,
    val totalWagered: Long,
    val totalPayout: Long,
    val winningBetsSummary: String,
)

object RouletteEngine {

    val EUROPEAN_WHEEL_ORDER = listOf(
        0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
        5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26,
    )

    private val RED_NUMBERS = setOf(
        1, 3, 5, 7, 9, 12, 14, 16, 18,
        19, 21, 23, 25, 27, 30, 32, 34, 36,
    )

    fun colorOf(number: Int): PocketColor = when {
        number == 0 -> PocketColor.GREEN
        number in RED_NUMBERS -> PocketColor.RED
        else -> PocketColor.BLACK
    }

    fun spinWheel(
        bets: Map<RouletteBetType, Long>,
        mode: RouletteRoomMode,
        random: Random = Random.Default,
    ): RouletteSpinOutcome {
        val number = random.nextInt(0, 37)
        return resolveSpin(number, bets, mode)
    }

    fun resolveSpin(
        winningNumber: Int,
        bets: Map<RouletteBetType, Long>,
        mode: RouletteRoomMode,
    ): RouletteSpinOutcome {
        val color = colorOf(winningNumber)
        var totalWagered = 0L
        var totalPayout = 0L
        val winners = mutableListOf<String>()

        bets.forEach { (betType, amount) ->
            if (amount <= 0L) return@forEach
            totalWagered += amount
            val multiplier = when (betType) {
                RouletteBetType.Red -> if (color == PocketColor.RED) 2L else 0L
                RouletteBetType.Black -> if (color == PocketColor.BLACK) 2L else 0L
                RouletteBetType.Even -> if (winningNumber > 0 && winningNumber % 2 == 0) 2L else 0L
                RouletteBetType.Odd -> if (winningNumber > 0 && winningNumber % 2 == 1) 2L else 0L
                RouletteBetType.Low1To18 -> if (winningNumber in 1..18) 2L else 0L
                RouletteBetType.High19To36 -> if (winningNumber in 19..36) 2L else 0L
                RouletteBetType.Dozen1 -> if (winningNumber in 1..12) (mode.dozenOdds + 1L) else 0L
                RouletteBetType.Dozen2 -> if (winningNumber in 13..24) (mode.dozenOdds + 1L) else 0L
                RouletteBetType.Dozen3 -> if (winningNumber in 25..36) (mode.dozenOdds + 1L) else 0L
                is RouletteBetType.Straight -> if (winningNumber == betType.number) (mode.straightOdds + 1L) else 0L
            }
            if (multiplier > 0L) {
                val won = amount * multiplier
                totalPayout += won
                winners += "${betType.label} (+$won)"
            }
        }

        val summary = if (winners.isEmpty()) {
            "No winning bets on #$winningNumber"
        } else {
            winners.joinToString(", ")
        }
        return RouletteSpinOutcome(
            winningNumber = winningNumber,
            pocketColor = color,
            totalWagered = totalWagered,
            totalPayout = totalPayout,
            winningBetsSummary = summary,
        )
    }
}
