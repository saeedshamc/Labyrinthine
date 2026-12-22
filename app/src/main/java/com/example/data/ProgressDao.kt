package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object (DAO) for all persistent game data.
 * Implements reactive Flow queries and asynchronous suspending transactions.
 */
@Dao
interface ProgressDao {

    @Query("SELECT * FROM level_progress ORDER BY level ASC")
    fun getAllProgress(): Flow<List<LevelProgress>>

    @Query("SELECT * FROM level_progress WHERE level = :level LIMIT 1")
    suspend fun getProgressForLevel(level: Int): LevelProgress?

    @Query("SELECT MAX(level) FROM level_progress WHERE isUnlocked = 1")
    suspend fun getMaxUnlockedLevel(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(progress: LevelProgress)

    @Query("DELETE FROM level_progress")
    suspend fun clearAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRun(run: LevelRun)

    @Query("SELECT * FROM level_runs WHERE level = :level ORDER BY timeMs ASC LIMIT :limit")
    fun getTopRunsForLevel(level: Int, limit: Int = 5): Flow<List<LevelRun>>

    @Query("DELETE FROM level_runs")
    suspend fun clearAllRuns()

    // Special custom random stage operations
    @Query("SELECT * FROM special_stages ORDER BY timestamp DESC")
    fun getAllSpecialStages(): Flow<List<SpecialStage>>

    @Query("SELECT * FROM special_stages WHERE id = :id LIMIT 1")
    suspend fun getSpecialStageById(id: Long): SpecialStage?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpecialStage(stage: SpecialStage): Long

    @Query(
        """
        UPDATE special_stages 
        SET bestTimeMs = CASE WHEN bestTimeMs = 0 OR :timeMs < bestTimeMs THEN :timeMs ELSE bestTimeMs END,
            stars = CASE WHEN :stars > stars THEN :stars ELSE stars END,
            bestSteps = CASE WHEN bestSteps = 0 OR :steps < bestSteps THEN :steps ELSE bestSteps END,
            completions = completions + 1
        WHERE id = :id
        """
    )
    suspend fun updateSpecialStageRecord(id: Long, stars: Int, timeMs: Long, steps: Int)

    @Query("DELETE FROM special_stages WHERE id = :id")
    suspend fun deleteSpecialStage(id: Long)

    @Query("DELETE FROM special_stages")
    suspend fun clearAllSpecialStages()

    // Daily challenges
    @Query("SELECT * FROM daily_challenges ORDER BY dateKey DESC")
    fun getAllDailyChallenges(): Flow<List<DailyChallenge>>

    @Query("SELECT * FROM daily_challenges WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getDailyChallenge(dateKey: String): DailyChallenge?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateDaily(daily: DailyChallenge)

    @Query("DELETE FROM daily_challenges")
    suspend fun clearAllDailyChallenges()

    // Achievements
    @Query("SELECT * FROM achievements")
    fun getAllAchievements(): Flow<List<AchievementRecord>>

    @Query("SELECT * FROM achievements WHERE id = :id LIMIT 1")
    suspend fun getAchievement(id: String): AchievementRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAchievement(record: AchievementRecord)

    @Query("DELETE FROM achievements")
    suspend fun clearAllAchievements()

    // Persistent preferences
    @Query("SELECT * FROM app_preferences")
    suspend fun getAllPreferences(): List<AppPreference>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setPreference(pref: AppPreference)
}
