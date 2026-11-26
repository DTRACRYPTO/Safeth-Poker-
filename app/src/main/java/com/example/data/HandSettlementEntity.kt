package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "hand_settlements")
data class HandSettlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val tableName: String,
    val blindsLabel: String,
    val totalPot: Long,
    val playerNetDelta: Long,
    val winnerSummary: String,
    val winningHand: String,
    val breakdownLines: String,
)
