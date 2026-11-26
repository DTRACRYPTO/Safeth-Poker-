package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "player_profile")
data class PlayerProfileEntity(
    @PrimaryKey val id: Int = 1,
    val alias: String = "Player One",
    val practiceChips: Long = 5_000L,
    val handsPlayed: Int = 0,
    val handsWon: Int = 0,
    val biggestPotWon: Long = 0L,
    val refillsClaimed: Int = 0,
)
