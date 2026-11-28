package com.example.mindarena.snakesladders.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.snakesladders.domain.SnakesLaddersColor
import com.example.mindarena.snakesladders.domain.SnakesLaddersEngine
import com.example.mindarena.snakesladders.domain.SnakesLaddersMoveKind
import com.example.mindarena.snakesladders.domain.SnakesLaddersState
import kotlin.math.hypot

/**
 * Interactive-quality 10x10 alternating-row (1–100) Snakes & Ladders board renderer.
 * Draws validated fixed ladders and stylized curved serpents, plus smoothly animated
 * multi-color player tokens without altering authoritative board cells.
 */
@Composable
fun SnakesLaddersBoardCanvas(
    state: SnakesLaddersState,
    selfUid: String?,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val animatedPositions = remember(state.roomId) {
        mutableMapOf<String, Pair<Animatable<Float, *>, Animatable<Float, *>>>()
    }
    var initialized by remember(state.roomId) { mutableStateOf(false) }

    state.turnOrderUids.forEach { uid ->
        val cell = state.positions[uid] ?: 0
        val center = SnakesLaddersEngine.cellToGridCenter(cell)
        val animPair = animatedPositions.getOrPut(uid) {
            Animatable(center.colCenter) to Animatable(center.rowCenter)
        }
        val wasLastActor = uid == state.lastActorUid
        LaunchedEffect(uid, cell, state.actionSequence) {
            val target = SnakesLaddersEngine.cellToGridCenter(cell)
            if (!initialized) {
                animPair.first.snapTo(target.colCenter)
                animPair.second.snapTo(target.rowCenter)
            } else if (wasLastActor &&
                (state.lastMoveKind == SnakesLaddersMoveKind.LADDER_CLIMB ||
                    state.lastMoveKind == SnakesLaddersMoveKind.SNAKE_SLIDE) &&
                state.lastLandedCell in 1..100
            ) {
                val intermediate = SnakesLaddersEngine.cellToGridCenter(state.lastLandedCell)
                animPair.first.animateTo(intermediate.colCenter, tween(220, easing = FastOutSlowInEasing))
                animPair.second.animateTo(intermediate.rowCenter, tween(220, easing = FastOutSlowInEasing))
                animPair.first.animateTo(target.colCenter, tween(360, easing = FastOutSlowInEasing))
                animPair.second.animateTo(target.rowCenter, tween(360, easing = FastOutSlowInEasing))
            } else {
                animPair.first.animateTo(target.colCenter, tween(260, easing = FastOutSlowInEasing))
                animPair.second.animateTo(target.rowCenter, tween(260, easing = FastOutSlowInEasing))
            }
        }
    }

    LaunchedEffect(state.roomId, state.turnOrderUids.size) {
        initialized = true
    }

    val ladderStartCells = remember { SnakesLaddersEngine.BOARD_LINKS.filter { it.isLadder }.map { it.startCell }.toSet() }
    val snakeHeadCells = remember { SnakesLaddersEngine.BOARD_LINKS.filter { !it.isLadder }.map { it.startCell }.toSet() }

    val numberPaint = remember(colors.isDark) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .testTag("snakes_ladders_board_canvas"),
        shape = RoundedCornerShape(20.dp),
        color = colors.elevatedSurface,
        border = BorderStroke(1.8.dp, colors.goldBorder),
        shadowElevation = 8.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val boardSide = size.minDimension
                val cellSize = boardSide / 10f

                // 1. Draw 10x10 alternating grid tiles + cell numbers
                for (topRow in 0 until 10) {
                    for (col in 0 until 10) {
                        val cellNum = SnakesLaddersEngine.gridCellAt(topRow, col)
                        val left = col * cellSize
                        val top = topRow * cellSize
                        val isAlt = (topRow + col) % 2 == 0

                        val tileColor = when {
                            cellNum == 100 -> Color(0xFF42320B)
                            cellNum == 1 -> Color(0xFF0B3532)
                            cellNum in ladderStartCells -> Color(0xFF132E24)
                            cellNum in snakeHeadCells -> Color(0xFF34141D)
                            isAlt -> if (colors.isDark) Color(0xFF141824) else Color(0xFFEDF2F7)
                            else -> if (colors.isDark) Color(0xFF1D2333) else Color(0xFFE2E8F0)
                        }

                        drawRect(
                            color = tileColor,
                            topLeft = Offset(left, top),
                            size = Size(cellSize, cellSize)
                        )
                        drawRect(
                            color = if (colors.isDark) Color(0x44334155) else Color(0x5594A3B8),
                            topLeft = Offset(left, top),
                            size = Size(cellSize, cellSize),
                            style = Stroke(width = 1f)
                        )

                        numberPaint.textSize = cellSize * 0.30f
                        numberPaint.color = when (cellNum) {
                            100 -> android.graphics.Color.rgb(255, 215, 0)
                            1 -> android.graphics.Color.rgb(0, 229, 255)
                            in ladderStartCells -> android.graphics.Color.rgb(110, 231, 183)
                            in snakeHeadCells -> android.graphics.Color.rgb(253, 164, 175)
                            else -> if (colors.isDark) {
                                android.graphics.Color.argb(185, 226, 232, 240)
                            } else {
                                android.graphics.Color.argb(210, 30, 41, 59)
                            }
                        }

                        drawContext.canvas.nativeCanvas.drawText(
                            if (cellNum == 100) "★100" else cellNum.toString(),
                            left + cellSize * 0.5f,
                            top + cellSize * 0.38f,
                            numberPaint
                        )
                    }
                }

                // 2. Draw Ladders (golden rails + wooden rungs)
                SnakesLaddersEngine.BOARD_LINKS.filter { it.isLadder }.forEach { ladder ->
                    val startFrac = SnakesLaddersEngine.cellToGridCenter(ladder.startCell)
                    val endFrac = SnakesLaddersEngine.cellToGridCenter(ladder.endCell)
                    val start = Offset(startFrac.colCenter * cellSize, startFrac.rowCenter * cellSize)
                    val end = Offset(endFrac.colCenter * cellSize, endFrac.rowCenter * cellSize)

                    val dx = end.x - start.x
                    val dy = end.y - start.y
                    val length = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                    val ux = -dy / length
                    val uy = dx / length
                    val halfWidth = cellSize * 0.16f

                    val rail1A = Offset(start.x + ux * halfWidth, start.y + uy * halfWidth)
                    val rail1B = Offset(end.x + ux * halfWidth, end.y + uy * halfWidth)
                    val rail2A = Offset(start.x - ux * halfWidth, start.y - uy * halfWidth)
                    val rail2B = Offset(end.x - ux * halfWidth, end.y - uy * halfWidth)

                    // Subtle shadow
                    drawLine(Color(0x55000000), rail1A, rail1B, strokeWidth = 6f, cap = StrokeCap.Round)
                    drawLine(Color(0x55000000), rail2A, rail2B, strokeWidth = 6f, cap = StrokeCap.Round)

                    // Rungs
                    val rungCount = (length / (cellSize * 0.42f)).toInt().coerceIn(4, 12)
                    for (i in 1 until rungCount) {
                        val t = i.toFloat() / rungCount.toFloat()
                        val rA = Offset(
                            rail1A.x + (rail1B.x - rail1A.x) * t,
                            rail1A.y + (rail1B.y - rail1A.y) * t
                        )
                        val rB = Offset(
                            rail2A.x + (rail2B.x - rail2A.x) * t,
                            rail2A.y + (rail2B.y - rail2A.y) * t
                        )
                        drawLine(Color(0xFFFBBF24), rA, rB, strokeWidth = 3.5f, cap = StrokeCap.Round)
                    }

                    // Rails
                    drawLine(Color(0xFFF59E0B), rail1A, rail1B, strokeWidth = 4.6f, cap = StrokeCap.Round)
                    drawLine(Color(0xFFF59E0B), rail2A, rail2B, strokeWidth = 4.6f, cap = StrokeCap.Round)
                }

                // 3. Draw Serpents (curved S-body from head=startCell to tail=endCell)
                SnakesLaddersEngine.BOARD_LINKS.filter { !it.isLadder }.forEachIndexed { idx, snake ->
                    val headFrac = SnakesLaddersEngine.cellToGridCenter(snake.startCell)
                    val tailFrac = SnakesLaddersEngine.cellToGridCenter(snake.endCell)
                    val head = Offset(headFrac.colCenter * cellSize, headFrac.rowCenter * cellSize)
                    val tail = Offset(tailFrac.colCenter * cellSize, tailFrac.rowCenter * cellSize)

                    val dx = tail.x - head.x
                    val dy = tail.y - head.y
                    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                    val nx = -dy / len
                    val ny = dx / len
                    val wave = cellSize * (if (idx % 2 == 0) 0.55f else -0.55f)

                    val cp1 = Offset(head.x + dx * 0.33f + nx * wave, head.y + dy * 0.33f + ny * wave)
                    val cp2 = Offset(head.x + dx * 0.67f - nx * wave, head.y + dy * 0.67f - ny * wave)

                    val snakePath = Path().apply {
                        moveTo(head.x, head.y)
                        cubicTo(cp1.x, cp1.y, cp2.x, cp2.y, tail.x, tail.y)
                    }

                    val bodyColor = if (idx % 2 == 0) Color(0xFFFF4D6D) else Color(0xFFEF4444)
                    drawPath(
                        path = snakePath,
                        color = Color(0x66000000),
                        style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = snakePath,
                        brush = Brush.linearGradient(
                            colors = listOf(bodyColor, Color(0xFFF97316)),
                            start = head,
                            end = tail
                        ),
                        style = Stroke(width = 7.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // Snake head & eyes
                    drawCircle(color = bodyColor, radius = cellSize * 0.22f, center = head)
                    drawCircle(color = Color.White, radius = cellSize * 0.055f, center = Offset(head.x - cellSize * 0.07f, head.y - cellSize * 0.05f))
                    drawCircle(color = Color.White, radius = cellSize * 0.055f, center = Offset(head.x + cellSize * 0.07f, head.y - cellSize * 0.05f))
                    drawCircle(color = Color.Black, radius = cellSize * 0.025f, center = Offset(head.x - cellSize * 0.07f, head.y - cellSize * 0.05f))
                    drawCircle(color = Color.Black, radius = cellSize * 0.025f, center = Offset(head.x + cellSize * 0.07f, head.y - cellSize * 0.05f))
                    // Tail tip
                    drawCircle(color = Color(0xFFF97316), radius = cellSize * 0.09f, center = tail)
                }

                // 4. Draw Animated Player Tokens (spread neatly if sharing same square)
                val groupedByCell = state.turnOrderUids.groupBy { state.positions[it] ?: 0 }
                state.turnOrderUids.forEach { uid ->
                    val anim = animatedPositions[uid]
                    val colFrac = anim?.first?.value ?: SnakesLaddersEngine.cellToGridCenter(state.positions[uid] ?: 0).colCenter
                    val rowFrac = anim?.second?.value ?: SnakesLaddersEngine.cellToGridCenter(state.positions[uid] ?: 0).rowCenter
                    val cell = state.positions[uid] ?: 0
                    val mates = groupedByCell[cell].orEmpty()
                    val indexInCell = mates.indexOf(uid).coerceAtLeast(0)

                    val offsetAngle = if (mates.size > 1) {
                        val delta = cellSize * 0.19f
                        when (indexInCell % 4) {
                            0 -> Offset(-delta, -delta * 0.6f)
                            1 -> Offset(delta, -delta * 0.6f)
                            2 -> Offset(-delta, delta * 0.7f)
                            else -> Offset(delta, delta * 0.7f)
                        }
                    } else {
                        Offset.Zero
                    }

                    val center = Offset(
                        x = colFrac * cellSize + offsetAngle.x,
                        y = rowFrac * cellSize + offsetAngle.y
                    )
                    val tokenColor = state.seatColors[uid] ?: SnakesLaddersColor.CYAN
                    val mainColor = Color(tokenColor.primaryHex)
                    val isCurrentTurn = state.currentTurnUid == uid
                    val isSelf = uid == selfUid

                    if (isCurrentTurn) {
                        drawCircle(
                            color = mainColor.copy(alpha = 0.35f),
                            radius = cellSize * 0.42f,
                            center = center
                        )
                    }
                    drawCircle(
                        color = Color(0x88000000),
                        radius = cellSize * 0.28f,
                        center = Offset(center.x, center.y + 2.5f)
                    )
                    drawCircle(
                        color = mainColor,
                        radius = cellSize * 0.27f,
                        center = center
                    )
                    drawCircle(
                        color = if (isSelf) Color.White else Color(0xCCFFFFFF),
                        radius = cellSize * 0.27f,
                        center = center,
                        style = Stroke(width = if (isSelf) 3f else 2f)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.7f),
                        radius = cellSize * 0.08f,
                        center = Offset(center.x - cellSize * 0.08f, center.y - cellSize * 0.08f)
                    )
                }
            }
        }
    }
}
