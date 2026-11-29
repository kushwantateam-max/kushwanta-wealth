package com.example.mindarena.ludo.ui.lobby

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoMatchRewardConfig
import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoMatchmakingStatus
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomPreview
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.domain.model.MatchmakingPhase
import com.example.mindarena.ludo.ui.chat.RoyalLudoChatPanel
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.GoldCoinDisplay
import com.example.mindarena.ludo.ui.components.PremiumPlayerCard
import com.example.mindarena.ludo.ui.components.PremiumSectionHeader
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalGameModeCard
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme

@Composable
fun RoyalLudoLobbyScreen(
    lobby: LudoRoomPreview,
    activeRoom: LudoRoom?,
    selfUid: String?,
    wallet: LudoCoinWallet? = null,
    cosmeticsState: LudoPlayerCosmeticsState = LudoPlayerCosmeticsState(),
    matchmakingStatus: LudoMatchmakingStatus,
    isBusy: Boolean,
    lobbyChatMessages: List<LudoChatMessage>,
    lobbyChatInput: String,
    quickEmojisEnabled: Boolean,
    isLoadingOlderChat: Boolean,
    onSelectTab: (LobbyEntryTab) -> Unit,
    onSelectMode: (LudoGameMode) -> Unit,
    onSelectCapacity: (LudoMatchCapacity) -> Unit,
    onSelectMatchFormat: (LudoMatchFormat) -> Unit = { format -> onSelectCapacity(format.capacity) },
    onAssignTeam: (String, String) -> Unit = { _, _ -> },
    onSelectPlayTier: (LudoPlayTier) -> Unit,
    onSelectHostColor: (LudoTokenColor) -> Unit,
    onJoinCodeChange: (String) -> Unit,
    onFindPublicMatch: () -> Unit,
    onCancelPublicMatchmaking: () -> Unit,
    onCreatePrivateRoom: () -> Unit,
    onJoinPrivateRoomByCode: () -> Unit,
    onToggleReady: () -> Unit,
    onKickMember: (String) -> Unit,
    onCancelRoom: () -> Unit,
    onLeaveRoom: () -> Unit,
    onStartMatch: () -> Unit,
    onInviteFriends: () -> Unit,
    onOpenWallet: () -> Unit = {},
    onLobbyChatInputChange: (String) -> Unit,
    onSendLobbyChatText: (String?) -> Unit,
    onSendLobbyChatEmoji: (String) -> Unit,
    onLoadOlderLobbyChat: () -> Unit,
    onReportLobbyMessage: (LudoChatMessage) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var copiedNotice by remember { mutableStateOf(false) }
    val roomTheme = RoyalLudoCosmeticCatalog.roomThemeOrDefault(cosmeticsState.equippedRoomThemeId)
    val roomThemeAccent = Color(roomTheme.secondaryHex)
    val equippedFrameColor = RoyalLudoCosmeticCatalog.findById(cosmeticsState.equippedProfileFrameId)
        ?.let { Color(it.primaryHex) }

    val isSeatedInRoom = activeRoom != null && !selfUid.isNullOrBlank() &&
        activeRoom.members.any { it.uid == selfUid }
    val isHost = activeRoom != null && !selfUid.isNullOrBlank() && activeRoom.hostUid == selfUid
    val selfMember = activeRoom?.members?.firstOrNull { it.uid == selfUid }
    val takenColorsByOthers = activeRoom?.members
        ?.filter { it.uid != selfUid }
        ?.map { it.tokenColor }
        ?.toSet()
        ?: emptySet()

    val startValidationError = if (activeRoom != null && selfUid != null) {
        RoyalLudoEngine.validateHostStartMatch(activeRoom, selfUid)
    } else {
        null
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .testTag("royal_ludo_lobby_screen"),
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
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
                            text = if (isSeatedInRoom) "LIVE ROOM LOBBY" else "MATCH LOBBY",
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp
                        )
                        val subtitle = when {
                            activeRoom != null ->
                                "${activeRoom.roomType.name} • ${activeRoom.matchFormat.shortLabel} • ${activeRoom.members.size}/${activeRoom.maxPlayers.playerCount} Seated"
                            else -> "Free Entry • ${roomTheme.name}"
                        }
                        Text(
                            text = subtitle,
                            color = colors.accentCyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                GoldCoinDisplay(
                    balance = wallet?.balance,
                    statusLabel = if (wallet?.balance == null) "Coins" else null,
                    onClick = onOpenWallet
                )
            }
        }

        // Entry Mode Tabs (disabled switching once seated in an active room)
        if (!isSeatedInRoom) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LobbyEntryTab.entries.forEach { tab ->
                        val selected = lobby.activeTab == tab
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectTab(tab) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) colors.accentCyan.copy(alpha = 0.16f) else colors.secondaryGlass,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.accentCyan else colors.subtleBorder
                            )
                        ) {
                            Text(
                                text = tab.title,
                                color = if (selected) colors.accentCyan else colors.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Active Room Code Share Card (once seated)
        if (activeRoom != null) {
            item {
                RoyalGameCard(highlightBorder = roomThemeAccent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${activeRoom.roomType.name} ROOM CODE • ${roomTheme.name.uppercase()}",
                                color = roomThemeAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.7.sp
                            )
                            Text(
                                text = activeRoom.roomCode,
                                color = colors.goldAccent,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.sp
                            )
                            Text(
                                text = if (copiedNotice) "Room code copied to clipboard" else "Share this code with friends to join directly",
                                color = if (copiedNotice) colors.accentCyan else colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(activeRoom.roomCode))
                                    copiedNotice = true
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy room code",
                                    tint = colors.goldAccent
                                )
                            }
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(
                                            Intent.EXTRA_TEXT,
                                            "Join my Royal Ludo Online table in KUSHWANTA! Room Code: ${activeRoom.roomCode}"
                                        )
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Royal Ludo Code"))
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Share room code",
                                    tint = colors.accentCyan
                                )
                            }
                        }
                    }
                }
            }
        }

        // Join Room by Code Panel
        if (!isSeatedInRoom && lobby.activeTab == LobbyEntryTab.JOIN_ROOM) {
            item {
                RoyalGameCard(highlightBorder = colors.accentBorder) {
                    Text(
                        text = "Enter Private Room Code",
                        color = colors.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = lobby.joinCodeInput,
                        onValueChange = onJoinCodeChange,
                        singleLine = true,
                        label = { Text("6-Char Code (e.g. K7M4XP)") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.subtleBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    RoyalPrimaryButton(
                        text = if (isBusy) "JOINING..." else "JOIN ROOM",
                        icon = Icons.Default.MeetingRoom,
                        enabled = !isBusy && lobby.joinCodeInput.isNotBlank(),
                        onClick = onJoinPrivateRoomByCode,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "ludo_join_room_submit_btn"
                    )
                }
            }
        }

        // Matchmaking Searching Indicator (Genuine waiting state, zero bots/timers)
        if (matchmakingStatus.phase == MatchmakingPhase.SEARCHING ||
            (activeRoom != null && activeRoom.roomType.name == "PUBLIC" && !activeRoom.isFull)
        ) {
            item {
                GlassPanel(accentBorderColor = colors.accentBorder) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = colors.accentCyan,
                            strokeWidth = 2.5.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Searching Live Players...",
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = matchmakingStatus.message
                                    ?: "Waiting for authenticated opponents on Firebase RTDB.",
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        RoyalSecondaryButton(
                            text = "Cancel",
                            icon = Icons.Default.Cancel,
                            enabled = !isBusy,
                            onClick = onCancelPublicMatchmaking,
                            borderColor = colors.danger.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }

        // Rules & Capacity Controls (Editable pre-match by host or before creating room)
        val canConfigureRules = !isSeatedInRoom || isHost
        if (lobby.activeTab != LobbyEntryTab.JOIN_ROOM || isSeatedInRoom) {
            if (canConfigureRules) {
                item {
                    PremiumSectionHeader(
                        title = "Match Rules & Capacity",
                        subtitle = if (isHost) "Host configures board pace & seat count" else "Select mode, seats & token color"
                    )
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LudoGameMode.entries.forEach { mode ->
                            RoyalGameModeCard(
                                mode = mode,
                                isSelected = lobby.mode == mode,
                                showCoinCost = lobby.playTier == LudoPlayTier.COIN_PLAY,
                                onClick = { onSelectMode(mode) }
                            )
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Match Format (Solo & Team)",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(LudoMatchFormat.SOLO_2P, LudoMatchFormat.SOLO_4P).forEach { format ->
                                val selected = lobby.matchFormat == format
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onSelectMatchFormat(format) }
                                        .testTag("ludo_format_${format.id.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.goldAccent.copy(alpha = 0.16f) else colors.secondaryGlass,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) colors.goldAccent else colors.subtleBorder
                                    )
                                ) {
                                    Text(
                                        text = format.label,
                                        color = if (selected) colors.goldAccent else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(LudoMatchFormat.TEAM_1V1, LudoMatchFormat.TEAM_2V2).forEach { format ->
                                val selected = lobby.matchFormat == format
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onSelectMatchFormat(format) }
                                        .testTag("ludo_format_${format.id.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.accentCyan.copy(alpha = 0.16f) else colors.secondaryGlass,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) colors.accentCyan else colors.subtleBorder
                                    )
                                ) {
                                    Text(
                                        text = format.label,
                                        color = if (selected) colors.accentCyan else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Free Match Entry & System Reward Disclosure (0 Coins required across all modes!)
            item {
                val coinBalance = wallet?.balance ?: 0L
                val rewardHint = when (lobby.matchFormat) {
                    LudoMatchFormat.SOLO_2P ->
                        "1st: +${RoyalLudoMatchRewardConfig.SOLO_TWO_PLAYER_FIRST_REWARD} Coins (+Skill up to ${RoyalLudoMatchRewardConfig.MAXIMUM_SKILL_BONUS_PER_PLAYER})"
                    LudoMatchFormat.SOLO_4P ->
                        "1st: +${RoyalLudoMatchRewardConfig.SOLO_FOUR_PLAYER_FIRST_REWARD} • 2nd: +${RoyalLudoMatchRewardConfig.SOLO_FOUR_PLAYER_SECOND_REWARD} (+Skill)"
                    LudoMatchFormat.TEAM_1V1 ->
                        "Win Team: +${RoyalLudoMatchRewardConfig.TEAM_ONE_VS_ONE_WINNER_REWARD} Coins (+Skill up to ${RoyalLudoMatchRewardConfig.MAXIMUM_SKILL_BONUS_PER_PLAYER})"
                    LudoMatchFormat.TEAM_2V2 ->
                        "Win Team: +${RoyalLudoMatchRewardConfig.TEAM_TWO_VS_TWO_SPLIT_WINNER_REWARD}/player (+Skill)"
                }
                GlassPanel(accentBorderColor = roomThemeAccent.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Match Entry: 0 Coins (100% Free)",
                            color = colors.onlineGreen,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Bal: %,d".format(coinBalance),
                            color = colors.goldAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = rewardHint,
                        color = colors.textSecondary,
                        fontSize = 11.5.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LudoPlayTier.entries.forEach { tier ->
                            val selected = lobby.playTier == tier
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isSeatedInRoom || isHost) { onSelectPlayTier(tier) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) colors.accentCyan.copy(alpha = 0.15f) else colors.elevatedSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) colors.accentCyan else colors.subtleBorder
                                )
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = tier.label,
                                        color = if (selected) colors.accentCyan else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "0 Coins Entry • Open Anytime",
                                        color = colors.textSecondary,
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Token Color Picker (Conflict-free with Firebase transaction!)
            item {
                RoyalGameCard {
                    Text(
                        text = "Select Your Token Color",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LudoTokenColor.entries.forEach { tokenColor ->
                            val selected = lobby.selectedHostColor == tokenColor
                            val isTakenByOther = tokenColor in takenColorsByOthers
                            val tint = Color(tokenColor.primaryHex)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isTakenByOther) { onSelectHostColor(tokenColor) }
                                    .padding(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(tint.copy(alpha = if (isTakenByOther) 0.25f else 1f))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) colors.textPrimary else colors.subtleBorder,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "${tokenColor.displayName} selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (isTakenByOther) "Taken" else tokenColor.displayName.split(" ").last(),
                                    color = if (selected) colors.textPrimary else colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pre-Room Creation / Matchmaking Entry Buttons
        if (!isSeatedInRoom && lobby.activeTab != LobbyEntryTab.JOIN_ROOM) {
            item {
                if (lobby.activeTab == LobbyEntryTab.ONLINE_MATCHMAKING) {
                    RoyalPrimaryButton(
                        text = if (isBusy) "MATCHING..." else "FIND LIVE MATCH",
                        icon = Icons.Default.Search,
                        enabled = !isBusy,
                        onClick = onFindPublicMatch,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "ludo_find_public_match_btn"
                    )
                } else {
                    RoyalPrimaryButton(
                        text = if (isBusy) "CREATING ROOM..." else "CREATE PRIVATE ROOM",
                        icon = Icons.Default.AddBox,
                        enabled = !isBusy,
                        useGoldStyle = true,
                        onClick = onCreatePrivateRoom,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "ludo_create_private_room_btn"
                    )
                }
            }
        }

        // Table Seats Section
        if (isSeatedInRoom || lobby.activeTab != LobbyEntryTab.JOIN_ROOM) {
            item {
                PremiumSectionHeader(
                    title = "Table Seats (${lobby.capacity.shortLabel})",
                    subtitle = if (activeRoom != null) {
                        "${activeRoom.members.size}/${activeRoom.maxPlayers.playerCount} real players seated"
                    } else {
                        "Real authenticated players only — zero bots"
                    },
                    badge = if (activeRoom != null) activeRoom.status.name else "STANDBY"
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    lobby.slots.forEach { slot ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val slotFrame = if (!selfUid.isNullOrBlank() && slot.uid == selfUid) equippedFrameColor else null
                            PremiumPlayerCard(
                                displayName = slot.displayName,
                                playerIdLabel = slot.playerIdLabel,
                                photoUrl = slot.photoUrl,
                                tokenColor = slot.tokenColor,
                                isHost = slot.isHost,
                                isOnline = slot.isOnline,
                                isReady = slot.isReady,
                                isEmptySlot = slot.isEmptySlot,
                                teamId = if (lobby.matchFormat.isTeamFormat) slot.teamId else null,
                                frameHighlightColor = slotFrame,
                                onInviteClick = if (slot.isEmptySlot && isSeatedInRoom) onInviteFriends else null
                            )
                            val showTeamToggle = isHost && lobby.matchFormat.isTeamFormat && !slot.isEmptySlot && slot.uid != null
                            val showKick = isHost && !slot.isEmptySlot && slot.uid != null && slot.uid != selfUid
                            if (showTeamToggle || showKick) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                ) {
                                    if (showTeamToggle) {
                                        val nextTeam = if (slot.teamId == LudoMatchFormat.TEAM_ALPHA) {
                                            LudoMatchFormat.TEAM_BETA
                                        } else {
                                            LudoMatchFormat.TEAM_ALPHA
                                        }
                                        RoyalSecondaryButton(
                                            text = "Switch Team",
                                            onClick = { onAssignTeam(slot.uid!!, nextTeam) },
                                            borderColor = colors.accentBorder
                                        )
                                    }
                                    if (showKick) {
                                        RoyalSecondaryButton(
                                            text = "Remove Player",
                                            icon = Icons.Default.PersonRemove,
                                            onClick = { onKickMember(slot.uid!!) },
                                            borderColor = colors.danger.copy(alpha = 0.45f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Seated Room Actions (Ready, Invite, Start, Leave/Cancel) + Separated Lobby Chat
        if (isSeatedInRoom && activeRoom != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val ready = selfMember?.isReady == true
                        RoyalSecondaryButton(
                            text = if (ready) "Ready ✓" else "Tap Ready",
                            icon = Icons.Default.Check,
                            enabled = !isBusy,
                            onClick = onToggleReady,
                            borderColor = if (ready) colors.onlineGreen else colors.accentBorder,
                            modifier = Modifier.weight(1f)
                        )
                        RoyalSecondaryButton(
                            text = "Invite Friend",
                            icon = Icons.Default.GroupAdd,
                            onClick = onInviteFriends,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (isHost) {
                        if (startValidationError != null) {
                            Text(
                                text = startValidationError,
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        RoyalPrimaryButton(
                            text = if (isBusy) "STARTING..." else "START MATCH",
                            icon = Icons.Default.PlayArrow,
                            enabled = !isBusy && startValidationError == null,
                            onClick = onStartMatch,
                            useGoldStyle = true,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "ludo_start_match_btn"
                        )
                        RoyalSecondaryButton(
                            text = "Cancel Room",
                            icon = Icons.Default.Cancel,
                            enabled = !isBusy,
                            onClick = onCancelRoom,
                            borderColor = colors.danger.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        GlassPanel {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SportsEsports,
                                    contentDescription = "Waiting for host",
                                    tint = colors.goldAccent
                                )
                                Text(
                                    text = "Waiting for host to start the match once all seats are Ready.",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        RoyalSecondaryButton(
                            text = "Leave Room",
                            icon = Icons.Default.Cancel,
                            enabled = !isBusy,
                            onClick = onLeaveRoom,
                            borderColor = colors.danger.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Separated Lobby Chat (distinct from Live Game Chat!)
            item {
                RoyalLudoChatPanel(
                    title = "LOBBY PRE-MATCH CHAT",
                    subtitle = "Room ${activeRoom.roomCode} • Text & Emoji Only",
                    messages = lobbyChatMessages,
                    inputText = lobbyChatInput,
                    quickEmojisEnabled = quickEmojisEnabled,
                    isLoadingOlder = isLoadingOlderChat,
                    onInputChange = onLobbyChatInputChange,
                    onSendClick = { onSendLobbyChatText(null) },
                    onQuickEmojiClick = onSendLobbyChatEmoji,
                    onQuickPhraseClick = { phrase -> onSendLobbyChatText(phrase) },
                    onLoadOlder = onLoadOlderLobbyChat,
                    onReportMessage = onReportLobbyMessage,
                    onClose = null,
                    isFloatingOverlay = false
                )
            }
        }
    }
}
