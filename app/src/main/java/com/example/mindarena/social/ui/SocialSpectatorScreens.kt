package com.example.mindarena.social.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ads.AdManager
import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.PlayingCard
import com.example.mindarena.cardgames.ui.PlayingCardBack
import com.example.mindarena.cardgames.ui.PlayingCardFace
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.ui.board.BoardPlayerCornerPanel
import com.example.mindarena.ludo.ui.board.LiveRoyalLudoBoardCanvas
import com.example.mindarena.ludo.ui.board.buildRenderedTokens
import com.example.mindarena.ludo.ui.components.GlassPanel
import com.example.mindarena.ludo.ui.components.PlayerAvatar
import com.example.mindarena.ludo.ui.components.RoyalGameCard
import com.example.mindarena.ludo.ui.components.RoyalLoadingIndicator
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.snakesladders.ui.SnakesLaddersBoardCanvas
import com.example.mindarena.social.domain.LiveSpectatorState
import com.example.mindarena.social.domain.SocialDestination
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.domain.SpectatableGameSuite
import com.example.mindarena.social.viewmodel.SocialViewModel

/**
 * Full-screen root router for the Social & Friends Ecosystem overlay.
 * Enforces AdManager zero-ad scope during Live Spectator sessions.
 */
@Composable
fun SocialNavContainer(
    socialViewModel: SocialViewModel,
    uiState: com.example.mindarena.social.viewmodel.SocialUiState,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val currentDest = uiState.currentDestination

    DisposableEffect(currentDest) {
        val isSpectating = currentDest is SocialDestination.SpectatorView
        if (isSpectating) {
            AdManager.setRoyalLudoAdFreeScope(true)
        }
        onDispose {
            if (isSpectating) {
                AdManager.setRoyalLudoAdFreeScope(false)
            }
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            socialViewModel.clearStatusMessage()
        }
    }

    BackHandler {
        socialViewModel.navigateBack()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (currentDest) {
                SocialDestination.Hub -> SocialHubScreen(
                    uiState = uiState,
                    onSelectTab = socialViewModel::selectHubTab,
                    onSearchQueryChange = socialViewModel::updateSearchQuery,
                    onSubmitSearch = socialViewModel::submitSearch,
                    onSendFriendRequest = {
                        uiState.searchResult?.let { socialViewModel.sendFriendRequest(it) }
                    },
                    onAcceptRequest = socialViewModel::acceptFriendRequest,
                    onDeclineRequest = socialViewModel::declineFriendRequest,
                    onCancelSentRequest = socialViewModel::cancelSentRequest,
                    onOpenFriendProfile = { f -> socialViewModel.navigateTo(SocialDestination.FriendProfile(f.uid)) },
                    onOpenDirectChat = socialViewModel::openDirectChat,
                    onOpenPlayInvite = socialViewModel::openPlayInvitePicker,
                    onSpectateFriend = socialViewModel::startSpectatingFriend,
                    onNavigate = socialViewModel::navigateTo,
                    onCloseHub = socialViewModel::closeHub
                )

                is SocialDestination.FriendProfile -> SocialFriendProfileScreen(
                    friendUid = currentDest.uid,
                    uiState = uiState,
                    onOpenChat = socialViewModel::openDirectChat,
                    onOpenPlayInvite = socialViewModel::openPlayInvitePicker,
                    onSpectateFriend = socialViewModel::startSpectatingFriend,
                    onRemoveFriend = socialViewModel::removeFriend,
                    onToggleMute = socialViewModel::toggleMuteFriend,
                    onBlockFriend = { f ->
                        socialViewModel.blockUser(f.uid, f.displayName, f.playerId, f.photoUrl)
                    },
                    onReportFriend = socialViewModel::openReportModal,
                    onBack = socialViewModel::navigateBack
                )

                is SocialDestination.DirectChat -> SocialDirectChatScreen(
                    otherUid = currentDest.otherUid,
                    uiState = uiState,
                    onDraftChange = { draft -> socialViewModel.updateChatDraft(currentDest.otherUid, draft) },
                    onSendMessage = { socialViewModel.sendDirectMessage(currentDest.otherUid) },
                    onRetryFailed = socialViewModel::retryFailedMessage,
                    onOpenFriendProfile = { uid -> socialViewModel.navigateTo(SocialDestination.FriendProfile(uid)) },
                    onOpenPlayInvite = socialViewModel::openPlayInvitePicker,
                    onToggleMute = socialViewModel::toggleMuteFriend,
                    onBlockFriend = { f ->
                        socialViewModel.blockUser(f.uid, f.displayName, f.playerId, f.photoUrl)
                    },
                    onReportTarget = socialViewModel::openReportModal,
                    onBack = socialViewModel::navigateBack
                )

                SocialDestination.Notifications -> SocialNotificationsScreen(
                    notifications = uiState.notifications,
                    onNotificationClick = socialViewModel::onNotificationClicked,
                    onMarkAllRead = socialViewModel::markAllNotificationsRead,
                    onBack = socialViewModel::navigateBack
                )

                SocialDestination.PrivacySettings -> SocialPrivacySettingsScreen(
                    uiState = uiState,
                    onSavePrivacy = socialViewModel::updatePrivacySettings,
                    onNavigate = socialViewModel::navigateTo,
                    onBack = socialViewModel::navigateBack
                )

                SocialDestination.BlockedUsers -> SocialBlockedUsersScreen(
                    blockedUsers = uiState.blockedUsers,
                    onUnblock = socialViewModel::unblockUser,
                    onBack = socialViewModel::navigateBack
                )

                SocialDestination.MutedConversations -> SocialMutedConversationsScreen(
                    mutedList = uiState.mutedConversations,
                    onUnmute = socialViewModel::unmuteConversation,
                    onBack = socialViewModel::navigateBack
                )

                is SocialDestination.SpectatorView -> LiveSpectatorScreen(
                    state = uiState.spectatorState,
                    onOpenViewerList = { socialViewModel.navigateTo(SocialDestination.SpectatorViewers) },
                    onExitSpectator = socialViewModel::navigateBack
                )

                SocialDestination.SpectatorViewers -> SpectatorViewersFullScreen(
                    state = uiState.spectatorState,
                    selfUid = uiState.profile?.uid,
                    onRemoveViewer = { viewerUid ->
                        val spec = uiState.spectatorState ?: return@SpectatorViewersFullScreen
                        if (uiState.profile == null) return@SpectatorViewersFullScreen
                        socialViewModel.bindSeatedMatchViewers(spec.suite, spec.roomId)
                        socialViewModel.removeMatchViewer(viewerUid)
                    },
                    onBack = socialViewModel::navigateBack
                )
            }

            uiState.invitePickerFriend?.let { friend ->
                SocialPlayInvitePickerDialog(
                    friend = friend,
                    activeRoomContext = uiState.activeRoomContext,
                    busy = uiState.isActionBusy,
                    onInviteToActiveRoom = { socialViewModel.inviteFriendToActiveRoom(friend) },
                    onCreateRoomAndInvite = socialViewModel::createRoomAndInviteFriend,
                    onDismiss = socialViewModel::dismissPlayInvitePicker
                )
            }

            uiState.reportTarget?.let { target ->
                SocialReportDialog(
                    target = target,
                    busy = uiState.isActionBusy,
                    onSubmit = socialViewModel::submitReport,
                    onDismiss = socialViewModel::dismissReportModal
                )
            }
        }
    }
}

@Composable
fun LiveSpectatorScreen(
    state: LiveSpectatorState?,
    onOpenViewerList: () -> Unit,
    onExitSpectator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    var showViewersModal by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("live_spectator_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
            SocialTopBar(
                title = state?.gameTitle ?: "Live Match Spectator",
                subtitle = state?.roomCode?.takeIf { it.isNotBlank() }?.let { "Room $it • Read-Only" } ?: "Read-Only Mode",
                onBack = onExitSpectator,
                actions = {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.goldAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, colors.goldAccent)
                    ) {
                        Text(
                            text = "SPECTATING (READ-ONLY)",
                            color = colors.goldAccent,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (state != null) {
                        SpectatorCountPill(
                            viewerCount = state.viewers.size,
                            onClick = {
                                showViewersModal = true
                                onOpenViewerList()
                            },
                            modifier = Modifier.padding(start = 6.dp, end = 6.dp)
                        )
                    }
                }
            )

            if (state == null || state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    RoyalLoadingIndicator("Connecting read-only spectator stream...")
                }
                return@Column
            }

            if (!state.isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RoyalGameCard(highlightBorder = colors.goldBorder) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Spectator Stream Ended",
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.terminationMessage ?: "This match is no longer active.",
                            color = colors.textSecondary,
                            fontSize = 13.5.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        RoyalPrimaryButton(
                            text = "Return to Friends",
                            useGoldStyle = true,
                            onClick = onExitSpectator,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "spectator_exit_ended_btn"
                        )
                    }
                }
                return@Column
            }

            when (state.suite) {
                SpectatableGameSuite.ROYAL_LUDO -> ReadOnlyLudoSpectatorBoard(state = state)
                SpectatableGameSuite.SNAKES_LADDERS -> ReadOnlySnakesLaddersSpectatorBoard(state = state)
                SpectatableGameSuite.GO_FISH,
                SpectatableGameSuite.CRAZY_EIGHT -> ReadOnlyCardGameSpectatorBoard(state = state)
                SpectatableGameSuite.MEMORY_MATCH -> Unit
            }
        }
    }

    if (showViewersModal && state != null) {
        SpectatorViewersModal(
            viewers = state.viewers,
            currentPrivacy = state.spectatorPrivacy,
            canModerate = false,
            onSelectPrivacy = {},
            onRemoveViewer = {},
            onDismiss = { showViewersModal = false }
        )
    }
}

@Composable
private fun ReadOnlyLudoSpectatorBoard(state: LiveSpectatorState) {
    val colors = RoyalLudoTheme.colors
    val room = state.ludoRoom
    val engine = state.ludoEngine
    if (room == null || engine == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            RoyalLoadingIndicator("Loading Royal Ludo board...")
        }
        return
    }
    val members = room.members
    val slotRed = members.firstOrNull { it.tokenColor == LudoTokenColor.RED }
    val slotGreen = members.firstOrNull { it.tokenColor == LudoTokenColor.GREEN }
    val slotBlue = members.firstOrNull { it.tokenColor == LudoTokenColor.BLUE }
    val slotYellow = members.firstOrNull { it.tokenColor == LudoTokenColor.YELLOW }

    val renderedTokens = remember(engine) {
        buildRenderedTokens(engineState = engine, selfUid = null, legalIndices = emptyList())
    }
    val pulseTransition = rememberInfiniteTransition(label = "specLudoPulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "specPulse"
    )
    val totalTokens = room.gameMode.tokensPerPlayer

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoardPlayerCornerPanel(
                member = slotRed,
                fallbackColor = LudoTokenColor.RED,
                finishedCount = slotRed?.let { engine.finishedTokensByUid[it.uid] } ?: 0,
                totalTokens = totalTokens,
                isActiveTurn = slotRed?.uid == engine.currentTurnUid,
                isSelf = false,
                teamId = slotRed?.let { room.teamAssignments[it.uid] },
                modifier = Modifier.weight(1f)
            )
            BoardPlayerCornerPanel(
                member = slotGreen,
                fallbackColor = LudoTokenColor.GREEN,
                finishedCount = slotGreen?.let { engine.finishedTokensByUid[it.uid] } ?: 0,
                totalTokens = totalTokens,
                isActiveTurn = slotGreen?.uid == engine.currentTurnUid,
                isSelf = false,
                teamId = slotGreen?.let { room.teamAssignments[it.uid] },
                modifier = Modifier.weight(1f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            contentAlignment = Alignment.Center
        ) {
            LiveRoyalLudoBoardCanvas(
                colors = colors,
                mode = room.gameMode,
                renderedTokens = renderedTokens,
                pulseFraction = pulse,
                onBoardTap = { /* Read-only spectator: interactive moves disabled */ },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoardPlayerCornerPanel(
                member = slotBlue,
                fallbackColor = LudoTokenColor.BLUE,
                finishedCount = slotBlue?.let { engine.finishedTokensByUid[it.uid] } ?: 0,
                totalTokens = totalTokens,
                isActiveTurn = slotBlue?.uid == engine.currentTurnUid,
                isSelf = false,
                teamId = slotBlue?.let { room.teamAssignments[it.uid] },
                modifier = Modifier.weight(1f)
            )
            BoardPlayerCornerPanel(
                member = slotYellow,
                fallbackColor = LudoTokenColor.YELLOW,
                finishedCount = slotYellow?.let { engine.finishedTokensByUid[it.uid] } ?: 0,
                totalTokens = totalTokens,
                isActiveTurn = slotYellow?.uid == engine.currentTurnUid,
                isSelf = false,
                teamId = slotYellow?.let { room.teamAssignments[it.uid] },
                modifier = Modifier.weight(1f)
            )
        }

        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            val activeName = members.firstOrNull { it.uid == engine.currentTurnUid }?.displayName ?: "Player"
            Text(
                text = "Turn: $activeName • Dice: ${engine.diceValue ?: "—"}",
                color = colors.accentCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = engine.lastActionSummary.ifBlank { "Spectating live Royal Ludo moves (controls disabled)" },
                color = colors.textSecondary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun ReadOnlySnakesLaddersSpectatorBoard(state: LiveSpectatorState) {
    val colors = RoyalLudoTheme.colors
    val room = state.slRoom
    val slState = state.slState
    if (room == null || slState == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            RoyalLoadingIndicator("Loading Snakes & Ladders board...")
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            room.members.forEach { m ->
                val active = m.uid == slState.currentTurnUid
                val cell = slState.positions[m.uid] ?: 0
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.elevatedSurface,
                    border = BorderStroke(if (active) 1.6.dp else 1.dp, if (active) colors.goldAccent else colors.subtleBorder)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(m.displayName, color = colors.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (cell == 0) "Start" else "Cell $cell",
                            color = if (active) colors.goldAccent else colors.textSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        SnakesLaddersBoardCanvas(
            state = slState,
            selfUid = null,
            modifier = Modifier.fillMaxWidth()
        )

        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            val activeName = room.members.firstOrNull { it.uid == slState.currentTurnUid }?.displayName ?: "Player"
            Text(
                text = "Turn: $activeName • Last Roll: ${slState.lastDiceRoll ?: "—"}",
                color = colors.accentCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = slState.lastActionSummary.ifBlank { "Spectating live Snakes & Ladders board (read-only)" },
                color = colors.textSecondary,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun ReadOnlyCardGameSpectatorBoard(state: LiveSpectatorState) {
    val colors = RoyalLudoTheme.colors
    val room = state.cardRoom
    val table = state.cardTable
    if (room == null || table == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            RoyalLoadingIndicator("Loading live card table...")
        }
        return
    }
    if (room.gameType == CardGameType.MEMORY_MATCH) {
        RoyalGameCard(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Spectating is disabled for Memory Match so hidden card positions stay private.",
                color = colors.textSecondary,
                fontSize = 13.sp
            )
        }
        return
    }

    val topDiscard = table.discardPileIds.lastOrNull()?.let { PlayingCard.fromId(it) }
    val activeMemberName = room.members.firstOrNull { it.uid == table.currentTurnUid }?.displayName ?: "Player"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            RoyalGameCard(highlightBorder = colors.goldBorder) {
                Text(
                    text = "${room.gameType.title} • Public Table View",
                    color = colors.goldAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Current Turn: $activeMemberName",
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = table.lastActionSummary.ifBlank { "Private player hands remain hidden to spectators." },
                    color = colors.textSecondary,
                    fontSize = 12.5.sp
                )
            }
        }

        item {
            RoyalGameCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PlayingCardBack(badgeText = table.stockCount.toString())
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Deck (${table.stockCount})", color = colors.textSecondary, fontSize = 11.5.sp)
                    }
                    if (room.gameType == CardGameType.CRAZY_EIGHT) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (topDiscard != null) {
                                PlayingCardFace(card = topDiscard, isPlayable = false)
                            } else {
                                PlayingCardBack(badgeText = "—")
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Active Suit: ${table.activeSuit.symbol} ${table.activeSuit.label}",
                                color = colors.accentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        items(room.members, key = { it.uid }) { member ->
            val cardCount = table.handCounts[member.uid] ?: 0
            val books = table.completedBooksByUid[member.uid].orEmpty()
            val isTurn = member.uid == table.currentTurnUid
            RoyalGameCard(highlightBorder = if (isTurn) colors.accentBorder else null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlayerAvatar(displayName = member.displayName, photoUrl = member.photoUrl, size = 40.dp, isOnline = member.isOnline)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(member.displayName, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = if (room.gameType == CardGameType.GO_FISH) {
                                "$cardCount hidden cards • Books: ${books.size} ${if (books.isNotEmpty()) "(${books.joinToString()})" else ""}"
                            } else {
                                "$cardCount cards remaining in hand"
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (isTurn) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.accentCyan.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "TURN",
                                color = colors.accentCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpectatorViewersFullScreen(
    state: LiveSpectatorState?,
    selfUid: String?,
    onRemoveViewer: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = RoyalLudoTheme.colors
    val viewers = state?.viewers.orEmpty()
    val canModerate = !selfUid.isNullOrBlank() && state?.hostUid == selfUid
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("spectator_viewers_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 600.dp)) {
            SocialTopBar(
                title = "Live Viewers (${viewers.size})",
                subtitle = state?.gameTitle,
                onBack = onBack
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (viewers.isEmpty()) {
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Text("No spectators are watching this match right now.", color = colors.textSecondary, fontSize = 13.sp)
                        }
                    }
                } else {
                    items(viewers, key = { it.uid }) { viewer ->
                        RoyalGameCard(contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PlayerAvatar(displayName = viewer.displayName, photoUrl = viewer.photoUrl, size = 42.dp, isOnline = true)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(viewer.displayName, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "${viewer.playerId} • Joined ${SocialPureRules.formatLocalTime(viewer.joinedAt)}",
                                        color = colors.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                                if (canModerate) {
                                    IconButton(onClick = { onRemoveViewer(viewer.uid) }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Default.Block, contentDescription = "Remove Viewer", tint = colors.danger)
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
