package com.example.mindarena.ludo.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ads.AdManager
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchResult
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoRoomStatus
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.ui.board.RoyalLudoBoardScreen
import com.example.mindarena.ludo.ui.components.RoyalBottomNavigation
import com.example.mindarena.ludo.ui.components.RoyalDialog
import com.example.mindarena.ludo.ui.components.RoyalPrimaryButton
import com.example.mindarena.ludo.ui.components.RoyalSecondaryButton
import com.example.mindarena.ludo.ui.extras.RoyalLudoCosmeticStoreScreen
import com.example.mindarena.ludo.ui.extras.RoyalLudoHistoryScreen
import com.example.mindarena.ludo.ui.extras.RoyalLudoLeaderboardScreen
import com.example.mindarena.ludo.ui.extras.RoyalLudoRulesScreen
import com.example.mindarena.ludo.ui.extras.RoyalLudoSettingsScreen
import com.example.mindarena.ludo.ui.friends.LudoInvitationDialog
import com.example.mindarena.ludo.ui.friends.RoyalLudoFriendsScreen
import com.example.mindarena.ludo.ui.home.RoyalLudoHomeScreen
import com.example.mindarena.ludo.ui.lobby.RoyalLudoLobbyScreen
import com.example.mindarena.ludo.ui.profile.RoyalLudoCoinWalletScreen
import com.example.mindarena.ludo.ui.profile.RoyalLudoProfileScreen
import com.example.mindarena.ludo.ui.results.RoyalLudoResultsScreen
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.ludo.viewmodel.RoyalLudoViewModel
import com.example.mindarena.social.domain.SpectatableGameSuite
import com.example.mindarena.social.viewmodel.ActiveSocialGameRoomContext

/**
 * Isolated full-screen navigation host for Royal Ludo Online inside Mind Arena.
 * Enforces the Strict Zero-Ad Policy inside Royal Ludo while preserving all ads elsewhere
 * in KUSHWANTA, and connects wallet, matchmaking, live gameplay, history, and progression.
 */
@Composable
fun RoyalLudoNavHost(
    onExitToMindArena: () -> Unit,
    modifier: Modifier = Modifier,
    pendingInviteRoomId: String? = null,
    onPendingInviteConsumed: () -> Unit = {},
    showInternalInvitationDialog: Boolean = true,
    onOpenSocialHub: (() -> Unit)? = null,
    onActiveRoomContextChanged: ((ActiveSocialGameRoomContext?) -> Unit)? = null,
    onActiveBoardSpectatableMatchChanged: ((SpectatableGameSuite?, String?) -> Unit)? = null,
    onActivelyPlayingBoardChanged: ((Boolean) -> Unit)? = null,
    spectatorCount: Int = 0,
    onOpenSpectatorList: (() -> Unit)? = null,
    ludoViewModel: RoyalLudoViewModel = viewModel()
) {
    val uiState by ludoViewModel.uiState.collectAsStateWithLifecycle()
    val colors = RoyalLudoTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Strict Zero-Ad boundary: block all AdManager triggers while inside Royal Ludo
    DisposableEffect(Unit) {
        AdManager.setRoyalLudoAdFreeScope(true)
        onDispose {
            AdManager.setRoyalLudoAdFreeScope(false)
            onActiveRoomContextChanged?.invoke(null)
            onActiveBoardSpectatableMatchChanged?.invoke(null, null)
            onActivelyPlayingBoardChanged?.invoke(false)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> ludoViewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> ludoViewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            ludoViewModel.onAppForegroundChanged(false)
        }
    }

    LaunchedEffect(Unit) {
        ludoViewModel.refreshProfile()
    }

    LaunchedEffect(pendingInviteRoomId) {
        val targetRoomId = pendingInviteRoomId?.trim()
        if (!targetRoomId.isNullOrBlank()) {
            ludoViewModel.joinInvitedRoomById(targetRoomId)
            onPendingInviteConsumed()
        }
    }

    LaunchedEffect(uiState.statusNotice) {
        val msg = uiState.statusNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            ludoViewModel.clearStatusNotice()
        }
    }

    BackHandler {
        ludoViewModel.navigateBack(onExitToMindArena = onExitToMindArena)
    }

    val currentDest = uiState.currentDestination
    val showBottomBar = currentDest is LudoDestination.Home ||
        currentDest is LudoDestination.Friends ||
        currentDest is LudoDestination.CoinWallet ||
        currentDest is LudoDestination.Profile

    LaunchedEffect(uiState.activeRoom, currentDest) {
        val room = uiState.activeRoom
        val ctx = if (room != null && room.status.isJoinable && !room.isFull) {
            ActiveSocialGameRoomContext(
                roomId = room.roomId,
                roomCode = room.roomCode,
                maxPlayers = room.maxPlayers.playerCount,
                gameSuite = "ROYAL_LUDO",
                variantLabel = "${room.gameMode.title} ${room.matchFormat.shortLabel}"
            )
        } else {
            null
        }
        onActiveRoomContextChanged?.invoke(ctx)
        val isOnBoard = currentDest is LudoDestination.Board
        onActivelyPlayingBoardChanged?.invoke(isOnBoard)
        if (isOnBoard && room != null && room.status == LudoRoomStatus.IN_PROGRESS) {
            onActiveBoardSpectatableMatchChanged?.invoke(SpectatableGameSuite.ROYAL_LUDO, room.roomId)
        } else {
            onActiveBoardSpectatableMatchChanged?.invoke(null, null)
        }
    }

    val readyProfile = (uiState.profileState as? LudoDataState.Ready)?.data
    val readyWallet = (uiState.walletState as? LudoDataState.Ready)?.data
    val recentMatches = (uiState.matchHistoryState as? LudoDataState.Ready)?.data.orEmpty()
    val selfUid = readyProfile?.uid

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                RoyalBottomNavigation(
                    currentDestination = currentDest,
                    onSelectTab = { tab ->
                        if (tab == LudoBottomTab.FRIENDS && onOpenSocialHub != null) {
                            onOpenSocialHub()
                        } else {
                            ludoViewModel.selectBottomTab(tab)
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentDest) {
                LudoDestination.Home -> RoyalLudoHomeScreen(
                    profileState = uiState.profileState,
                    walletState = uiState.walletState,
                    onlineCountState = uiState.onlineCountState,
                    recoverableRoom = uiState.recoverableRoom,
                    isRegisteringPlayerId = uiState.isRegisteringPlayerId,
                    registrationError = uiState.registrationError,
                    cosmeticsState = uiState.cosmeticsState,
                    crownState = uiState.crownState,
                    welcomeBonusBannerMessage = uiState.welcomeBonusBannerMessage,
                    replenishSuccessBannerMessage = uiState.replenishSuccessBannerMessage,
                    onDismissWalletBanners = { ludoViewModel.dismissWalletBanners() },
                    onResumeRecoverableRoom = { ludoViewModel.resumeRecoverableRoom() },
                    onRetryRegistration = { ludoViewModel.triggerPlayerRegistration() },
                    onExitToMindArena = onExitToMindArena,
                    onNavigate = { dest ->
                        if (dest == LudoDestination.Friends && onOpenSocialHub != null) {
                            onOpenSocialHub()
                        } else {
                            ludoViewModel.navigateTo(dest)
                        }
                    }
                )

                is LudoDestination.Lobby -> RoyalLudoLobbyScreen(
                    lobby = uiState.lobbyPreview,
                    activeRoom = uiState.activeRoom,
                    selfUid = selfUid,
                    wallet = readyWallet,
                    cosmeticsState = uiState.cosmeticsState,
                    matchmakingStatus = uiState.matchmakingStatus,
                    isBusy = uiState.isRoomActionBusy,
                    lobbyChatMessages = uiState.lobbyChatMessages,
                    lobbyChatInput = uiState.lobbyChatInput,
                    quickEmojisEnabled = uiState.settings.quickEmojisEnabled,
                    isLoadingOlderChat = uiState.isLoadingOlderChat,
                    onSelectTab = { tab -> ludoViewModel.selectLobbyTab(tab) },
                    onSelectMode = { mode -> ludoViewModel.setLobbyMode(mode) },
                    onSelectCapacity = { cap -> ludoViewModel.setLobbyCapacity(cap) },
                    onSelectMatchFormat = { format -> ludoViewModel.setLobbyMatchFormat(format) },
                    onAssignTeam = { uid, teamId -> ludoViewModel.assignLobbyTeam(uid, teamId) },
                    onSelectPlayTier = { tier -> ludoViewModel.setLobbyPlayTier(tier) },
                    onSelectHostColor = { color -> ludoViewModel.setHostTokenColor(color) },
                    onJoinCodeChange = { code -> ludoViewModel.updateJoinRoomCodeInput(code) },
                    onFindPublicMatch = { ludoViewModel.findPublicMatch() },
                    onCancelPublicMatchmaking = { ludoViewModel.cancelPublicMatchmaking() },
                    onCreatePrivateRoom = { ludoViewModel.createPrivateRoom() },
                    onJoinPrivateRoomByCode = { ludoViewModel.joinPrivateRoomByCode() },
                    onToggleReady = { ludoViewModel.toggleReady() },
                    onKickMember = { uid -> ludoViewModel.kickLobbyMember(uid) },
                    onCancelRoom = { ludoViewModel.cancelActiveRoom() },
                    onLeaveRoom = { ludoViewModel.leaveActiveLobby() },
                    onStartMatch = { ludoViewModel.startActiveMatch() },
                    onInviteFriends = {
                        if (onOpenSocialHub != null) onOpenSocialHub()
                        else ludoViewModel.navigateTo(LudoDestination.Friends)
                    },
                    onOpenWallet = { ludoViewModel.navigateTo(LudoDestination.CoinWallet) },
                    onLobbyChatInputChange = { text -> ludoViewModel.updateLobbyChatInput(text) },
                    onSendLobbyChatText = { textOverride ->
                        ludoViewModel.sendChatMessage(LudoChatContext.LOBBY, textOverride, isEmoji = false)
                    },
                    onSendLobbyChatEmoji = { emoji ->
                        ludoViewModel.sendChatMessage(LudoChatContext.LOBBY, emoji, isEmoji = true)
                    },
                    onLoadOlderLobbyChat = { ludoViewModel.loadOlderChatMessages(LudoChatContext.LOBBY) },
                    onReportLobbyMessage = { msg ->
                        ludoViewModel.reportChatMessage(LudoChatContext.LOBBY, msg)
                    },
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                )

                LudoDestination.Board -> RoyalLudoBoardScreen(
                    room = uiState.activeRoom,
                    engineState = uiState.engineState,
                    selfUid = selfUid,
                    cosmeticsState = uiState.cosmeticsState,
                    isActionBusy = uiState.isMatchActionBusy,
                    isChatOpen = uiState.isChatOpen,
                    chatInputText = uiState.gameChatInput,
                    chatMessages = uiState.gameChatMessages,
                    unreadChatCount = uiState.unreadGameChatCount,
                    isLoadingOlderChat = uiState.isLoadingOlderChat,
                    showExitDialog = uiState.showBoardExitConfirm,
                    quickEmojisEnabled = uiState.settings.quickEmojisEnabled,
                    settings = uiState.settings,
                    onToggleSound = {
                        ludoViewModel.updateSettings { s -> s.copy(boardSoundEnabled = !s.boardSoundEnabled) }
                    },
                    onOpenRules = { ludoViewModel.navigateTo(LudoDestination.Rules) },
                    onOpenSettings = { ludoViewModel.navigateTo(LudoDestination.Settings) },
                    onRollDice = { ludoViewModel.rollLiveDice() },
                    onMoveToken = { idx -> ludoViewModel.moveLiveToken(idx) },
                    onToggleChat = { open -> ludoViewModel.setGameChatOpen(open) },
                    onChatInputChange = { text -> ludoViewModel.updateGameChatInput(text) },
                    onSendChatText = { textOverride ->
                        ludoViewModel.sendChatMessage(LudoChatContext.GAME, textOverride, isEmoji = false)
                    },
                    onSendChatEmoji = { emoji ->
                        ludoViewModel.sendChatMessage(LudoChatContext.GAME, emoji, isEmoji = true)
                    },
                    onLoadOlderChat = { ludoViewModel.loadOlderChatMessages(LudoChatContext.GAME) },
                    onReportMessage = { msg ->
                        ludoViewModel.reportChatMessage(LudoChatContext.GAME, msg)
                    },
                    onRequestExit = { ludoViewModel.navigateBack(onExitToMindArena) },
                    onConfirmExit = { ludoViewModel.confirmExitBoard() },
                    onAbandonMatch = { ludoViewModel.abandonActiveMatch() },
                    onDismissExitDialog = { ludoViewModel.dismissExitBoardDialog() },
                    spectatorCount = spectatorCount,
                    onOpenSpectatorList = onOpenSpectatorList
                )

                LudoDestination.Friends -> RoyalLudoFriendsScreen(
                    searchQuery = uiState.friendSearchQuery,
                    searchLoading = uiState.friendSearchLoading,
                    searchResult = uiState.friendSearchResult,
                    searchStatusMessage = uiState.friendSearchStatusMessage,
                    friendsState = uiState.friendsState,
                    requestsState = uiState.incomingFriendRequestsState,
                    activeRoom = uiState.activeRoom,
                    onSearchQueryChange = { q -> ludoViewModel.updateFriendSearchQuery(q) },
                    onSubmitSearch = { ludoViewModel.submitFriendSearch() },
                    onSendFriendRequest = { target -> ludoViewModel.sendFriendRequest(target) },
                    onAcceptFriendRequest = { req -> ludoViewModel.acceptFriendRequest(req) },
                    onDeclineFriendRequest = { req -> ludoViewModel.declineFriendRequest(req) },
                    onInviteFriendToRoom = { friend -> ludoViewModel.inviteFriendToActiveRoom(friend) },
                    onRemoveFriend = { friend -> ludoViewModel.removeFriend(friend) },
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                )

                LudoDestination.Leaderboard -> RoyalLudoLeaderboardScreen(
                    leaderboardState = uiState.leaderboardState,
                    profile = readyProfile,
                    selectedCategory = uiState.selectedLeaderboardCategory,
                    onSelectCategory = { cat -> ludoViewModel.selectLeaderboardCategory(cat) },
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                )

                LudoDestination.Profile -> RoyalLudoProfileScreen(
                    profileState = uiState.profileState,
                    wallet = readyWallet,
                    recentMatches = recentMatches,
                    cosmeticsState = uiState.cosmeticsState,
                    crownState = uiState.crownState,
                    isClaimingCrown = uiState.isClaimingCrown,
                    onClaimRoyalCrown = { ludoViewModel.claimRoyalCrown() },
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) },
                    onNavigate = { dest -> ludoViewModel.navigateTo(dest) }
                )

                LudoDestination.CoinWallet -> RoyalLudoCoinWalletScreen(
                    walletState = uiState.walletState,
                    selectedPlayTier = uiState.lobbyPreview.playTier,
                    selectedMode = uiState.lobbyPreview.mode,
                    welcomeBonusBannerMessage = uiState.welcomeBonusBannerMessage,
                    replenishSuccessBannerMessage = uiState.replenishSuccessBannerMessage,
                    onDismissWalletBanners = { ludoViewModel.dismissWalletBanners() },
                    onSelectPlayTier = { tier -> ludoViewModel.setLobbyPlayTier(tier) },
                    onEnterLobby = { tab -> ludoViewModel.navigateTo(LudoDestination.Lobby(tab)) },
                    onOpenCosmeticStore = { ludoViewModel.navigateTo(LudoDestination.CosmeticStore) },
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                )

                LudoDestination.CosmeticStore -> RoyalLudoCosmeticStoreScreen(
                    wallet = readyWallet,
                    arenaLevel = readyProfile?.arenaLevel ?: 1,
                    cosmeticsState = uiState.cosmeticsState,
                    selectedCategory = uiState.selectedCosmeticCategory,
                    isPurchasing = uiState.isPurchasingCosmetic,
                    onSelectCategory = { cat -> ludoViewModel.selectCosmeticCategory(cat) },
                    onRequestPurchase = { item -> ludoViewModel.requestCosmeticPurchase(item) },
                    onEquipItem = { item -> ludoViewModel.equipCosmetic(item) },
                    onUnequipProfileSlot = { slot -> ludoViewModel.unequipProfileCosmetic(slot) },
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                )

                LudoDestination.History -> RoyalLudoHistoryScreen(
                    historyState = uiState.matchHistoryState,
                    hasMoreHistory = uiState.hasMoreHistory,
                    isLoadingOlderHistory = uiState.isLoadingOlderHistory,
                    onLoadOlderHistory = { ludoViewModel.loadOlderMatchHistory() },
                    onPlayNow = { tab -> ludoViewModel.navigateTo(LudoDestination.Lobby(tab)) },
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                )

                LudoDestination.Rules -> RoyalLudoRulesScreen(
                    sections = uiState.ruleSections,
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                )

                LudoDestination.Settings -> RoyalLudoSettingsScreen(
                    settings = uiState.settings,
                    onUpdateSettings = { transform -> ludoViewModel.updateSettings(transform) },
                    onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                )

                LudoDestination.Results -> {
                    val result = uiState.completedMatchResult ?: LudoMatchResult(
                        winnerName = readyProfile?.displayName ?: "Champion",
                        winnerPhotoUrl = readyProfile?.photoUrl,
                        winnerTokenColor = LudoTokenColor.BLUE,
                        mode = LudoGameMode.CLASSIC,
                        playTier = LudoPlayTier.FREE_PLAY,
                        durationLabel = "Completed",
                        standings = emptyList(),
                        isUiPreviewTemplate = false
                    )
                    RoyalLudoResultsScreen(
                        result = result,
                        profile = readyProfile,
                        cosmeticsState = uiState.cosmeticsState,
                        levelUpBanner = uiState.levelUpCelebration,
                        onDismissLevelUp = { ludoViewModel.dismissLevelUpCelebration() },
                        onPlayAgain = { ludoViewModel.playAgainFromResults() },
                        onReturnToLobby = { ludoViewModel.returnToLobbyFromResults() },
                        onViewProfile = { ludoViewModel.navigateTo(LudoDestination.Profile) },
                        onBack = { ludoViewModel.navigateBack(onExitToMindArena) }
                    )
                }
            }

            // Explicit Cosmetic Store Purchase Confirmation Dialog (Current Balance -> Remaining Balance)
            val pendingItem = uiState.pendingCosmeticPurchaseItem
            if (pendingItem != null) {
                val currentBalance = readyWallet?.balance ?: 0L
                val remaining = (currentBalance - pendingItem.priceCoins).coerceAtLeast(0L)
                RoyalDialog(
                    title = "Confirm Cosmetic Purchase",
                    onDismissRequest = { ludoViewModel.dismissCosmeticPurchase() },
                    icon = Icons.Default.Palette
                ) {
                    Text(
                        text = pendingItem.name,
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = pendingItem.category.title,
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (pendingItem.priceCoins == 0L) "Price: Free" else "Price: %,d Royal Gold Coins".format(pendingItem.priceCoins),
                        color = colors.goldAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Balance Preview: %,d -> %,d Coins remaining".format(currentBalance, remaining),
                        color = colors.accentCyan,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "One-time unlock synced to your Firebase UID. Virtual cosmetic item only — zero real-money value.",
                        color = colors.textSecondary,
                        fontSize = 11.5.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RoyalSecondaryButton(
                            text = "Cancel",
                            onClick = { ludoViewModel.dismissCosmeticPurchase() },
                            modifier = Modifier.weight(1f)
                        )
                        RoyalPrimaryButton(
                            text = if (uiState.isPurchasingCosmetic) "Unlocking..." else "Confirm Purchase",
                            enabled = !uiState.isPurchasingCosmetic && currentBalance >= pendingItem.priceCoins,
                            onClick = { ludoViewModel.confirmCosmeticPurchase() },
                            useGoldStyle = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Global Real-Time Incoming Match Invitation Popup (deferred to root GlobalPlayInvitePopup when mounted)
            val liveInvite = uiState.activeInvitationDialog
            if (showInternalInvitationDialog && liveInvite != null) {
                LudoInvitationDialog(
                    invitation = liveInvite,
                    onAccept = { ludoViewModel.acceptIncomingInvitation(liveInvite) },
                    onDecline = { ludoViewModel.declineIncomingInvitation(liveInvite) }
                )
            }
        }
    }
}
