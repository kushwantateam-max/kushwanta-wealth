package com.example.mindarena.cardgames.ui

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
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.cardgames.domain.CardGameStats
import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardLobbyConfig
import com.example.mindarena.cardgames.domain.CardMatchHistoryItem
import com.example.mindarena.cardgames.domain.CardRoom
import com.example.mindarena.cardgames.domain.CardTableState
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

@Composable
fun CardGamesSelectorScreen(
    profileState: LudoDataState<LudoProfile>,
    onlineCountState: LudoDataState<Int>,
    allStatsState: LudoDataState<Map<CardGameType, CardGameStats>>,
    recoverableRoom: CardRoom?,
    onSelectGame: (CardGameType) -> Unit,
    onResumeRecoverableRoom: () -> Unit,
    onOpenFriends: () -> Unit,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val readyProfile = (profileState as? LudoDataState.Ready)?.data
    val statsMap = (allStatsState as? LudoDataState.Ready)?.data.orEmpty()
    val onlineCount = (onlineCountState as? LudoDataState.Ready)?.data

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("card_games_selector_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                    Column {
                        Text("CASUAL CARD GAMES", color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Black)
                        Text("Free Online Play • Zero Wagering • Zero Ads", color = colors.accentCyan, fontSize = 11.sp)
                    }
                }
                IconButton(onClick = onOpenHistory, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.History, contentDescription = "Card History", tint = colors.goldAccent)
                }
            }
        }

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
                            size = 44.dp,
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
                                text = "${readyProfile?.playerId?.displayCode ?: "KSH-......"} • ${onlineCount?.let { "$it online" } ?: "RTDB Live"}",
                                color = colors.goldAccent,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    RoyalSecondaryButton(text = "Friends", onClick = onOpenFriends)
                }
            }
        }

        if (recoverableRoom != null) {
            item {
                RoyalGameCard(highlightBorder = colors.accentCyan) {
                    Text(
                        text = "Resume Active ${recoverableRoom.gameType.title} (${recoverableRoom.roomCode})",
                        color = colors.accentCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    RoyalPrimaryButton(
                        text = "RESUME TABLE",
                        icon = Icons.Default.PlayArrow,
                        onClick = onResumeRecoverableRoom,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            PremiumSectionHeader(
                title = "Choose a Card Table",
                subtitle = "Play online with friends via KSH-XXXXXX or live matchmaking"
            )
        }

        items(CardGameType.entries, key = { it.id }) { game ->
            val st = statsMap[game] ?: CardGameStats(game)
            RoyalGameCard(
                highlightBorder = colors.accentBorder,
                onClick = { onSelectGame(game) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.goldAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Style, contentDescription = game.title, tint = colors.goldAccent)
                        }
                        Column {
                            Text(game.title, color = colors.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Black)
                            Text(game.subtitle, color = colors.textSecondary, fontSize = 12.sp)
                            Text(
                                text = "${game.badge} • ${st.matchesWon}W / ${st.matchesPlayed}P",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    RoyalPrimaryButton(
                        text = "Play",
                        useGoldStyle = true,
                        onClick = { onSelectGame(game) }
                    )
                }
            }
        }
    }
}

@Composable
fun CardGamesLobbyScreen(
    lobbyConfig: CardLobbyConfig,
    activeRoom: CardRoom?,
    selfUid: String?,
    isBusy: Boolean,
    lobbyChatMessages: List<LudoChatMessage>,
    lobbyChatInput: String,
    quickEmojisEnabled: Boolean,
    onSelectTab: (LobbyEntryTab) -> Unit,
    onSelectMaxPlayers: (Int) -> Unit,
    onToggleQueenSkipsTurn: () -> Unit,
    onJoinCodeChange: (String) -> Unit,
    onFindPublicMatch: () -> Unit,
    onCreatePrivateRoom: () -> Unit,
    onJoinRoomByCode: () -> Unit,
    onToggleReady: () -> Unit,
    onStartMatch: () -> Unit,
    onLeaveOrCancelRoom: () -> Unit,
    onInviteFriends: () -> Unit,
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

    val game = activeRoom?.gameType ?: lobbyConfig.selectedGameType
    val isSeated = activeRoom != null && !selfUid.isNullOrBlank() && activeRoom.members.any { it.uid == selfUid }
    val isHost = activeRoom != null && activeRoom.hostUid == selfUid
    val selfMember = activeRoom?.members?.firstOrNull { it.uid == selfUid }
    val canStart = activeRoom != null && isHost &&
        activeRoom.members.size >= activeRoom.gameType.minPlayers &&
        activeRoom.members.all { it.isReady }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("card_games_lobby_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                    Column {
                        Text(game.title.uppercase(), color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        Text("${game.badge} • Casual Online Lobby", color = colors.accentCyan, fontSize = 11.sp)
                    }
                }
                IconButton(onClick = onOpenRules, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = "Rules", tint = colors.goldAccent)
                }
            }
        }

        if (!isSeated) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            Text("TABLE CODE", color = colors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            Text(activeRoom.roomCode, color = colors.goldAccent, fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                            Text(
                                text = if (copiedNotice) "Code copied!" else "${activeRoom.members.size}/${activeRoom.maxPlayers} players seated",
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
                    OutlinedTextField(
                        value = lobbyConfig.joinCodeInput,
                        onValueChange = onJoinCodeChange,
                        singleLine = true,
                        label = { Text("Enter 6-Char Room Code") },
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
                        text = if (isBusy) "JOINING..." else "JOIN TABLE",
                        icon = Icons.Default.MeetingRoom,
                        enabled = !isBusy && lobbyConfig.joinCodeInput.isNotBlank(),
                        onClick = onJoinRoomByCode,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (!isSeated && lobbyConfig.activeTab != LobbyEntryTab.JOIN_ROOM) {
            if (game.maxPlayers > game.minPlayers) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        (game.minPlayers..game.maxPlayers).forEach { count ->
                            val selected = lobbyConfig.maxPlayers == count
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSelectMaxPlayers(count) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) colors.goldAccent.copy(alpha = 0.16f) else colors.secondaryGlass,
                                border = BorderStroke(1.dp, if (selected) colors.goldAccent else colors.subtleBorder)
                            ) {
                                Text(
                                    text = "$count Players",
                                    color = if (selected) colors.goldAccent else colors.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (game == CardGameType.CRAZY_EIGHT) {
                item {
                    GlassPanel {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Queen Skips Next Player", color = colors.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                Text("Optional classic Crazy Eights house rule", color = colors.textSecondary, fontSize = 11.5.sp)
                            }
                            Switch(checked = lobbyConfig.queenSkipsTurn, onCheckedChange = { onToggleQueenSkipsTurn() })
                        }
                    }
                }
            }
            item {
                RoyalPrimaryButton(
                    text = if (isBusy) "MATCHING..." else if (lobbyConfig.activeTab == LobbyEntryTab.ONLINE_MATCHMAKING) "FIND ONLINE TABLE" else "CREATE PRIVATE TABLE",
                    icon = if (lobbyConfig.activeTab == LobbyEntryTab.ONLINE_MATCHMAKING) Icons.Default.Search else Icons.Default.AddBox,
                    enabled = !isBusy,
                    useGoldStyle = lobbyConfig.activeTab == LobbyEntryTab.PRIVATE_ROOM,
                    onClick = if (lobbyConfig.activeTab == LobbyEntryTab.ONLINE_MATCHMAKING) onFindPublicMatch else onCreatePrivateRoom,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (isSeated && activeRoom != null) {
            items(activeRoom.members, key = { it.uid }) { member ->
                RoyalGameCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PlayerAvatar(member.displayName, member.photoUrl, size = 40.dp, isOnline = member.isOnline)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = member.displayName + if (member.isHost) " (Host)" else "",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(member.playerId, color = colors.goldAccent, fontSize = 11.sp)
                        }
                        OnlineStatusIndicator(isOnline = member.isReady, label = if (member.isReady) "READY" else "WAITING")
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            text = if (canStart) "DEAL & START GAME" else "Wait for Players & Ready",
                            icon = Icons.Default.PlayArrow,
                            enabled = !isBusy && canStart,
                            useGoldStyle = true,
                            onClick = onStartMatch,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    RoyalSecondaryButton(
                        text = if (isHost) "Cancel Table" else "Leave Table",
                        enabled = !isBusy,
                        onClick = onLeaveOrCancelRoom,
                        borderColor = colors.danger.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            item {
                RoyalLudoChatPanel(
                    title = "Table Lobby Chat",
                    subtitle = "Room ${activeRoom.roomCode}",
                    messages = lobbyChatMessages,
                    inputText = lobbyChatInput,
                    quickEmojisEnabled = quickEmojisEnabled,
                    isLoadingOlder = false,
                    onInputChange = onLobbyChatInputChange,
                    onSendClick = { onSendLobbyChatText(null) },
                    onQuickEmojiClick = onSendLobbyChatEmoji,
                    onQuickPhraseClick = { onSendLobbyChatText(it) },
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
fun CardGamesHistoryScreen(
    historyState: LudoDataState<List<CardMatchHistoryItem>>,
    allStatsState: LudoDataState<Map<CardGameType, CardGameStats>>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val statsMap = (allStatsState as? LudoDataState.Ready)?.data.orEmpty()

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
                    Text("CARD GAMES HISTORY", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
                    Text("Per-game stats & completed tables", color = colors.accentCyan, fontSize = 11.sp)
                }
            }
        }
        items(CardGameType.entries, key = { it.id }) { gt ->
            val st = statsMap[gt] ?: CardGameStats(gt)
            RoyalGameCard(highlightBorder = colors.goldBorder) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(gt.title, color = colors.goldAccent, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${st.matchesWon}W / ${st.matchesPlayed}P (${st.winRatePercent}%)", color = colors.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        when (historyState) {
            LudoDataState.Loading -> item { RoyalLoadingIndicator("Loading Card Games history...") }
            is LudoDataState.Unavailable -> item { PremiumEmptyState(title = "Unavailable", description = historyState.reason) }
            is LudoDataState.Ready -> {
                if (historyState.data.isEmpty()) {
                    item {
                        PremiumEmptyState(
                            title = "No Completed Card Matches",
                            description = "Play Go Fish, Crazy Eights, or Memory Match Cards to record your separate match history."
                        )
                    }
                } else {
                    items(historyState.data, key = { it.matchId }) { item ->
                        RoyalGameCard {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.gameType.title} • ${item.resultLabel}",
                                        color = if (item.resultLabel == "WIN") colors.goldAccent else colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text("Winner: ${item.winnerName} • ${item.scoreSummary}", color = colors.textSecondary, fontSize = 11.5.sp)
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
fun CardGamesRulesScreen(
    gameTitle: String,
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
                Text("${gameTitle.uppercase()} RULES", color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
            }
        }
        items(rules, key = { it.id }) { s ->
            RoyalGameCard(highlightBorder = colors.accentBorder) {
                Text(s.title, color = colors.goldAccent, fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(s.summary, color = colors.textPrimary, fontSize = 12.5.sp)
                Spacer(modifier = Modifier.height(6.dp))
                s.bulletPoints.forEach { b ->
                    Text("• $b", color = colors.textSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun CardGamesResultsScreen(
    room: CardRoom?,
    tableState: CardTableState?,
    selfUid: String?,
    onPlayAgain: () -> Unit,
    onExitToHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val winnerName = when {
        tableState?.isTie == true -> "Draw / Tie!"
        else -> room?.members?.firstOrNull { it.uid == tableState?.winnerUid }?.displayName ?: "Champion"
    }
    val didWin = !selfUid.isNullOrBlank() && tableState?.winnerUid == selfUid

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
                    Icon(Icons.Default.EmojiEvents, contentDescription = "Winner", tint = colors.goldAccent, modifier = Modifier.size(44.dp))
                    Text(
                        text = when {
                            tableState?.isTie == true -> "FRIENDLY TIE!"
                            didWin -> "CASUAL VICTORY!"
                            else -> "TABLE COMPLETED"
                        },
                        color = colors.goldAccent,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text("${room?.gameType?.title ?: "Card Match"} • Winner: $winnerName", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (room != null && tableState != null) {
            val order = tableState.placements.ifEmpty { room.members.map { it.uid } }
            items(order.mapIndexed { idx, uid -> idx to uid }, key = { it.second }) { (idx, uid) ->
                val member = room.members.firstOrNull { it.uid == uid }
                val score = when (room.gameType) {
                    CardGameType.GO_FISH -> "${tableState.completedBooksByUid[uid]?.size ?: 0} Books"
                    CardGameType.MEMORY_MATCH -> "${tableState.memoryScores[uid] ?: 0} Pairs"
                    CardGameType.CRAZY_EIGHT -> "${tableState.handCounts[uid] ?: 0} Cards Left"
                }
                RoyalGameCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("#${idx + 1} ${member?.displayName ?: "Player"}", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(score, color = colors.accentCyan, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
        item {
            RoyalPrimaryButton("PLAY AGAIN", icon = Icons.Default.PlayArrow, useGoldStyle = true, onClick = onPlayAgain, modifier = Modifier.fillMaxWidth())
        }
        item {
            RoyalSecondaryButton("Back to Mind Arena", onClick = onExitToHub, modifier = Modifier.fillMaxWidth())
        }
    }
}
