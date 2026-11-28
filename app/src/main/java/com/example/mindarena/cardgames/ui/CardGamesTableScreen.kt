package com.example.mindarena.cardgames.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardGamesEngines
import com.example.mindarena.cardgames.domain.CardRank
import com.example.mindarena.cardgames.domain.CardRoom
import com.example.mindarena.cardgames.domain.CardRoomMember
import com.example.mindarena.cardgames.domain.CardSuit
import com.example.mindarena.cardgames.domain.CardTableState
import com.example.mindarena.cardgames.domain.PlayingCard
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoSettingsState
import com.example.mindarena.ludo.ui.chat.RoyalLudoChatPanel
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalDialog
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.social.ui.SpectatorCountPill

@Composable
fun CardGamesTableScreen(
    room: CardRoom?,
    tableState: CardTableState?,
    privateHand: List<PlayingCard>,
    selfUid: String?,
    selectedGoFishTargetUid: String?,
    selectedGoFishRank: CardRank?,
    pendingEightCard: PlayingCard?,
    isActionBusy: Boolean,
    isChatOpen: Boolean,
    chatInputText: String,
    chatMessages: List<LudoChatMessage>,
    unreadChatCount: Int,
    showExitDialog: Boolean,
    settings: LudoSettingsState,
    onSelectGoFishTarget: (String) -> Unit,
    onSelectGoFishRank: (CardRank) -> Unit,
    onSubmitGoFishAsk: () -> Unit,
    onCrazyEightCardClick: (PlayingCard) -> Unit,
    onPickCrazyEightSuit: (CardSuit) -> Unit,
    onCancelSuitPick: () -> Unit,
    onDrawCrazyEightCard: () -> Unit,
    onFlipMemoryCard: (Int) -> Unit,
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
    if (room == null || tableState == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            RoyalLoadingIndicator("Dealing cards from table...")
        }
        return
    }

    val isMyTurn = !selfUid.isNullOrBlank() && tableState.currentTurnUid == selfUid

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("card_games_table_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRequestExit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                    Column {
                        Text(
                            text = "${room.gameType.title.uppercase()} • ${room.roomCode}",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Free Casual Play • Zero Wagering",
                            color = colors.accentCyan,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onOpenSpectatorList != null && room.gameType != CardGameType.MEMORY_MATCH) {
                        SpectatorCountPill(
                            viewerCount = spectatorCount,
                            onClick = onOpenSpectatorList
                        )
                    }
                    IconButton(onClick = onToggleSound, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (settings.boardSoundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Sound",
                            tint = if (settings.boardSoundEnabled) colors.accentCyan else colors.textSecondary
                        )
                    }
                    IconButton(onClick = onOpenRules, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Rules", tint = colors.goldAccent)
                    }
                    Box {
                        IconButton(onClick = { onToggleChat(!isChatOpen) }, modifier = Modifier.size(48.dp)) {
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

            // Player Seats Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                room.members.forEach { member ->
                    CardSeatCard(
                        member = member,
                        table = tableState,
                        isTurn = member.uid == tableState.currentTurnUid,
                        isSelf = member.uid == selfUid,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Table Status Feed
            GlassPanel(
                accentBorderColor = if (isMyTurn) colors.goldBorder else colors.subtleBorder
            ) {
                Text(
                    text = if (isMyTurn) "YOUR TURN • ${tableState.lastActionSummary}" else tableState.lastActionSummary,
                    color = if (isMyTurn) colors.goldAccent else colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Main Game Felt Area
            when (room.gameType) {
                CardGameType.GO_FISH -> GoFishTableArea(
                    room = room,
                    tableState = tableState,
                    privateHand = privateHand,
                    selfUid = selfUid,
                    isMyTurn = isMyTurn,
                    isActionBusy = isActionBusy,
                    selectedTargetUid = selectedGoFishTargetUid,
                    selectedRank = selectedGoFishRank,
                    onSelectTarget = onSelectGoFishTarget,
                    onSelectRank = onSelectGoFishRank,
                    onSubmitAsk = onSubmitGoFishAsk,
                    modifier = Modifier.weight(1f)
                )

                CardGameType.CRAZY_EIGHT -> CrazyEightsTableArea(
                    tableState = tableState,
                    privateHand = privateHand,
                    isMyTurn = isMyTurn,
                    isActionBusy = isActionBusy,
                    onCardClick = onCrazyEightCardClick,
                    onDrawClick = onDrawCrazyEightCard,
                    modifier = Modifier.weight(1f)
                )

                CardGameType.MEMORY_MATCH -> MemoryMatchTableArea(
                    tableState = tableState,
                    isMyTurn = isMyTurn,
                    isActionBusy = isActionBusy,
                    onFlipSlot = onFlipMemoryCard,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (pendingEightCard != null) {
            RoyalDialog(
                title = "Choose Wild Suit (8)",
                icon = Icons.Default.Style,
                onDismissRequest = onCancelSuitPick
            ) {
                Text(
                    text = "You played ${pendingEightCard.shortText}. Pick the next active suit:",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardSuit.entries.forEach { suit ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onPickCrazyEightSuit(suit) },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.secondaryGlass,
                            border = BorderStroke(1.2.dp, colors.goldBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = suit.symbol,
                                    color = if (suit.isRed) colors.danger else colors.textPrimary,
                                    fontSize = 24.sp
                                )
                                Text(
                                    text = suit.label,
                                    color = colors.textPrimary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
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
                title = "${room.gameType.title} Chat",
                subtitle = "Room ${room.roomCode} • Casual Table",
                messages = chatMessages,
                inputText = chatInputText,
                quickEmojisEnabled = settings.quickEmojisEnabled,
                isLoadingOlder = false,
                onInputChange = onChatInputChange,
                onSendClick = { onSendChatText(null) },
                onQuickEmojiClick = onSendChatEmoji,
                onQuickPhraseClick = { p -> onSendChatText(p) },
                onLoadOlder = null,
                onReportMessage = null,
                onClose = { onToggleChat(false) },
                isFloatingOverlay = true
            )
        }

        if (showExitDialog) {
            RoyalDialog(
                title = "Pause or Leave Table?",
                icon = Icons.Default.Warning,
                onDismissRequest = onDismissExitDialog
            ) {
                Text(
                    text = "Pause and return to the card lobby, or abandon this room.",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
                RoyalPrimaryButton("Keep Playing", onClick = onDismissExitDialog, useGoldStyle = true, modifier = Modifier.fillMaxWidth())
                RoyalSecondaryButton("Pause & Return to Lobby", onClick = onPauseReturnLobby, modifier = Modifier.fillMaxWidth())
                RoyalSecondaryButton("Abandon Match", onClick = onAbandonMatch, borderColor = colors.danger.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CardSeatCard(
    member: CardRoomMember,
    table: CardTableState,
    isTurn: Boolean,
    isSelf: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val metric = when (table.gameType) {
        CardGameType.GO_FISH -> "${table.completedBooksByUid[member.uid]?.size ?: 0} Books • ${table.handCounts[member.uid] ?: 0} Cards"
        CardGameType.CRAZY_EIGHT -> "${table.handCounts[member.uid] ?: 0} Cards"
        CardGameType.MEMORY_MATCH -> "${table.memoryScores[member.uid] ?: 0} Pairs"
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (isTurn) colors.goldAccent.copy(alpha = 0.14f) else colors.secondaryGlass,
        border = BorderStroke(if (isTurn) 1.5.dp else 0.8.dp, if (isTurn) colors.goldAccent else colors.subtleBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PlayerAvatar(member.displayName, member.photoUrl, size = 26.dp, isOnline = member.isOnline)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isSelf) "You" else member.displayName,
                    color = colors.textPrimary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(metric, color = colors.accentCyan, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun GoFishTableArea(
    room: CardRoom,
    tableState: CardTableState,
    privateHand: List<PlayingCard>,
    selfUid: String?,
    isMyTurn: Boolean,
    isActionBusy: Boolean,
    selectedTargetUid: String?,
    selectedRank: CardRank?,
    onSelectTarget: (String) -> Unit,
    onSelectRank: (CardRank) -> Unit,
    onSubmitAsk: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val opponents = room.members.filter { it.uid != selfUid }
    val heldRanks = privateHand.map { it.rank }.distinct().sortedBy { it.orderValue }
    val myBooks = tableState.completedBooksByUid[selfUid].orEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        RoyalGameCard(highlightBorder = colors.accentBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("STOCK & BOOKS", color = colors.goldAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Stock remaining: ${tableState.stockCount} cards", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (myBooks.isEmpty()) "Your books: None yet" else "Your books: ${myBooks.joinToString(", ")}",
                        color = colors.accentCyan,
                        fontSize = 11.5.sp
                    )
                }
                PlayingCardBack(width = 50.dp, height = 72.dp, badgeText = tableState.stockCount.toString())
            }
        }

        // Ask Controls (when it's our turn and no ask pending)
        val pending = tableState.pendingGoFishAsk != null || tableState.pendingTransfer != null
        RoyalGameCard(highlightBorder = if (isMyTurn) colors.goldBorder else colors.subtleBorder) {
            Text(
                text = when {
                    pending -> "Resolving card request..."
                    isMyTurn -> "Select Opponent & Rank to Ask"
                    else -> "Waiting for opponent's move..."
                },
                color = colors.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
            if (isMyTurn && !pending) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    opponents.forEach { opp ->
                        val chosen = opp.uid == selectedTargetUid
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectTarget(opp.uid) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (chosen) colors.accentCyan.copy(alpha = 0.2f) else colors.secondaryGlass,
                            border = BorderStroke(1.dp, if (chosen) colors.accentCyan else colors.subtleBorder)
                        ) {
                            Text(
                                text = opp.displayName,
                                color = colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(heldRanks, key = { it.name }) { rank ->
                        val chosen = rank == selectedRank
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectRank(rank) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (chosen) colors.goldAccent else colors.secondaryGlass,
                            border = BorderStroke(1.dp, if (chosen) colors.goldAccent else colors.subtleBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = rank.shortLabel,
                                    color = if (chosen) colors.onGold else colors.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                RoyalPrimaryButton(
                    text = if (isActionBusy) "ASKING..." else "ASK FOR ${selectedRank?.displayName?.uppercase() ?: "RANK"}",
                    enabled = !isActionBusy && selectedTargetUid != null && selectedRank != null,
                    useGoldStyle = true,
                    onClick = onSubmitAsk,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Private Hand Tray
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Your Private Hand (${privateHand.size})",
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(privateHand, key = { it.cardId }) { card ->
                    PlayingCardFace(
                        card = card,
                        isSelected = card.rank == selectedRank,
                        isPlayable = true,
                        onClick = { onSelectRank(card.rank) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CrazyEightsTableArea(
    tableState: CardTableState,
    privateHand: List<PlayingCard>,
    isMyTurn: Boolean,
    isActionBusy: Boolean,
    onCardClick: (PlayingCard) -> Unit,
    onDrawClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val topCard = tableState.topDiscardCard

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        RoyalGameCard(highlightBorder = colors.goldBorder) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("DRAW STOCK", color = colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    PlayingCardBack(
                        width = 74.dp,
                        height = 104.dp,
                        badgeText = "${tableState.stockCount}",
                        onClick = if (isMyTurn && !isActionBusy) onDrawClick else null
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SUIT: ${tableState.activeSuit.symbol} ${tableState.activeSuit.label.uppercase()}",
                        color = colors.goldAccent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (topCard != null) {
                        PlayingCardFace(
                            card = topCard,
                            isPlayable = true,
                            width = 74.dp,
                            height = 104.dp
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Your Hand (${privateHand.size}) • Highlighted cards are playable",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                if (isMyTurn) {
                    RoyalSecondaryButton(
                        text = "Draw",
                        enabled = !isActionBusy,
                        onClick = onDrawClick
                    )
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(privateHand, key = { it.cardId }) { card ->
                    val playable = isMyTurn && !isActionBusy && CardGamesEngines.isPlayableInCrazyEights(card, tableState)
                    PlayingCardFace(
                        card = card,
                        isPlayable = playable,
                        onClick = { if (playable) onCardClick(card) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryMatchTableArea(
    tableState: CardTableState,
    isMyTurn: Boolean,
    isActionBusy: Boolean,
    onFlipSlot: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val canTap = isMyTurn && !isActionBusy && !tableState.awaitingMismatchReset
    val rows = tableState.memorySlots.chunked(4)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { rowSlots ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                rowSlots.forEach { slot ->
                    FlippableMemoryCard(
                        card = slot.card,
                        isFaceUp = slot.isFaceUp,
                        isMatched = slot.isMatched,
                        enabled = canTap,
                        onClick = { onFlipSlot(slot.index) }
                    )
                }
            }
        }
    }
}
