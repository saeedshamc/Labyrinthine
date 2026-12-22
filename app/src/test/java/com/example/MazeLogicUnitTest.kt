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
