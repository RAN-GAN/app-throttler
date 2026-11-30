package com.rangandale.appthrottler.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ThrottleProfileEntity::class, SessionSummaryEntity::class],
    version = 2,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class ThrottleDatabase : RoomDatabase() {
    abstract fun throttleProfileDao(): ThrottleProfileDao
    abstract fun sessionSummaryDao(): SessionSummaryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `session_summaries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `startTimeMs` INTEGER NOT NULL,
                        `endTimeMs` INTEGER NOT NULL,
                        `profileName` TEXT NOT NULL,
                        `bytesUp` INTEGER NOT NULL,
                        `bytesDown` INTEGER NOT NULL,
                        `blockedAttempts` INTEGER NOT NULL,
                        `errorCount` INTEGER NOT NULL,
                        `appTotalsJson` TEXT NOT NULL,
                        `topHostsJson` TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}