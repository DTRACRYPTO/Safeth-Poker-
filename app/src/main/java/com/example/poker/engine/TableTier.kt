package com.example.poker.engine

enum class TableTier(
    val id: String,
    val title: String,
    val subtitle: String,
    val smallBlind: Long,
    val bigBlind: Long,
    val minBuyIn: Long,
    val maxBuyIn: Long,
    val defaultBuyIn: Long,
) {
    MICRO_VELVET(
        id = "micro",
        title = "Micro Velvet",
        subtitle = "Low-stakes practice table for sharpening reads",
        smallBlind = 5L,
        bigBlind = 10L,
        minBuyIn = 200L,
        maxBuyIn = 1_000L,
        defaultBuyIn = 500L,
    ),
    EMERALD_CLUB(
        id = "club",
        title = "Emerald Club",
        subtitle = "Classic mid-stake Texas Hold'em action",
        smallBlind = 25L,
        bigBlind = 50L,
        minBuyIn = 1_000L,
        maxBuyIn = 5_000L,
        defaultBuyIn = 2_500L,
    ),
    GOLD_SALON(
        id = "salon",
        title = "Gold Salon",
        subtitle = "Deep-stack practice pots with bold opponents",
        smallBlind = 100L,
        bigBlind = 200L,
        minBuyIn = 2_500L,
        maxBuyIn = 10_000L,
        defaultBuyIn = 5_000L,
    );

    val blindsLabel: String get() = "$smallBlind / $bigBlind"

    companion object {
        fun fromId(id: String): TableTier = entries.firstOrNull { it.id == id } ?: MICRO_VELVET
    }
}
