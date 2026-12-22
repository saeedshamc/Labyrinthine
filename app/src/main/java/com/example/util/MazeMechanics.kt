package com.example.util

import com.example.data.MazeCell
import java.util.ArrayDeque
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.random.Random

/**
 * Paired teleport portals inside a maze. Stepping on entry warps player to target and vice versa.
 */
data class MazePortalPair(
    val id: Int,
    val pointA: Pair<Int, Int>,
    val pointB: Pair<Int, Int>,
    val colorIndex: Int
)

/**
 * Complete procedural mechanics descriptor for a maze session.
 * All special mechanics activate from Level 10+ (and in Daily Challenge / optional Special stages).
 */
data class MazeMechanicsConfig(
    val hasFog: Boolean = false,
    val fogRadiusCells: Float = 2.8f,
    val keyLocations: List<Pair<Int, Int>> = emptyList(),
    val portalPairs: List<MazePortalPair> = emptyList(),
    val maxHints: Int = 3
)

/**
 * Metadata for a player achievement badge.
 */
data class AchievementDef(
    val id: String,
    val titleKey: String,
    val descKey: String
)

/**
 * Difficulty preset when creating a custom Special maze.
 */
enum class SpecialDifficulty(val labelKey: String, val dbValue: String, val sizeRange: IntRange) {
    RANDOM("diff_random", "random", 9..21),
    EASY("diff_easy", "easy", 9..11),
    MEDIUM("diff_medium", "medium", 13..17),
    HARD("diff_hard", "hard", 19..25)
}

/**
 * Core algorithmic helpers for:
 * - Level 10+ Keys & Locked Exit Gate placement
 * - Level 12+ Teleport Portal pair placement
 * - Level 10+ Fog of War flashlight radius
 * - BFS shortest-path solver (supports portals and sequential key routing!)
 * - Hint path calculation
 * - Limited Moves budget
 * - Daily Challenge deterministic seed
 * - Shareable Seed code encoding / decoding
 * - Achievement catalog
 */
object MazeMechanics {

    val ACHIEVEMENTS: List<AchievementDef> = listOf(
        AchievementDef("first_win", "ach_first_win", "ach_first_win_desc"),
        AchievementDef("first_3_stars", "ach_3_stars", "ach_3_stars_desc"),
        AchievementDef("reach_level_10", "ach_level_10", "ach_level_10_desc"),
        AchievementDef("reach_level_25", "ach_level_25", "ach_level_25_desc"),
        AchievementDef("key_master", "ach_key_master", "ach_key_master_desc"),
        AchievementDef("portal_jumper", "ach_portal_jumper", "ach_portal_jumper_desc"),
        AchievementDef("fog_explorer", "ach_fog_explorer", "ach_fog_explorer_desc"),
        AchievementDef("special_creator", "ach_special_creator", "ach_special_creator_desc"),
        AchievementDef("special_winner", "ach_special_winner", "ach_special_winner_desc"),
        AchievementDef("daily_champion", "ach_daily_champion", "ach_daily_champion_desc"),
        AchievementDef("limited_moves_win", "ach_limited_moves", "ach_limited_moves_desc"),
        AchievementDef("hint_free", "ach_hint_free", "ach_hint_free_desc")
    )

    /**
     * Generates deterministic mechanics for any standard, special, or daily level.
     * Standard levels 1..9 remain pure classic mazes; Level 10+ unlocks fog, keys, and portals!
     */
    fun generateMechanics(
        grid: Array<Array<MazeCell>>,
        exitX: Int,
        exitY: Int,
        level: Int,
        seed: Long,
        isDaily: Boolean = false,
        isSpecial: Boolean = false
    ): MazeMechanicsConfig {
        val size = grid.size
        val enableAdvanced = isDaily || level >= 10 || (isSpecial && size >= 13)
        if (!enableAdvanced) {
            return MazeMechanicsConfig(
                hasFog = false,
                fogRadiusCells = 99f,
                keyLocations = emptyList(),
                portalPairs = emptyList(),
                maxHints = 2
            )
        }

        val rng = Random(seed xor 0x5A3C9E21L)
        val hasFog = isDaily || level >= 10 || (isSpecial && size >= 15)
        val fogRadius = when {
            size <= 13 -> 3.0f
            size <= 19 -> 2.8f
            size <= 27 -> 2.6f
            else -> 2.4f
        }

        // Compute BFS distances from start (0,0) to pick interesting far/dead-end key spots
        val distFromStart = bfsDistances(grid, 0 to 0)
        val directPathSet = computeShortestPathSimple(grid, 0 to 0, exitX to exitY, emptyList()).toSet()
        val reserved = mutableSetOf(0 to 0, exitX to exitY)

        // Number of keys: 1 for Level 10..24 / Daily / medium special, 2 for 25..59, 3 for 60+
        val keyCount = when {
            isDaily -> 2
            isSpecial -> if (size >= 19) 2 else 1
            level >= 60 -> 3
            level >= 25 -> 2
            else -> 1
        }

        // Candidate cells for keys: prefer dead-ends and cells off the direct path, reasonably far from start
        val candidates = mutableListOf<Pair<Int, Int>>()
        for (x in 0 until size) {
            for (y in 0 until size) {
                val p = x to y
                if (p in reserved) continue
                val d = distFromStart[x][y]
                if (d >= maxOf(3, size / 3)) {
                    candidates.add(p)
                }
            }
        }

        // Score candidates once before sorting so the comparator is strictly deterministic (avoids TimSort contract crash)
        val scoredCandidates = candidates
            .map { (x, y) ->
                val cell = grid[x][y]
                val wallCount = listOf(cell.topWall, cell.rightWall, cell.bottomWall, cell.leftWall).count { it }
                val deadEndBonus = if (wallCount >= 3) 12 else 0
                val offPathBonus = if ((x to y) !in directPathSet) 6 else 0
                val distScore = distFromStart[x][y]
                val score = deadEndBonus + offPathBonus + distScore + rng.nextInt(4)
                (x to y) to score
            }
            .sortedByDescending { it.second }
            .map { it.first }

        val keys = mutableListOf<Pair<Int, Int>>()
        for (candidate in scoredCandidates) {
            if (keys.size >= keyCount) break
            // Ensure keys are spaced nicely apart
            val tooClose = keys.any { (kx, ky) ->
                abs(kx - candidate.first) + abs(ky - candidate.second) < maxOf(3, size / 3)
            }
            if (!tooClose) {
                keys.add(candidate)
                reserved.add(candidate)
            }
        }
        // Fallback if grid is compact and spacing was strict
        if (keys.size < keyCount) {
            for (candidate in scoredCandidates) {
                if (keys.size >= keyCount) break
                if (candidate !in reserved) {
                    keys.add(candidate)
                    reserved.add(candidate)
                }
            }
        }

        // Portals: active from Level 12+, Daily, or Special >= 13
        val portalPairCount = when {
            isDaily -> 1
            isSpecial -> if (size >= 19) 2 else if (size >= 13) 1 else 0
            level >= 30 -> 2
            level >= 12 -> 1
            else -> 0
        }

        val portalPairs = mutableListOf<MazePortalPair>()
        if (portalPairCount > 0) {
            val portalCandidates = mutableListOf<Pair<Int, Int>>()
            for (x in 0 until size) {
                for (y in 0 until size) {
                    val p = x to y
                    if (p !in reserved) portalCandidates.add(p)
                }
            }
            portalCandidates.shuffle(rng)

            for (pairIdx in 0 until portalPairCount) {
                val a = portalCandidates.firstOrNull { it !in reserved } ?: break
                reserved.add(a)
                val b = portalCandidates
                    .filter { it !in reserved }
                    .maxByOrNull { abs(it.first - a.first) + abs(it.second - a.second) }
                    ?: break
                reserved.add(b)
                portalPairs.add(
                    MazePortalPair(
                        id = pairIdx,
                        pointA = a,
                        pointB = b,
                        colorIndex = pairIdx % 2
                    )
                )
            }
        }

        return MazeMechanicsConfig(
            hasFog = hasFog,
            fogRadiusCells = fogRadius,
            keyLocations = keys,
            portalPairs = portalPairs,
            maxHints = if (size >= 25) 4 else 3
        )
    }

    /**
     * Computes BFS step distances from a starting cell through normal walls (no portals).
     */
    private fun bfsDistances(grid: Array<Array<MazeCell>>, start: Pair<Int, Int>): Array<IntArray> {
        val size = grid.size
        val dist = Array(size) { IntArray(size) { -1 } }
        if (start.first !in 0 until size || start.second !in 0 until size) return dist
        val queue = ArrayDeque<Pair<Int, Int>>()
        dist[start.first][start.second] = 0
        queue.add(start)

        while (queue.isNotEmpty()) {
            val (x, y) = queue.removeFirst()
            val d = dist[x][y] + 1
            for ((nx, ny) in getWalkableNeighbors(grid, x, y, emptyList())) {
                if (dist[nx][ny] == -1) {
                    dist[nx][ny] = d
                    queue.add(nx to ny)
                }
            }
        }
        return dist
    }

    /**
     * Returns adjacent cells reachable through open walls, plus instant portal warp destinations.
     */
    private fun getWalkableNeighbors(
        grid: Array<Array<MazeCell>>,
        x: Int,
        y: Int,
        portals: List<MazePortalPair>
    ): List<Pair<Int, Int>> {
        val size = grid.size
        val cell = grid[x][y]
        val list = mutableListOf<Pair<Int, Int>>()
        if (!cell.topWall && y > 0) list.add(x to (y - 1))
        if (!cell.bottomWall && y < size - 1) list.add(x to (y + 1))
        if (!cell.leftWall && x > 0) list.add((x - 1) to y)
        if (!cell.rightWall && x < size - 1) list.add((x + 1) to y)

        for (pair in portals) {
            if (x == pair.pointA.first && y == pair.pointA.second) {
                list.add(pair.pointB)
            } else if (x == pair.pointB.first && y == pair.pointB.second) {
                list.add(pair.pointA)
            }
        }
        return list
    }

    /**
     * Computes exact shortest path between two points using BFS (with optional portals).
     */
    fun computeShortestPathSimple(
        grid: Array<Array<MazeCell>>,
        start: Pair<Int, Int>,
        goal: Pair<Int, Int>,
        portals: List<MazePortalPair>
    ): List<Pair<Int, Int>> {
        val size = grid.size
        if (start == goal) return listOf(start)
        if (start.first !in 0 until size || start.second !in 0 until size) return listOf(start)
        if (goal.first !in 0 until size || goal.second !in 0 until size) return listOf(start)
        val visited = Array(size) { BooleanArray(size) }
        val parent = mutableMapOf<Pair<Int, Int>, Pair<Int, Int>>()
        val queue = ArrayDeque<Pair<Int, Int>>()
        visited[start.first][start.second] = true
        queue.add(start)

        var found = false
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current == goal) {
                found = true
                break
            }
            for (next in getWalkableNeighbors(grid, current.first, current.second, portals)) {
                if (!visited[next.first][next.second]) {
                    visited[next.first][next.second] = true
                    parent[next] = current
                    queue.add(next)
                }
            }
        }

        if (!found) return listOf(start)

        val path = mutableListOf<Pair<Int, Int>>()
        var node: Pair<Int, Int>? = goal
        while (node != null) {
            path.add(node)
            node = parent[node]
        }
        return path.reversed()
    }

    /**
     * Computes a shortest path visiting all remaining keys (greedy nearest) then finishing at the exit.
     */
    fun computeFullOptimalPath(
        grid: Array<Array<MazeCell>>,
        start: Pair<Int, Int>,
        exit: Pair<Int, Int>,
        remainingKeys: Collection<Pair<Int, Int>>,
        portals: List<MazePortalPair>
    ): List<Pair<Int, Int>> {
        val uncollected = remainingKeys.toMutableList()
        var current = start
        val fullPath = mutableListOf(start)

        while (uncollected.isNotEmpty()) {
            var bestPath: List<Pair<Int, Int>>? = null
            var bestKey: Pair<Int, Int>? = null
            for (key in uncollected) {
                val p = computeShortestPathSimple(grid, current, key, portals)
                if (bestPath == null || p.size < bestPath.size) {
                    bestPath = p
                    bestKey = key
                }
            }
            if (bestPath != null && bestKey != null) {
                fullPath.addAll(bestPath.drop(1))
                current = bestKey
                uncollected.remove(bestKey)
            } else {
                break
            }
        }

        val toExit = computeShortestPathSimple(grid, current, exit, portals)
        fullPath.addAll(toExit.drop(1))
        return fullPath
    }

    /**
     * Calculates a fair but challenging move budget for Limited Moves mode.
     */
    fun calculateMoveBudget(optimalSteps: Int): Int {
        val base = maxOf(optimalSteps, 4)
        return ceil(base * 1.45).toInt() + 5
    }

    /**
     * Returns today's date key (e.g., "20261222") for the Daily Challenge.
     * Always uses Locale.US so Persian/Arabic device locales still produce ASCII keys.
     */
    fun getTodayDateKey(): String {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d%02d%02d", year, month, day)
    }

    /**
     * Deterministic seed & grid size for today's Daily Challenge.
     */
    fun getDailyChallengeSpec(dateKey: String = getTodayDateKey()): Triple<String, Long, Int> {
        val numeric = dateKey.toLongOrNull() ?: 20261222L
        val seed = numeric * 7919L + 104729L
        val rng = Random(seed)
        val rawSize = rng.nextInt(15, 22)
        val oddSize = if (rawSize % 2 == 0) rawSize + 1 else rawSize
        return Triple(dateKey, seed, oddSize)
    }

    /**
     * Encodes a Special Stage into a compact, lossless shareable seed code (e.g. "LAB-15-482913").
     */
    fun encodeShareCode(gridSize: Int, seed: Long): String {
        val positiveSeed = if (seed == Long.MIN_VALUE) 0L else abs(seed)
        return "LAB-$gridSize-$positiveSeed"
    }

    /**
     * Parses a shareable seed code (supports "LAB-15-482913" or raw numeric seed).
     * Returns Pair(gridSize, seed) or null if invalid.
     */
    fun decodeShareCode(raw: String): Pair<Int, Long>? {
        val cleaned = raw.trim().uppercase(Locale.US)
        if (cleaned.isEmpty()) return null
        val match = Regex("^LAB-(\\d{1,2})-(\\d{1,19})$").matchEntire(cleaned)
        if (match != null) {
            val size = match.groupValues[1].toIntOrNull() ?: return null
            val seed = match.groupValues[2].toLongOrNull() ?: return null
            val clampedSize = size.coerceIn(7, 29).let { if (it % 2 == 0) it + 1 else it }
            return clampedSize to seed
        }
        val numeric = cleaned.toLongOrNull() ?: return null
        return 15 to (if (numeric == Long.MIN_VALUE) 0L else abs(numeric))
    }
}
