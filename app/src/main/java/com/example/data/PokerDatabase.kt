package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlayerProfileEntity::class,
        HandSettlementEntity::class,
        HbarSafethTransactionEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class PokerDatabase : RoomDatabase() {
    abstract fun pokerDao(): PokerDao
    abstract fun hbarSafethTransactionDao(): HbarSafethTransactionDao

    companion object {
        @Volatile
        private var INSTANCE: PokerDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hbar_safeth_transactions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `direction` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `transactionId` TEXT NOT NULL,
                        `hbarAmountTinybars` INTEGER NOT NULL,
                        `safethCashAmount` INTEGER NOT NULL,
                        `hbarUsdPriceMicros` INTEGER NOT NULL,
                        `network` TEXT NOT NULL,
                        `accountId` TEXT NOT NULL,
                        `details` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): PokerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PokerDatabase::class.java,
                    "safeth_poker_practice.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
