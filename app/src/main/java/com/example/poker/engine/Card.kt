package com.example.poker.engine

import kotlin.random.Random

enum class Suit(val symbol: String, val isRed: Boolean) {
    SPADES("♠", false),
    HEARTS("♥", true),
    DIAMONDS("♦", true),
    CLUBS("♣", false),
}

enum class Rank(val value: Int, val shortLabel: String, val pluralName: String, val singularName: String) {
    TWO(2, "2", "Twos", "Two"),
    THREE(3, "3", "Threes", "Three"),
    FOUR(4, "4", "Fours", "Four"),
    FIVE(5, "5", "Fives", "Five"),
    SIX(6, "6", "Sixes", "Six"),
    SEVEN(7, "7", "Sevens", "Seven"),
    EIGHT(8, "8", "Eights", "Eight"),
    NINE(9, "9", "Nines", "Nine"),
    TEN(10, "10", "Tens", "Ten"),
    JACK(11, "J", "Jacks", "Jack"),
    QUEEN(12, "Q", "Queens", "Queen"),
    KING(13, "K", "Kings", "King"),
    ACE(14, "A", "Aces", "Ace");

    companion object {
        fun fromValue(value: Int): Rank = entries.first { it.value == value }
    }
}

data class Card(val rank: Rank, val suit: Suit) {
    val label: String get() = "${rank.shortLabel}${suit.symbol}"
}

class Deck(private val random: Random = Random.Default) {
    private val cards = buildList {
        for (suit in Suit.entries) {
            for (rank in Rank.entries) {
                add(Card(rank, suit))
            }
        }
    }.shuffled(random).toMutableList()

    val remainingCount: Int get() = cards.size

    fun draw(): Card {
        check(cards.isNotEmpty()) { "Deck is empty" }
        return cards.removeAt(0)
    }

    fun burn(): Card = draw()

    fun deal(count: Int): List<Card> {
        require(count >= 0) { "Count must be non-negative" }
        check(cards.size >= count) { "Not enough cards in deck: requested $count, remaining ${cards.size}" }
        return List(count) { draw() }
    }
}
