package com.example.ui.maze

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import java.util.Locale
import com.example.data.MazeCell
import com.example.ui.theme.MazePalettes
import com.example.ui.theme.WarmGold
import com.example.util.DifficultyCurve
import com.example.util.Localization
import com.example.util.MazeMechanics
import com.example.util.SpecialDifficulty
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.foundation.Canvas
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun MazeScreen(viewModel: MazeViewModel) {
    val layoutDir = Localization.getLayoutDirection(viewModel.currentLanguage)
    val isDark = viewModel.isDarkTheme

    // Dynamically retrieve the palette matching the current level difficulty tier
    val currentTier = viewModel.getActiveTier()
    val activePalette = MazePalettes.getPalette(currentTier, isDark)

    // Detect persistent 3-button bottom navigation bar before safeDrawing consumes insets
    val density = LocalDensity.current
    val tappableBottomPx = WindowInsets.tappableElement.getBottom(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val threeButtonThresholdPx = with(density) { 36.dp.roundToPx() }
    val hasPersistentBottomNav = tappableBottomPx > 0 || navBottomPx >= threeButtonThresholdPx

    // Layout configuration enforcing RTL/LTR dynamically
    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(activePalette.bgStart, activePalette.bgEnd)
                    )
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Screen router with smooth cross-fade (no sudden scale resizing)
            AnimatedContent(
                targetState = viewModel.currentScreen,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(220)) togetherWith
                            fadeOut(animationSpec = tween(180)))
                        .using(SizeTransform(clip = false))
                },
                label = "screen_routing"
            ) { screen ->
                when (screen) {
                    GameScreen.WELCOME -> WelcomeView(viewModel, activePalette)
                    GameScreen.LEVEL_SELECT -> LevelSelectView(viewModel, activePalette)
                    GameScreen.GAME_PLAY -> GameplayView(viewModel, activePalette, hasPersistentBottomNav)
                    GameScreen.SETTINGS -> SettingsView(viewModel, activePalette)
                    GameScreen.SPECIAL_SECTION -> SpecialSectionView(viewModel, activePalette)
                }
            }

            // Floating Feedback Banner (Keys, Portals, Achievement Unlocked, Seed Copied)
            val bannerText = viewModel.feedbackBannerText
            androidx.compose.animation.AnimatedVisibility(
                visible = bannerText != null,
                enter = fadeIn(tween(180)) + slideInVertically { -it },
                exit = fadeOut(tween(180)) + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = activePalette.cardBg.copy(alpha = 0.96f),
                    border = borderStroke(1.5.dp, activePalette.accent),
                    shadowElevation = 8.dp
                ) {
                    Text(
                        text = bannerText.orEmpty(),
                        color = activePalette.text,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }

            // Achievements Gallery Dialog
            if (viewModel.showAchievementsDialog) {
                AchievementsDialog(
                    viewModel = viewModel,
                    palette = activePalette,
                    onDismiss = { viewModel.showAchievementsDialog = false }
                )
            }

            // SEAMLESS FADE-IN / FADE-OUT LEVEL TRANSITION OVERLAY
            val transitionAlpha by animateFloatAsState(
                targetValue = if (viewModel.isTransitioning) 1f else 0f,
                animationSpec = tween(durationMillis = 250, easing = LinearEasing),
                label = "level_transition_fade"
            )

            if (transitionAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = transitionAlpha))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = activePalette.accent,
                        strokeWidth = 4.dp
                    )
                }
            }
        }
    }
}

/**
 * --- 1. WELCOME SCREEN ---
 */
@Composable
fun WelcomeView(viewModel: MazeViewModel, palette: com.example.ui.theme.MazeTierPalette) {
    val lang = viewModel.currentLanguage

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // High-end Hero Banner Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .border(1.5.dp, palette.wallColor.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .testTag("welcome_hero_card"),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.labyrinth_banner_1784371700675),
                        contentDescription = "Labyrinth Banner",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                                )
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Title and localized descriptor text
            Text(
                text = Localization.getString("welcome_title", lang),
                color = palette.wallColor,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("app_title_text")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = Localization.getString("welcome_subtitle", lang),
                color = palette.text.copy(alpha = 0.8f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Premium Mode Selector Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .testTag("mode_selector_card"),
                colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.5f)),
                border = borderStroke(1.2.dp, palette.wallColor.copy(alpha = 0.25f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = when (viewModel.gameMode) {
                            GameMode.STANDARD -> Localization.getString("standard_mode", lang)
                            GameMode.TIME_TRIAL -> Localization.getString("time_trial_mode", lang)
                            GameMode.LIMITED_MOVES -> Localization.getString("limited_moves_mode", lang)
                        },
                        color = palette.wallColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.bgStart.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val tabs = listOf(
                            Triple(GameMode.STANDARD, "standard_mode", "mode_tab_standard"),
                            Triple(GameMode.TIME_TRIAL, "time_trial", "mode_tab_timetrial"),
                            Triple(GameMode.LIMITED_MOVES, "limited_moves", "mode_tab_limited")
                        )
                        tabs.forEach { (mode, key, tag) ->
                            val selected = viewModel.gameMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) palette.accent else Color.Transparent)
                                    .clickable { viewModel.gameMode = mode }
                                    .padding(horizontal = 6.dp, vertical = 8.dp)
                                    .testTag(tag),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = Localization.getString(key, lang),
                                    color = if (selected) (if (viewModel.isDarkTheme) Color.Black else Color.White) else palette.text.copy(alpha = 0.65f),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Quick Launch Button
            Button(
                onClick = { viewModel.startLevel(viewModel.currentLevel) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("play_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(26.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Localization.getString("play", lang),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (viewModel.isDarkTheme) Color.Black else Color.White
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.currentScreen = GameScreen.LEVEL_SELECT },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.wallColor),
                    border = borderStroke(1.dp, palette.wallColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("level_select_menu_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.getString("select_level", lang),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { viewModel.currentScreen = GameScreen.SETTINGS },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.wallColor),
                    border = borderStroke(1.dp, palette.wallColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("settings_menu_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.getString("settings", lang),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Daily Challenge + Achievements Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.startDailyChallenge() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = WarmGold),
                    border = borderStroke(1.2.dp, WarmGold.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("daily_challenge_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (viewModel.isTodayDailyCompleted) Icons.Default.Verified else Icons.Default.Today,
                        contentDescription = null,
                        tint = WarmGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (viewModel.isTodayDailyCompleted) {
                            Localization.getString("daily_completed", lang)
                        } else {
                            Localization.getString("daily_challenge", lang)
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { viewModel.showAchievementsDialog = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.wallColor),
                    border = borderStroke(1.2.dp, palette.wallColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("achievements_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = WarmGold, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${Localization.getString("achievements", lang)} (${Localization.formatNumbers(viewModel.unlockedAchievementIds.size.toString(), lang)})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Special Section Button (Random Procedural Stage Generation)
            Button(
                onClick = { viewModel.currentScreen = GameScreen.SPECIAL_SECTION },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("special_section_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = if (viewModel.isDarkTheme) Color.Black else Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Localization.getString("special_title", lang),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (viewModel.isDarkTheme) Color.Black else Color.White
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Subtle Level 10+ mechanics badge
            Text(
                text = "${Localization.getString("level_number", lang, 10)}+: ${Localization.getString("level10_mechanics", lang)}",
                color = palette.text.copy(alpha = 0.52f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * --- 2. SETTINGS SCREEN ---
 */
@Composable
fun SettingsView(viewModel: MazeViewModel, palette: com.example.ui.theme.MazeTierPalette) {
    val lang = viewModel.currentLanguage
    var showResetDialog by remember { mutableStateOf(false) }

    BackHandler {
        viewModel.currentScreen = GameScreen.WELCOME
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.currentScreen = GameScreen.WELCOME },
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = palette.wallColor
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = Localization.getString("settings", lang),
                    color = palette.wallColor,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Options List Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, palette.wallColor.copy(alpha = 0.2f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {

                    // Option 1: Language Switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, tint = palette.wallColor)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = Localization.getString("language", lang),
                                color = palette.text,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.wallColor.copy(alpha = 0.1f))
                        ) {
                            Text(
                                text = Localization.getString("en_lang_name", lang),
                                color = if (viewModel.currentLanguage == Localization.Language.EN) (if (viewModel.isDarkTheme) Color.Black else Color.White) else palette.text,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .background(if (viewModel.currentLanguage == Localization.Language.EN) palette.accent else Color.Transparent)
                                    .clickable { viewModel.currentLanguage = Localization.Language.EN }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("lang_en_switch"),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = Localization.getString("fa_lang_name", lang),
                                color = if (viewModel.currentLanguage == Localization.Language.FA) (if (viewModel.isDarkTheme) Color.Black else Color.White) else palette.text,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .background(if (viewModel.currentLanguage == Localization.Language.FA) palette.accent else Color.Transparent)
                                    .clickable { viewModel.currentLanguage = Localization.Language.FA }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("lang_fa_switch"),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    HorizontalDivider(color = palette.text.copy(alpha = 0.1f))

                    // Option 2: Theme Select
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = palette.wallColor)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = Localization.getString("theme", lang),
                                color = palette.text,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.wallColor.copy(alpha = 0.1f))
                        ) {
                            Text(
                                text = Localization.getString("light_mode", lang),
                                color = if (!viewModel.isDarkTheme) Color.White else palette.text,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .background(if (!viewModel.isDarkTheme) palette.accent else Color.Transparent)
                                    .clickable { viewModel.isDarkTheme = false }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("theme_light_switch"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = Localization.getString("dark_mode", lang),
                                color = if (viewModel.isDarkTheme) Color.Black else palette.text,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .background(if (viewModel.isDarkTheme) palette.accent else Color.Transparent)
                                    .clickable { viewModel.isDarkTheme = true }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("theme_dark_switch"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    HorizontalDivider(color = palette.text.copy(alpha = 0.1f))

                    // Option 3: Control Scheme Select (Swipe vs Joystick)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Gamepad, contentDescription = null, tint = palette.wallColor)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = Localization.getString("controls", lang),
                                color = palette.text,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.wallColor.copy(alpha = 0.1f))
                        ) {
                            Text(
                                text = Localization.getString("swipes", lang),
                                color = if (viewModel.controlScheme == ControlScheme.SWIPE) (if (viewModel.isDarkTheme) Color.Black else Color.White) else palette.text,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .background(if (viewModel.controlScheme == ControlScheme.SWIPE) palette.accent else Color.Transparent)
                                    .clickable { viewModel.controlScheme = ControlScheme.SWIPE }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("control_swipe_switch"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = Localization.getString("joystick", lang),
                                color = if (viewModel.controlScheme == ControlScheme.JOYSTICK) (if (viewModel.isDarkTheme) Color.Black else Color.White) else palette.text,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .background(if (viewModel.controlScheme == ControlScheme.JOYSTICK) palette.accent else Color.Transparent)
                                    .clickable { viewModel.controlScheme = ControlScheme.JOYSTICK }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("control_joystick_switch"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    HorizontalDivider(color = palette.text.copy(alpha = 0.1f))

                    // Option 4: Sound Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (viewModel.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = null,
                                tint = palette.wallColor
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = Localization.getString("sound_effects", lang),
                                color = palette.text,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = viewModel.soundEnabled,
                            onCheckedChange = { viewModel.soundEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.accent, checkedTrackColor = palette.accent.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("sound_switch")
                        )
                    }

                    HorizontalDivider(color = palette.text.copy(alpha = 0.1f))

                    // Option 4.5: Ambient Background Music Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (viewModel.musicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
                                contentDescription = null,
                                tint = palette.wallColor
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = Localization.getString("background_music", lang),
                                color = palette.text,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = viewModel.musicEnabled,
                            onCheckedChange = { viewModel.musicEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.accent, checkedTrackColor = palette.accent.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("music_switch")
                        )
                    }

                    HorizontalDivider(color = palette.text.copy(alpha = 0.1f))

                    // Option 5: Haptic Feedback Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Vibration, contentDescription = null, tint = palette.wallColor)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = Localization.getString("haptic_feedback", lang),
                                color = palette.text,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = viewModel.hapticEnabled,
                            onCheckedChange = { viewModel.hapticEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.accent, checkedTrackColor = palette.accent.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("haptic_switch")
                        )
                    }

                    HorizontalDivider(color = palette.text.copy(alpha = 0.1f))

                    // Option 6: Minimap Overlay Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Map, contentDescription = null, tint = palette.wallColor)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = Localization.getString("minimap", lang),
                                color = palette.text,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = viewModel.minimapEnabled,
                            onCheckedChange = { viewModel.minimapEnabled = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = palette.accent, checkedTrackColor = palette.accent.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("minimap_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Section: Ball Customization
            Text(
                text = Localization.getString("ball_customization", lang),
                color = palette.wallColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, palette.wallColor.copy(alpha = 0.2f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BallStyle.values().forEach { style ->
                        val isUnlocked = viewModel.maxUnlockedLevel >= style.requiredLevel
                        val isSelected = viewModel.selectedBallStyle == style

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) palette.accent.copy(alpha = 0.15f)
                                    else if (!isUnlocked) Color.Black.copy(alpha = 0.15f)
                                    else Color.Transparent
                                )
                                .clickable(enabled = isUnlocked) {
                                    viewModel.selectedBallStyle = style
                                }
                                .padding(12.dp)
                                .testTag("ball_style_${style.name.lowercase()}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = palette.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else if (!isUnlocked) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Locked",
                                        tint = palette.text.copy(alpha = 0.4f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.RadioButtonUnchecked,
                                        contentDescription = "Unselected",
                                        tint = palette.text.copy(alpha = 0.4f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Column {
                                    Text(
                                        text = if (lang == Localization.Language.FA) style.displayNameFa else style.displayNameEn,
                                        color = if (isUnlocked) palette.text else palette.text.copy(alpha = 0.4f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!isUnlocked) {
                                        Text(
                                            text = Localization.getString("unlocks_at_level", lang, style.requiredLevel),
                                            color = Color.Red.copy(alpha = 0.6f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isUnlocked) palette.playerColor else palette.text.copy(alpha = 0.15f))
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Section: Trail Customization
            Text(
                text = Localization.getString("trail_customization", lang),
                color = palette.wallColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, palette.wallColor.copy(alpha = 0.2f), RoundedCornerShape(16.dp)),
                colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TrailColorStyle.values().forEach { style ->
                        val isUnlocked = viewModel.maxUnlockedLevel >= style.requiredLevel
                        val isSelected = viewModel.selectedTrailColor == style

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) palette.accent.copy(alpha = 0.15f)
                                    else if (!isUnlocked) Color.Black.copy(alpha = 0.15f)
                                    else Color.Transparent
                                )
                                .clickable(enabled = isUnlocked) {
                                    viewModel.selectedTrailColor = style
                                }
                                .padding(12.dp)
                                .testTag("trail_style_${style.name.lowercase()}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = palette.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else if (!isUnlocked) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Locked",
                                        tint = palette.text.copy(alpha = 0.4f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.RadioButtonUnchecked,
                                        contentDescription = "Unselected",
                                        tint = palette.text.copy(alpha = 0.4f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Column {
                                    Text(
                                        text = if (lang == Localization.Language.FA) style.displayNameFa else style.displayNameEn,
                                        color = if (isUnlocked) palette.text else palette.text.copy(alpha = 0.4f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!isUnlocked) {
                                        Text(
                                            text = Localization.getString("unlocks_at_level", lang, style.requiredLevel),
                                            color = Color.Red.copy(alpha = 0.6f),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, palette.text.copy(alpha = 0.2f), CircleShape)
                                    .background(if (isUnlocked) (style.color ?: palette.accent) else palette.text.copy(alpha = 0.15f))
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Reset Progression Trigger
            Button(
                onClick = { showResetDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("reset_progress_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = Localization.getString("reset_progress", lang), color = Color.White, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = Localization.getString("data_safe_note", lang),
                color = palette.text.copy(alpha = 0.6f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = Localization.getString("version_label", lang, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                color = palette.text.copy(alpha = 0.5f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_version_text")
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Modal Confirmation dialog for resetting stats
    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(text = Localization.getString("reset", lang), fontWeight = FontWeight.Bold) },
            text = { Text(text = Localization.getString("reset_warning", lang)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetSavedProgress()
                        showResetDialog = false
                    },
                    modifier = Modifier.testTag("confirm_reset_action")
                ) {
                    Text(text = Localization.getString("reset", lang), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(text = Localization.getString("cancel", lang))
                }
            },
            properties = DialogProperties(usePlatformDefaultWidth = true),
            modifier = Modifier.testTag("reset_progress_confirm_dialog")
        )
    }
}

/**
 * --- 3. LEVEL SELECT SCREEN ---
 */
@Composable
fun LevelSelectView(viewModel: MazeViewModel, palette: com.example.ui.theme.MazeTierPalette) {
    val lang = viewModel.currentLanguage
    val progressList by viewModel.levelProgressList.collectAsStateWithLifecycle()

    BackHandler {
        viewModel.currentScreen = GameScreen.WELCOME
    }

    // Map Room records for direct quick access
    val progressMap = remember(progressList) {
        progressList.associateBy { it.level }
    }

    val maxUnlockedLevel = remember(progressList) {
        progressList.filter { it.isUnlocked }.maxOfOrNull { it.level } ?: 1
    }

    val categories = remember {
        listOf(
            Pair(0, "tab_beginner"),
            Pair(1, "tab_medium"),
            Pair(2, "tab_hard"),
            Pair(3, "tab_expert"),
            Pair(4, "tab_endless")
        )
    }

    val initialCategory = remember(maxUnlockedLevel) {
        when {
            maxUnlockedLevel <= 50 -> 0
            maxUnlockedLevel <= 150 -> 1
            maxUnlockedLevel <= 400 -> 2
            maxUnlockedLevel <= 1000 -> 3
            else -> 4
        }
    }

    var selectedCategoryState by remember { mutableStateOf<Int?>(null) }
    val selectedCategory = selectedCategoryState ?: initialCategory

    val levels = remember(selectedCategory, maxUnlockedLevel) {
        when (selectedCategory) {
            0 -> (1..50).toList()
            1 -> (51..150).toList()
            2 -> (151..400).toList()
            3 -> (401..1000).toList()
            else -> (1001..kotlin.math.max(1050, maxUnlockedLevel)).toList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.currentScreen = GameScreen.WELCOME }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.wallColor
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = Localization.getString("select_level", lang),
                    color = palette.wallColor,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                if (viewModel.isTimeTrialMode) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = palette.accent.copy(alpha = 0.25f)),
                        border = androidx.compose.foundation.BorderStroke(1.dp, palette.accent),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("timetrial_badge")
                    ) {
                        Text(
                            text = Localization.getString("time_trial", lang),
                            color = palette.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Category tabs filter chips row
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
        ) {
            items(categories.size) { index ->
                val (catId, stringKey) = categories[index]
                val isSelected = selectedCategory == catId
                val label = Localization.getString(stringKey, lang)
                
                val isCatUnlocked = when (catId) {
                    0 -> true
                    1 -> maxUnlockedLevel > 50
                    2 -> maxUnlockedLevel > 150
                    3 -> maxUnlockedLevel > 400
                    else -> maxUnlockedLevel > 1000
                }
                
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isSelected) palette.accent
                            else if (isCatUnlocked) palette.cardBg.copy(alpha = 0.5f)
                            else Color.Gray.copy(alpha = 0.1f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isSelected) palette.accent else if (isCatUnlocked) palette.wallColor.copy(alpha = 0.3f) else Color.Gray.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(20.dp)
                        )
                        .clickable(enabled = isCatUnlocked) {
                            selectedCategoryState = catId
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (isSelected) (if (viewModel.isDarkTheme) Color.Black else Color.White) else if (isCatUnlocked) palette.text else palette.text.copy(alpha = 0.3f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(80.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(levels) { lvl ->
                // Assess progression record to lock/unlock level item
                val record = progressMap[lvl]
                val isUnlocked = lvl == 1 || record?.isUnlocked == true
                val stars = record?.stars ?: 0

                val tier = DifficultyCurve.getTier(lvl)
                val levelPalette = MazePalettes.getPalette(tier, viewModel.isDarkTheme)

                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isUnlocked) levelPalette.cardBg.copy(alpha = 0.6f)
                            else Color.Gray.copy(alpha = 0.15f)
                        )
                        .border(
                            width = if (isUnlocked) 1.5.dp else 0.5.dp,
                            color = if (isUnlocked) levelPalette.wallColor.copy(alpha = 0.8f) else Color.Gray.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable(enabled = isUnlocked) {
                            viewModel.startLevel(lvl)
                        }
                        .testTag("level_item_$lvl"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isUnlocked) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            // Level Identifier
                            Text(
                                text = Localization.formatNumbers(lvl.toString(), lang),
                                color = levelPalette.text,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            // Star badges
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                for (i in 1..3) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = if (i <= stars) WarmGold else Color.Gray.copy(alpha = 0.4f),
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        // Locked Indicator
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Locked",
                            tint = Color.Gray.copy(alpha = 0.5f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * --- 4. GAMEPLAY PLAYING VIEW ---
 */
@Composable
fun GameplayView(
    viewModel: MazeViewModel,
    palette: com.example.ui.theme.MazeTierPalette,
    hasPersistentBottomNav: Boolean = false
) {
    val lang = viewModel.currentLanguage
    val grid = viewModel.mazeGrid ?: return

    BackHandler {
        if (viewModel.isPaused) {
            viewModel.isPaused = false
        } else {
            viewModel.exitGameplayToMenu()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val bottomClearance = if (hasPersistentBottomNav) 18.dp else 4.dp
        val joystickSize = when {
            maxHeight < 620.dp -> 140.dp
            hasPersistentBottomNav || maxHeight < 700.dp -> 152.dp
            else -> 168.dp
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            // Fixed-height Header Row so timer/title changes NEVER cause canvas size jumps
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.exitGameplayToMenu() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.wallColor
                        )
                    }

                    // Pause Button
                    IconButton(
                        onClick = { viewModel.isPaused = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pause_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Pause,
                            contentDescription = "Pause",
                            tint = palette.wallColor
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (viewModel.isSpecialStageActive || viewModel.isDailyChallengeActive) {
                            viewModel.activeSpecialStageName
                        } else {
                            Localization.getString("level_number", lang, viewModel.currentLevel)
                        },
                        color = palette.wallColor,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (viewModel.isSpecialStageActive || viewModel.isDailyChallengeActive) {
                            Localization.formatNumbers("${grid.size} × ${grid.size}", lang)
                        } else {
                            Localization.getString(
                                "grid_size",
                                lang,
                                DifficultyCurve.getGridSize(viewModel.currentLevel),
                                DifficultyCurve.getGridSize(viewModel.currentLevel)
                            )
                        },
                        color = palette.text.copy(alpha = 0.65f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Dynamic Live Clock & Competitive Challenge Star Countdown (stable width)
                Card(
                    colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(14.dp),
                    border = borderStroke(1.dp, palette.wallColor.copy(alpha = 0.4f))
                ) {
                    val tenths = (viewModel.gameTimeTicks % 10).toInt()
                    val totalSec = (viewModel.gameTimeTicks / 10).toInt()
                    val (threeStarSec, twoStarSec) = viewModel.getActiveStarThresholds()

                    Row(
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Timer",
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )

                        Text(
                            text = Localization.getString("timer", lang, totalSec, tenths),
                            color = palette.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            modifier = Modifier.testTag("game_timer_ticks")
                        )

                        // Competitive challenge element: Star countdown pill (always occupies fixed slot)
                        val (currentStars, nextMilestoneSec, starColor) = when {
                            totalSec < threeStarSec -> Triple(3, threeStarSec, WarmGold)
                            totalSec < twoStarSec -> Triple(2, twoStarSec, Color.LightGray)
                            else -> Triple(1, 0, Color.Gray.copy(alpha = 0.7f))
                        }

                        val badgeText = if (nextMilestoneSec > 0) {
                            val remaining = nextMilestoneSec - totalSec
                            val remainingStr = Localization.formatNumbers(remaining.toString(), lang)
                            "${Localization.formatNumbers(currentStars.toString(), lang)}: -${remainingStr}s"
                        } else {
                            "${Localization.formatNumbers(currentStars.toString(), lang)}★"
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(starColor.copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "Star Tier",
                                    tint = starColor,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = badgeText,
                                    color = starColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Smooth Neon Proximity Progress Bar (fixed height)
            val proximityFraction = viewModel.proximityFraction
            val animatedProximity by animateFloatAsState(
                targetValue = proximityFraction,
                animationSpec = tween(durationMillis = 200, easing = LinearOutSlowInEasing),
                label = "proximity_progress"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Localization.getString("proximity_to_exit", lang),
                        color = palette.text.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = Localization.formatNumbers("${(animatedProximity * 100).toInt()}%", lang),
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1
                    )
                }
                LinearProgressIndicator(
                    progress = { animatedProximity },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .testTag("proximity_progress_bar"),
                    color = palette.accent,
                    trackColor = palette.wallColor.copy(alpha = 0.15f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Central Canvas Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.cardBg.copy(alpha = 0.2f))
                    .border(0.5.dp, palette.wallColor.copy(alpha = 0.15f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                // Keep spatial maze canvas in LTR so directions stay visually consistent
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    key(viewModel.mazeSessionId) {
                        MazeCanvas(
                            grid = grid,
                            playerX = viewModel.playerX,
                            playerY = viewModel.playerY,
                            exitX = viewModel.exitX,
                            exitY = viewModel.exitY,
                            trail = viewModel.playerTrail,
                            palette = palette,
                            particles = viewModel.activeParticles,
                            controlScheme = viewModel.controlScheme,
                            onSwipeMove = { dx, dy -> viewModel.movePlayer(dx, dy) },
                            modifier = Modifier.fillMaxSize(),
                            level = viewModel.currentLevel,
                            tier = viewModel.getActiveTier(),
                            ballStyle = viewModel.selectedBallStyle,
                            trailColorStyle = viewModel.selectedTrailColor,
                            hasFog = viewModel.activeMechanics.hasFog,
                            fogRadiusCells = viewModel.activeMechanics.fogRadiusCells,
                            uncollectedKeys = viewModel.activeMechanics.keyLocations.filter { it !in viewModel.collectedKeys },
                            portalPairs = viewModel.activeMechanics.portalPairs,
                            hintPath = viewModel.activeHintPath,
                            isExitUnlocked = viewModel.isExitUnlocked,
                            isDarkTheme = viewModel.isDarkTheme
                        )
                    }
                }

                // Top-Start Mechanics HUD Chips (Keys, Fog badge, Limited Moves counter)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val totalKeys = viewModel.activeMechanics.keyLocations.size
                    if (totalKeys > 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.cardBg.copy(alpha = 0.88f),
                            border = borderStroke(1.dp, WarmGold.copy(alpha = 0.65f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = "Keys",
                                    tint = if (viewModel.isExitUnlocked) palette.accent else WarmGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = Localization.getString("keys_progress", lang, viewModel.collectedKeys.size, totalKeys),
                                    color = palette.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (viewModel.isLimitedMovesMode) {
                        val isLow = viewModel.remainingMoves <= 5
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.cardBg.copy(alpha = 0.88f),
                            border = borderStroke(1.dp, if (isLow) MaterialTheme.colorScheme.error else palette.accent)
                        ) {
                            Text(
                                text = Localization.getString("moves_left", lang, viewModel.remainingMoves),
                                color = if (isLow) MaterialTheme.colorScheme.error else palette.text,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (viewModel.activeMechanics.hasFog) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.cardBg.copy(alpha = 0.82f),
                            border = borderStroke(1.dp, palette.wallColor.copy(alpha = 0.35f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.FlashlightOn,
                                contentDescription = Localization.getString("fog_active", lang),
                                tint = palette.accent,
                                modifier = Modifier
                                    .padding(5.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                }

                // Bottom-Start Hint Pulse Action Button (48.dp touch target)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (viewModel.hintsRemaining > 0) palette.cardBg.copy(alpha = 0.88f) else palette.cardBg.copy(alpha = 0.4f),
                    border = borderStroke(1.2.dp, if (viewModel.hintsRemaining > 0) Color(0xFF38BDF8) else palette.text.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(24.dp))
                        .clickable(enabled = viewModel.hintsRemaining > 0 && !viewModel.levelCompleted) {
                            viewModel.activateHint()
                        }
                        .testTag("hint_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lightbulb,
                            contentDescription = Localization.getString("hint", lang),
                            tint = if (viewModel.hintsRemaining > 0) Color(0xFF38BDF8) else palette.text.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = Localization.getString("hints_left", lang, viewModel.hintsRemaining),
                            color = palette.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Render Optional Corner Mini-map Overlay for complex mazes (Tiers 3+)
                val isComplex = if (viewModel.isSpecialStageActive || viewModel.isDailyChallengeActive) grid.size >= 15 else DifficultyCurve.getGridSize(viewModel.currentLevel) >= 21
                if (viewModel.minimapEnabled && isComplex) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(88.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.cardBg.copy(alpha = 0.9f))
                            .border(1.dp, palette.wallColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    ) {
                        MinimapCanvas(
                            grid = grid,
                            playerX = viewModel.playerX,
                            playerY = viewModel.playerY,
                            exitX = viewModel.exitX,
                            exitY = viewModel.exitY,
                            palette = palette
                        )
                    }
                }

                // Render Time Trial Leaderboard Overlay
                if (viewModel.isTimeTrialMode && !viewModel.isSpecialStageActive && !viewModel.isDailyChallengeActive) {
                    LeaderboardOverlay(
                        viewModel = viewModel,
                        palette = palette,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 12.dp)
                    )
                }

                // BRIEF LEVEL COMPLETE OVERLAY WITH EFFICIENCY + PATH REPLAY + NEXT NOW
                androidx.compose.animation.AnimatedVisibility(
                    visible = viewModel.levelCompleted && !viewModel.showPathReplayDialog,
                    enter = fadeIn(animationSpec = tween(320)) + scaleIn(initialScale = 0.88f, animationSpec = tween(320)),
                    exit = fadeOut(animationSpec = tween(220)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.78f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            modifier = Modifier
                                .widthIn(max = 390.dp)
                                .fillMaxWidth(0.88f)
                                .padding(12.dp)
                                .testTag("brief_complete_overlay"),
                            colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.96f)),
                            border = borderStroke(2.dp, palette.accent),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .padding(22.dp)
                                    .fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(48.dp)
                                )

                                Text(
                                    text = Localization.getString("level_complete_brief", lang),
                                    color = palette.accent,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )

                                // Stars row
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    for (s in 1..3) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = if (s <= viewModel.starsEarned) WarmGold else Color.Gray.copy(alpha = 0.35f),
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceAround
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = Localization.getString("time_taken", lang),
                                            color = palette.text.copy(alpha = 0.65f),
                                            fontSize = 11.sp
                                        )
                                        val finalSec = (viewModel.completionTimeMs / 1000f)
                                        val displaySecStr = Localization.formatNumbers(String.format(Locale.US, "%.1f", finalSec), lang)
                                        Text(
                                            text = "${displaySecStr}s",
                                            color = palette.text,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = Localization.getString("score", lang),
                                            color = palette.text.copy(alpha = 0.65f),
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = Localization.formatNumbers(viewModel.currentScore.toString(), lang),
                                            color = palette.text,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = Localization.getString("efficiency", lang, viewModel.pathEfficiencyPercent),
                                            color = Color(0xFF38BDF8),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = Localization.formatNumbers("${viewModel.stepsTaken}/${viewModel.optimalStepsCount}", lang),
                                            color = palette.text,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                viewModel.autoTransitionCountdown?.let { secondsLeft ->
                                    Text(
                                        text = Localization.getString("next_maze_in", lang, secondsLeft),
                                        color = palette.text.copy(alpha = 0.8f),
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.openPathReplay() },
                                        border = borderStroke(1.dp, Color(0xFF38BDF8)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("view_path_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = Localization.getString("view_path", lang),
                                            color = Color(0xFF38BDF8),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Button(
                                        onClick = { viewModel.skipToNextLevelNow() },
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("next_now_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = Localization.getString("next_now", lang),
                                            color = if (viewModel.isDarkTheme) Color.Black else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Path Replay Comparison Dialog
                if (viewModel.showPathReplayDialog) {
                    PathReplayDialog(
                        viewModel = viewModel,
                        palette = palette,
                        onContinue = { viewModel.closePathReplayAndContinue() }
                    )
                }

                // Out of Moves Dialog (Limited Moves mode)
                if (viewModel.isOutOfMoves) {
                    OutOfMovesDialog(viewModel = viewModel, palette = palette)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Bottom Controls Area (stable height per mode, with extra clearance above 3-button nav bar)
            if (viewModel.controlScheme == ControlScheme.JOYSTICK) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = bottomClearance)
                        .height(joystickSize + 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Lock D-Pad spatial directions to LTR so Left/Right never swap in Persian RTL
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        JoystickControls(
                            viewModel = viewModel,
                            palette = palette,
                            padSize = joystickSize
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (hasPersistentBottomNav) 10.dp else 0.dp)
                        .height(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.cardBg.copy(alpha = 0.55f))
                            .border(0.5.dp, palette.wallColor.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Swipe,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Localization.getString("swipe_hint", lang),
                            color = palette.text.copy(alpha = 0.8f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // LEVEL COMPLETE FALLBACK FULL VIEW DIALOG (only if explicitly shown)
        if (viewModel.showFullCompleteDialog) {
            LevelCompleteView(viewModel = viewModel, palette = palette)
        }

        // OVERLAY PAUSE MENU DIALOG
        if (viewModel.isPaused) {
            PauseMenuView(viewModel = viewModel, palette = palette)
        }
    }
}

/**
 * --- 4. OVERLAY PAUSE MENU ---
 */
@Composable
fun PauseMenuView(viewModel: MazeViewModel, palette: com.example.ui.theme.MazeTierPalette) {
    val lang = viewModel.currentLanguage
    Dialog(
        onDismissRequest = { viewModel.isPaused = false },
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(16.dp)
                .testTag("pause_menu_dialog"),
            colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.95f)),
            border = borderStroke(2.dp, palette.wallColor),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PauseCircle,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(64.dp)
                )

                Text(
                    text = Localization.getString("game_paused", lang),
                    color = palette.wallColor,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = Localization.getString("paused_subtitle", lang),
                    color = palette.text.copy(alpha = 0.7f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Resume Button
                Button(
                    onClick = { viewModel.isPaused = false },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("resume_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = if (viewModel.isDarkTheme) Color.Black else Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Localization.getString("resume", lang),
                        color = if (viewModel.isDarkTheme) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Restart Button
                OutlinedButton(
                    onClick = { viewModel.restartCurrentStage() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.text),
                    border = borderStroke(1.dp, palette.text.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("restart_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Localization.getString("restart_level", lang),
                        fontWeight = FontWeight.Bold
                    )
                }

                // Return to Menu Button
                OutlinedButton(
                    onClick = { viewModel.exitGameplayToMenu() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.text),
                    border = borderStroke(1.dp, palette.text.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("main_menu_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Home, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Localization.getString("main_menu", lang),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * --- 4.5. SPECIAL SECTION SCREEN ---
 */
@Composable
fun SpecialSectionView(viewModel: MazeViewModel, palette: com.example.ui.theme.MazeTierPalette) {
    val lang = viewModel.currentLanguage
    val list = viewModel.specialStagesList
    val clipboard = LocalClipboardManager.current
    var showImportDialog by remember { mutableStateOf(false) }

    BackHandler {
        viewModel.currentScreen = GameScreen.WELCOME
    }

    if (showImportDialog) {
        SeedImportDialog(
            viewModel = viewModel,
            palette = palette,
            onDismiss = { showImportDialog = false }
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.currentScreen = GameScreen.WELCOME },
                    modifier = Modifier.testTag("special_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = palette.wallColor
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Localization.getString("special_title", lang),
                    color = palette.wallColor,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Difficulty Preset Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpecialDifficulty.values().forEach { diff ->
                    val selected = viewModel.selectedSpecialDifficulty == diff
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) palette.accent else palette.cardBg.copy(alpha = 0.55f))
                            .border(
                                1.dp,
                                if (selected) palette.accent else palette.wallColor.copy(alpha = 0.25f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { viewModel.selectedSpecialDifficulty = diff }
                            .padding(vertical = 10.dp, horizontal = 4.dp)
                            .testTag("special_diff_${diff.dbValue}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Localization.getString(diff.labelKey, lang),
                            color = if (selected) (if (viewModel.isDarkTheme) Color.Black else Color.White) else palette.text,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Create random stage + Import Seed code actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.generateAndSaveRandomSpecialStage(lang, playImmediately = true) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("generate_special_stage_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = if (viewModel.isDarkTheme) Color.Black else Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.getString("generate_random_maze", lang),
                        color = if (viewModel.isDarkTheme) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { showImportDialog = true },
                    border = borderStroke(1.2.dp, palette.wallColor.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("import_seed_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.QrCode, contentDescription = null, tint = palette.wallColor, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = Localization.getString("import_seed", lang),
                        color = palette.wallColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = Localization.getString("special_section", lang),
                color = palette.wallColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            if (list.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = Localization.getString("no_special_mazes", lang),
                        color = palette.text.copy(alpha = 0.5f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(list) { stage ->
                        val shareCode = MazeMechanics.encodeShareCode(stage.gridSize, stage.seed)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("special_stage_card_${stage.id}"),
                            colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.48f)),
                            border = borderStroke(1.dp, palette.wallColor.copy(alpha = 0.18f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stage.name,
                                        color = palette.text,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = Localization.formatNumbers("${stage.gridSize}×${stage.gridSize} • $shareCode", lang),
                                        color = palette.text.copy(alpha = 0.6f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    // Best stars & time record badge
                                    if (stage.stars > 0 || stage.bestTimeMs > 0L) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                                for (s in 1..3) {
                                                    Icon(
                                                        imageVector = Icons.Default.Star,
                                                        contentDescription = null,
                                                        tint = if (s <= stage.stars) WarmGold else Color.Gray.copy(alpha = 0.3f),
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                }
                                            }
                                            if (stage.bestTimeMs > 0L) {
                                                val secStr = Localization.formatNumbers(String.format(Locale.US, "%.1fs", stage.bestTimeMs / 1000f), lang)
                                                Text(
                                                    text = Localization.getString("best_short", lang, secStr),
                                                    color = palette.accent,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(shareCode))
                                            viewModel.showFeedbackBanner(Localization.getString("seed_copied", lang, shareCode))
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("copy_seed_${stage.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = Localization.getString("copy_seed", lang),
                                            tint = palette.wallColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { viewModel.startSpecialStage(stage) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .background(palette.accent.copy(alpha = 0.15f), CircleShape)
                                            .testTag("play_special_${stage.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PlayArrow,
                                            contentDescription = "Play",
                                            tint = palette.accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    IconButton(
                                        onClick = { viewModel.deleteSpecialStage(stage.id) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .background(Color.Red.copy(alpha = 0.1f), CircleShape)
                                            .testTag("delete_special_${stage.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete",
                                            tint = Color.Red,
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
    }
}

/**
 * --- 5. COMPACT MINIMAP DRAWING CANVAS ---
 */
@Composable
fun MinimapCanvas(
    grid: Array<Array<MazeCell>>,
    playerX: Int,
    playerY: Int,
    exitX: Int,
    exitY: Int,
    palette: com.example.ui.theme.MazeTierPalette
) {
    val gridSize = grid.size
    Canvas(modifier = Modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val mapCellSize = min(this.size.width, this.size.height) / gridSize.toFloat()

        // Draw solid wall outlines
        grid.forEach { row ->
            row.forEach { cell ->
                val cx = cell.x * mapCellSize
                val cy = cell.y * mapCellSize

                if (cell.topWall) {
                    drawLine(palette.wallColor.copy(alpha = 0.4f), Offset(cx, cy), Offset(cx + mapCellSize, cy), 1f)
                }
                if (cell.bottomWall) {
                    drawLine(palette.wallColor.copy(alpha = 0.4f), Offset(cx, cy + mapCellSize), Offset(cx + mapCellSize, cy + mapCellSize), 1f)
                }
                if (cell.leftWall) {
                    drawLine(palette.wallColor.copy(alpha = 0.4f), Offset(cx, cy), Offset(cx, cy + mapCellSize), 1f)
                }
                if (cell.rightWall) {
                    drawLine(palette.wallColor.copy(alpha = 0.4f), Offset(cx + mapCellSize, cy), Offset(cx + mapCellSize, cy + mapCellSize), 1f)
                }
            }
        }

        // Draw exit marker on minimap
        if (exitX in 0 until gridSize && exitY in 0 until gridSize) {
            drawCircle(
                color = palette.exitColor,
                radius = max(3f, mapCellSize * 0.55f),
                center = Offset(
                    exitX * mapCellSize + mapCellSize / 2f,
                    exitY * mapCellSize + mapCellSize / 2f
                )
            )
        }

        // Draw player marker as glowing orb
        drawCircle(
            color = palette.playerColor,
            radius = max(3f, mapCellSize * 0.5f),
            center = Offset(
                playerX * mapCellSize + mapCellSize / 2f,
                playerY * mapCellSize + mapCellSize / 2f
            )
        )
    }
}

/**
 * --- 6. SMOOTH HYBRID ANALOG + D-PAD JOYSTICK CONTROLS ---
 * Features generous touch capture, diagonal hysteresis to avoid jitter,
 * live analog speed scaling (gentle = precise step, full push = fast glide),
 * instant knob tracking with bouncy release, and a glowing directional arc.
 */
@Composable
fun JoystickControls(
    viewModel: MazeViewModel,
    palette: com.example.ui.theme.MazeTierPalette,
    padSize: Dp = 160.dp
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var activeDirection by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var isPressed by remember { mutableStateOf(false) }
    var analogStrength by remember { mutableFloatStateOf(0f) }

    // Instant tracking while pressed, smooth bouncy snap-back on release
    val knobOffsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val knobScale by animateFloatAsState(
        targetValue = if (isPressed) 1.1f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "joystick_knob_scale"
    )

    val knobSize = (padSize * 0.28f).coerceIn(40.dp, 48.dp)
    val arrowBoxSize = (padSize * 0.34f).coerceAtLeast(48.dp)
    val arrowIconSize = (padSize * 0.22f).coerceIn(30.dp, 36.dp)
    val touchPaddingH = 16.dp
    val touchPaddingV = 6.dp

    // Clear active state automatically if gameplay pauses, completes, or runs out of moves
    val gameplayBlocked = viewModel.isPaused || viewModel.levelCompleted || viewModel.isOutOfMoves
    LaunchedEffect(gameplayBlocked) {
        if (gameplayBlocked) {
            activeDirection = null
            isPressed = false
            analogStrength = 0f
            knobOffsetAnim.animateTo(
                Offset.Zero,
                spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    // Generous outer hit zone catches slightly off-center thumb presses effortlessly
    Box(
        modifier = Modifier
            .size(width = padSize + touchPaddingH * 2, height = padSize + touchPaddingV * 2)
            .pointerInput(padSize, viewModel.hapticEnabled) {
                val entryDeadzonePx = with(density) { 10.dp.toPx() }
                val dragDeadzonePx = with(density) { 14.dp.toPx() }
                val knobRadiusPx = with(density) { (knobSize / 2).toPx() }
                val rimPaddingPx = with(density) { 6.dp.toPx() }
                val visualPadRadiusPx = with(density) { (padSize / 2).toPx() }

                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (viewModel.isPaused || viewModel.levelCompleted || viewModel.isOutOfMoves) return@awaitEachGesture
                        down.consume()

                        val center = Offset(size.width / 2f, size.height / 2f)
                        val maxTravel = (visualPadRadiusPx - knobRadiusPx - rimPaddingPx).coerceAtLeast(18f)

                        fun resolveDir(delta: Offset, prevDir: Pair<Int, Int>?): Pair<Int, Int>? {
                            val dist = hypot(delta.x, delta.y)
                            val threshold = if (prevDir == null) entryDeadzonePx else dragDeadzonePx
                            if (dist < threshold) return null

                            val ax = abs(delta.x)
                            val ay = abs(delta.y)
                            // Diagonal hysteresis: favor keeping the current axis near 45° to stop jitter
                            val hysteresis = 1.2f
                            return when {
                                prevDir != null && prevDir.first != 0 -> {
                                    if (ay > ax * hysteresis) {
                                        if (delta.y > 0f) 0 to 1 else 0 to -1
                                    } else {
                                        if (delta.x > 0f) 1 to 0 else -1 to 0
                                    }
                                }
                                prevDir != null && prevDir.second != 0 -> {
                                    if (ax > ay * hysteresis) {
                                        if (delta.x > 0f) 1 to 0 else -1 to 0
                                    } else {
                                        if (delta.y > 0f) 0 to 1 else 0 to -1
                                    }
                                }
                                ax > ay -> if (delta.x > 0f) 1 to 0 else -1 to 0
                                else -> if (delta.y > 0f) 0 to 1 else 0 to -1
                            }
                        }

                        fun computeStrength(delta: Offset): Float {
                            val dist = hypot(delta.x, delta.y)
                            if (dist <= entryDeadzonePx) return 0f
                            return ((dist - entryDeadzonePx) / (maxTravel - entryDeadzonePx).coerceAtLeast(1f))
                                .coerceIn(0f, 1f)
                        }

                        fun clampOffset(delta: Offset): Offset {
                            val dist = hypot(delta.x, delta.y)
                            return if (dist <= maxTravel || dist == 0f) {
                                delta
                            } else {
                                val ratio = maxTravel / dist
                                Offset(delta.x * ratio, delta.y * ratio)
                            }
                        }

                        val initialDelta = down.position - center
                        var currentDir = resolveDir(initialDelta, null)
                        var currentStrength = computeStrength(initialDelta)
                        isPressed = true
                        activeDirection = currentDir
                        analogStrength = currentStrength
                        launch { knobOffsetAnim.snapTo(clampOffset(initialDelta)) }

                        if (currentDir != null && viewModel.hapticEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        var repeatJob: Job? = null
                        fun restartRepeat(dir: Pair<Int, Int>?) {
                            repeatJob?.cancel()
                            repeatJob = null
                            if (dir != null) {
                                repeatJob = launch {
                                    viewModel.movePlayer(dir.first, dir.second)
                                    // Proportional hold delay: gentle nudge = deliberate step, full push = quick glide
                                    val initialDelay = (165L - (currentStrength * 60f).toLong()).coerceIn(105L, 165L)
                                    delay(initialDelay)
                                    while (!viewModel.isPaused && !viewModel.levelCompleted && !viewModel.isOutOfMoves) {
                                        viewModel.movePlayer(dir.first, dir.second)
                                        val repeatDelay = (112L - (currentStrength * 56f).toLong()).coerceIn(56L, 112L)
                                        delay(repeatDelay)
                                    }
                                }
                            }
                        }
                        restartRepeat(currentDir)

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pointer = event.changes.firstOrNull { it.id == down.id }
                                if (pointer == null || !pointer.pressed) {
                                    break
                                }
                                if (viewModel.isPaused || viewModel.levelCompleted || viewModel.isOutOfMoves) {
                                    break
                                }
                                pointer.consume()
                                val delta = pointer.position - center
                                currentStrength = computeStrength(delta)
                                analogStrength = currentStrength
                                launch { knobOffsetAnim.snapTo(clampOffset(delta)) }

                                val nextDir = resolveDir(delta, currentDir)
                                if (nextDir != currentDir) {
                                    currentDir = nextDir
                                    activeDirection = nextDir
                                    if (nextDir != null && viewModel.hapticEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    restartRepeat(nextDir)
                                }
                            }
                        } finally {
                            repeatJob?.cancel()
                            isPressed = false
                            activeDirection = null
                            analogStrength = 0f
                            scope.launch {
                                knobOffsetAnim.animateTo(
                                    targetValue = Offset.Zero,
                                    animationSpec = spring(
                                        dampingRatio = 0.62f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Visual Joystick Pad Circle
        Box(
            modifier = Modifier
                .size(padSize)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            palette.cardBg.copy(alpha = 0.92f),
                            palette.bgStart.copy(alpha = 0.85f)
                        )
                    )
                )
                .border(
                    width = if (activeDirection != null) 2.5.dp else 1.8.dp,
                    color = if (activeDirection != null) {
                        palette.accent.copy(alpha = 0.55f + 0.35f * analogStrength)
                    } else {
                        palette.wallColor.copy(alpha = 0.35f)
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            // Subtle guide rings, crosshairs, and bright rim direction arc visible even under the thumb
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = min(size.width, size.height) / 2f
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Inner precision guide ring
                drawCircle(
                    color = palette.wallColor.copy(alpha = 0.14f),
                    radius = r * 0.42f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5f)
                )
                // Crosshair axis guides
                drawLine(
                    color = palette.wallColor.copy(alpha = 0.12f),
                    start = Offset(cx, r * 0.18f),
                    end = Offset(cx, size.height - r * 0.18f),
                    strokeWidth = 1.5f
                )
                drawLine(
                    color = palette.wallColor.copy(alpha = 0.12f),
                    start = Offset(r * 0.18f, cy),
                    end = Offset(size.width - r * 0.18f, cy),
                    strokeWidth = 1.5f
                )

                // Illuminated rim direction arc showing active direction + analog push intensity
                val dir = activeDirection
                if (dir != null) {
                    val startAngle = when (dir) {
                        0 to -1 -> 225f
                        1 to 0 -> 315f
                        0 to 1 -> 45f
                        else -> 135f
                    }
                    val arcInset = r * 0.08f
                    val arcStroke = (4f + 4f * analogStrength) * density.density
                    drawArc(
                        color = palette.accent.copy(alpha = 0.25f + 0.35f * analogStrength),
                        startAngle = startAngle,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(arcInset, arcInset),
                        size = Size(size.width - arcInset * 2f, size.height - arcInset * 2f),
                        style = Stroke(width = arcStroke * 0.9f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = palette.accent.copy(alpha = 0.65f + 0.35f * analogStrength),
                        startAngle = startAngle + 10f,
                        sweepAngle = 70f,
                        useCenter = false,
                        topLeft = Offset(arcInset, arcInset),
                        size = Size(size.width - arcInset * 2f, size.height - arcInset * 2f),
                        style = Stroke(width = arcStroke * 0.42f, cap = StrokeCap.Round)
                    )
                }
            }

            // D-Pad Arrows with glowing active pill + gentle scale pop
            JoystickArrowBadge(
                icon = Icons.Default.KeyboardArrowUp,
                contentDescription = "Up",
                isActive = activeDirection == 0 to -1,
                palette = palette,
                boxSize = arrowBoxSize,
                iconSize = arrowIconSize,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .semantics { onClick { viewModel.movePlayer(0, -1); true } }
                    .testTag("joystick_up")
            )

            JoystickArrowBadge(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Right",
                isActive = activeDirection == 1 to 0,
                palette = palette,
                boxSize = arrowBoxSize,
                iconSize = arrowIconSize,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .semantics { onClick { viewModel.movePlayer(1, 0); true } }
                    .testTag("joystick_right")
            )

            JoystickArrowBadge(
                icon = Icons.Default.KeyboardArrowDown,
                contentDescription = "Down",
                isActive = activeDirection == 0 to 1,
                palette = palette,
                boxSize = arrowBoxSize,
                iconSize = arrowIconSize,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .semantics { onClick { viewModel.movePlayer(0, 1); true } }
                    .testTag("joystick_down")
            )

            JoystickArrowBadge(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "Left",
                isActive = activeDirection == -1 to 0,
                palette = palette,
                boxSize = arrowBoxSize,
                iconSize = arrowIconSize,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .semantics { onClick { viewModel.movePlayer(-1, 0); true } }
                    .testTag("joystick_left")
            )

            // Responsive Thumbstick Knob with tactile center grip dot
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            knobOffsetAnim.value.x.roundToInt(),
                            knobOffsetAnim.value.y.roundToInt()
                        )
                    }
                    .scale(knobScale)
                    .size(knobSize)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = if (isPressed) {
                                listOf(
                                    palette.accent.copy(alpha = 0.7f),
                                    palette.accent.copy(alpha = 0.35f)
                                )
                            } else {
                                listOf(
                                    palette.accent.copy(alpha = 0.38f),
                                    palette.accent.copy(alpha = 0.18f)
                                )
                            }
                        )
                    )
                    .border(
                        width = if (isPressed) 2.5.dp else 2.dp,
                        color = palette.accent,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPressed) Color.White.copy(alpha = 0.92f)
                            else palette.accent.copy(alpha = 0.7f)
                        )
                )
            }
        }
    }
}

@Composable
private fun JoystickArrowBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean,
    palette: com.example.ui.theme.MazeTierPalette,
    boxSize: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    val arrowScale by animateFloatAsState(
        targetValue = if (isActive) 1.2f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "arrow_scale_$contentDescription"
    )
    Box(
        modifier = modifier.size(boxSize),
        contentAlignment = Alignment.Center
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .size(iconSize + 8.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.22f))
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) palette.accent else palette.wallColor.copy(alpha = 0.75f),
            modifier = Modifier
                .size(iconSize)
                .scale(arrowScale)
        )
    }
}


/**
 * --- 7. CELEBRATORY LEVEL COMPLETE MODAL ---
 */
@Composable
fun LevelCompleteView(viewModel: MazeViewModel, palette: com.example.ui.theme.MazeTierPalette) {
    val lang = viewModel.currentLanguage

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = true
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .border(2.dp, palette.wallColor, RoundedCornerShape(20.dp))
                .testTag("level_complete_dialog"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = palette.cardBg)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Complete Banner
                Text(
                    text = Localization.getString("level_completed", lang, viewModel.currentLevel),
                    color = palette.wallColor,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Stars display (with animated scales)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 1..3) {
                        val isEarned = i <= viewModel.starsEarned
                        val scale = remember { Animatable(0f) }

                        LaunchedEffect(Unit) {
                            delay(i * 150L)
                            scale.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = if (isEarned) WarmGold else Color.Gray.copy(alpha = 0.3f),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("earned_star_$i")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Score Details Row: Time Taken, best record
                val displaySec = (viewModel.completionTimeMs / 1000f)
                val displaySecStr = Localization.formatNumbers(String.format(Locale.US, "%.1f", displaySec), lang)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = palette.accent.copy(alpha = 0.08f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    val progress = viewModel.levelProgressList.value.find { it.level == viewModel.currentLevel }
                    val savedHighScore = progress?.highScore ?: 0
                    val savedBestSteps = progress?.bestSteps ?: 0

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = Localization.getString("time_taken", lang), color = palette.text.copy(alpha = 0.7f), fontSize = 14.sp)
                            Text(text = "$displaySecStr s", color = palette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }

                        // Steps Taken
                        val stepsStr = Localization.formatNumbers(viewModel.stepsTaken.toString(), lang)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = Localization.getString("steps_taken", lang), color = palette.text.copy(alpha = 0.7f), fontSize = 14.sp)
                            Text(text = stepsStr, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }

                        // Current Score (Highlighted with primary accent color)
                        val scoreStr = Localization.formatNumbers(viewModel.currentScore.toString(), lang)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = Localization.getString("score", lang), color = palette.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(text = scoreStr, color = palette.accent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            thickness = 0.5.dp,
                            color = palette.wallColor.copy(alpha = 0.15f)
                        )

                        // High Score
                        val finalHighScore = maxOf(savedHighScore, viewModel.currentScore)
                        val highScoreStr = Localization.formatNumbers(finalHighScore.toString(), lang)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = Localization.getString("high_score", lang), color = palette.text.copy(alpha = 0.7f), fontSize = 14.sp)
                            Text(text = highScoreStr, color = palette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }

                        if (viewModel.isTimeTrialMode) {
                            val finalEntries = viewModel.getLeaderboardEntries(viewModel.completionTimeMs)
                            val finalRank = finalEntries.find { it.isUser }?.rank ?: 5
                            val finalRankStr = when (finalRank) {
                                1 -> Localization.getString("rank_1", lang)
                                2 -> Localization.getString("rank_2", lang)
                                3 -> Localization.getString("rank_3", lang)
                                4 -> Localization.getString("rank_4", lang)
                                else -> Localization.getString("rank_5", lang)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = Localization.getString("rank", lang), color = palette.text.copy(alpha = 0.7f), fontSize = 14.sp)
                                Text(
                                    text = finalRankStr,
                                    color = if (finalRank == 1) palette.accent else palette.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }

                        val pbTimeMs = viewModel.levelProgressList.value.find { it.level == viewModel.currentLevel }?.bestTimeMs ?: 0L
                        if (pbTimeMs > 0L) {
                            val pbSec = pbTimeMs / 1000f
                            val pbSecStr = Localization.formatNumbers(String.format(Locale.US, "%.1f", pbSec), lang)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = Localization.getString("best_time", lang), color = palette.text.copy(alpha = 0.7f), fontSize = 14.sp)
                                Text(text = "$pbSecStr s", color = palette.text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Action controls
                Button(
                    onClick = { viewModel.startLevel(viewModel.currentLevel + 1) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("next_level_action"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = if (viewModel.isDarkTheme) Color.Black else Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = Localization.getString("next_level", lang),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (viewModel.isDarkTheme) Color.Black else Color.White
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.startLevel(viewModel.currentLevel) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.wallColor),
                        border = borderStroke(1.dp, palette.wallColor.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("try_again_action"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(text = Localization.getString("try_again", lang), fontSize = 13.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.currentScreen = GameScreen.LEVEL_SELECT
                            viewModel.levelCompleted = false
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.wallColor),
                        border = borderStroke(1.dp, palette.wallColor.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("back_to_menu_action"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(text = Localization.getString("level_menu", lang), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * Clean helper function to map border stroke configurations.
 */
private fun borderStroke(width: androidx.compose.ui.unit.Dp, color: Color) =
    androidx.compose.foundation.BorderStroke(width, color)

@Composable
fun LeaderboardOverlay(
    viewModel: MazeViewModel,
    palette: com.example.ui.theme.MazeTierPalette,
    modifier: Modifier = Modifier
) {
    val lang = viewModel.currentLanguage
    var isExpanded by remember { mutableStateOf(false) }

    val activeTimeMs = viewModel.gameTimeTicks * 100L
    val entries = viewModel.getLeaderboardEntries(activeTimeMs)
    val userEntry = entries.find { it.isUser }
    val userRank = userEntry?.rank ?: 1

    val rankStr = when (userRank) {
        1 -> Localization.getString("rank_1", lang)
        2 -> Localization.getString("rank_2", lang)
        3 -> Localization.getString("rank_3", lang)
        4 -> Localization.getString("rank_4", lang)
        else -> Localization.getString("rank_5", lang)
    }

    Box(modifier = modifier) {
        if (!isExpanded) {
            // Collapsed: Pulsing glassmorphic mini-pill button
            Card(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { isExpanded = true }
                    .testTag("leaderboard_pill"),
                colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.85f)),
                border = androidx.compose.foundation.BorderStroke(1.2.dp, palette.accent.copy(alpha = 0.6f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Leaderboard",
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = rankStr,
                        color = palette.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            // Expanded: Exquisite slide-out glassmorphic panel
            Card(
                modifier = Modifier
                    .width(180.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = false) {} // Consume clicks to prevent background swipe
                    .testTag("leaderboard_expanded_card"),
                colors = CardDefaults.cardColors(containerColor = palette.cardBg.copy(alpha = 0.92f)),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, palette.wallColor.copy(alpha = 0.4f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Header Row with collapse arrow
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = Localization.getString("leaderboard", lang),
                                color = palette.wallColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { isExpanded = false },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Collapse",
                                tint = palette.text.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Divider line
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(palette.wallColor.copy(alpha = 0.2f))
                    )

                    // Ranking rows
                    entries.take(5).forEach { entry ->
                        val displaySec = (entry.timeMs / 1000f)
                        val displaySecStr = Localization.formatNumbers(String.format(Locale.US, "%.1f", displaySec), lang)

                        val isUser = entry.isUser
                        val entryBg = if (isUser) palette.accent.copy(alpha = 0.15f) else Color.Transparent
                        val entryBorderColor = if (isUser) palette.accent.copy(alpha = 0.4f) else Color.Transparent

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(entryBg, RoundedCornerShape(8.dp))
                                .border(
                                    if (isUser) 1.dp else 0.dp,
                                    entryBorderColor,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${entry.rank}.",
                                    color = if (isUser) palette.accent else palette.text.copy(alpha = 0.6f),
                                    fontWeight = if (isUser) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = if (entry.isPersonalBest) Localization.getString("personal_best", lang) else if (isUser) Localization.getString("you_label", lang) else entry.name,
                                    color = if (isUser) palette.accent else palette.text,
                                    fontWeight = if (isUser) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${displaySecStr}s",
                                color = if (isUser) palette.accent else palette.text.copy(alpha = 0.8f),
                                fontWeight = if (isUser) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
