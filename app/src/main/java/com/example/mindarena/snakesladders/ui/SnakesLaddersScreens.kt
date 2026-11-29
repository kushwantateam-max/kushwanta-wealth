package com.example.mindarena.snakesladders.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRuleSection
import com.example.mindarena.ludo.ui.chat.RoyalLudoChatPanel
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.OnlineStatusIndicator
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.PremiumEmptyState
import com.example.mindarena.ludo.ui.components.PremiumSectionHeader
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.snakesladders.domain.SnakesLaddersCapacity
import com.example.mindarena.snakesladders.domain.SnakesLaddersEngine
import com.example.mindarena.snakesladders.domain.SnakesLaddersFinishRule
import com.example.mindarena.snakesladders.domain.SnakesLaddersHistoryItem
import com.example.mindarena.snakesladders.domain.SnakesLaddersPreviewConfig
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersState
import com.example.mindarena.snakesladders.domain.SnakesLaddersStats

@Composable
fun SnakesLaddersLobbyScreen(
    profileState: LudoDataState<LudoProfile>,
    onlineCountState: LudoDataState<Int>,
    statsState: LudoDataState<SnakesLaddersStats>,
    lobbyConfig: SnakesLaddersPreviewConfig,
    activeRoom: SnakesLaddersRoom?,
    recoverableRoom: SnakesLaddersRoom?,
    selfUid: String?,
    isBusy: Boolean,
    lobbyChatMessages: List<LudoChatMessage>,
    lobbyChatInput: String,
    quickEmojisEnabled: Boolean,
    onSelectTab: (LobbyEntryTab) -> Unit,
    onSelectCapacity: (SnakesLaddersCapacity) -> Unit,
    onSelectFinishRule: (SnakesLaddersFinishRule) -> Unit,
    onJoinCodeChange: (String) -> Unit,
    onFindPublicMatch: () -> Unit,
    onCreatePrivateRoom: () -> Unit,
    onJoinRoomByCode: () -> Unit,
    onToggleReady: () -> Unit,
    onStartMatch: () -> Unit,
    onLeaveOrCancelRoom: () -> Unit,
    onResumeRecoverableRoom: () -> Unit,
    onInviteFriends: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenRules: () -> Unit,
    onLobbyChatInputChange: (String) -> Unit,
    onSendLobbyChatText: (String?) -> Unit,
    onSendLobbyChatEmoji: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val clipboard = LocalClipboardManager.current
    var copiedNotice by remember { mutableStateOf(false) }

    val readyProfile = (profileState as? LudoDataState.Ready)?.data
    val stats = (statsState as? LudoDataState.Ready)?.data ?: SnakesLaddersStats()
    val onlineCount = (onlineCountState as? LudoDataState.Ready)?.data
    val isSeated = activeRoom != null && !selfUid.isNullOrBlank() && activeRoom.members.any { it.uid == selfUid }
    val isHost = activeRoom != null && activeRoom.hostUid == selfUid
    val selfMember = activeRoom?.members?.firstOrNull { it.uid == selfUid }
    val startError = activeRoom?.let { r ->
        selfUid?.let { uid -> SnakesLaddersEngine.validateHostStartMatch(r, uid) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("snakes_ladders_lobby_screen"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Mind Arena",
                            tint = colors.textPrimary
                        )
                    }
                    Column {
                        Text(
                            text = "SNAKES & LADDERS",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = "Classic 1–100 Online • Zero Ads • Free Play",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Row {
                    IconButton(onClick = onOpenHistory, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.History, contentDescription = "Match History", tint = colors.goldAccent)
                    }
                    IconButton(onClick = onOpenRules, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Rules", tint = colors.accentCyan)
                    }
                }
            }
        }

        // Player ID & Quick Stats Card
        item {
            RoyalGameCard(highlightBorder = colors.goldBorder) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        PlayerAvatar(
                            displayName = readyProfile?.displayName ?: "Player",
                            photoUrl = readyProfile?.photoUrl,
                            size = 46.dp,
                            borderColor = colors.goldAccent,
                            isOnline = readyProfile?.isOnline == true
                        )
                        Column {
                            Text(
                                text = readyProfile?.displayName ?: "Syncing Player...",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = readyProfile?.playerId?.displayCode ?: "KSH-......",
                                color = colors.goldAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${stats.matchesWon}W / ${stats.matchesPlayed}P",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = if (onlineCount != null) "$onlineCount online now" else "Live RTDB",
                            color = colors.accentCyan,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }

        if (recoverableRoom != null && !isSeated) {
            item {
                RoyalGameCard(highlightBorder = colors.accentCyan) {
                    Text(
                        text = "Active Match Available (${recoverableRoom.roomCode})",
                        color = colors.accentCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Tap below to reconnect to your ongoing Snakes & Ladders match.",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    RoyalPrimaryButton(
                        text = "RESUME MATCH",
                        icon = Icons.Default.PlayArrow,
                        onClick = onResumeRecoverableRoom,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (!isSeated) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LobbyEntryTab.entries.forEach { tab ->
                        val selected = lobbyConfig.activeTab == tab
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectTab(tab) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) colors.accentCyan.copy(alpha = 0.16f) else colors.secondaryGlass,
                            border = BorderStroke(1.dp, if (selected) colors.accentCyan else colors.subtleBorder)
                        ) {
                            Text(
                                text = tab.title,
                                color = if (selected) colors.accentCyan else colors.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        if (activeRoom != null) {
            item {
                RoyalGameCard(highlightBorder = colors.goldBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${activeRoom.roomType.name} ROOM CODE",
                                color = colors.accentCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = activeRoom.roomCode,
                                color = colors.goldAccent,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.sp
                            )
                            Text(
                                text = if (copiedNotice) "Code copied!" else "${activeRoom.members.size}/${activeRoom.maxPlayers.playerCount} seated • ${activeRoom.finishRule.title}",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(activeRoom.roomCode))
                                copiedNotice = true
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy room code", tint = colors.goldAccent)
                        }
                    }
                }
            }
        }

        if (!isSeated && lobbyConfig.activeTab == LobbyEntryTab.JOIN_ROOM) {
            item {
                RoyalGameCard(highlightBorder = colors.accentBorder) {
                    Text(
                        text = "Enter Room Code",
                        color = colors.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = lobbyConfig.joinCodeInput,
                        onValueChange = onJoinCodeChange,
                        singleLine = true,
                        label = { Text("6-Char Code") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.subtleBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    RoyalPrimaryButton(
                        text = if (isBusy) "JOINING..." else "JOIN ROOM",
                        icon = Icons.Default.MeetingRoom,
                        enabled = !isBusy && lobbyConfig.joinCodeInput.isNotBlank(),
                        onClick = onJoinRoomByCode,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Rules & Capacity selector (visible pre-match or to host)
        if (!isSeated && lobbyConfig.activeTab != LobbyEntryTab.JOIN_ROOM || isHost) {
            item {
                PremiumSectionHeader(
                    title = "Table Format & 100-Square Rule",
                    subtitle = "Choose seat capacity (2P/3P/4P) and finish rule"
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SnakesLaddersCapacity.entries.forEach { cap ->
                        val activeCap = (activeRoom?.maxPlayers ?: lobbyConfig.capacity) == cap
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectCapacity(cap) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (activeCap) colors.goldAccent.copy(alpha = 0.16f) else colors.secondaryGlass,
                            border = BorderStroke(1.dp, if (activeCap) colors.goldAccent else colors.subtleBorder)
                        ) {
                            Text(
                                text = cap.label,
                                color = if (activeCap) colors.goldAccent else colors.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnakesLaddersFinishRule.entries.forEach { rule ->
                        val selectedRule = (activeRoom?.finishRule ?: lobbyConfig.finishRule) == rule
                        GlassPanel(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onSelectFinishRule(rule) },
                            accentBorderColor = if (selectedRule) colors.accentCyan else colors.subtleBorder
                        ) {
                            Text(
                                text = rule.title,
                                color = if (selectedRule) colors.accentCyan else colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = rule.description,
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }
        }

        if (!isSeated && lobbyConfig.activeTab != LobbyEntryTab.JOIN_ROOM) {
            item {
                RoyalPrimaryButton(
                    text = if (isBusy) "MATCHING..." else if (lobbyConfig.activeTab == LobbyEntryTab.ONLINE_MATCHMAKING) "FIND LIVE MATCH" else "CREATE PRIVATE ROOM",
                    icon = if (lobbyConfig.activeTab == LobbyEntryTab.ONLINE_MATCHMAKING) Icons.Default.Search else Icons.Default.AddBox,
                    enabled = !isBusy,
                    useGoldStyle = lobbyConfig.activeTab == LobbyEntryTab.PRIVATE_ROOM,
                    onClick = if (lobbyConfig.activeTab == LobbyEntryTab.ONLINE_MATCHMAKING) onFindPublicMatch else onCreatePrivateRoom,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "snakes_ladders_enter_room_btn"
                )
            }
        }

        if (isSeated && activeRoom != null) {
            item {
                PremiumSectionHeader(
                    title = "Seated Players (${activeRoom.members.size}/${activeRoom.maxPlayers.playerCount})",
                    subtitle = "Tap Ready when all players are seated"
                )
            }
            items(activeRoom.members, key = { it.uid }) { member ->
                val seatColor = Color(member.tokenColor.primaryHex)
                RoyalGameCard(highlightBorder = seatColor.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PlayerAvatar(
                            displayName = member.displayName,
                            photoUrl = member.photoUrl,
                            size = 42.dp,
                            borderColor = seatColor,
                            isOnline = member.isOnline
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.displayName + if (member.isHost) " (Host)" else "",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${member.playerId} • ${member.tokenColor.displayName}",
                                color = seatColor,
                                fontSize = 11.sp
                            )
                        }
                        OnlineStatusIndicator(isOnline = member.isReady, label = if (member.isReady) "READY" else "WAITING")
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RoyalSecondaryButton(
                            text = if (selfMember?.isReady == true) "Unready" else "Ready Up",
                            icon = Icons.Default.Check,
                            onClick = onToggleReady,
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        )
                        if (!activeRoom.isFull) {
                            RoyalSecondaryButton(
                                text = "Invite Friends",
                                icon = Icons.Default.GroupAdd,
                                onClick = onInviteFriends,
                                borderColor = colors.goldBorder,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (isHost) {
                        RoyalPrimaryButton(
                            text = if (startError == null) "START MATCH" else startError,
                            icon = Icons.Default.PlayArrow,
                            enabled = !isBusy && startError == null,
                            useGoldStyle = true,
                            onClick = onStartMatch,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "snakes_ladders_start_match_btn"
                        )
                    }
                    RoyalSecondaryButton(
                        text = if (isHost) "Cancel Room" else "Leave Room",
                        enabled = !isBusy,
                        onClick = onLeaveOrCancelRoom,
                        borderColor = colors.danger.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            item {
                RoyalLudoChatPanel(
                    title = "Room Lobby Chat",
                    subtitle = "Room ${activeRoom.roomCode}",
                    messages = lobbyChatMessages,
                    inputText = lobbyChatInput,
                    quickEmojisEnabled = quickEmojisEnabled,
                    isLoadingOlder = false,
                    onInputChange = onLobbyChatInputChange,
                    onSendClick = { onSendLobbyChatText(null) },
                    onQuickEmojiClick = onSendLobbyChatEmoji,
                    onQuickPhraseClick = { p -> onSendLobbyChatText(p) },
                    onLoadOlder = null,
                    onReportMessage = null,
                    onClose = null,
                    isFloatingOverlay = false
                )
            }
        }
    }
}

@Composable
fun SnakesLaddersHistoryScreen(
    historyState: LudoDataState<List<SnakesLaddersHistoryItem>>,
    statsState: LudoDataState<SnakesLaddersStats>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val stats = (statsState as? LudoDataState.Ready)?.data ?: SnakesLaddersStats()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                }
                Column {
                    Text("SNAKES & LADDERS HISTORY", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text("Separate stats & 1–100 match records", color = colors.accentCyan, fontSize = 11.5.sp)
                }
            }
        }
        item {
            RoyalGameCard(highlightBorder = colors.goldBorder) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SlStatCell("Matches", stats.matchesPlayed.toString(), colors.textPrimary)
                    SlStatCell("Wins", stats.matchesWon.toString(), colors.goldAccent)
                    SlStatCell("Ladders", stats.totalLaddersClimbed.toString(), colors.onlineGreen)
                    SlStatCell("Snakes", stats.totalSnakesHit.toString(), colors.danger)
                }
            }
        }
        when (historyState) {
            LudoDataState.Loading -> item { RoyalLoadingIndicator("Loading Snakes & Ladders history...") }
            is LudoDataState.Unavailable -> item {
                PremiumEmptyState(title = "Unavailable", description = historyState.reason)
            }
            is LudoDataState.Ready -> {
                if (historyState.data.isEmpty()) {
                    item {
                        PremiumEmptyState(
                            title = "No Completed Matches Yet",
                            description = "Play an online Snakes & Ladders match to see your climb history and statistics here."
                        )
                    }
                } else {
                    items(historyState.data, key = { it.matchId }) { item ->
                        RoyalGameCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.resultLabel} • #${item.placement} of ${item.playerCount}",
                                        color = if (item.placement == 1) colors.goldAccent else colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "${item.finishRule.title} • Winner: ${item.winnerName}",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                    Text(
                                        text = "Rolls ${item.rollsCount} • Ladders ${item.laddersClimbed} • Snakes ${item.snakesSlid}",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(item.dateLabel, color = colors.textSecondary, fontSize = 10.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SlStatCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Black)
        Text(label, color = RoyalLudoTheme.colors.textSecondary, fontSize = 11.sp)
    }
}

@Composable
fun SnakesLaddersRulesScreen(
    rules: List<LudoRuleSection>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                }
                Text("OFFICIAL RULES", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
            }
        }
        items(rules, key = { it.id }) { section ->
            RoyalGameCard(highlightBorder = colors.accentBorder) {
                Text(section.title, color = colors.goldAccent, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(section.summary, color = colors.textPrimary, fontSize = 12.5.sp)
                Spacer(modifier = Modifier.height(6.dp))
                section.bulletPoints.forEach { pt ->
                    Text("• $pt", color = colors.textSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun SnakesLaddersResultsScreen(
    room: SnakesLaddersRoom?,
    gameState: SnakesLaddersState?,
    selfUid: String?,
    onPlayAgain: () -> Unit,
    onExitToHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val winnerMember = room?.members?.firstOrNull { it.uid == gameState?.winnerUid }
    val didWin = !selfUid.isNullOrBlank() && gameState?.winnerUid == selfUid

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            RoyalGameCard(highlightBorder = colors.goldBorder) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = "Winner",
                        tint = colors.goldAccent,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = if (didWin) "SQUARE 100 VICTORY!" else "MATCH COMPLETED",
                        color = colors.goldAccent,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Winner: ${winnerMember?.displayName ?: "Champion"}",
                        color = colors.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (room != null && gameState != null) {
            val ranked = gameState.placements.ifEmpty { room.members.map { it.uid } }
            items(ranked.mapIndexed { idx, uid -> idx to uid }, key = { it.second }) { (idx, uid) ->
                val member = room.members.firstOrNull { it.uid == uid }
                RoyalGameCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "#${idx + 1} ${member?.displayName ?: "Player"}",
                                color = if (idx == 0) colors.goldAccent else colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Square ${gameState.positions[uid] ?: 0} • Rolls ${gameState.rollsByUid[uid] ?: 0} • Ladders ${gameState.laddersByUid[uid] ?: 0} • Snakes ${gameState.snakesByUid[uid] ?: 0}",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }
            }
        }
        item {
            RoyalPrimaryButton(
                text = "PLAY AGAIN",
                icon = Icons.Default.PlayArrow,
                useGoldStyle = true,
                onClick = onPlayAgain,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            RoyalSecondaryButton(
                text = "Back to Mind Arena",
                onClick = onExitToHub,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
