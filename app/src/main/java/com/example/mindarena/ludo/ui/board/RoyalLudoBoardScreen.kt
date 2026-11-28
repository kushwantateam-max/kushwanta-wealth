package com.example.mindarena.ludo.ui.board

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoConnectionState
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomMember
import com.example.mindarena.ludo.domain.model.LudoSettingsState
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.ui.chat.RoyalLudoChatPanel
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalDialog
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoColors
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.social.ui.SpectatorCountPill
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class RenderedToken(
    val uid: String,
    val tokenIndex: Int,
    val color: LudoTokenColor,
    val progress: Int,
    val gridX: Float,
    val gridY: Float,
    val isLegalMove: Boolean
)

@Composable
fun RoyalLudoBoardScreen(
    room: LudoRoom?,
    engineState: LudoEngineState?,
    selfUid: String?,
    cosmeticsState: LudoPlayerCosmeticsState = LudoPlayerCosmeticsState(),
    isActionBusy: Boolean,
    isChatOpen: Boolean,
    chatInputText: String,
    chatMessages: List<LudoChatMessage>,
    unreadChatCount: Int,
    isLoadingOlderChat: Boolean,
    showExitDialog: Boolean,
    quickEmojisEnabled: Boolean,
    settings: LudoSettingsState = LudoSettingsState(),
    onToggleSound: () -> Unit = {},
    onOpenRules: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onRollDice: () -> Unit,
    onMoveToken: (Int) -> Unit,
    onToggleChat: (Boolean) -> Unit,
    onChatInputChange: (String) -> Unit,
    onSendChatText: (String?) -> Unit,
    onSendChatEmoji: (String) -> Unit,
    onLoadOlderChat: () -> Unit,
    onReportMessage: (LudoChatMessage) -> Unit,
    onRequestExit: () -> Unit,
    onConfirmExit: () -> Unit,
    onAbandonMatch: () -> Unit = {},
    onDismissExitDialog: () -> Unit,
    spectatorCount: Int = 0,
    onOpenSpectatorList: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val boardSkin = RoyalLudoCosmeticCatalog.boardSkinOrDefault(cosmeticsState.equippedBoardSkinId)
    val diceSkin = RoyalLudoCosmeticCatalog.diceSkinOrDefault(cosmeticsState.equippedDiceSkinId)
    val tokenSkin = RoyalLudoCosmeticCatalog.tokenSkinOrDefault(cosmeticsState.equippedTokenSkinId)

    if (room == null || engineState == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            RoyalLoadingIndicator("Syncing live match board...")
        }
        return
    }

    val members = room.members
    val slotRed = members.firstOrNull { it.tokenColor == LudoTokenColor.RED }
    val slotGreen = members.firstOrNull { it.tokenColor == LudoTokenColor.GREEN }
    val slotBlue = members.firstOrNull { it.tokenColor == LudoTokenColor.BLUE }
    val slotYellow = members.firstOrNull { it.tokenColor == LudoTokenColor.YELLOW }

    val isMyTurn = !selfUid.isNullOrBlank() && engineState.currentTurnUid == selfUid
    val legalIndices = remember(engineState, selfUid) {
        if (selfUid != null) engineState.legalMovableTokenIndices(selfUid) else emptyList()
    }
    val activeMember = members.firstOrNull { it.uid == engineState.currentTurnUid }
    val activeTurnColor = activeMember?.tokenColor
        ?: engineState.seatColors[engineState.currentTurnUid]
        ?: LudoTokenColor.BLUE

    val renderedTokens = remember(engineState, selfUid, legalIndices) {
        buildRenderedTokens(engineState = engineState, selfUid = selfUid, legalIndices = legalIndices)
    }

    val pulseTransition = rememberInfiniteTransition(label = "ludoTokenPulse")
    val pulseFraction by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tokenRingPulse"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("royal_ludo_board_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            val turnSecondsRemaining = remember(engineState.turnUpdatedAt, engineState.currentTurnUid, settings.showTurnTimerIndicator) {
                mutableIntStateOf(30)
            }
            val fallbackAnchorMs = remember(engineState.turnUpdatedAt, engineState.currentTurnUid) {
                System.currentTimeMillis()
            }
            LaunchedEffect(engineState.turnUpdatedAt, engineState.currentTurnUid, settings.showTurnTimerIndicator) {
                if (!settings.showTurnTimerIndicator) return@LaunchedEffect
                val anchor = engineState.turnUpdatedAt.takeIf { it > 0L } ?: fallbackAnchorMs
                while (true) {
                    val elapsedSec = ((System.currentTimeMillis() - anchor).coerceAtLeast(0L) / 1000L).toInt()
                    turnSecondsRemaining.intValue = (30 - elapsedSec).coerceIn(0, 30)
                    delay(1000L)
                }
            }

            // 1. Top Match Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onRequestExit,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Pause or Exit Game Board",
                            tint = colors.textPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "${room.gameMode.title.uppercase()} • ${room.roomCode}",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = engineState.lastActionSummary.ifBlank { "Turn #${engineState.turnNumber}" },
                            color = colors.accentCyan,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (settings.showTurnTimerIndicator) {
                        val timerUrgent = turnSecondsRemaining.intValue <= 7
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (timerUrgent) colors.danger.copy(alpha = 0.16f) else colors.secondaryGlass,
                            border = BorderStroke(
                                0.9.dp,
                                if (timerUrgent) colors.danger else colors.subtleBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = "Turn Timer",
                                    tint = if (timerUrgent) colors.danger else colors.goldAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "${turnSecondsRemaining.intValue}s",
                                    color = if (timerUrgent) colors.danger else colors.goldAccent,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.secondaryGlass,
                            border = BorderStroke(0.9.dp, colors.subtleBorder)
                        ) {
                            Text(
                                text = "T${engineState.turnNumber}",
                                color = colors.goldAccent,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (onOpenSpectatorList != null) {
                        SpectatorCountPill(
                            viewerCount = spectatorCount,
                            onClick = onOpenSpectatorList
                        )
                    }

                    IconButton(
                        onClick = onToggleSound,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (settings.boardSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (settings.boardSoundEnabled) "Mute Sound" else "Enable Sound",
                            tint = if (settings.boardSoundEnabled) colors.accentCyan else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenRules,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = "Official Rules",
                            tint = colors.goldAccent,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Board Settings",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // 2. Top Player Panels (Red & Green quadrants)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BoardPlayerCornerPanel(
                    member = slotRed,
                    fallbackColor = LudoTokenColor.RED,
                    finishedCount = slotRed?.let { m ->
                        engineState.tokens[m.uid]?.count { it == RoyalLudoEngine.HOME_FINISHED_PROGRESS } ?: 0
                    } ?: 0,
                    totalTokens = room.gameMode.tokensPerPlayer,
                    isActiveTurn = engineState.currentTurnUid == slotRed?.uid,
                    isSelf = slotRed?.uid == selfUid,
                    teamId = if (room.matchFormat.isTeamFormat) slotRed?.teamId ?: room.teamAssignments[slotRed?.uid] else null,
                    modifier = Modifier.weight(1f)
                )
                BoardPlayerCornerPanel(
                    member = slotGreen,
                    fallbackColor = LudoTokenColor.GREEN,
                    finishedCount = slotGreen?.let { m ->
                        engineState.tokens[m.uid]?.count { it == RoyalLudoEngine.HOME_FINISHED_PROGRESS } ?: 0
                    } ?: 0,
                    totalTokens = room.gameMode.tokensPerPlayer,
                    isActiveTurn = engineState.currentTurnUid == slotGreen?.uid,
                    isSelf = slotGreen?.uid == selfUid,
                    teamId = if (room.matchFormat.isTeamFormat) slotGreen?.teamId ?: room.teamAssignments[slotGreen?.uid] else null,
                    modifier = Modifier.weight(1f)
                )
            }

            // 3. Interactive 15x15 Royal Ludo Board Canvas
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .align(Alignment.CenterHorizontally),
                shape = RoundedCornerShape(18.dp),
                color = if (boardSkin.cosmeticId == RoyalLudoCosmeticCatalog.DEFAULT_BOARD_ID) {
                    colors.boardOuterFrame
                } else {
                    Color(boardSkin.primaryHex)
                },
                border = BorderStroke(2.dp, Color(boardSkin.secondaryHex)),
                shadowElevation = 8.dp
            ) {
                LiveRoyalLudoBoardCanvas(
                    colors = colors,
                    mode = room.gameMode,
                    renderedTokens = renderedTokens,
                    pulseFraction = pulseFraction,
                    boardAccentColor = Color(boardSkin.secondaryHex),
                    tokenSkinId = tokenSkin.cosmeticId,
                    onBoardTap = { tappedTokenIndex ->
                        if (isMyTurn && engineState.diceRolled && !isActionBusy && !isChatOpen) {
                            onMoveToken(tappedTokenIndex)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                )
            }

            // 4. Bottom Player Panels (Blue & Yellow quadrants)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BoardPlayerCornerPanel(
                    member = slotBlue,
                    fallbackColor = LudoTokenColor.BLUE,
                    finishedCount = slotBlue?.let { m ->
                        engineState.tokens[m.uid]?.count { it == RoyalLudoEngine.HOME_FINISHED_PROGRESS } ?: 0
                    } ?: 0,
                    totalTokens = room.gameMode.tokensPerPlayer,
                    isActiveTurn = engineState.currentTurnUid == slotBlue?.uid,
                    isSelf = slotBlue?.uid == selfUid,
                    teamId = if (room.matchFormat.isTeamFormat) slotBlue?.teamId ?: room.teamAssignments[slotBlue?.uid] else null,
                    modifier = Modifier.weight(1f)
                )
                BoardPlayerCornerPanel(
                    member = slotYellow,
                    fallbackColor = LudoTokenColor.YELLOW,
                    finishedCount = slotYellow?.let { m ->
                        engineState.tokens[m.uid]?.count { it == RoyalLudoEngine.HOME_FINISHED_PROGRESS } ?: 0
                    } ?: 0,
                    totalTokens = room.gameMode.tokensPerPlayer,
                    isActiveTurn = engineState.currentTurnUid == slotYellow?.uid,
                    isSelf = slotYellow?.uid == selfUid,
                    teamId = if (room.matchFormat.isTeamFormat) slotYellow?.teamId ?: room.teamAssignments[slotYellow?.uid] else null,
                    modifier = Modifier.weight(1f)
                )
            }

            // 5. Live Turn Control, Dice & Unread-Badged Chat Deck
            val canRollNow = isMyTurn && !engineState.diceRolled && !isActionBusy
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = colors.elevatedSurface,
                border = BorderStroke(
                    1.2.dp,
                    if (isMyTurn) colors.tokenColor(activeTurnColor) else colors.subtleBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        val isCustomDice = diceSkin.cosmeticId != RoyalLudoCosmeticCatalog.DEFAULT_DICE_ID
                        val diceBg = when {
                            isCustomDice -> Color(diceSkin.primaryHex)
                            canRollNow -> colors.goldAccent.copy(alpha = 0.22f)
                            else -> colors.secondaryGlass
                        }
                        val dicePip = when {
                            isCustomDice -> Color(diceSkin.secondaryHex)
                            canRollNow -> colors.goldAccent
                            else -> colors.textPrimary
                        }
                        val diceRotation by animateFloatAsState(
                            targetValue = (engineState.actionSequence % 4L) * 90f + if (isActionBusy) 180f else 0f,
                            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                            label = "ludoDiceSpin"
                        )
                        val diceScale by animateFloatAsState(
                            targetValue = if (isActionBusy) 1.12f else 1f,
                            animationSpec = tween(durationMillis = 180),
                            label = "ludoDiceScale"
                        )
                        Surface(
                            modifier = Modifier
                                .size(50.dp)
                                .graphicsLayer {
                                    rotationZ = diceRotation
                                    scaleX = diceScale
                                    scaleY = diceScale
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(enabled = canRollNow, onClick = onRollDice)
                                .testTag("ludo_dice_box"),
                            shape = RoundedCornerShape(14.dp),
                            color = diceBg,
                            border = BorderStroke(
                                if (canRollNow) 1.8.dp else 1.dp,
                                if (canRollNow) colors.goldAccent else Color(diceSkin.secondaryHex).copy(alpha = 0.55f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = (engineState.diceValue ?: "—").toString(),
                                    color = dicePip,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.graphicsLayer { rotationZ = -diceRotation }
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            val turnHeadline = when {
                                isMyTurn && !engineState.diceRolled -> "YOUR TURN • ROLL DICE"
                                isMyTurn && engineState.diceRolled -> "YOUR TURN • TAP TOKEN"
                                else -> "${activeMember?.displayName?.uppercase() ?: "OPPONENT"}'S TURN"
                            }
                            Text(
                                text = turnHeadline,
                                color = if (isMyTurn) colors.accentCyan else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val turnSubtext = when {
                                isActionBusy -> "Syncing move to Firebase..."
                                isMyTurn && !engineState.diceRolled -> "Tap Roll to cast the royal die"
                                isMyTurn && engineState.diceRolled -> "Select any glowing token (${legalIndices.size} ready)"
                                else -> "Waiting for opponent move..."
                            }
                            Text(
                                text = turnSubtext,
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RoyalPrimaryButton(
                            text = if (isActionBusy) "..." else "Roll",
                            icon = Icons.Default.Casino,
                            enabled = canRollNow,
                            useGoldStyle = canRollNow,
                            onClick = onRollDice,
                            testTag = "ludo_roll_dice_btn"
                        )

                        Box {
                            Surface(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onToggleChat(!isChatOpen) }
                                    .testTag("ludo_open_chat_btn"),
                                shape = RoundedCornerShape(14.dp),
                                color = colors.accentCyan.copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, colors.accentBorder)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = "Open Match Text Chat",
                                        tint = colors.accentCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (unreadChatCount > 0) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp),
                                    shape = CircleShape,
                                    color = colors.danger
                                ) {
                                    Text(
                                        text = if (unreadChatCount > 9) "9+" else unreadChatCount.toString(),
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Active-Match Chat Overlay (Board stays visible behind!)
        AnimatedVisibility(
            visible = isChatOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            RoyalLudoChatPanel(
                title = "LIVE MATCH CHAT",
                subtitle = "Room ${room.roomCode} • Text & Emoji Only",
                messages = chatMessages,
                inputText = chatInputText,
                quickEmojisEnabled = quickEmojisEnabled,
                isLoadingOlder = isLoadingOlderChat,
                onInputChange = onChatInputChange,
                onSendClick = { onSendChatText(null) },
                onQuickEmojiClick = onSendChatEmoji,
                onQuickPhraseClick = { phrase -> onSendChatText(phrase) },
                onLoadOlder = onLoadOlderChat,
                onReportMessage = onReportMessage,
                onClose = { onToggleChat(false) },
                isFloatingOverlay = true
            )
        }

        // Safe Pause / Leave / Abandon Confirmation Dialog
        if (showExitDialog) {
            RoyalDialog(
                title = "Leave Live Match?",
                icon = Icons.Default.Warning,
                onDismissRequest = onDismissExitDialog
            ) {
                Text(
                    text = "Pause keeps your match synced so you can reconnect from Royal Ludo Home. Abandoning ends your participation cleanly with 0 Coins and 0 XP.",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RoyalSecondaryButton(
                        text = "Stay",
                        onClick = onDismissExitDialog,
                        modifier = Modifier.weight(1f)
                    )
                    RoyalPrimaryButton(
                        text = "Pause (Home)",
                        onClick = onConfirmExit,
                        useGoldStyle = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                RoyalSecondaryButton(
                    text = "Abandon Match (0 Coins / 0 XP)",
                    onClick = onAbandonMatch,
                    borderColor = colors.danger.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "ludo_abandon_match_btn"
                )
            }
        }
    }
}

internal fun buildRenderedTokens(
    engineState: LudoEngineState,
    selfUid: String?,
    legalIndices: List<Int>
): List<RenderedToken> {
    val rawPoints = mutableListOf<RenderedToken>()
    engineState.turnOrderUids.forEach { uid ->
        val color = engineState.seatColors[uid] ?: return@forEach
        val tokenProgressList = engineState.tokens[uid].orEmpty()
        tokenProgressList.forEachIndexed { tokenIdx, progress ->
            val pt = RoyalLudoEngine.computeBoardPosition(
                color = color,
                progress = progress,
                tokenIndex = tokenIdx
            )
            rawPoints.add(
                RenderedToken(
                    uid = uid,
                    tokenIndex = tokenIdx,
                    color = color,
                    progress = progress,
                    gridX = pt.xCells,
                    gridY = pt.yCells,
                    isLegalMove = uid == selfUid && tokenIdx in legalIndices
                )
            )
        }
    }

    // Separate stacked tokens on shared path squares cleanly inside the cell
    val groupedByCell = rawPoints.groupBy {
        "${(it.gridX * 2f).roundToInt()}_${(it.gridY * 2f).roundToInt()}"
    }
    val adjusted = mutableListOf<RenderedToken>()
    groupedByCell.values.forEach { group ->
        if (group.size <= 1) {
            adjusted.addAll(group)
        } else {
            val radiusOffset = 0.16f
            group.forEachIndexed { idx, token ->
                val angle = (2.0 * PI * idx) / group.size
                adjusted.add(
                    token.copy(
                        gridX = token.gridX + (cos(angle) * radiusOffset).toFloat(),
                        gridY = token.gridY + (sin(angle) * radiusOffset).toFloat()
                    )
                )
            }
        }
    }
    // Draw non-movable tokens first so movable glowing tokens sit on top
    return adjusted.sortedBy { it.isLegalMove }
}

@Composable
internal fun BoardPlayerCornerPanel(
    member: LudoRoomMember?,
    fallbackColor: LudoTokenColor,
    finishedCount: Int,
    totalTokens: Int,
    isActiveTurn: Boolean,
    isSelf: Boolean,
    teamId: String? = null,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val seatColor = colors.tokenColor(member?.tokenColor ?: fallbackColor)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.elevatedSurface,
        border = BorderStroke(
            width = if (isActiveTurn) 1.8.dp else 1.dp,
            color = if (isActiveTurn) seatColor else colors.subtleBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlayerAvatar(
                displayName = member?.displayName ?: fallbackColor.displayName,
                photoUrl = member?.photoUrl,
                size = 32.dp,
                borderColor = seatColor,
                badgeLabel = when (teamId) {
                    "TEAM_ALPHA" -> "A"
                    "TEAM_BETA" -> "B"
                    else -> null
                },
                isOnline = member?.isOnline
            )
            Column(modifier = Modifier.weight(1f)) {
                val title = when {
                    member == null -> "Empty Seat"
                    isSelf -> "${member.displayName} (You)"
                    else -> member.displayName
                }
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusLabel = when {
                    member == null -> "Not seated"
                    !member.isOnline || member.connectionState == LudoConnectionState.BACKGROUNDED ->
                        "Reconnecting..."
                    isActiveTurn -> "TURN • Home $finishedCount/$totalTokens"
                    else -> "Home $finishedCount/$totalTokens"
                }
                Text(
                    text = statusLabel,
                    color = when {
                        member != null && !member.isOnline -> colors.danger
                        isActiveTurn -> seatColor
                        else -> colors.textSecondary
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun LiveRoyalLudoBoardCanvas(
    colors: RoyalLudoColors,
    mode: LudoGameMode,
    renderedTokens: List<RenderedToken>,
    pulseFraction: Float,
    boardAccentColor: Color = colors.goldAccent,
    tokenSkinId: String = RoyalLudoCosmeticCatalog.DEFAULT_TOKEN_ID,
    onBoardTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasPixelSize by remember { mutableStateOf(IntSize.Zero) }
    var previousTokens by remember { mutableStateOf(renderedTokens) }
    val tokenGlideProgress = remember { Animatable(1f) }
    LaunchedEffect(renderedTokens) {
        tokenGlideProgress.snapTo(0f)
        tokenGlideProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        )
        previousTokens = renderedTokens
    }
    val interpolatedTokens = remember(renderedTokens, previousTokens, tokenGlideProgress.value) {
        val t = tokenGlideProgress.value
        val prevByKey = previousTokens.associateBy { "${it.uid}_${it.tokenIndex}" }
        renderedTokens.map { current ->
            val prev = prevByKey["${current.uid}_${current.tokenIndex}"]
            if (prev == null || t >= 1f) {
                current
            } else {
                current.copy(
                    gridX = prev.gridX + (current.gridX - prev.gridX) * t,
                    gridY = prev.gridY + (current.gridY - prev.gridY) * t
                )
            }
        }
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { canvasPixelSize = it }
            .pointerInput(renderedTokens, canvasPixelSize) {
                detectTapGestures { tapOffset ->
                    val w = canvasPixelSize.width.toFloat()
                    val h = canvasPixelSize.height.toFloat()
                    val boardSize = min(w, h)
                    if (boardSize <= 0f) return@detectTapGestures
                    val cell = boardSize / 15f
                    val left = (w - boardSize) / 2f
                    val top = (h - boardSize) / 2f

                    val legalTokens = renderedTokens.filter { it.isLegalMove }
                    if (legalTokens.isEmpty()) return@detectTapGestures

                    var closestToken: RenderedToken? = null
                    var bestDist = Float.MAX_VALUE
                    val hitRadiusPx = cell * 1.25f

                    legalTokens.forEach { token ->
                        val tx = left + token.gridX * cell
                        val ty = top + token.gridY * cell
                        val dist = hypot(tapOffset.x - tx, tapOffset.y - ty)
                        if (dist <= hitRadiusPx && dist < bestDist) {
                            bestDist = dist
                            closestToken = token
                        }
                    }

                    closestToken?.let { onBoardTap(it.tokenIndex) }
                }
            }
    ) {
        val boardSize = min(size.width, size.height)
        val cell = boardSize / 15f
        val left = (size.width - boardSize) / 2f
        val top = (size.height - boardSize) / 2f

        val red = colors.tokenColor(LudoTokenColor.RED)
        val green = colors.tokenColor(LudoTokenColor.GREEN)
        val blue = colors.tokenColor(LudoTokenColor.BLUE)
        val yellow = colors.tokenColor(LudoTokenColor.YELLOW)

        val redTint = colors.tokenBaseTint(LudoTokenColor.RED)
        val greenTint = colors.tokenBaseTint(LudoTokenColor.GREEN)
        val blueTint = colors.tokenBaseTint(LudoTokenColor.BLUE)
        val yellowTint = colors.tokenBaseTint(LudoTokenColor.YELLOW)

        fun cellRectTopLeft(c: Int, r: Int) = Offset(left + c * cell, top + r * cell)

        // 1. Track Squares
        for (r in 0 until 15) {
            for (c in 0 until 15) {
                val inCornerBase = (c < 6 && r < 6) || (c >= 9 && r < 6) || (c < 6 && r >= 9) || (c >= 9 && r >= 9)
                val inCenter = c in 6..8 && r in 6..8
                if (inCornerBase || inCenter) continue

                val fillColor = when {
                    (c == 1 && r == 6) || (r == 7 && c in 1..5) -> red
                    (c == 8 && r == 1) || (c == 7 && r in 1..5) -> green
                    (c == 13 && r == 8) || (r == 7 && c in 9..13) -> yellow
                    (c == 6 && r == 13) || (c == 7 && r in 9..13) -> blue
                    (c == 2 && r == 8) || (c == 6 && r == 2) || (c == 12 && r == 6) || (c == 8 && r == 12) ->
                        colors.boardSafeStarBg
                    else -> colors.boardCellBg
                }

                val tl = cellRectTopLeft(c, r)
                drawRect(color = fillColor, topLeft = tl, size = Size(cell, cell))
                drawRect(
                    color = colors.boardCellBorder,
                    topLeft = tl,
                    size = Size(cell, cell),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        // 2. Safe Star Emblems
        val starCoords = listOf(2 to 8, 6 to 2, 12 to 6, 8 to 12)
        starCoords.forEach { (c, r) ->
            val center = Offset(left + (c + 0.5f) * cell, top + (r + 0.5f) * cell)
            drawStar(center = center, outerRadius = cell * 0.34f, color = colors.goldAccent)
        }

        // 3. Home Base Cradles (without hardcoded static tokens!)
        fun drawHomeBaseCradles(startCol: Int, startRow: Int, solid: Color, tint: Color) {
            val tl = cellRectTopLeft(startCol, startRow)
            val baseSize = cell * 6f
            drawRoundRect(
                color = solid,
                topLeft = tl,
                size = Size(baseSize, baseSize),
                cornerRadius = CornerRadius(cell * 0.45f, cell * 0.45f)
            )
            val innerInset = cell * 0.85f
            val innerSize = baseSize - innerInset * 2f
            drawRoundRect(
                color = tint.copy(alpha = if (colors.isDark) 0.92f else 0.96f),
                topLeft = Offset(tl.x + innerInset, tl.y + innerInset),
                size = Size(innerSize, innerSize),
                cornerRadius = CornerRadius(cell * 0.4f, cell * 0.4f)
            )
            drawRoundRect(
                color = colors.goldAccent.copy(alpha = 0.45f),
                topLeft = Offset(tl.x + innerInset, tl.y + innerInset),
                size = Size(innerSize, innerSize),
                cornerRadius = CornerRadius(cell * 0.4f, cell * 0.4f),
                style = Stroke(width = 1.2.dp.toPx())
            )

            val cradleOffsets = listOf(
                Offset(1.9f, 1.9f),
                Offset(4.1f, 1.9f),
                Offset(1.9f, 4.1f),
                Offset(4.1f, 4.1f)
            )
            val activeTokens = mode.tokensPerPlayer
            cradleOffsets.take(activeTokens).forEach { offset ->
                val cx = tl.x + offset.x * cell
                val cy = tl.y + offset.y * cell
                drawCircle(
                    color = colors.boardCellBg,
                    radius = cell * 0.6f,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = solid.copy(alpha = 0.7f),
                    radius = cell * 0.6f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }
        }

        drawHomeBaseCradles(0, 0, red, redTint)
        drawHomeBaseCradles(9, 0, green, greenTint)
        drawHomeBaseCradles(0, 9, blue, blueTint)
        drawHomeBaseCradles(9, 9, yellow, yellowTint)

        // 4. Center Royal Crown Triangles
        val cLeft = left + 6f * cell
        val cTop = top + 6f * cell
        val cRight = left + 9f * cell
        val cBottom = top + 9f * cell
        val cMid = Offset(left + 7.5f * cell, top + 7.5f * cell)

        fun drawTriangle(p1: Offset, p2: Offset, fill: Color) {
            val path = Path().apply {
                moveTo(p1.x, p1.y)
                lineTo(p2.x, p2.y)
                lineTo(cMid.x, cMid.y)
                close()
            }
            drawPath(path = path, color = fill)
            drawPath(path = path, color = colors.boardCellBorder, style = Stroke(width = 1.dp.toPx()))
        }

        drawTriangle(Offset(cLeft, cTop), Offset(cLeft, cBottom), red)
        drawTriangle(Offset(cLeft, cTop), Offset(cRight, cTop), green)
        drawTriangle(Offset(cRight, cTop), Offset(cRight, cBottom), yellow)
        drawTriangle(Offset(cLeft, cBottom), Offset(cRight, cBottom), blue)

        drawCircle(color = boardAccentColor, radius = cell * 0.42f, center = cMid)
        drawCircle(color = colors.elevatedSurface, radius = cell * 0.24f, center = cMid)

        // 5. Render Live Synchronized Tokens + Pulsing Legal Highlights
        val tokenRim = when (tokenSkinId) {
            "token_imperial_crown" -> Color(0xFFFFD700)
            "token_cyber_pulse" -> Color(0xFF00E5FF)
            else -> Color.White
        }
        interpolatedTokens.forEach { token ->
            val center = Offset(left + token.gridX * cell, top + token.gridY * cell)
            val baseRadius = if (token.progress < 0) cell * 0.41f else cell * 0.36f

            if (token.isLegalMove) {
                val ringRadius = baseRadius * (1.25f + 0.22f * pulseFraction)
                drawCircle(
                    color = colors.accentCyan.copy(alpha = 0.85f - 0.3f * pulseFraction),
                    radius = ringRadius,
                    center = center,
                    style = Stroke(width = 2.6.dp.toPx())
                )
            }

            drawLudoToken(
                center = center,
                radius = baseRadius,
                color = colors.tokenColor(token.color),
                rimColor = tokenRim,
                isRoyalCrownStyle = tokenSkinId == "token_imperial_crown"
            )
        }
    }
}

private fun DrawScope.drawStar(
    center: Offset,
    outerRadius: Float,
    color: Color
) {
    val innerRadius = outerRadius * 0.45f
    val path = Path()
    for (i in 0 until 10) {
        val angleRad = (-90.0 + i * 36.0) * PI / 180.0
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (cos(angleRad) * r).toFloat()
        val y = center.y + (sin(angleRad) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}

private fun DrawScope.drawLudoToken(
    center: Offset,
    radius: Float,
    color: Color,
    rimColor: Color,
    isRoyalCrownStyle: Boolean = false
) {
    drawCircle(
        color = Color.Black.copy(alpha = 0.3f),
        radius = radius * 1.08f,
        center = Offset(center.x, center.y + radius * 0.14f)
    )
    drawCircle(
        color = color,
        radius = radius,
        center = center
    )
    drawCircle(
        color = rimColor.copy(alpha = 0.9f),
        radius = radius * 0.72f,
        center = center,
        style = Stroke(width = radius * 0.18f)
    )
    if (isRoyalCrownStyle) {
        drawCircle(
            color = Color(0xFFFFD700),
            radius = radius * 0.34f,
            center = center
        )
    } else {
        drawCircle(
            color = rimColor.copy(alpha = 0.95f),
            radius = radius * 0.28f,
            center = center
        )
    }
}
