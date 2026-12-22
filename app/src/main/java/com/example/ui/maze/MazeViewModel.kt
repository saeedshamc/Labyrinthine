package com.example.ui.maze

import android.app.Application
import android.content.Context
import android.os.Vibrator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AchievementRecord
import com.example.data.DailyChallenge
import com.example.data.LevelProgress
import com.example.data.LevelRun
import com.example.data.MazeCell
import com.example.data.MazeGenerator
import com.example.data.ProgressRepository
import com.example.data.SpecialStage
import com.example.util.DifficultyCurve
import com.example.util.Localization
import com.example.util.MazeMechanics
import com.example.util.MazeMechanicsConfig
import com.example.util.SoundManager
import com.example.util.SpecialDifficulty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.random.Random

/**
 * Screen navigation state indicators.
 */
enum class GameScreen {
    WELCOME,
    LEVEL_SELECT,
    GAME_PLAY,
    SETTINGS,
    SPECIAL_SECTION
}

/**
 * Game mode selector on the Welcome screen.
 */
enum class GameMode {
    STANDARD,
    TIME_TRIAL,
    LIMITED_MOVES
}

/**
 * Customizable Ball Styles and milestones.
 */
enum class BallStyle(val displayNameEn: String, val displayNameFa: String, val requiredLevel: Int) {
    CLASSIC("Classic Glow", "کلاسیک درخشان", 1),
    CYBER_RING("Cyber Ring", "حلقه سایبری", 3),
    PLASMA_ORB("Plasma Orb", "گوی پلاسما", 5),
    PULSING_STAR("Pulsing Star", "ستاره تپنده", 8)
}

/**
 * Customizable Trail Effect Colors and milestones.
 */
enum class TrailColorStyle(val displayNameEn: String, val displayNameFa: String, val color: Color?, val requiredLevel: Int) {
    MATCH_THEME("Theme Default", "پیش‌فرض پوسته", null, 1),
    CYAN("Neon Cyan", "سایان نئون", Color(0xFF06B6D4), 2),
    VIOLET("Electric Violet", "بنفش الکتریک", Color(0xFF8B5CF6), 4),
    ORANGE("Fire Orange", "نارنجی آتشین", Color(0xFFF97316), 6),
    EMERALD("Emerald Green", "سبز زمردی", Color(0xFF10B981), 8)
}

/**
 * Game control inputs.
 */
enum class ControlScheme {
    SWIPE,
    JOYSTICK
}

/**
 * Leaderboard record representing competitor ranking in Time Trial.
 */
data class LeaderboardEntry(
    val rank: Int,
    val name: String,
    val timeMs: Long,
    val isUser: Boolean = false,
    val isPersonalBest: Boolean = false
)

private data class RawEntry(
    val name: String,
    val timeMs: Long,
    val isUser: Boolean,
    val isPB: Boolean
)

/**
 * Visual particle modeling for the celebratory complete explosion.
 */
data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val size: Float,
    var alpha: Float,
    var life: Int,
    val maxLife: Int,
    val colorType: Int = 0
)

class MazeViewModel(
    application: Application,
    private val repository: ProgressRepository
) : AndroidViewModel(application) {

    // Dynamic localisation & theme settings states (persisted safely in Room app_preferences)
    private var _currentLanguage by mutableStateOf(Localization.Language.EN)
    var currentLanguage: Localization.Language
        get() = _currentLanguage
        set(value) {
            _currentLanguage = value
            savePref("language", value.name)
        }

    private var _isDarkTheme by mutableStateOf(true)
    var isDarkTheme: Boolean
        get() = _isDarkTheme
        set(value) {
            _isDarkTheme = value
            savePref("dark_theme", value.toString())
        }

    private var _soundEnabled by mutableStateOf(true)
    var soundEnabled: Boolean
        get() = _soundEnabled
        set(value) {
            _soundEnabled = value
            SoundManager.isSoundEnabled = value
            savePref("sound_enabled", value.toString())
        }

    private var _musicEnabled by mutableStateOf(true)
    var musicEnabled: Boolean
        get() = _musicEnabled
        set(value) {
            _musicEnabled = value
            SoundManager.isMusicEnabled = value
            SoundManager.syncAmbientMusic()
            savePref("music_enabled", value.toString())
        }

    private var _hapticEnabled by mutableStateOf(true)
    var hapticEnabled: Boolean
        get() = _hapticEnabled
        set(value) {
            _hapticEnabled = value
            savePref("haptic_enabled", value.toString())
        }

    private var _controlScheme by mutableStateOf(ControlScheme.JOYSTICK)
    var controlScheme: ControlScheme
        get() = _controlScheme
        set(value) {
            _controlScheme = value
            savePref("control_scheme", value.name)
        }

    private var _minimapEnabled by mutableStateOf(true)
    var minimapEnabled: Boolean
        get() = _minimapEnabled
        set(value) {
            _minimapEnabled = value
            savePref("minimap_enabled", value.toString())
        }

    private var _gameMode by mutableStateOf(GameMode.STANDARD)
    var gameMode: GameMode
        get() = _gameMode
        set(value) {
            _gameMode = value
            savePref("game_mode", value.name)
        }

    val isTimeTrialMode: Boolean
        get() = _gameMode == GameMode.TIME_TRIAL

    val isLimitedMovesMode: Boolean
        get() = _gameMode == GameMode.LIMITED_MOVES

    private var _selectedBallStyle by mutableStateOf(BallStyle.CLASSIC)
    var selectedBallStyle: BallStyle
        get() = _selectedBallStyle
        set(value) {
            _selectedBallStyle = value
            savePref("ball_style", value.name)
        }

    private var _selectedTrailColor by mutableStateOf(TrailColorStyle.MATCH_THEME)
    var selectedTrailColor: TrailColorStyle
        get() = _selectedTrailColor
        set(value) {
            _selectedTrailColor = value
            savePref("trail_style", value.name)
        }

    // Pause & overlays state
    var isPaused by mutableStateOf(false)
    var showAchievementsDialog by mutableStateOf(false)
    var showPathReplayDialog by mutableStateOf(false)
    var autoTransitionCountdown by mutableStateOf<Int?>(null)
    var isOutOfMoves by mutableStateOf(false)

    // Toast / inline feedback banner (keys locked, portal warped, achievement unlocked, etc.)
    var feedbackBannerText by mutableStateOf<String?>(null)
    private var feedbackBannerJob: Job? = null

    // Special & Daily challenge stage states
    var isSpecialStageActive by mutableStateOf(false)
    var isDailyChallengeActive by mutableStateOf(false)
    var activeDailyDateKey by mutableStateOf("")
    var activeSpecialStageId by mutableStateOf<Long?>(null)
    var activeSpecialStageName by mutableStateOf("")
    var selectedSpecialDifficulty by mutableStateOf(SpecialDifficulty.RANDOM)
    var specialStagesList by mutableStateOf<List<SpecialStage>>(emptyList())
    var dailyChallengesList by mutableStateOf<List<DailyChallenge>>(emptyList())
    var achievementsList by mutableStateOf<List<AchievementRecord>>(emptyList())
    private var currentActiveSeed by mutableStateOf(0L)

    // Level 10+ Advanced Mechanics state
    var activeMechanics by mutableStateOf(MazeMechanicsConfig())
    var collectedKeys by mutableStateOf<Set<Pair<Int, Int>>>(emptySet())
    var hintsRemaining by mutableStateOf(2)
    var hintsUsedInRun by mutableStateOf(0)
    var activeHintPath by mutableStateOf<List<Pair<Int, Int>>>(emptyList())
    var optimalPath by mutableStateOf<List<Pair<Int, Int>>>(emptyList())
    var playerWalkedPath by mutableStateOf<List<Pair<Int, Int>>>(emptyList())
    var moveLimitBudget by mutableStateOf(0)
    var usedPortalInRun by mutableStateOf(false)
    private var justTeleported by mutableStateOf(false)
    private var hintJob: Job? = null

    val isExitUnlocked: Boolean
        get() = collectedKeys.size >= activeMechanics.keyLocations.size

    val remainingMoves: Int
        get() = maxOf(0, moveLimitBudget - stepsTaken)

    val optimalStepsCount: Int
        get() = maxOf(1, optimalPath.size - 1)

    val pathEfficiencyPercent: Int
        get() = if (stepsTaken <= 0) 100 else ((optimalStepsCount.toFloat() / stepsTaken.toFloat()) * 100f).toInt().coerceIn(1, 100)

    val unlockedAchievementIds: Set<String>
        get() = achievementsList.filter { it.unlocked }.map { it.id }.toSet()

    val isTodayDailyCompleted: Boolean
        get() {
            val today = MazeMechanics.getTodayDateKey()
            return dailyChallengesList.any { it.dateKey == today && it.completed }
        }

    // Helper to calculate maximum level unlocked
    val maxUnlockedLevel: Int
        get() = levelProgressList.value
            .filter { it.isUnlocked }
            .maxOfOrNull { it.level } ?: 1

    // Proximity to exit (or nearest uncollected key!)
    val proximityFraction: Float
        get() {
            if (mazeGrid == null) return 0f
            val uncollected = activeMechanics.keyLocations.filter { it !in collectedKeys }
            val totalKeys = activeMechanics.keyLocations.size
            if (totalKeys > 0 && uncollected.isNotEmpty()) {
                val keysProgress = collectedKeys.size.toFloat() / (totalKeys + 1).toFloat()
                return keysProgress.coerceIn(0f, 0.85f)
            }
            val startDist = abs(0 - exitX) + abs(0 - exitY)
            if (startDist == 0) return 1f
            val currentDist = abs(playerX - exitX) + abs(playerY - exitY)
            val base = if (totalKeys > 0) 0.7f else 0f
            val ratio = (1f - currentDist.toFloat() / startDist.toFloat()).coerceIn(0f, 1f)
            return (base + ratio * (1f - base)).coerceIn(0f, 1f)
        }

    // Current navigation state
    var currentScreen by mutableStateOf(GameScreen.WELCOME)
    var isTransitioning by mutableStateOf(false)

    // Persistent Level Progression state Flow
    val levelProgressList: StateFlow<List<LevelProgress>> = repository.allProgress
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun getLeaderboardEntries(activeTimeMs: Long): List<LeaderboardEntry> {
        val (threeStarSec, _) = DifficultyCurve.getStarThresholds(currentLevel)
        val baseSec = threeStarSec.toDouble()

        val comp1Time = (baseSec * 0.70 * 1000).toLong()
        val comp2Time = (baseSec * 0.90 * 1000).toLong()
        val comp3Time = (baseSec * 1.15 * 1000).toLong()
        val comp4Time = (baseSec * 1.40 * 1000).toLong()

        val rawList = mutableListOf<RawEntry>()
        if (topRunsForCurrentLevel.isNotEmpty()) {
            topRunsForCurrentLevel.forEach { run ->
                rawList.add(RawEntry("You", run.timeMs, isUser = true, isPB = false))
            }
        } else {
            val pbTimeMs = levelProgressList.value.find { it.level == currentLevel }?.bestTimeMs ?: 0L
            if (pbTimeMs > 0L) {
                rawList.add(RawEntry("You", pbTimeMs, isUser = true, isPB = true))
            }
        }

        rawList.add(RawEntry("LabyrinthLegend", comp1Time, isUser = false, isPB = false))
        rawList.add(RawEntry("CyberGlider", comp2Time, isUser = false, isPB = false))
        rawList.add(RawEntry("NeonRacer", comp3Time, isUser = false, isPB = false))
        rawList.add(RawEntry("ShadowRunner", comp4Time, isUser = false, isPB = false))

        if (activeTimeMs > 0L) {
            rawList.add(RawEntry("You (Current)", activeTimeMs, isUser = true, isPB = false))
        }

        val sortedList = rawList.sortedBy { it.timeMs }
        val minUserTime = if (topRunsForCurrentLevel.isNotEmpty()) {
            topRunsForCurrentLevel.minOf { it.timeMs }
        } else {
            levelProgressList.value.find { it.level == currentLevel }?.bestTimeMs ?: Long.MAX_VALUE
        }

        val finalEntries = mutableListOf<LeaderboardEntry>()
        var rank = 1
        for (entry in sortedList) {
            if (rank > 5) break
            val isPb = entry.isPB || (entry.isUser && entry.name != "You (Current)" && entry.timeMs <= minUserTime)
            finalEntries.add(
                LeaderboardEntry(
                    rank = rank,
                    name = entry.name,
                    timeMs = entry.timeMs,
                    isUser = entry.isUser,
                    isPersonalBest = isPb
                )
            )
            rank++
        }
        return finalEntries
    }

    // Active gameplay variables
    var currentLevel by mutableStateOf(1)
    var mazeGrid by mutableStateOf<Array<Array<MazeCell>>?>(null)
    var playerX by mutableStateOf(0)
    var playerY by mutableStateOf(0)
    var exitX by mutableStateOf(0)
    var exitY by mutableStateOf(0)
    var playerTrail by mutableStateOf<List<Pair<Int, Int>>>(emptyList())

    // Game stats
    var isTimerRunning by mutableStateOf(false)
    var gameTimeTicks by mutableStateOf(0L)
    var levelCompleted by mutableStateOf(false)
    var starsEarned by mutableStateOf(0)
    var completionTimeMs by mutableStateOf(0L)
    var stepsTaken by mutableStateOf(0)
    var currentScore by mutableStateOf(0)
    var topRunsForCurrentLevel by mutableStateOf<List<LevelRun>>(emptyList())
    var mazeSessionId by mutableStateOf(0L)
    var showFullCompleteDialog by mutableStateOf(false)
    var activeParticles by mutableStateOf<List<Particle>>(emptyList())

    private var timerJob: Job? = null
    private var particlesJob: Job? = null
    private var topRunsJob: Job? = null
    private var transitionJob: Job? = null
    private var startLevelJob: Job? = null

    fun observeTopRuns(level: Int) {
        topRunsJob?.cancel()
        topRunsJob = viewModelScope.launch {
            repository.getTopRunsForLevel(level)
                .catch { e ->
                    android.util.Log.e("MazeViewModel", "Failed to observe top runs for level $level", e)
                    emit(emptyList())
                }
                .collect {
                    topRunsForCurrentLevel = it
                }
        }
    }

    init {
        viewModelScope.launch {
            repository.initializeProgress()
            loadPersistedPreferences()
        }
        viewModelScope.launch {
            repository.allSpecialStages.collect {
                specialStagesList = it
            }
        }
        viewModelScope.launch {
            repository.allDailyChallenges.collect {
                dailyChallengesList = it
            }
        }
        viewModelScope.launch {
            repository.allAchievements.collect {
                achievementsList = it
            }
        }
    }

    private suspend fun loadPersistedPreferences() {
        val prefs = repository.getPreferencesMap()
        prefs["language"]?.let { name ->
            runCatching { Localization.Language.valueOf(name) }.getOrNull()?.let { _currentLanguage = it }
        }
        prefs["dark_theme"]?.toBooleanStrictOrNull()?.let { _isDarkTheme = it }
        prefs["sound_enabled"]?.toBooleanStrictOrNull()?.let {
            _soundEnabled = it
            SoundManager.isSoundEnabled = it
        }
        prefs["music_enabled"]?.toBooleanStrictOrNull()?.let {
            _musicEnabled = it
            SoundManager.isMusicEnabled = it
            SoundManager.syncAmbientMusic()
        }
        prefs["haptic_enabled"]?.toBooleanStrictOrNull()?.let { _hapticEnabled = it }
        prefs["control_scheme"]?.let { name ->
            runCatching { ControlScheme.valueOf(name) }.getOrNull()?.let { _controlScheme = it }
        }
        prefs["minimap_enabled"]?.toBooleanStrictOrNull()?.let { _minimapEnabled = it }
        prefs["game_mode"]?.let { name ->
            runCatching { GameMode.valueOf(name) }.getOrNull()?.let { _gameMode = it }
        }
        prefs["ball_style"]?.let { name ->
            runCatching { BallStyle.valueOf(name) }.getOrNull()?.let { _selectedBallStyle = it }
        }
        prefs["trail_style"]?.let { name ->
            runCatching { TrailColorStyle.valueOf(name) }.getOrNull()?.let { _selectedTrailColor = it }
        }
        val savedLastLevel = prefs["last_level"]?.toIntOrNull()?.takeIf { it >= 1 }
        val maxUnlocked = repository.getMaxUnlockedLevel()
        currentLevel = savedLastLevel ?: maxUnlocked
        if (maxUnlocked >= 10) checkAndUnlockAchievement("reach_level_10")
        if (maxUnlocked >= 25) checkAndUnlockAchievement("reach_level_25")
    }

    private fun savePref(key: String, value: String) {
        viewModelScope.launch {
            repository.setPreference(key, value)
        }
    }

    fun showFeedbackBanner(message: String, durationMs: Long = 2200L) {
        feedbackBannerJob?.cancel()
        feedbackBannerText = message
        feedbackBannerJob = viewModelScope.launch {
            delay(durationMs)
            feedbackBannerText = null
        }
    }

    fun getActiveTier(): Int {
        if (isDailyChallengeActive) return 3
        if (!isSpecialStageActive) return DifficultyCurve.getTier(currentLevel)
        val size = mazeGrid?.size ?: 11
        return when {
            size <= 11 -> 1
            size <= 14 -> 2
            size <= 17 -> 3
            else -> 4
        }
    }

    fun getActiveStarThresholds(): Pair<Int, Int> {
        if (!isSpecialStageActive && !isDailyChallengeActive) {
            return DifficultyCurve.getStarThresholds(currentLevel)
        }
        val size = mazeGrid?.size ?: 15
        val cellsCount = size * size
        val extraKeysTime = activeMechanics.keyLocations.size * 10
        val threeStarSeconds = minOf(15 + cellsCount / 4 + extraKeysTime, 300)
        return Pair(threeStarSeconds, threeStarSeconds * 2)
    }

    private fun placeExitOnOuterBorder(
        grid: Array<Array<MazeCell>>,
        size: Int,
        seed: Long
    ): Pair<Int, Int> {
        val random = java.util.Random(seed)
        val edgeChoices = if (size >= 11) 4 else 2
        return when (random.nextInt(edgeChoices)) {
            0 -> {
                val ex = size / 2 + random.nextInt(size - size / 2)
                val ey = size - 1
                grid[ex][ey].bottomWall = false
                ex to ey
            }
            1 -> {
                val ex = size - 1
                val ey = size / 2 + random.nextInt(size - size / 2)
                grid[ex][ey].rightWall = false
                ex to ey
            }
            2 -> {
                val ex = size / 2 + random.nextInt(size - size / 2)
                val ey = 0
                grid[ex][ey].topWall = false
                ex to ey
            }
            else -> {
                val ex = 0
                val ey = size / 2 + random.nextInt(size - size / 2)
                grid[ex][ey].leftWall = false
                ex to ey
            }
        }
    }

    private data class PreparedMazeSession(
        val grid: Array<Array<MazeCell>>,
        val exitPos: Pair<Int, Int>,
        val mechanics: MazeMechanicsConfig,
        val optimalPath: List<Pair<Int, Int>>,
        val moveLimitBudget: Int,
        val seed: Long
    )

    private suspend fun buildSessionOffMain(
        size: Int,
        levelForMechanics: Int,
        seed: Long,
        exitSeed: Long,
        isDaily: Boolean,
        isSpecial: Boolean
    ): PreparedMazeSession = withContext(Dispatchers.Default) {
        val generatedGrid = MazeGenerator.generate(size, size, seed = seed)
        val exitPos = placeExitOnOuterBorder(generatedGrid, size, exitSeed)
        val mechanics = MazeMechanics.generateMechanics(
            grid = generatedGrid,
            exitX = exitPos.first,
            exitY = exitPos.second,
            level = levelForMechanics,
            seed = seed,
            isDaily = isDaily,
            isSpecial = isSpecial
        )
        val optPath = MazeMechanics.computeFullOptimalPath(
            grid = generatedGrid,
            start = 0 to 0,
            exit = exitPos,
            remainingKeys = mechanics.keyLocations,
            portals = mechanics.portalPairs
        )
        PreparedMazeSession(
            grid = generatedGrid,
            exitPos = exitPos,
            mechanics = mechanics,
            optimalPath = optPath,
            moveLimitBudget = MazeMechanics.calculateMoveBudget(optPath.size),
            seed = seed
        )
    }

    private fun applyPreparedSession(session: PreparedMazeSession) {
        currentActiveSeed = session.seed
        mazeGrid = session.grid
        exitX = session.exitPos.first
        exitY = session.exitPos.second
        playerX = 0
        playerY = 0
        playerTrail = listOf(0 to 0)
        playerWalkedPath = listOf(0 to 0)
        justTeleported = false
        usedPortalInRun = false
        collectedKeys = emptySet()
        hintsUsedInRun = 0
        activeHintPath = emptyList()
        hintJob?.cancel()

        activeMechanics = session.mechanics
        hintsRemaining = session.mechanics.maxHints
        optimalPath = session.optimalPath
        moveLimitBudget = session.moveLimitBudget

        levelCompleted = false
        isOutOfMoves = false
        showPathReplayDialog = false
        starsEarned = 0
        gameTimeTicks = 0L
        stepsTaken = 0
        currentScore = 0
        activeParticles = emptyList()
        mazeSessionId++
    }

    /**
     * Prepares and starts a specific standard level.
     */
    fun startLevel(level: Int) {
        val safeLevel = level.coerceAtLeast(1)
        transitionJob?.cancel()
        startLevelJob?.cancel()
        autoTransitionCountdown = null
        showFullCompleteDialog = false
        isPaused = false
        startLevelJob = viewModelScope.launch {
            isTransitioning = true
            delay(250)
            val size = DifficultyCurve.getGridSize(safeLevel)
            val seed = safeLevel.toLong() * 9997L
            val session = buildSessionOffMain(
                size = size,
                levelForMechanics = safeLevel,
                seed = seed,
                exitSeed = safeLevel.toLong() * 12345L,
                isDaily = false,
                isSpecial = false
            )
            isSpecialStageActive = false
            isDailyChallengeActive = false
            currentLevel = safeLevel
            savePref("last_level", safeLevel.toString())
            observeTopRuns(safeLevel)
            applyPreparedSession(session)

            currentScreen = GameScreen.GAME_PLAY
            startTimer()
            delay(110)
            isTransitioning = false
        }
    }

    /**
     * Prepares and starts a specific custom special stage.
     */
    fun startSpecialStage(stage: SpecialStage) {
        transitionJob?.cancel()
        startLevelJob?.cancel()
        autoTransitionCountdown = null
        showFullCompleteDialog = false
        isPaused = false

        startLevelJob = viewModelScope.launch {
            isTransitioning = true
            delay(250)
            val safeSize = stage.gridSize.coerceIn(5, 89)
            val session = buildSessionOffMain(
                size = safeSize,
                levelForMechanics = -1,
                seed = stage.seed,
                exitSeed = stage.seed,
                isDaily = false,
                isSpecial = true
            )
            isSpecialStageActive = true
            isDailyChallengeActive = false
            activeSpecialStageId = stage.id
            activeSpecialStageName = stage.name
            currentLevel = -1
            applyPreparedSession(session)

            currentScreen = GameScreen.GAME_PLAY
            startTimer()
            delay(110)
            isTransitioning = false
        }
    }

    /**
     * Starts today's deterministic Daily Challenge maze (with Fog, Keys, and Portals!).
     */
    fun startDailyChallenge() {
        transitionJob?.cancel()
        startLevelJob?.cancel()
        autoTransitionCountdown = null
        showFullCompleteDialog = false
        isPaused = false

        val (dateKey, seed, size) = MazeMechanics.getDailyChallengeSpec()
        startLevelJob = viewModelScope.launch {
            isTransitioning = true
            delay(250)
            val session = buildSessionOffMain(
                size = size,
                levelForMechanics = 15,
                seed = seed,
                exitSeed = seed xor 0x2F6E2B1L,
                isDaily = true,
                isSpecial = false
            )
            isSpecialStageActive = false
            isDailyChallengeActive = true
            activeDailyDateKey = dateKey
            activeSpecialStageName = Localization.getString("daily_challenge", currentLanguage)
            currentLevel = -2
            applyPreparedSession(session)

            currentScreen = GameScreen.GAME_PLAY
            startTimer()
            delay(110)
            isTransitioning = false
        }
    }

    /**
     * Restarts the currently active stage (Standard, Special, or Daily).
     */
    fun restartCurrentStage() {
        isPaused = false
        isOutOfMoves = false
        showPathReplayDialog = false
        when {
            isDailyChallengeActive -> startDailyChallenge()
            isSpecialStageActive -> {
                val activeStage = specialStagesList.find { it.id == activeSpecialStageId }
                if (activeStage != null) startSpecialStage(activeStage)
            }
            else -> startLevel(currentLevel)
        }
    }

    /**
     * Triggers an animated glowing hint along the BFS shortest path to the next key or exit.
     */
    fun activateHint() {
        if (levelCompleted || isPaused || isOutOfMoves) return
        val grid = mazeGrid ?: return
        if (hintsRemaining <= 0) return

        val remainingKeys = activeMechanics.keyLocations.filter { it !in collectedKeys }
        val path = MazeMechanics.computeFullOptimalPath(
            grid = grid,
            start = playerX to playerY,
            exit = exitX to exitY,
            remainingKeys = remainingKeys,
            portals = activeMechanics.portalPairs
        )
        hintsRemaining--
        hintsUsedInRun++
        activeHintPath = path.take(7)
        SoundManager.playHint()
        triggerHapticClick()

        hintJob?.cancel()
        hintJob = viewModelScope.launch {
            delay(2800L)
            activeHintPath = emptyList()
        }
    }

    /**
     * Smoothly returns from gameplay to Level Select, Special Section, or Welcome.
     */
    fun exitGameplayToMenu() {
        transitionJob?.cancel()
        startLevelJob?.cancel()
        hintJob?.cancel()
        stopTimer()
        autoTransitionCountdown = null
        showFullCompleteDialog = false
        showPathReplayDialog = false
        levelCompleted = false
        isOutOfMoves = false
        isPaused = false
        isTransitioning = false
        activeHintPath = emptyList()
        when {
            isSpecialStageActive -> {
                isSpecialStageActive = false
                currentLevel = maxUnlockedLevel
                currentScreen = GameScreen.SPECIAL_SECTION
            }
            isDailyChallengeActive -> {
                isDailyChallengeActive = false
                currentLevel = maxUnlockedLevel
                currentScreen = GameScreen.WELCOME
            }
            else -> {
                currentScreen = GameScreen.LEVEL_SELECT
            }
        }
    }

    /**
     * Generates a random or difficulty-targeted special maze and saves it permanently to Room.
     */
    fun generateAndSaveRandomSpecialStage(
        lang: Localization.Language,
        playImmediately: Boolean = false,
        difficulty: SpecialDifficulty = selectedSpecialDifficulty
    ) {
        viewModelScope.launch {
            val randomSeed = Random.nextLong(100_000L, 9_999_999L)
            val rawSize = Random.nextInt(difficulty.sizeRange.first, difficulty.sizeRange.last + 1)
            val oddSize = if (rawSize % 2 == 0) rawSize + 1 else rawSize

            val adjsEn = listOf("Enchanted", "Cosmic", "Mysterious", "Forgotten", "Quantum", "Cyber", "Sacred")
            val nounsEn = listOf("Void", "Labyrinth", "Chamber", "Nexus", "Portal", "Dimension", "Haven")
            val adjsFa = listOf("افسون شده", "کیهانی", "مرموز", "فراموش شده", "کوانتومی", "سایبری", "مقدس")
            val nounsFa = listOf("خلاء", "هزارتو", "تالار", "هسته", "درگاه", "بعد", "پناهگاه")

            val randomIdx = Random.nextInt(adjsEn.size)
            val name = if (lang == Localization.Language.FA) {
                "${nounsFa[randomIdx]} ${adjsFa[randomIdx]}"
            } else {
                "${adjsEn[randomIdx]} ${nounsEn[randomIdx]}"
            }

            val newStage = SpecialStage(
                name = name,
                seed = randomSeed,
                gridSize = oddSize,
                difficultyLabel = difficulty.dbValue
            )
            val newId = repository.insertSpecialStage(newStage)
            checkAndUnlockAchievement("special_creator")
            if (playImmediately) {
                startSpecialStage(newStage.copy(id = newId))
            }
        }
    }

    /**
     * Imports a shared Special Stage seed code (e.g., LAB-15-482913). Returns true if valid.
     */
    fun importSpecialStageFromCode(rawCode: String, lang: Localization.Language): Boolean {
        val parsed = MazeMechanics.decodeShareCode(rawCode) ?: return false
        val (size, seed) = parsed
        val diffLabel = when {
            size <= 11 -> "easy"
            size <= 17 -> "medium"
            else -> "hard"
        }
        val title = if (lang == Localization.Language.FA) "مارپیچ کد #${seed % 10000}" else "Shared #${seed % 10000}"
        viewModelScope.launch {
            val stage = SpecialStage(
                name = title,
                seed = seed,
                gridSize = size,
                difficultyLabel = diffLabel
            )
            val id = repository.insertSpecialStage(stage)
            checkAndUnlockAchievement("special_creator")
            startSpecialStage(stage.copy(id = id))
        }
        return true
    }

    fun deleteSpecialStage(id: Long) {
        viewModelScope.launch {
            repository.deleteSpecialStage(id)
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        isTimerRunning = true
        timerJob = viewModelScope.launch {
            while (isTimerRunning && !levelCompleted && !isOutOfMoves) {
                delay(100L)
                if (!isPaused) {
                    gameTimeTicks++
                }
            }
        }
    }

    private fun stopTimer() {
        isTimerRunning = false
        timerJob?.cancel()
    }

    /**
     * Direct user instruction to move in one of the 4 cardinal directions.
     * Supports Keys & Locked Exit, Teleport Portals, Fog of War, and Limited Moves.
     */
    fun movePlayer(dx: Int, dy: Int) {
        if (levelCompleted || isPaused || isOutOfMoves) return
        val grid = mazeGrid ?: return
        val size = grid.size

        val targetX = playerX + dx
        val targetY = playerY + dy

        // Check exiting through outer doorway
        if (playerX == exitX && playerY == exitY) {
            val cell = grid[playerX][playerY]
            val isExiting = when {
                dx == 0 && dy == -1 && !cell.topWall && targetY == -1 -> true
                dx == 0 && dy == 1 && !cell.bottomWall && targetY == size -> true
                dx == -1 && dy == 0 && !cell.leftWall && targetX == -1 -> true
                dx == 1 && dy == 0 && !cell.rightWall && targetX == size -> true
                else -> false
            }
            if (isExiting) {
                if (!isExitUnlocked) {
                    SoundManager.playLockedDoor()
                    triggerHapticCollision()
                    showFeedbackBanner(Localization.getString("exit_locked", currentLanguage))
                    return
                }
                playerX = targetX
                playerY = targetY
                stepsTaken++
                completeLevel()
                return
            }
        }

        if (targetX !in 0 until size || targetY !in 0 until size) {
            triggerHapticCollision()
            SoundManager.playCollision()
            return
        }

        val currentCell = grid[playerX][playerY]
        val moveBlocked = when {
            dx == 1 && dy == 0 -> currentCell.rightWall
            dx == -1 && dy == 0 -> currentCell.leftWall
            dx == 0 && dy == 1 -> currentCell.bottomWall
            dx == 0 && dy == -1 -> currentCell.topWall
            else -> true
        }

        if (moveBlocked) {
            triggerHapticCollision()
            SoundManager.playCollision()
            return
        }

        playerX = targetX
        playerY = targetY
        stepsTaken++
        justTeleported = false

        val pos = playerX to playerY
        if (pos !in playerTrail) {
            playerTrail = playerTrail + pos
        }
        playerWalkedPath = playerWalkedPath + pos

        // Check Key pickup
        if (pos in activeMechanics.keyLocations && pos !in collectedKeys) {
            collectedKeys = collectedKeys + pos
            SoundManager.playKeyPickup()
            triggerHapticCompletion()
            activeHintPath = emptyList()
            val bannerMsg = if (collectedKeys.size >= activeMechanics.keyLocations.size) {
                Localization.getString("exit_unlocked", currentLanguage)
            } else {
                Localization.getString(
                    "keys_progress",
                    currentLanguage,
                    collectedKeys.size,
                    activeMechanics.keyLocations.size
                )
            }
            showFeedbackBanner(bannerMsg, 1600L)
        } else {
            triggerHapticClick()
            SoundManager.playMove()
        }

        // Check Teleport Portal warp
        if (!justTeleported) {
            for (pair in activeMechanics.portalPairs) {
                val dest = when (pos) {
                    pair.pointA -> pair.pointB
                    pair.pointB -> pair.pointA
                    else -> null
                }
                if (dest != null) {
                    playerX = dest.first
                    playerY = dest.second
                    justTeleported = true
                    usedPortalInRun = true
                    if (dest !in playerTrail) playerTrail = playerTrail + dest
                    playerWalkedPath = playerWalkedPath + dest
                    SoundManager.playPortal()
                    triggerHapticCompletion()
                    showFeedbackBanner(Localization.getString("portal_warped", currentLanguage), 1200L)
                    checkAndUnlockAchievement("portal_jumper")
                    break
                }
            }
        }

        // Check Limited Moves exhaustion
        if (isLimitedMovesMode && stepsTaken >= moveLimitBudget) {
            isOutOfMoves = true
            stopTimer()
            triggerHapticCollision()
            SoundManager.playLockedDoor()
        }
    }

    /**
     * Allows pausing auto-transition so the player can inspect the Path Replay comparison.
     */
    fun openPathReplay() {
        transitionJob?.cancel()
        autoTransitionCountdown = null
        showPathReplayDialog = true
    }

    fun closePathReplayAndContinue() {
        showPathReplayDialog = false
        advanceAfterCompletion()
    }

    fun skipToNextLevelNow() {
        transitionJob?.cancel()
        autoTransitionCountdown = null
        showPathReplayDialog = false
        advanceAfterCompletion()
    }

    private fun advanceAfterCompletion() {
        viewModelScope.launch {
            when {
                isSpecialStageActive -> {
                    isTransitioning = true
                    delay(250)
                    levelCompleted = false
                    isSpecialStageActive = false
                    currentLevel = maxUnlockedLevel
                    currentScreen = GameScreen.SPECIAL_SECTION
                    delay(110)
                    isTransitioning = false
                }
                isDailyChallengeActive -> {
                    isTransitioning = true
                    delay(250)
                    levelCompleted = false
                    isDailyChallengeActive = false
                    currentLevel = maxUnlockedLevel
                    currentScreen = GameScreen.WELCOME
                    delay(110)
                    isTransitioning = false
                }
                else -> startLevel(currentLevel + 1)
            }
        }
    }

    private fun checkAndUnlockAchievement(id: String) {
        if (id in unlockedAchievementIds) return
        viewModelScope.launch {
            repository.unlockAchievement(id)
            val def = MazeMechanics.ACHIEVEMENTS.find { it.id == id }
            if (def != null) {
                val title = Localization.getString(def.titleKey, currentLanguage)
                showFeedbackBanner(Localization.getString("achievement_unlocked", currentLanguage, title), 2600L)
            }
        }
    }

    private fun completeLevel() {
        levelCompleted = true
        stopTimer()
        hintJob?.cancel()
        activeHintPath = emptyList()

        completionTimeMs = gameTimeTicks * 100L
        val secondsElapsed = (completionTimeMs / 1000f).toInt()

        val (threeStarSec, twoStarSec) = getActiveStarThresholds()
        starsEarned = when {
            secondsElapsed <= threeStarSec -> 3
            secondsElapsed <= twoStarSec -> 2
            else -> 1
        }

        val effectiveLevel = if (isSpecialStageActive || isDailyChallengeActive) (mazeGrid?.size ?: 15) else currentLevel
        val baseScore = 1000 + effectiveLevel * 100
        val timePenalty = (completionTimeMs / 100).toInt()
        val stepsPenalty = stepsTaken * 20
        val efficiencyBonus = if (pathEfficiencyPercent >= 85) 250 else 0
        currentScore = maxOf(100, baseScore - timePenalty - stepsPenalty + efficiencyBonus)

        triggerCompletionExplosion()
        triggerHapticCompletion()
        SoundManager.playWin()

        viewModelScope.launch {
            when {
                isDailyChallengeActive -> {
                    val (_, seed, size) = MazeMechanics.getDailyChallengeSpec(activeDailyDateKey)
                    repository.saveDailyChallengeResult(
                        dateKey = activeDailyDateKey,
                        seed = seed,
                        gridSize = size,
                        stars = starsEarned,
                        timeMs = completionTimeMs,
                        steps = stepsTaken,
                        score = currentScore
                    )
                    checkAndUnlockAchievement("daily_champion")
                }
                isSpecialStageActive -> {
                    activeSpecialStageId?.let { stageId ->
                        repository.recordSpecialStageCompletion(stageId, starsEarned, completionTimeMs, stepsTaken)
                    }
                    checkAndUnlockAchievement("special_winner")
                }
                else -> {
                    repository.saveProgress(currentLevel, starsEarned, completionTimeMs, currentScore, stepsTaken)
                    if (currentLevel + 1 >= 10) checkAndUnlockAchievement("reach_level_10")
                    if (currentLevel + 1 >= 25) checkAndUnlockAchievement("reach_level_25")
                    if (currentLevel >= 10 && hintsUsedInRun == 0) checkAndUnlockAchievement("hint_free")
                }
            }

            checkAndUnlockAchievement("first_win")
            if (starsEarned == 3) checkAndUnlockAchievement("first_3_stars")
            if (activeMechanics.keyLocations.isNotEmpty()) checkAndUnlockAchievement("key_master")
            if (activeMechanics.hasFog) checkAndUnlockAchievement("fog_explorer")
            if (usedPortalInRun) checkAndUnlockAchievement("portal_jumper")
            if (isLimitedMovesMode) checkAndUnlockAchievement("limited_moves_win")
        }

        // Auto-transition countdown (5s so players can glance at efficiency or tap View Path / Next Now)
        transitionJob?.cancel()
        transitionJob = viewModelScope.launch {
            for (i in 5 downTo 1) {
                autoTransitionCountdown = i
                delay(1000)
            }
            if (!showPathReplayDialog) {
                advanceAfterCompletion()
            }
        }
    }

    private fun triggerCompletionExplosion() {
        val particles = mutableListOf<Particle>()
        val random = Random(System.currentTimeMillis())
        for (i in 0 until 60) {
            val angle = random.nextFloat() * 2f * Math.PI.toFloat()
            val speed = 2f + random.nextFloat() * 10f
            particles.add(
                Particle(
                    x = exitX.toFloat() + 0.5f,
                    y = exitY.toFloat() + 0.5f,
                    vx = Math.cos(angle.toDouble()).toFloat() * speed * 0.05f,
                    vy = Math.sin(angle.toDouble()).toFloat() * speed * 0.05f,
                    size = 6f + random.nextFloat() * 14f,
                    alpha = 1.0f,
                    life = 0,
                    maxLife = 20 + random.nextInt(35),
                    colorType = random.nextInt(3)
                )
            )
        }
        activeParticles = particles

        particlesJob?.cancel()
        particlesJob = viewModelScope.launch {
            while (activeParticles.isNotEmpty() && levelCompleted) {
                delay(16L)
                activeParticles = activeParticles.map { p ->
                    p.life++
                    p.alpha = 1f - (p.life.toFloat() / p.maxLife.toFloat())
                    p.copy(x = p.x + p.vx, y = p.y + p.vy, alpha = p.alpha, life = p.life)
                }.filter { it.life < it.maxLife }
            }
        }
    }

    private fun getVibrator(): Vibrator? {
        val app = getApplication<Application>()
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val mgr = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager
            mgr?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun triggerHapticClick() {
        if (!hapticEnabled) return
        try {
            getVibrator()?.let {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    it.vibrate(android.os.VibrationEffect.createOneShot(10, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    it.vibrate(10)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun triggerHapticCollision() {
        if (!hapticEnabled) return
        try {
            getVibrator()?.let {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    it.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_DOUBLE_CLICK))
                } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    it.vibrate(android.os.VibrationEffect.createOneShot(30, 180))
                } else {
                    @Suppress("DEPRECATION")
                    it.vibrate(30)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun triggerHapticCompletion() {
        if (!hapticEnabled) return
        try {
            getVibrator()?.let {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    val pattern = longArrayOf(0, 50, 40, 100)
                    it.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    it.vibrate(150)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun resetSavedProgress() {
        topRunsJob?.cancel()
        topRunsForCurrentLevel = emptyList()
        _selectedBallStyle = BallStyle.CLASSIC
        _selectedTrailColor = TrailColorStyle.MATCH_THEME
        viewModelScope.launch {
            repository.resetProgress()
            repository.setPreference("ball_style", BallStyle.CLASSIC.name)
            repository.setPreference("trail_style", TrailColorStyle.MATCH_THEME.name)
            repository.setPreference("last_level", "1")
            currentLevel = 1
            currentScreen = GameScreen.WELCOME
        }
    }
}

class MazeViewModelFactory(
    private val application: Application,
    private val repository: ProgressRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MazeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MazeViewModel(application, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
