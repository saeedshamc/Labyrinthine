package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room Entity representing the player's performance and unlock status on each maze level.
 */
@Entity(tableName = "level_progress")
data class LevelProgress(
    @PrimaryKey val level: Int,
    val stars: Int = 0,
    val bestTimeMs: Long = 0L,
    val isUnlocked: Boolean = false,
    val highScore: Int = 0,
    val bestSteps: Int = 0
)

/**
 * Room Entity representing a single completed level run to populate a leaderboard.
 */
@Entity(tableName = "level_runs")
data class LevelRun(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val level: Int,
    val timeMs: Long,
    val steps: Int,
    val score: Int,
    val playerName: String,
    val timestamp: Long
)

/**
 * Room Entity representing a custom randomly generated stage in the Special Section.
 * Migration v4 -> v5 adds bestTimeMs, stars, bestSteps, completions, and difficultyLabel
 * with safe defaults so existing saved stages are never lost on app update.
 */
@Entity(tableName = "special_stages")
data class SpecialStage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val seed: Long,
    val gridSize: Int,
    val timestamp: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val bestTimeMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val stars: Int = 0,
    @ColumnInfo(defaultValue = "0") val bestSteps: Int = 0,
    @ColumnInfo(defaultValue = "0") val completions: Int = 0,
    @ColumnInfo(defaultValue = "'random'") val difficultyLabel: String = "random"
)

/**
 * Room Entity tracking Daily Challenge completion & best record per date (yyyyMMdd).
 */
@Entity(tableName = "daily_challenges")
data class DailyChallenge(
    @PrimaryKey val dateKey: String,
    val seed: Long,
    val gridSize: Int,
    val completed: Boolean = false,
    val bestTimeMs: Long = 0L,
    val bestSteps: Int = 0,
    val stars: Int = 0,
    val score: Int = 0
)

/**
 * Room Entity tracking unlocked player achievements permanently.
 */
@Entity(tableName = "achievements")
data class AchievementRecord(
    @PrimaryKey val id: String,
    val unlocked: Boolean = false,
    val unlockedAt: Long = 0L
)

/**
 * Room Entity persisting user preferences safely across app updates without extra dependencies.
 */
@Entity(tableName = "app_preferences")
data class AppPreference(
    @PrimaryKey val key: String,
    val value: String
)
