package com.example.mindarena.cardgames.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ads.AdManager
import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardGamesEngines
import com.example.mindarena.cardgames.domain.CardRoomStatus
import com.example.mindarena.cardgames.ui.CardGamesHistoryScreen
import com.example.mindarena.cardgames.ui.CardGamesLobbyScreen
import com.example.mindarena.cardgames.ui.CardGamesResultsScreen
import com.example.mindarena.cardgames.ui.CardGamesRulesScreen
import com.example.mindarena.cardgames.ui.CardGamesSelectorScreen
import com.example.mindarena.cardgames.ui.CardGamesTableScreen
import com.example.mindarena.cardgames.viewmodel.CardGamesDestination
import com.example.mindarena.cardgames.viewmodel.CardGamesViewModel
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.ui.friends.LudoInvitationDialog
import com.example.mindarena.ludo.ui.friends.RoyalLudoFriendsScreen
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.social.domain.SpectatableGameSuite
import com.example.mindarena.social.viewmodel.ActiveSocialGameRoomContext

/**
 * Full-screen navigation host for Casual Card Games (Go Fish, Crazy Eights, Memory Match).
 * Enforces Zero-Ad & Zero-Wagering policies and reuses permanent KSH identities & Friends.
 */
@Composable
fun CardGamesNavHost(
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
    cardViewModel: CardGamesViewModel = viewModel()
) {
    val uiState by cardViewModel.uiState.collectAsStateWithLifecycle()
    val colors = RoyalLudoTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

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
                Lifecycle.Event.ON_START -> cardViewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> cardViewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            cardViewModel.onAppForegroundChanged(false)
        }
    }

    LaunchedEffect(Unit) {
        cardViewModel.refreshProfile()
    }

    LaunchedEffect(pendingInviteRoomId) {
        val targetRoomId = pendingInviteRoomId?.trim()
        if (!targetRoomId.isNullOrBlank()) {
            cardViewModel.joinInvitedRoomById(targetRoomId)
            onPendingInviteConsumed()
        }
    }

    LaunchedEffect(uiState.activeRoom, uiState.currentDestination) {
        val room = uiState.activeRoom
        val ctx = if (room != null && room.status.isJoinable && !room.isFull) {
            ActiveSocialGameRoomContext(
                roomId = room.roomId,
                roomCode = room.roomCode,
                maxPlayers = room.maxPlayers,
                gameSuite = "CARD_GAMES",
                variantLabel = room.gameType.title
            )
        } else {
            null
        }
        onActiveRoomContextChanged?.invoke(ctx)
        val isOnTable = uiState.currentDestination == CardGamesDestination.Table
        onActivelyPlayingBoardChanged?.invoke(isOnTable)
        val suite = when (room?.gameType) {
            CardGameType.GO_FISH -> SpectatableGameSuite.GO_FISH
            CardGameType.CRAZY_EIGHT -> SpectatableGameSuite.CRAZY_EIGHT
            CardGameType.MEMORY_MATCH, null -> null
        }
        if (isOnTable && room != null && room.status == CardRoomStatus.ACTIVE && suite != null) {
            onActiveBoardSpectatableMatchChanged?.invoke(suite, room.roomId)
        } else {
            onActiveBoardSpectatableMatchChanged?.invoke(null, null)
        }
    }

    LaunchedEffect(uiState.statusNotice) {
        val msg = uiState.statusNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            cardViewModel.clearStatusNotice()
        }
    }

    BackHandler {
        cardViewModel.navigateBack(onExitToMindArena)
    }

    val selfUid = (uiState.profileState as? LudoDataState.Ready)?.data?.uid

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (uiState.currentDestination) {
                CardGamesDestination.Selector -> CardGamesSelectorScreen(
                    profileState = uiState.profileState,
                    onlineCountState = uiState.onlineCountState,
                    allStatsState = uiState.allStatsState,
                    recoverableRoom = uiState.recoverableRoom,
                    onSelectGame = cardViewModel::selectGameAndOpenLobby,
                    onResumeRecoverableRoom = cardViewModel::resumeRecoverableRoom,
                    onOpenFriends = {
                        if (onOpenSocialHub != null) onOpenSocialHub()
                        else cardViewModel.navigateTo(CardGamesDestination.Friends)
                    },
                    onOpenHistory = { cardViewModel.navigateTo(CardGamesDestination.History) },
                    onBack = { cardViewModel.navigateBack(onExitToMindArena) }
                )

                CardGamesDestination.Lobby -> CardGamesLobbyScreen(
                    lobbyConfig = uiState.lobbyConfig,
                    activeRoom = uiState.activeRoom,
                    selfUid = selfUid,
                    isBusy = uiState.isRoomBusy,
                    lobbyChatMessages = uiState.lobbyChatMessages,
                    lobbyChatInput = uiState.lobbyChatInput,
                    quickEmojisEnabled = uiState.settings.quickEmojisEnabled,
                    onSelectTab = cardViewModel::selectTab,
                    onSelectMaxPlayers = cardViewModel::selectMaxPlayers,
                    onToggleQueenSkipsTurn = cardViewModel::toggleQueenSkipsTurn,
                    onJoinCodeChange = cardViewModel::updateJoinCodeInput,
                    onFindPublicMatch = cardViewModel::findPublicMatch,
                    onCreatePrivateRoom = cardViewModel::createPrivateRoom,
                    onJoinRoomByCode = cardViewModel::joinRoomByCode,
                    onToggleReady = cardViewModel::toggleReady,
                    onStartMatch = cardViewModel::startMatch,
                    onLeaveOrCancelRoom = cardViewModel::leaveOrCancelRoom,
                    onInviteFriends = {
                        if (onOpenSocialHub != null) onOpenSocialHub()
                        else cardViewModel.navigateTo(CardGamesDestination.Friends)
                    },
                    onOpenRules = { cardViewModel.navigateTo(CardGamesDestination.Rules) },
                    onLobbyChatInputChange = cardViewModel::updateLobbyChatInput,
                    onSendLobbyChatText = { cardViewModel.sendChatMessage(LudoChatContext.LOBBY, it, false) },
                    onSendLobbyChatEmoji = { cardViewModel.sendChatMessage(LudoChatContext.LOBBY, it, true) },
                    onBack = { cardViewModel.navigateBack(onExitToMindArena) }
                )

                CardGamesDestination.Table -> CardGamesTableScreen(
                    room = uiState.activeRoom,
                    tableState = uiState.tableState,
                    privateHand = uiState.privateHand,
                    selfUid = selfUid,
                    selectedGoFishTargetUid = uiState.selectedGoFishTargetUid,
                    selectedGoFishRank = uiState.selectedGoFishRank,
                    pendingEightCard = uiState.pendingEightCardForSuitPick,
                    isActionBusy = uiState.isActionBusy,
                    isChatOpen = uiState.isChatOpen,
                    chatInputText = uiState.gameChatInput,
                    chatMessages = uiState.gameChatMessages,
                    unreadChatCount = uiState.unreadChatCount,
                    showExitDialog = uiState.showExitConfirmDialog,
                    settings = uiState.settings,
                    onSelectGoFishTarget = cardViewModel::selectGoFishTarget,
                    onSelectGoFishRank = cardViewModel::selectGoFishRank,
                    onSubmitGoFishAsk = cardViewModel::submitGoFishAsk,
                    onCrazyEightCardClick = cardViewModel::onCrazyEightCardClick,
                    onPickCrazyEightSuit = cardViewModel::pickSuitForCrazyEight,
                    onCancelSuitPick = cardViewModel::cancelSuitPickDialog,
                    onDrawCrazyEightCard = cardViewModel::drawCrazyEightCard,
                    onFlipMemoryCard = cardViewModel::flipMemoryCard,
                    onToggleSound = cardViewModel::toggleBoardSound,
                    onOpenRules = { cardViewModel.navigateTo(CardGamesDestination.Rules) },
                    onToggleChat = cardViewModel::toggleChat,
                    onChatInputChange = cardViewModel::updateGameChatInput,
                    onSendChatText = { cardViewModel.sendChatMessage(LudoChatContext.GAME, it, false) },
                    onSendChatEmoji = { cardViewModel.sendChatMessage(LudoChatContext.GAME, it, true) },
                    onRequestExit = { cardViewModel.navigateBack(onExitToMindArena) },
                    onPauseReturnLobby = cardViewModel::pauseAndReturnToLobby,
                    onAbandonMatch = cardViewModel::abandonMatch,
                    onDismissExitDialog = cardViewModel::dismissExitConfirmDialog,
                    spectatorCount = spectatorCount,
                    onOpenSpectatorList = onOpenSpectatorList
                )

                CardGamesDestination.Friends -> RoyalLudoFriendsScreen(
                    searchQuery = uiState.friendSearchQuery,
                    searchLoading = uiState.friendSearchLoading,
                    searchResult = uiState.friendSearchResult,
                    searchStatusMessage = uiState.friendSearchStatusMessage,
                    friendsState = uiState.friendsState,
                    requestsState = uiState.incomingFriendRequestsState,
                    activeRoom = null,
                    overrideInvitableRoomCode = uiState.activeRoom
                        ?.takeIf { it.status.isJoinable && !it.isFull }
                        ?.roomCode,
                    onSearchQueryChange = cardViewModel::updateFriendSearchQuery,
                    onSubmitSearch = cardViewModel::submitFriendSearch,
                    onSendFriendRequest = cardViewModel::sendFriendRequest,
                    onAcceptFriendRequest = cardViewModel::acceptFriendRequest,
                    onDeclineFriendRequest = cardViewModel::declineFriendRequest,
                    onInviteFriendToRoom = cardViewModel::inviteFriendToRoom,
                    onRemoveFriend = cardViewModel::removeFriend,
                    onBack = { cardViewModel.navigateBack(onExitToMindArena) }
                )

                CardGamesDestination.History -> CardGamesHistoryScreen(
                    historyState = uiState.historyState,
                    allStatsState = uiState.allStatsState,
                    onBack = { cardViewModel.navigateBack(onExitToMindArena) }
                )

                CardGamesDestination.Rules -> {
                    val gt = uiState.activeRoom?.gameType ?: uiState.lobbyConfig.selectedGameType
                    CardGamesRulesScreen(
                        gameTitle = gt.title,
                        rules = CardGamesEngines.officialRules(gt),
                        onBack = { cardViewModel.navigateBack(onExitToMindArena) }
                    )
                }

                CardGamesDestination.Results -> CardGamesResultsScreen(
                    room = uiState.activeRoom,
                    tableState = uiState.tableState,
                    selfUid = selfUid,
                    onPlayAgain = cardViewModel::playAgainFromResults,
                    onExitToHub = onExitToMindArena
                )
            }

            val pendingInvite = uiState.activeInvitationDialog
            if (showInternalInvitationDialog && pendingInvite != null) {
                LudoInvitationDialog(
                    invitation = pendingInvite,
                    onAccept = { cardViewModel.acceptInvitation(pendingInvite) },
                    onDecline = { cardViewModel.declineInvitation(pendingInvite) }
                )
            }
        }
    }
}
