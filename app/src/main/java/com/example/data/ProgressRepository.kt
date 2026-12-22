package com.example.data

import kotlinx.coroutines.flow.Flow

/**
 * Repository pattern implementation to abstract the local Room database operations.
 */
class ProgressRepository(private val progressDao: ProgressDao) {

    val allProgress: Flow<List<LevelProgress>> = progressDao.getAllProgress()
    val allSpecialStages: Flow<List<SpecialStage>> = progressDao.getAllSpecialStages()
    val allDailyChallenges: Flow<List<DailyChallenge>> = progressDao.getAllDailyChallenges()
    val allAchievements: Flow<List<AchievementRecord>> = progressDao.getAllAchievements()

    suspend fun getProgressForLevel(level: Int): LevelProgress? {
        return progressDao.getProgressForLevel(level)
    }

    suspend fun getMaxUnlockedLevel(): Int {
        return progressDao.getMaxUnlockedLevel()?.coerceAtLeast(1) ?: 1
    }

    /**
     * Saves progress for a completed level and automatically unlocks the next level.
     */
    suspend fun saveProgress(level: Int, stars: Int, timeMs: Long, score: Int, steps: Int) {
        val existing = progressDao.getProgressForLevel(level)
        val bestTime = if (existing == null || existing.bestTimeMs == 0L || timeMs < existing.bestTimeMs) {
            timeMs
        } else {
            existing.bestTimeMs
        }
        val maxStars = if (existing == null || stars > existing.stars) stars else existing.stars
        val finalScore = if (existing == null || score > existing.highScore) score else existing.highScore
        val minSteps = if (existing == null || existing.bestSteps == 0 || steps < existing.bestSteps) {
            steps
        } else {
            existing.bestSteps
        }

        progressDao.insertOrUpdate(
            LevelProgress(
                level = level,
                stars = maxStars,
                bestTimeMs = bestTime,
                isUnlocked = true,
                highScore = finalScore,
                bestSteps = minSteps
            )
        )

        progressDao.insertRun(
            LevelRun(
                level = level,
                timeMs = timeMs,
                steps = steps,
                score = score,
                playerName = "You",
                timestamp = System.currentTimeMillis()
            )
        )

        val nextLevel = level + 1
        val nextExisting = progressDao.getProgressForLevel(nextLevel)
        if (nextExisting == null || !nextExisting.isUnlocked) {
            progressDao.insertOrUpdate(
                LevelProgress(
                    level = nextLevel,
                    stars = nextExisting?.stars ?: 0,
                    bestTimeMs = nextExisting?.bestTimeMs ?: 0L,
                    isUnlocked = true,
                    highScore = nextExisting?.highScore ?: 0,
                    bestSteps = nextExisting?.bestSteps ?: 0
                )
            )
        }
    }

    fun getTopRunsForLevel(level: Int, limit: Int = 5): Flow<List<LevelRun>> {
        return progressDao.getTopRunsForLevel(level, limit)
    }

    suspend fun initializeProgress() {
        val level1 = progressDao.getProgressForLevel(1)
        if (level1 == null) {
            progressDao.insertOrUpdate(
                LevelProgress(
                    level = 1,
                    stars = 0,
                    bestTimeMs = 0L,
                    isUnlocked = true
                )
            )
        }
    }

    suspend fun resetProgress() {
        progressDao.clearAll()
        progressDao.clearAllRuns()
        progressDao.clearAllSpecialStages()
        progressDao.clearAllDailyChallenges()
        progressDao.clearAllAchievements()
        initializeProgress()
    }

    // Special custom random stage repository methods
    suspend fun insertSpecialStage(stage: SpecialStage): Long {
        return progressDao.insertSpecialStage(stage)
    }

    suspend fun recordSpecialStageCompletion(id: Long, stars: Int, timeMs: Long, steps: Int) {
        progressDao.updateSpecialStageRecord(id, stars, timeMs, steps)
    }

    suspend fun deleteSpecialStage(id: Long) {
        progressDao.deleteSpecialStage(id)
    }

    // Daily Challenge persistence
    suspend fun saveDailyChallengeResult(
        dateKey: String,
        seed: Long,
        gridSize: Int,
        stars: Int,
        timeMs: Long,
        steps: Int,
        score: Int
    ) {
        val existing = progressDao.getDailyChallenge(dateKey)
        val bestTime = if (existing == null || existing.bestTimeMs == 0L || timeMs < existing.bestTimeMs) timeMs else existing.bestTimeMs
        val bestSteps = if (existing == null || existing.bestSteps == 0 || steps < existing.bestSteps) steps else existing.bestSteps
        val maxStars = if (existing == null || stars > existing.stars) stars else existing.stars
        val highScore = if (existing == null || score > existing.score) score else existing.score

        progressDao.insertOrUpdateDaily(
            DailyChallenge(
                dateKey = dateKey,
                seed = seed,
                gridSize = gridSize,
                completed = true,
                bestTimeMs = bestTime,
                bestSteps = bestSteps,
                stars = maxStars,
                score = highScore
            )
        )
    }

    // Achievements
    suspend fun unlockAchievement(id: String) {
        val existing = progressDao.getAchievement(id)
        if (existing == null || !existing.unlocked) {
            progressDao.insertAchievement(
                AchievementRecord(
                    id = id,
                    unlocked = true,
                    unlockedAt = System.currentTimeMillis()
                )
            )
        }
    }

    // Preferences (preserved permanently across app updates)
    suspend fun getPreferencesMap(): Map<String, String> {
        return progressDao.getAllPreferences().associate { it.key to it.value }
    }

    suspend fun setPreference(key: String, value: String) {
        progressDao.setPreference(AppPreference(key, value))
    }
}
