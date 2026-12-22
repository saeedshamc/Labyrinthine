package com.example.ui.maze

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MazeCell
import com.example.ui.theme.MazeTierPalette
import com.example.ui.theme.WarmGold
import com.example.util.Localization
import com.example.util.MazeMechanics
import kotlin.math.min

/**
 * Achievements gallery dialog showing all 12 unlockable badges.
 */
@Composable
fun AchievementsDialog(
    viewModel: MazeViewModel,
    palette: MazeTierPalette,
    onDismiss: () -> Unit
) {
    val lang = viewModel.currentLanguage
    val unlockedSet = viewModel.unlockedAchievementIds
    val total = MazeMechanics.ACHIEVEMENTS.size
    val unlockedCount = unlockedSet.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.8f)
                .testTag("achievements_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.96f)),
            border = BorderStroke(1.5.dp, palette.accent.copy(alpha = 0.55f))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = WarmGold,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = Localization.getString("achievements", lang),
                                color = palette.wallColor,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = Localization.getString("achievements_progress", lang, unlockedCount, total),
                                color = palette.text.copy(alpha = 0.65f),
                                fontSize = 12.sp
                            )
                        }
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = palette.text.copy(alpha = 0.7f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else unlockedCount.toFloat() / total.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = WarmGold,
                    trackColor = palette.wallColor.copy(alpha = 0.15f)
                )

                Spacer(modifier = Modifier.height(14.dp))

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(MazeMechanics.ACHIEVEMENTS) { ach ->
                        val isUnlocked = ach.id in unlockedSet
                        val badgeIcon = when (ach.id) {
                            "first_win" -> Icons.Default.Flag
                            "first_3_stars" -> Icons.Default.Star
                            "reach_level_10" -> Icons.Default.FlashlightOn
                            "reach_level_25" -> Icons.Default.WorkspacePremium
                            "key_master" -> Icons.Default.Key
                            "portal_jumper" -> Icons.Default.AutoAwesome
                            "fog_explorer" -> Icons.Default.Visibility
                            "special_creator" -> Icons.Default.Build
                            "special_winner" -> Icons.Default.MilitaryTech
                            "daily_champion" -> Icons.Default.Today
                            "limited_moves_win" -> Icons.AutoMirrored.Filled.DirectionsWalk
                            else -> Icons.Default.Psychology
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isUnlocked) palette.accent.copy(alpha = 0.14f)
                                    else palette.bgStart.copy(alpha = 0.45f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isUnlocked) WarmGold.copy(alpha = 0.55f) else palette.text.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isUnlocked) WarmGold.copy(alpha = 0.2f)
                                        else palette.text.copy(alpha = 0.08f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isUnlocked) badgeIcon else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (isUnlocked) WarmGold else palette.text.copy(alpha = 0.35f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Localization.getString(ach.titleKey, lang),
                                    color = if (isUnlocked) palette.text else palette.text.copy(alpha = 0.45f),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Localization.getString(ach.descKey, lang),
                                    color = palette.text.copy(alpha = if (isUnlocked) 0.72f else 0.38f),
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isUnlocked) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Path Replay & Shortest Path Comparison Dialog shown on demand after finishing a level.
 */
@Composable
fun PathReplayDialog(
    viewModel: MazeViewModel,
    palette: MazeTierPalette,
    onContinue: () -> Unit
) {
    val lang = viewModel.currentLanguage
    val grid = viewModel.mazeGrid ?: return

    Dialog(
        onDismissRequest = onContinue,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(0.92f)
                .testTag("path_replay_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.96f)),
            border = BorderStroke(1.5.dp, palette.accent)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = Localization.getString("path_comparison", lang),
                    color = palette.wallColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                // Stats badges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Text(
                        text = Localization.getString("your_steps", lang, viewModel.stepsTaken),
                        color = WarmGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = Localization.getString("optimal_steps", lang, viewModel.optimalStepsCount),
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = Localization.getString("efficiency", lang, viewModel.pathEfficiencyPercent),
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.bgStart)
                        .border(1.dp, palette.wallColor.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                        .padding(8.dp)
                ) {
                    PathComparisonCanvas(
                        grid = grid,
                        playerPath = viewModel.playerWalkedPath,
                        optimalPath = viewModel.optimalPath,
                        palette = palette
                    )
                }

                Button(
                    onClick = onContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("path_replay_continue_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = Localization.getString("next_now", lang),
                        color = if (viewModel.isDarkTheme) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = if (viewModel.isDarkTheme) Color.Black else Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun PathComparisonCanvas(
    grid: Array<Array<MazeCell>>,
    playerPath: List<Pair<Int, Int>>,
    optimalPath: List<Pair<Int, Int>>,
    palette: MazeTierPalette
) {
    val gridSize = grid.size
    Canvas(modifier = Modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val cellSize = min(size.width, size.height) / gridSize.toFloat()
        val offsetX = (size.width - cellSize * gridSize) / 2f
        val offsetY = (size.height - cellSize * gridSize) / 2f

        // Walls (subtle outline)
        grid.forEach { row ->
            row.forEach { cell ->
                val cx = offsetX + cell.x * cellSize
                val cy = offsetY + cell.y * cellSize
                val wallColor = palette.wallColor.copy(alpha = 0.32f)
                if (cell.topWall) drawLine(wallColor, Offset(cx, cy), Offset(cx + cellSize, cy), 1.5f)
                if (cell.bottomWall) drawLine(wallColor, Offset(cx, cy + cellSize), Offset(cx + cellSize, cy + cellSize), 1.5f)
                if (cell.leftWall) drawLine(wallColor, Offset(cx, cy), Offset(cx, cy + cellSize), 1.5f)
                if (cell.rightWall) drawLine(wallColor, Offset(cx + cellSize, cy), Offset(cx + cellSize, cy + cellSize), 1.5f)
            }
        }

        // Player path (warm gold)
        if (playerPath.size >= 2) {
            val pPath = Path()
            playerPath.forEachIndexed { i, (x, y) ->
                val px = offsetX + x * cellSize + cellSize / 2f
                val py = offsetY + y * cellSize + cellSize / 2f
                if (i == 0) pPath.moveTo(px, py) else pPath.lineTo(px, py)
            }
            drawPath(
                path = pPath,
                color = WarmGold.copy(alpha = 0.85f),
                style = Stroke(width = (cellSize * 0.22f).coerceAtLeast(2.5f), cap = StrokeCap.Round)
            )
        }

        // Optimal shortest path (dashed cyan)
        if (optimalPath.size >= 2) {
            val oPath = Path()
            optimalPath.forEachIndexed { i, (x, y) ->
                val px = offsetX + x * cellSize + cellSize / 2f
                val py = offsetY + y * cellSize + cellSize / 2f
                if (i == 0) oPath.moveTo(px, py) else oPath.lineTo(px, py)
            }
            drawPath(
                path = oPath,
                color = Color(0xFF38BDF8),
                style = Stroke(
                    width = (cellSize * 0.14f).coerceAtLeast(2f),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf((cellSize * 0.35f).coerceAtLeast(2f), (cellSize * 0.25f).coerceAtLeast(2f)),
                        0f
                    )
                )
            )
        }
    }
}

/**
 * Dialog allowing players to paste or enter a friend's Special Maze share code.
 */
@Composable
fun SeedImportDialog(
    viewModel: MazeViewModel,
    palette: MazeTierPalette,
    onDismiss: () -> Unit
) {
    val lang = viewModel.currentLanguage
    var codeText by remember { mutableStateOf("") }
    var isInvalid by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardBg,
        title = {
            Text(
                text = Localization.getString("import_seed", lang),
                color = palette.wallColor,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = codeText,
                    onValueChange = {
                        codeText = it
                        isInvalid = false
                    },
                    placeholder = { Text(Localization.getString("import_seed_hint", lang), fontSize = 13.sp) },
                    singleLine = true,
                    isError = isInvalid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seed_code_input")
                )
                if (isInvalid) {
                    Text(
                        text = Localization.getString("import_seed_invalid", lang),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ok = viewModel.importSpecialStageFromCode(codeText, lang)
                    if (ok) {
                        onDismiss()
                    } else {
                        isInvalid = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier.testTag("confirm_import_seed_button")
            ) {
                Text(
                    text = Localization.getString("create_play", lang),
                    color = if (viewModel.isDarkTheme) Color.Black else Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = Localization.getString("cancel", lang), color = palette.text)
            }
        }
    )
}

/**
 * Dialog shown when player runs out of steps in Limited Moves mode.
 */
@Composable
fun OutOfMovesDialog(
    viewModel: MazeViewModel,
    palette: MazeTierPalette
) {
    val lang = viewModel.currentLanguage
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth(0.9f)
                .testTag("out_of_moves_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.96f)),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.error)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(52.dp)
                )
                Text(
                    text = Localization.getString("out_of_moves", lang),
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = Localization.getString("out_of_moves_desc", lang),
                    color = palette.text.copy(alpha = 0.78f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { viewModel.restartCurrentStage() },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retry_out_of_moves_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = if (viewModel.isDarkTheme) Color.Black else Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.getString("try_again", lang),
                        color = if (viewModel.isDarkTheme) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.exitGameplayToMenu() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = Localization.getString("level_menu", lang), color = palette.text)
                }
            }
        }
    }
}
