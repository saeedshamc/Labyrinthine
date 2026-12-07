package com.example

import androidx.compose.ui.unit.LayoutDirection
import com.example.data.MazeGenerator
import com.example.util.DifficultyCurve
import com.example.util.Localization
import org.junit.Assert.assertEquals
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
