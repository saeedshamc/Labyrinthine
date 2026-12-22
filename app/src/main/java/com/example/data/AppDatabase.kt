package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Main Room Database for local data persistence.
 * Uses explicit non-destructive SQLite Migrations so updating the app NEVER erases player data.
 */
@Database(
    entities = [
        LevelProgress::class,
        LevelRun::class,
        SpecialStage::class,
        DailyChallenge::class,
        AchievementRecord::class,
        AppPreference::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun progressDao(): ProgressDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Ensures players updating from v3 retain all progress and get special_stages safely.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `special_stages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `seed` INTEGER NOT NULL,
                        `gridSize` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Non-destructive migration v4 -> v5:
         * Adds record columns to special_stages and creates daily_challenges,
         * achievements, and app_preferences tables while preserving 100% of existing rows.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `special_stages` ADD COLUMN `bestTimeMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `special_stages` ADD COLUMN `stars` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `special_stages` ADD COLUMN `bestSteps` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `special_stages` ADD COLUMN `completions` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `special_stages` ADD COLUMN `difficultyLabel` TEXT NOT NULL DEFAULT 'random'")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_challenges` (
                        `dateKey` TEXT NOT NULL,
                        `seed` INTEGER NOT NULL,
                        `gridSize` INTEGER NOT NULL,
                        `completed` INTEGER NOT NULL,
                        `bestTimeMs` INTEGER NOT NULL,
                        `bestSteps` INTEGER NOT NULL,
                        `stars` INTEGER NOT NULL,
                        `score` INTEGER NOT NULL,
                        PRIMARY KEY(`dateKey`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `achievements` (
                        `id` TEXT NOT NULL,
                        `unlocked` INTEGER NOT NULL,
                        `unlockedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_preferences` (
                        `key` TEXT NOT NULL,
                        `value` TEXT NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Safe migrations for legacy v1 -> v2 and v2 -> v3 installs as well.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Ensure extra columns exist if upgrading from an early build
                ensureColumnExists(db, "level_progress", "highScore", "INTEGER NOT NULL DEFAULT 0")
                ensureColumnExists(db, "level_progress", "bestSteps", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `level_runs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `level` INTEGER NOT NULL,
                        `timeMs` INTEGER NOT NULL,
                        `steps` INTEGER NOT NULL,
                        `score` INTEGER NOT NULL,
                        `playerName` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private fun ensureColumnExists(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            definition: String
        ) {
            val cursor = db.query("PRAGMA table_info(`$tableName`)")
            var exists = false
            cursor.use {
                val nameIndex = it.getColumnIndex("name")
                while (it.moveToNext()) {
                    if (nameIndex >= 0 && it.getString(nameIndex) == columnName) {
                        exists = true
                        break
                    }
                }
            }
            if (!exists) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $definition")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "labyrinth_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
