package com.example.ui.maze

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.CenterFocusStrong
import com.example.data.MazeCell
import com.example.ui.theme.MazeTierPalette
import com.example.util.DifficultyCurve
import com.example.util.MazePortalPair
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * High-performance, Canvas-based Maze Renderer.
 * Draws custom neon glowing walls, entrance/exit, particles, fading trails,
 * and implements a camera tracking mechanism with manual pinch-zoom and drag/pan overrides.
 */
@Composable
fun MazeCanvas(
    grid: Array<Array<MazeCell>>,
    playerX: Int,
    playerY: Int,
    exitX: Int,
    exitY: Int,
    trail: List<Pair<Int, Int>>,
    palette: MazeTierPalette,
    particles: List<Particle>,
    controlScheme: ControlScheme = ControlScheme.SWIPE,
    onSwipeMove: (dx: Int, dy: Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    level: Int = 1,
    tier: Int = DifficultyCurve.getTier(level),
    ballStyle: BallStyle = BallStyle.CLASSIC,
    trailColorStyle: TrailColorStyle = TrailColorStyle.MATCH_THEME,
    hasFog: Boolean = false,
    fogRadiusCells: Float = 2.8f,
    uncollectedKeys: List<Pair<Int, Int>> = emptyList(),
    portalPairs: List<MazePortalPair> = emptyList(),
    hintPath: List<Pair<Int, Int>> = emptyList(),
    isExitUnlocked: Boolean = true,
    isDarkTheme: Boolean = true
) {
    val gridSize = grid.size
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 26.dp.toPx() } }

    // Smooth physics-based interpolation of player coordinates (spring glide)
    val animPlayerX by animateFloatAsState(
        targetValue = playerX.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "playerX"
    )
    val animPlayerY by animateFloatAsState(
        targetValue = playerY.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "playerY"
    )

    // Pulse animation for the glowing Exit portal
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    // Cached drawing objects to avoid per-frame allocations
    val shadowPaint = remember { Paint().asFrameworkPaint() }
    val reusableKeyPath = remember { Path() }
    val reusableHintPath = remember { Path() }
    val reusableStarPath = remember { Path() }

    // Manual Pan and Zoom Gesture Configuration
    var scale by remember { mutableStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    // Auto-adjust scale (zoom) consistently without abrupt shrinking on medium grids.
    // baseCellSizePx already fits the entire grid in the viewport at scale = 1.0f.
    // For very large grids (>21), zoom in smoothly so corridors stay crisp and readable.
    val autoBaseScale = remember(gridSize) {
        when {
            gridSize <= 21 -> 1.0f
            gridSize <= 35 -> 1.35f
            gridSize <= 55 -> 1.85f
            else -> 2.4f
        }
    }

    // Reset offsets when a level changes
    LaunchedEffect(grid) {
        scale = autoBaseScale
        panOffset = Offset.Zero
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(grid, controlScheme, swipeThresholdPx) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var accumulatedDrag = Offset.Zero
                    var isMultiTouchGesture = false

                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }

                        if (pressedCount >= 2) {
                            isMultiTouchGesture = true
                            accumulatedDrag = Offset.Zero
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                scale = (scale * zoomChange).coerceIn(0.5f, 3.5f)
                                val limitX = containerSize.width * 0.45f
                                val limitY = containerSize.height * 0.45f
                                panOffset = Offset(
                                    (panOffset.x + panChange.x).coerceIn(-limitX, limitX),
                                    (panOffset.y + panChange.y).coerceIn(-limitY, limitY)
                                )
                            }
                            event.changes.forEach { it.consume() }
                        } else if (!isMultiTouchGesture && pressedCount == 1) {
                            val change = event.changes.firstOrNull { it.pressed }
                            if (change != null) {
                                val delta = change.positionChange()
                                if (delta != Offset.Zero) {
                                    change.consume()
                                    accumulatedDrag += delta
                                    if (abs(accumulatedDrag.x) >= swipeThresholdPx || abs(accumulatedDrag.y) >= swipeThresholdPx) {
                                        if (abs(accumulatedDrag.x) > abs(accumulatedDrag.y)) {
                                            if (accumulatedDrag.x > 0) onSwipeMove(1, 0)
                                            else onSwipeMove(-1, 0)
                                        } else {
                                            if (accumulatedDrag.y > 0) onSwipeMove(0, 1)
                                            else onSwipeMove(0, -1)
                                        }
                                        accumulatedDrag = Offset.Zero
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasWidth = this.size.width
            val canvasHeight = this.size.height
            if (canvasWidth <= 0f || canvasHeight <= 0f) return@Canvas
            val centerOffset = Offset(canvasWidth / 2f, canvasHeight / 2f)

            // Let each cell size be dynamically adjusted to fit
            val baseCellSizePx = min(canvasWidth, canvasHeight) / max(gridSize + 2, 8).toFloat()
            val cellSize = max(1f, baseCellSizePx * scale)

            // Auto-centering mechanism: centers the viewport on the player orb
            // If the user has dragged (panOffset != Zero), respect their manual panning
            val playerTargetCenterX = animPlayerX * cellSize + (cellSize / 2)
            val playerTargetCenterY = animPlayerY * cellSize + (cellSize / 2)

            val cameraX = centerOffset.x - playerTargetCenterX + panOffset.x
            val cameraY = centerOffset.y - playerTargetCenterY + panOffset.y

            // --- 1. DRAW VISITED CELLS TRAIL ---
            val resolvedTrailColor = trailColorStyle.color ?: palette.trailColor
            trail.forEach { (tx, ty) ->
                val rx = tx * cellSize + cameraX
                val ry = ty * cellSize + cameraY
                // Soft glow of breadcrumbs
                drawRect(
                    color = resolvedTrailColor,
                    topLeft = Offset(rx + cellSize * 0.15f, ry + cellSize * 0.15f),
                    size = Size(cellSize * 0.7f, cellSize * 0.7f)
                )
            }

            // --- 2. DRAW TELEPORT PORTALS ---
            portalPairs.forEach { pair ->
                val portalColor = if (pair.colorIndex == 0) Color(0xFF06B6D4) else Color(0xFFD946EF)
                listOf(pair.pointA, pair.pointB).forEach { (pxCell, pyCell) ->
                    val pcx = pxCell * cellSize + cameraX + cellSize / 2f
                    val pcy = pyCell * cellSize + cameraY + cellSize / 2f
                    val outerR = cellSize * 0.38f * (0.92f + 0.10f * pulseScale)
                    drawCircle(
                        color = portalColor.copy(alpha = 0.22f),
                        radius = outerR * 1.2f,
                        center = Offset(pcx, pcy)
                    )
                    drawCircle(
                        color = portalColor,
                        radius = outerR,
                        center = Offset(pcx, pcy),
                        style = Stroke(width = max(2f, cellSize * 0.08f))
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.85f),
                        radius = outerR * 0.35f,
                        center = Offset(pcx, pcy)
                    )
                }
            }

            // --- 2.5. DRAW COLLECTIBLE KEYS ---
            uncollectedKeys.forEach { (kx, ky) ->
                val kcx = kx * cellSize + cameraX + cellSize / 2f
                val kcy = ky * cellSize + cameraY + cellSize / 2f
                val keyR = cellSize * 0.28f * (0.95f + 0.08f * pulseScale)
                // Soft golden halo
                drawCircle(
                    color = Color(0xFFFBBF24).copy(alpha = 0.25f),
                    radius = keyR * 1.65f,
                    center = Offset(kcx, kcy)
                )
                // Glowing diamond key emblem
                reusableKeyPath.reset()
                reusableKeyPath.apply {
                    moveTo(kcx, kcy - keyR)
                    lineTo(kcx + keyR * 0.85f, kcy)
                    lineTo(kcx, kcy + keyR)
                    lineTo(kcx - keyR * 0.85f, kcy)
                    close()
                }
                drawPath(reusableKeyPath, color = Color(0xFFF59E0B))
                drawPath(reusableKeyPath, color = Color.White.copy(alpha = 0.9f), style = Stroke(width = max(1.5f, cellSize * 0.05f)))
                drawCircle(
                    color = Color(0xFFFEF3C7),
                    radius = keyR * 0.28f,
                    center = Offset(kcx, kcy)
                )
            }

            // --- 2.6. DRAW PULSING EXIT PORTAL / DOORWAY BEACON ---
            if (exitX in 0 until gridSize && exitY in 0 until gridSize) {
                val exCell = grid[exitX][exitY]
                val ecx = exitX * cellSize + cameraX
                val ecy = exitY * cellSize + cameraY
                val eCenter = Offset(ecx + cellSize / 2f, ecy + cellSize / 2f)
                val beaconColor = if (isExitUnlocked) palette.exitColor else Color(0xFFF59E0B)
                val beaconRadius = cellSize * 0.34f * (0.9f + 0.14f * pulseScale)
                drawCircle(
                    color = beaconColor.copy(alpha = if (isExitUnlocked) 0.26f else 0.16f),
                    radius = beaconRadius * 1.55f,
                    center = eCenter
                )
                drawCircle(
                    color = beaconColor,
                    radius = beaconRadius,
                    center = eCenter,
                    style = Stroke(width = max(2f, cellSize * 0.08f))
                )
                if (isExitUnlocked) {
                    drawCircle(
                        color = beaconColor.copy(alpha = 0.85f),
                        radius = beaconRadius * 0.42f,
                        center = eCenter
                    )
                }
                // Highlight the open outer doorway edge when unlocked
                if (isExitUnlocked) {
                    val doorStroke = max(3f, cellSize * 0.16f)
                    when {
                        !exCell.bottomWall && exitY == gridSize - 1 ->
                            drawLine(beaconColor, Offset(ecx, ecy + cellSize), Offset(ecx + cellSize, ecy + cellSize), strokeWidth = doorStroke, cap = StrokeCap.Round)
                        !exCell.topWall && exitY == 0 ->
                            drawLine(beaconColor, Offset(ecx, ecy), Offset(ecx + cellSize, ecy), strokeWidth = doorStroke, cap = StrokeCap.Round)
                        !exCell.rightWall && exitX == gridSize - 1 ->
                            drawLine(beaconColor, Offset(ecx + cellSize, ecy), Offset(ecx + cellSize, ecy + cellSize), strokeWidth = doorStroke, cap = StrokeCap.Round)
                        !exCell.leftWall && exitX == 0 ->
                            drawLine(beaconColor, Offset(ecx, ecy), Offset(ecx, ecy + cellSize), strokeWidth = doorStroke, cap = StrokeCap.Round)
                    }
                }
            }

            // --- 2.75. DRAW ACTIVE HINT PATH ---
            if (hintPath.size >= 2) {
                reusableHintPath.reset()
                hintPath.forEachIndexed { idx, (hx, hy) ->
                    val pxH = hx * cellSize + cameraX + cellSize / 2f
                    val pyH = hy * cellSize + cameraY + cellSize / 2f
                    if (idx == 0) reusableHintPath.moveTo(pxH, pyH) else reusableHintPath.lineTo(pxH, pyH)
                }
                drawPath(
                    path = reusableHintPath,
                    color = Color(0xFF38BDF8).copy(alpha = 0.35f + 0.25f * pulseScale.coerceIn(0f, 1f)),
                    style = Stroke(
                        width = max(3f, cellSize * 0.22f),
                        cap = StrokeCap.Round
                    )
                )
                drawPath(
                    path = reusableHintPath,
                    color = Color(0xFFE0F2FE).copy(alpha = 0.95f),
                    style = Stroke(
                        width = max(1.5f, cellSize * 0.08f),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(max(2f, cellSize * 0.25f), max(2f, cellSize * 0.18f)),
                            0f
                        )
                    )
                )
            }

            // --- 3. DRAW MAZE WALLS (DEDUPLICATED + PREMIUM GLOW EFFECT) ---
            val wallStrokeWidth = max(2f, cellSize * 0.10f)
            val glowWidth = wallStrokeWidth * 2.8f
            val tier2Dash = if (tier == 2) {
                PathEffect.dashPathEffect(
                    floatArrayOf(max(2f, wallStrokeWidth * 3f), max(2f, wallStrokeWidth * 1.5f)),
                    0f
                )
            } else null

            for (x in 0 until gridSize) {
                val col = grid[x]
                for (y in 0 until col.size) {
                    val cell = col[y]
                    val cx = cell.x * cellSize + cameraX
                    val cy = cell.y * cellSize + cameraY

                    if (cell.topWall && (y == 0 || !col[y - 1].bottomWall)) {
                        drawMazeWall(cx, cy, cx + cellSize, cy, wallStrokeWidth, glowWidth, palette.wallColor, palette.wallGlowColor, tier, tier2Dash)
                    }
                    if (cell.bottomWall) {
                        drawMazeWall(cx, cy + cellSize, cx + cellSize, cy + cellSize, wallStrokeWidth, glowWidth, palette.wallColor, palette.wallGlowColor, tier, tier2Dash)
                    }
                    if (cell.leftWall && (x == 0 || !grid[x - 1][y].rightWall)) {
                        drawMazeWall(cx, cy, cx, cy + cellSize, wallStrokeWidth, glowWidth, palette.wallColor, palette.wallGlowColor, tier, tier2Dash)
                    }
                    if (cell.rightWall) {
                        drawMazeWall(cx + cellSize, cy, cx + cellSize, cy + cellSize, wallStrokeWidth, glowWidth, palette.wallColor, palette.wallGlowColor, tier, tier2Dash)
                    }
                }
            }

            // --- 3.5. DRAW LOCKED EXIT GATE BARRIER (when keys are still missing) ---
            if (!isExitUnlocked && exitX in 0 until gridSize && exitY in 0 until gridSize) {
                val exCell = grid[exitX][exitY]
                val ecx = exitX * cellSize + cameraX
                val ecy = exitY * cellSize + cameraY
                val gateColor = Color(0xFFF59E0B)
                val gateGlow = gateColor.copy(alpha = 0.45f)
                when {
                    !exCell.bottomWall && exitY == gridSize - 1 ->
                        drawMazeWall(ecx, ecy + cellSize, ecx + cellSize, ecy + cellSize, wallStrokeWidth * 1.3f, glowWidth, gateColor, gateGlow, 4, null)
                    !exCell.topWall && exitY == 0 ->
                        drawMazeWall(ecx, ecy, ecx + cellSize, ecy, wallStrokeWidth * 1.3f, glowWidth, gateColor, gateGlow, 4, null)
                    !exCell.rightWall && exitX == gridSize - 1 ->
                        drawMazeWall(ecx + cellSize, ecy, ecx + cellSize, ecy + cellSize, wallStrokeWidth * 1.3f, glowWidth, gateColor, gateGlow, 4, null)
                    !exCell.leftWall && exitX == 0 ->
                        drawMazeWall(ecx, ecy, ecx, ecy + cellSize, wallStrokeWidth * 1.3f, glowWidth, gateColor, gateGlow, 4, null)
                }
            }

            // --- 4. DRAW PLAYER ORB WITH LIGHT FLARE ---
            val px = animPlayerX * cellSize + cameraX + (cellSize / 2f)
            val py = animPlayerY * cellSize + cameraY + (cellSize / 2f)
            val playerCenter = Offset(px, py)
            val playerRadius = cellSize * 0.35f

            val pColor = palette.playerColor.toArgb()
            val baseColor = palette.playerColor

            when (ballStyle) {
                BallStyle.CLASSIC -> {
                    drawIntoCanvas { canvas ->
                        shadowPaint.color = pColor
                        shadowPaint.setShadowLayer(cellSize * 0.5f, 0f, 0f, pColor)
                        canvas.nativeCanvas.drawCircle(px, py, playerRadius, shadowPaint)
                    }
                }
                BallStyle.CYBER_RING -> {
                    drawCircle(
                        color = baseColor,
                        radius = playerRadius,
                        center = playerCenter,
                        style = Stroke(width = playerRadius * 0.3f)
                    )
                    drawCircle(
                        color = baseColor,
                        radius = playerRadius * 0.35f,
                        center = playerCenter
                    )
                }
                BallStyle.PLASMA_ORB -> {
                    for (i in 1..4) {
                        drawCircle(
                            color = baseColor.copy(alpha = 0.22f * i),
                            radius = playerRadius * (1.1f - i * 0.2f),
                            center = playerCenter
                        )
                    }
                    drawCircle(
                        color = Color.White,
                        radius = playerRadius * 0.25f,
                        center = playerCenter
                    )
                }
                BallStyle.PULSING_STAR -> {
                    val r = playerRadius * (0.94f + 0.14f * pulseScale)
                    reusableStarPath.reset()
                    reusableStarPath.apply {
                        moveTo(px, py - r)
                        quadraticTo(px, py, px + r, py)
                        quadraticTo(px, py, px, py + r)
                        quadraticTo(px, py, px - r, py)
                        quadraticTo(px, py, px, py - r)
                        close()
                    }
                    drawPath(reusableStarPath, color = baseColor)
                    drawCircle(
                        color = Color.White,
                        radius = playerRadius * 0.25f,
                        center = playerCenter
                    )
                }
            }

            // --- 5. CELEBRATORY COMPLETION PARTICLES ---
            if (particles.isNotEmpty()) {
                particles.forEach { p ->
                    val pCanvasX = p.x * cellSize + cameraX
                    val pCanvasY = p.y * cellSize + cameraY
                    val particleColor = when (p.colorType) {
                        1 -> palette.accent.copy(alpha = p.alpha)
                        2 -> Color.White.copy(alpha = p.alpha)
                        else -> palette.playerColor.copy(alpha = p.alpha)
                    }
                    drawCircle(
                        color = particleColor,
                        radius = p.size * scale,
                        center = Offset(pCanvasX, pCanvasY)
                    )
                }
            }

            // --- 6. FOG OF WAR / FLASHLIGHT OVERLAY (Level 10+) ---
            if (hasFog) {
                val hintBoost = if (hintPath.isNotEmpty()) 1.65f else 0f
                val lightRadius = (fogRadiusCells + hintBoost) * cellSize
                val fogBaseColor = if (isDarkTheme) Color(0xFF020408) else Color(0xFF0F172A)
                val fogBrush = Brush.radialGradient(
                    0.0f to Color.Transparent,
                    0.52f to fogBaseColor.copy(alpha = 0.08f),
                    0.82f to fogBaseColor.copy(alpha = 0.72f),
                    1.0f to fogBaseColor.copy(alpha = 0.94f),
                    center = playerCenter,
                    radius = max(16f, max(cellSize * 1.8f, lightRadius))
                )
                drawRect(
                    brush = fogBrush,
                    topLeft = Offset.Zero,
                    size = Size(canvasWidth, canvasHeight)
                )
            }
        }

        // Floating Zoom Controls Overlay on the middle-right edge of the maze
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .background(palette.cardBg.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
                .border(1.2.dp, palette.wallColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IconButton(
                onClick = { scale = (scale + 0.15f).coerceIn(0.5f, 3.5f) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Zoom In",
                    tint = palette.wallColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = {
                    scale = autoBaseScale
                    panOffset = Offset.Zero
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CenterFocusStrong,
                    contentDescription = "Reset Zoom",
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = { scale = (scale - 0.15f).coerceIn(0.5f, 3.5f) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Remove,
                    contentDescription = "Zoom Out",
                    tint = palette.wallColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Extension function to draw a line segment with dual-pass bloom glow and tier-based procedural textures.
 */
private fun DrawScope.drawMazeWall(
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
    strokeWidth: Float,
    glowWidth: Float,
    coreColor: Color,
    glowColor: Color,
    tier: Int,
    tier2DashEffect: PathEffect?
) {
    // Pass 1: Draw Thick semi-transparent glow path (all tiers get gorgeous glow)
    drawLine(
        color = glowColor,
        start = Offset(startX, startY),
        end = Offset(endX, endY),
        strokeWidth = glowWidth,
        cap = StrokeCap.Round
    )

    // Pass 2: Core line based on procedural difficulty level (tier)
    when (tier) {
        1 -> {
            // Tier 1 (Novice): Sleek, solid high-intensity neon core path
            drawLine(
                color = coreColor,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
        2 -> {
            // Tier 2 (Adventurer): Dashed/Tech-line style using native PathEffect (single draw call)
            drawLine(
                color = coreColor,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
                pathEffect = tier2DashEffect
            )
        }
        3 -> {
            // Tier 3 (Master): Textured brick pattern with physical masonry tick markers
            // First, draw the core wall line
            drawLine(
                color = coreColor,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            // Draw perpendicular tick marks along the wall at regular intervals
            val isHorizontal = Math.abs(startY - endY) < 0.1f
            val length = if (isHorizontal) Math.abs(startX - endX) else Math.abs(startY - endY)
            val interval = strokeWidth * 4f
            val tickLength = strokeWidth * 1.5f
            
            var currentPos = interval / 2f
            while (currentPos < length - 1f) {
                val midX = if (isHorizontal) startX + currentPos else startX
                val midY = if (isHorizontal) startY else startY + currentPos
                
                val tickStart = if (isHorizontal) {
                    Offset(midX, midY - tickLength)
                } else {
                    Offset(midX - tickLength, midY)
                }
                val tickEnd = if (isHorizontal) {
                    Offset(midX, midY + tickLength)
                } else {
                    Offset(midX + tickLength, midY)
                }
                drawLine(
                    color = coreColor.copy(alpha = 0.8f),
                    start = tickStart,
                    end = tickEnd,
                    strokeWidth = strokeWidth * 0.6f,
                    cap = StrokeCap.Round
                )
                currentPos += interval
            }
        }
        else -> {
            // Tier 4 (Insane/Expert): Overlapping volcanic dual-line hazard stripes
            // Draw base thick lava core
            drawLine(
                color = coreColor,
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
            // Draw secondary hot high-intensity core line inside it
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = Offset(startX, startY),
                end = Offset(endX, endY),
                strokeWidth = strokeWidth * 0.4f,
                cap = StrokeCap.Round
            )
            // Add diagonal orange hazard warning markings along the wall
            val isHorizontal = Math.abs(startY - endY) < 0.1f
            val length = if (isHorizontal) Math.abs(startX - endX) else Math.abs(startY - endY)
            val interval = strokeWidth * 6f
            var currentPos = interval / 3f
            while (currentPos < length - 1f) {
                val midX = if (isHorizontal) startX + currentPos else startX
                val midY = if (isHorizontal) startY else startY + currentPos
                val hStart = Offset(midX - strokeWidth, midY - strokeWidth)
                val hEnd = Offset(midX + strokeWidth, midY + strokeWidth)
                drawLine(
                    color = Color(0xFFF59E0B),
                    start = hStart,
                    end = hEnd,
                    strokeWidth = strokeWidth * 0.4f,
                    cap = StrokeCap.Round
                )
                currentPos += interval
            }
        }
    }
}
