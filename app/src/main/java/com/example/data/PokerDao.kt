package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PokerDao {
    @Query("SELECT * FROM player_profile WHERE id = 1")
    fun observeProfile(): Flow<PlayerProfileEntity?>

    @Query("SELECT * FROM player_profile WHERE id = 1")
    suspend fun getProfileOnce(): PlayerProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: PlayerProfileEntity)

    @Query("SELECT * FROM hand_settlements ORDER BY timestamp DESC LIMIT 50")
    fun observeRecentSettlements(): Flow<List<HandSettlementEntity>>

    @Insert
    suspend fun insertSettlement(settlement: HandSettlementEntity)

    @Query("DELETE FROM hand_settlements")
    suspend fun clearSettlements()
}
