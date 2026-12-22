package com.example

import androidx.compose.ui.unit.LayoutDirection
import com.example.data.MazeGenerator
import com.example.util.DifficultyCurve
import com.example.util.Localization
import com.example.util.MazeMechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.ArrayDeque

class MazeLogicUnitTest {

    @Test
    fun proceduralMazeScalesAcross100PlusLevelsAndIsConnected() {
        val levels = listOf(1, 10, 50, 100, 150, 400)
        for (level in levels) {
            val size = DifficultyCurve.getGridSize(level)
            val grid = MazeGenerator.generate(size, size, seed = level.toLong() * 9997L)
            assertEquals(size, grid.size)
            assertTrue("All cells must be reachable in level $level", isFullyConnected(grid))
        }
        assertTrue(DifficultyCurve.getGridSize(120) > DifficultyCurve.getGridSize(1))
    }

    @Test
    fun mechanicsActivateFromLevel10AndSolveOptimalPath() {
        val size9 = DifficultyCurve.getGridSize(5)
        val grid5 = MazeGenerator.generate(size9, size9, seed = 5L * 9997L)
        val mech5 = MazeMechanics.generateMechanics(grid5, size9 - 1, size9 - 1, level = 5, seed = 5L * 9997L)
        assertFalse(mech5.hasFog)
        assertTrue(mech5.keyLocations.isEmpty())
        assertTrue(mech5.portalPairs.isEmpty())

        val size12 = DifficultyCurve.getGridSize(12)
        val grid12 = MazeGenerator.generate(size12, size12, seed = 12L * 9997L)
        val mech12 = MazeMechanics.generateMechanics(grid12, size12 - 1, size12 - 1, level = 12, seed = 12L * 9997L)
        assertTrue(mech12.hasFog)
        assertTrue("Level 12 should spawn keys", mech12.keyLocations.isNotEmpty())
        assertTrue("Level 12 should spawn portal pairs", mech12.portalPairs.isNotEmpty())

        val optPath = MazeMechanics.computeFullOptimalPath(
            grid12,
            0 to 0,
            (size12 - 1) to (size12 - 1),
            mech12.keyLocations,
            mech12.portalPairs
        )
        assertTrue(optPath.size > 1)
        assertEquals(0 to 0, optPath.first())
        assertEquals((size12 - 1) to (size12 - 1), optPath.last())
        assertTrue(MazeMechanics.calculateMoveBudget(optPath.size) > optPath.size)
    }

    @Test
    fun seedCodeEncodeDecodeRoundTripsCorrectly() {
        val code = MazeMechanics.encodeShareCode(15, 482913L)
        assertEquals("LAB-15-482913", code)
        val decoded = MazeMechanics.decodeShareCode(code)
        assertNotNull(decoded)
        assertEquals(15, decoded!!.first)
        assertEquals(482913L, decoded.second)

        val largeSeed = 7382910482913L
        val largeCode = MazeMechanics.encodeShareCode(19, largeSeed)
        val decodedLarge = MazeMechanics.decodeShareCode(largeCode)
        assertNotNull(decodedLarge)
        assertEquals(19, decodedLarge!!.first)
        assertEquals(largeSeed, decodedLarge.second)

        val minCode = MazeMechanics.encodeShareCode(15, Long.MIN_VALUE)
        assertNotNull(MazeMechanics.decodeShareCode(minCode))

        assertTrue(MazeMechanics.getTodayDateKey().matches(Regex("^\\d{8}$")))
    }

    @Test
    fun dailyChallengeSpecIsDeterministicPerDate() {
        val a = MazeMechanics.getDailyChallengeSpec("20261222")
        val b = MazeMechanics.getDailyChallengeSpec("20261222")
        assertEquals(a, b)
        assertTrue(a.third in 15..23)
        assertTrue(a.third % 2 == 1)
    }

    @Test
    fun localizationSupportsEnglishAndPersianRtlWithDigits() {
        assertEquals(LayoutDirection.Ltr, Localization.getLayoutDirection(Localization.Language.EN))
        assertEquals(LayoutDirection.Rtl, Localization.getLayoutDirection(Localization.Language.FA))

        val formatted = Localization.formatNumbers("1234567890", Localization.Language.FA)
        assertEquals("۱۲۳۴۵۶۷۸۹۰", formatted)

        val enLevel = Localization.getString("level_number", Localization.Language.EN, 42)
        val faLevel = Localization.getString("level_number", Localization.Language.FA, 42)
        assertEquals("Level 42", enLevel)
        assertEquals("مرحله ۴۲", faLevel)
    }

    @Test
    fun level60AndAllTiersGenerateAndSolveSafely() {
        val levelsToTest = (1..120).toList() + listOf(150, 200, 300, 400, 500, 1000)
        for (level in levelsToTest) {
            val size = DifficultyCurve.getGridSize(level)
            assertTrue("Grid size must be positive odd for level $level", size >= 5 && size % 2 == 1)
            val seed = level.toLong() * 9997L
            val grid = MazeGenerator.generate(size, size, seed = seed)
            val exitPos = placeExitDeterministic(grid, size, level.toLong() * 12345L)
            val mechanics = MazeMechanics.generateMechanics(
                grid = grid,
                exitX = exitPos.first,
                exitY = exitPos.second,
                level = level,
                seed = seed,
                isDaily = false,
                isSpecial = false
            )
            if (level >= 60) {
                assertEquals("Level $level should have 3 keys", 3, mechanics.keyLocations.size)
                assertEquals("Level $level should have 2 portal pairs", 2, mechanics.portalPairs.size)
            }
            val optPath = MazeMechanics.computeFullOptimalPath(
                grid = grid,
                start = 0 to 0,
                exit = exitPos,
                remainingKeys = mechanics.keyLocations,
                portals = mechanics.portalPairs
            )
            assertTrue("Optimal path must exist for level $level", optPath.size >= 2)
            assertEquals(0 to 0, optPath.first())
            assertEquals(exitPos, optPath.last())
        }
    }

    @Test
    fun nonPositiveLevelGridSizeIsSafe() {
        for (lvl in listOf(0, -1, -2, -100, -2000)) {
            val size = DifficultyCurve.getGridSize(lvl)
            assertTrue("Grid size for level $lvl must be >= 5, got $size", size >= 5)
            assertTrue("Grid size for level $lvl must be odd, got $size", size % 2 == 1)
        }
    }

    private fun placeExitDeterministic(
        grid: Array<Array<com.example.data.MazeCell>>,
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

    private fun isFullyConnected(grid: Array<Array<com.example.data.MazeCell>>): Boolean {
        val size = grid.size
        val visited = Array(size) { BooleanArray(size) }
        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.add(0 to 0)
        visited[0][0] = true
        var count = 0

        while (queue.isNotEmpty()) {
            val (x, y) = queue.removeFirst()
            count++
            val cell = grid[x][y]
            if (!cell.topWall && y > 0 && !visited[x][y - 1]) {
                visited[x][y - 1] = true
                queue.add(x to (y - 1))
            }
            if (!cell.bottomWall && y < size - 1 && !visited[x][y + 1]) {
                visited[x][y + 1] = true
                queue.add(x to (y + 1))
            }
            if (!cell.leftWall && x > 0 && !visited[x - 1][y]) {
                visited[x - 1][y] = true
                queue.add((x - 1) to y)
            }
            if (!cell.rightWall && x < size - 1 && !visited[x + 1][y]) {
                visited[x + 1][y] = true
                queue.add((x + 1) to y)
            }
        }
        return count == size * size
    }
}
