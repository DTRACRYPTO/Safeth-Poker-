package com.example.casino.engine

import kotlin.math.roundToLong
import kotlin.random.Random

enum class SlotSymbol(
    val label: String,
    val glyph: String,
    val threeMatchMultiplier: Int,
    val twoMatchMultiplier: Int,
    val accentArgb: Long,
) {
    SAFETH_GEM("Safeth Gem", "💎", 50, 2, 0xFF5AD2A0),
    LUCKY_SEVEN("Lucky 7", "7️⃣", 25, 1, 0xFFE3C16E),
    CROWN("Royal Crown", "👑", 12, 1, 0xFFF3D992),
    CLOVER("Emerald Clover", "🍀", 6, 0, 0xFF39C988),
    BELL("Golden Bell", "🔔", 2, 0, 0xFFF3A738),
    CHERRY("Ruby Cherry", "🍒", 1, 0, 0xFFE55959),
}

enum class SlotsRoomMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val rtpBadge: String,
    val targetRtpPercent: Double,
    val jackpotMultiplierBoost: Double,
    val highVolatility: Boolean,
    val cabinetCenterArgb: Long,
    val cabinetEdgeArgb: Long,
    val accentArgb: Long,
) {
    AMETHYST_LOUNGE(
        id = "slots_classic",
        title = "Amethyst Lounge",
        subtitle = "Calibrated 96.5% RTP • 5 Paylines (Rows + Diagonals)",
        rtpBadge = "96.5% RTP",
        targetRtpPercent = 96.5,
        jackpotMultiplierBoost = 1.0,
        highVolatility = false,
        cabinetCenterArgb = 0xFF361459,
        cabinetEdgeArgb = 0xFF140624,
        accentArgb = 0xFFBA7AFF,
    ),
    SAFETH_777_JACKPOT(
        id = "slots_jackpot",
        title = "Safeth 777 Vault",
        subtitle = "Calibrated 98.0% RTP • 2× Jackpot Boost on 💎 & 7️⃣",
        rtpBadge = "98.0% RTP • 2× Jackpot",
        targetRtpPercent = 98.0,
        jackpotMultiplierBoost = 2.0,
        highVolatility = true,
        cabinetCenterArgb = 0xFF18493A,
        cabinetEdgeArgb = 0xFF071B14,
        accentArgb = 0xFFE3C16E,
    );
}

data class SlotsSpinOutcome(
    val grid: List<List<SlotSymbol>>, // 3 rows x 3 cols
    val wager: Long,
    val totalPayout: Long,
    val winningLines: List<String>,
    val winningPaylineIndices: Set<Int> = emptySet(),
    val isJackpot: Boolean,
) {
    val netDelta: Long get() = totalPayout - wager
}

object SlotsEngine {

    // Exact analytical 96.50% RTP across 5 three-match paylines + center-line pairs
    internal val classicWeights = listOf(
        SlotSymbol.SAFETH_GEM to 6,
        SlotSymbol.LUCKY_SEVEN to 11,
        SlotSymbol.CROWN to 16,
        SlotSymbol.CLOVER to 17,
        SlotSymbol.BELL to 25,
        SlotSymbol.CHERRY to 25,
    )

    // Exact analytical 98.00% RTP with 2x Jackpot Boost on Gem & Lucky 7
    internal val jackpotWeights = listOf(
        SlotSymbol.SAFETH_GEM to 5,
        SlotSymbol.LUCKY_SEVEN to 8,
        SlotSymbol.CROWN to 16,
        SlotSymbol.CLOVER to 19,
        SlotSymbol.BELL to 21,
        SlotSymbol.CHERRY to 31,
    )

    fun weightsForMode(mode: SlotsRoomMode): List<Pair<SlotSymbol, Int>> =
        if (mode.highVolatility) jackpotWeights else classicWeights

    /**
     * Computes exact analytical Return-To-Player ratio (e.g., 0.9650 = 96.50% RTP)
     * across all 5 three-of-a-kind paylines plus Center Line two-of-a-kind pairs.
     */
    fun theoreticalRtp(mode: SlotsRoomMode): Double {
        val weights = weightsForMode(mode)
        val totalWeight = weights.sumOf { it.second }.toDouble()
        var threeMatchEv = 0.0
        var twoMatchEv = 0.0

        for ((symbol, weight) in weights) {
            val p = weight / totalWeight
            val boost = if (symbol == SlotSymbol.SAFETH_GEM || symbol == SlotSymbol.LUCKY_SEVEN) {
                mode.jackpotMultiplierBoost
            } else {
                1.0
            }
            threeMatchEv += 5.0 * p * p * p * symbol.threeMatchMultiplier * boost
            twoMatchEv += 3.0 * p * p * (1.0 - p) * symbol.twoMatchMultiplier
        }
        return threeMatchEv + twoMatchEv
    }

    fun pickWeightedSymbol(mode: SlotsRoomMode, random: Random = Random.Default): SlotSymbol {
        val weights = weightsForMode(mode)
        val total = weights.sumOf { it.second }
        var roll = random.nextInt(total)
        for ((symbol, weight) in weights) {
            if (roll < weight) return symbol
            roll -= weight
        }
        return SlotSymbol.CHERRY
    }

    fun spin(
        wager: Long,
        mode: SlotsRoomMode,
        random: Random = Random.Default,
    ): SlotsSpinOutcome {
        val grid = List(3) {
            List(3) { pickWeightedSymbol(mode, random) }
        }
        return evaluateGrid(grid, wager, mode)
    }

    fun evaluateGrid(
        grid: List<List<SlotSymbol>>,
        wager: Long,
        mode: SlotsRoomMode,
    ): SlotsSpinOutcome {
        require(grid.size == 3 && grid.all { it.size == 3 }) { "Slots grid must be 3x3." }
        var totalPayout = 0L
        val winningLines = mutableListOf<String>()
        val winningIndices = mutableSetOf<Int>()
        var isJackpot = false

        val lines = listOf(
            "Top Line" to listOf(grid[0][0], grid[0][1], grid[0][2]),
            "Center Line" to listOf(grid[1][0], grid[1][1], grid[1][2]),
            "Bottom Line" to listOf(grid[2][0], grid[2][1], grid[2][2]),
            "Diagonal ↘" to listOf(grid[0][0], grid[1][1], grid[2][2]),
            "Diagonal ↗" to listOf(grid[2][0], grid[1][1], grid[0][2]),
        )

        lines.forEachIndexed { idx, (lineName, symbols) ->
            val (a, b, c) = symbols
            if (a == b && b == c) {
                val boost = if (a == SlotSymbol.SAFETH_GEM || a == SlotSymbol.LUCKY_SEVEN) {
                    mode.jackpotMultiplierBoost
                } else {
                    1.0
                }
                val lineWin = (wager * a.threeMatchMultiplier * boost).roundToLong()
                totalPayout += lineWin
                winningIndices += idx
                if (a == SlotSymbol.SAFETH_GEM || a == SlotSymbol.LUCKY_SEVEN) {
                    isJackpot = true
                }
                winningLines += "$lineName: 3× ${a.glyph} (+$lineWin)"
            } else if (lineName == "Center Line" && (a == b || b == c || a == c)) {
                val matched = when {
                    a == b -> a
                    b == c -> b
                    else -> a
                }
                if (matched.twoMatchMultiplier > 0) {
                    val lineWin = wager * matched.twoMatchMultiplier
                    totalPayout += lineWin
                    winningIndices += idx
                    winningLines += "$lineName: 2× ${matched.glyph} (+$lineWin)"
                }
            }
        }

        return SlotsSpinOutcome(
            grid = grid,
            wager = wager,
            totalPayout = totalPayout,
            winningLines = winningLines,
            winningPaylineIndices = winningIndices,
            isJackpot = isJackpot,
        )
    }
}
