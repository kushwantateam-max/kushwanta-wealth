package com.example.mindarena.snakesladders.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoSettingsState
import com.example.mindarena.ludo.ui.chat.RoyalLudoChatPanel
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalDialog
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.snakesladders.domain.SnakesLaddersMember
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersState
import com.example.mindarena.social.ui.SpectatorCountPill
import kotlinx.coroutines.delay

@Composable
fun SnakesLaddersBoardScreen(
    room: SnakesLaddersRoom?,
    gameState: SnakesLaddersState?,
    selfUid: String?,
    isActionBusy: Boolean,
    isChatOpen: Boolean,
    chatInputText: String,
    chatMessages: List<LudoChatMessage>,
    unreadChatCount: Int,
    showExitDialog: Boolean,
    settings: LudoSettingsState,
    onRollDice: () -> Unit,
    onToggleSound: () -> Unit,
    onOpenRules: () -> Unit,
    onToggleChat: (Boolean) -> Unit,
    onChatInputChange: (String) -> Unit,
    onSendChatText: (String?) -> Unit,
    onSendChatEmoji: (String) -> Unit,
    onRequestExit: () -> Unit,
    onPauseReturnLobby: () -> Unit,
    onAbandonMatch: () -> Unit,
    onDismissExitDialog: () -> Unit,
    spectatorCount: Int = 0,
    onOpenSpectatorList: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors

    if (room == null || gameState == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            RoyalLoadingIndicator("Syncing Snakes & Ladders board...")
        }
        return
    }

    val isMyTurn = !selfUid.isNullOrBlank() && gameState.currentTurnUid == selfUid
    val currentMember = room.members.firstOrNull { it.uid == gameState.currentTurnUid }

    var turnRemainingSeconds by remember(gameState.turnNumber, gameState.turnUpdatedAt) {
        mutableIntStateOf(30)
    }
    val fallbackAnchorMs = remember(gameState.turnNumber, gameState.turnUpdatedAt) {
        System.currentTimeMillis()
    }
    LaunchedEffect(gameState.turnNumber, gameState.turnUpdatedAt) {
        val anchor = gameState.turnUpdatedAt.takeIf { it > 0L } ?: fallbackAnchorMs
        while (true) {
            val elapsedSec = ((System.currentTimeMillis() - anchor).coerceAtLeast(0L) / 1000L).toInt()
            turnRemainingSeconds = (30 - elapsedSec).coerceIn(0, 30)
            delay(1000L)
        }
    }

    val diceScale by animateFloatAsState(
        targetValue = if (isMyTurn && !isActionBusy) 1.04f else 1f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "slDiceScale"
    )
    val diceRotation by animateFloatAsState(
        targetValue = (gameState.actionSequence % 4L) * 90f,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "slDiceSpin"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("snakes_ladders_board_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onRequestExit,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "SNAKES & LADDERS • ${room.roomCode}",
                            color = colors.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${room.finishRule.title} • Turn #${gameState.turnNumber}",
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
                    if (onOpenSpectatorList != null) {
                        SpectatorCountPill(
                            viewerCount = spectatorCount,
                            onClick = onOpenSpectatorList
                        )
                    }
                    IconButton(onClick = onToggleSound, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (settings.boardSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (settings.boardSoundEnabled) "Mute sound" else "Enable sound",
                            tint = if (settings.boardSoundEnabled) colors.accentCyan else colors.textSecondary
                        )
                    }
                    IconButton(onClick = onOpenRules, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.MenuBook,
                            contentDescription = "Rules",
                            tint = colors.goldAccent
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { onToggleChat(!isChatOpen) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = "Table chat",
                                tint = if (isChatOpen) colors.goldAccent else colors.textPrimary
                            )
                        }
                        if (unreadChatCount > 0 && !isChatOpen) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(colors.danger),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = unreadChatCount.coerceAtMost(9).toString(),
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
            }

            // Player Seats Strip (compact 2-to-4 cards)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                room.members.forEach { member ->
                    SlSeatChip(
                        member = member,
                        cell = gameState.positions[member.uid] ?: 0,
                        isTurn = member.uid == gameState.currentTurnUid,
                        isSelf = member.uid == selfUid,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Status / Turn Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = if (isMyTurn) colors.goldAccent.copy(alpha = 0.14f) else colors.secondaryGlass,
                border = BorderStroke(
                    1.dp,
                    if (isMyTurn) colors.goldBorder else colors.subtleBorder
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = gameState.lastActionSummary,
                        color = colors.textPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (settings.showTurnTimerIndicator) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = "Turn timer",
                                tint = if (turnRemainingSeconds <= 7) colors.danger else colors.accentCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${turnRemainingSeconds}s",
                                color = if (turnRemainingSeconds <= 7) colors.danger else colors.accentCyan,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }

            // Main 1-100 Board Canvas
            SnakesLaddersBoardCanvas(
                state = gameState,
                selfUid = selfUid,
                modifier = Modifier.weight(1f, fill = false)
            )

            // Dice & Turn Dock
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = colors.elevatedSurface,
                border = BorderStroke(1.2.dp, if (isMyTurn) colors.goldBorder else colors.subtleBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(50.dp)
                                .graphicsLayer {
                                    scaleX = diceScale
                                    scaleY = diceScale
                                    rotationZ = diceRotation
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isMyTurn) colors.goldAccent else colors.secondaryGlass,
                            border = BorderStroke(1.2.dp, colors.goldBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = gameState.lastDiceRoll?.toString() ?: "—",
                                    color = if (isMyTurn) colors.onGold else colors.textPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                        Column {
                            Text(
                                text = if (isMyTurn) "YOUR TURN TO ROLL" else "${currentMember?.displayName ?: "Opponent"}'s Turn",
                                color = if (isMyTurn) colors.goldAccent else colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black
                            )
                            val selfCell = gameState.positions[selfUid] ?: 0
                            Text(
                                text = "Your Position: ${if (selfCell <= 0) "Start" else "Square $selfCell"} / 100",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    RoyalPrimaryButton(
                        text = if (isActionBusy) "..." else if (isMyTurn) "ROLL DICE" else "WAIT",
                        icon = Icons.Default.Casino,
                        enabled = isMyTurn && !isActionBusy,
                        useGoldStyle = true,
                        onClick = onRollDice,
                        testTag = "snakes_ladders_roll_button"
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isChatOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            RoyalLudoChatPanel(
                title = "Table Chat",
                subtitle = "Room ${room.roomCode} • Text & Quick Reactions",
                messages = chatMessages,
                inputText = chatInputText,
                quickEmojisEnabled = settings.quickEmojisEnabled,
                isLoadingOlder = false,
                onInputChange = onChatInputChange,
                onSendClick = { onSendChatText(null) },
                onQuickEmojiClick = onSendChatEmoji,
                onQuickPhraseClick = { phrase -> onSendChatText(phrase) },
                onLoadOlder = null,
                onReportMessage = null,
                onClose = { onToggleChat(false) },
                isFloatingOverlay = true
            )
        }

        if (showExitDialog) {
            RoyalDialog(
                title = "Pause or Leave Match?",
                icon = Icons.Default.Warning,
                onDismissRequest = onDismissExitDialog
            ) {
                Text(
                    text = "You can pause and resume later, or leave this room completely.",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                RoyalPrimaryButton(
                    text = "Keep Playing",
                    onClick = onDismissExitDialog,
                    useGoldStyle = true,
                    modifier = Modifier.fillMaxWidth()
                )
                RoyalSecondaryButton(
                    text = "Pause & Return to Lobby",
                    onClick = onPauseReturnLobby,
                    modifier = Modifier.fillMaxWidth()
                )
                RoyalSecondaryButton(
                    text = "Abandon Match",
                    onClick = onAbandonMatch,
                    borderColor = colors.danger.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SlSeatChip(
    member: SnakesLaddersMember,
    cell: Int,
    isTurn: Boolean,
    isSelf: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val seatColor = Color(member.tokenColor.primaryHex)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isTurn) seatColor.copy(alpha = 0.16f) else colors.secondaryGlass,
        border = BorderStroke(if (isTurn) 1.5.dp else 0.8.dp, if (isTurn) seatColor else colors.subtleBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PlayerAvatar(
                displayName = member.displayName,
                photoUrl = member.photoUrl,
                size = 26.dp,
                borderColor = seatColor,
                isOnline = member.isOnline
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isSelf) "You" else member.displayName,
                    color = colors.textPrimary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (cell <= 0) "Start" else "Sq $cell",
                    color = seatColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}
