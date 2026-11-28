package com.example.mindarena.snakesladders.navigation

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
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.ui.friends.LudoInvitationDialog
import com.example.mindarena.ludo.ui.friends.RoyalLudoFriendsScreen
import com.example.mindarena.ludo.ui.theme.RoyalLudoTheme
import com.example.mindarena.snakesladders.domain.SnakesLaddersEngine
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomStatus
import com.example.mindarena.snakesladders.ui.SnakesLaddersBoardScreen
import com.example.mindarena.snakesladders.ui.SnakesLaddersHistoryScreen
import com.example.mindarena.snakesladders.ui.SnakesLaddersLobbyScreen
import com.example.mindarena.snakesladders.ui.SnakesLaddersResultsScreen
import com.example.mindarena.snakesladders.ui.SnakesLaddersRulesScreen
import com.example.mindarena.snakesladders.viewmodel.SnakesLaddersDestination
import com.example.mindarena.snakesladders.viewmodel.SnakesLaddersViewModel
import com.example.mindarena.social.domain.SpectatableGameSuite
import com.example.mindarena.social.viewmodel.ActiveSocialGameRoomContext

/**
 * Full-screen navigation host for Online Snakes & Ladders inside Mind Arena.
 * Enforces the Strict Zero-Ad Policy matching Royal Ludo and reuses permanent KSH identities & Friends.
 */
@Composable
fun SnakesLaddersNavHost(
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
    slViewModel: SnakesLaddersViewModel = viewModel()
) {
    val uiState by slViewModel.uiState.collectAsStateWithLifecycle()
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
                Lifecycle.Event.ON_START -> slViewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> slViewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            slViewModel.onAppForegroundChanged(false)
        }
    }

    LaunchedEffect(Unit) {
        slViewModel.refreshProfile()
    }

    LaunchedEffect(pendingInviteRoomId) {
        val targetRoomId = pendingInviteRoomId?.trim()
        if (!targetRoomId.isNullOrBlank()) {
            slViewModel.joinInvitedRoomById(targetRoomId)
            onPendingInviteConsumed()
        }
    }

    LaunchedEffect(uiState.activeRoom, uiState.currentDestination) {
        val room = uiState.activeRoom
        val ctx = if (room != null && room.status.isJoinable && !room.isFull) {
            ActiveSocialGameRoomContext(
                roomId = room.roomId,
                roomCode = room.roomCode,
                maxPlayers = room.maxPlayers.playerCount,
                gameSuite = "SNAKES_LADDERS",
                variantLabel = "${room.maxPlayers.label} • ${room.finishRule.title}"
            )
        } else {
            null
        }
        onActiveRoomContextChanged?.invoke(ctx)
        val isOnBoard = uiState.currentDestination == SnakesLaddersDestination.Board
        onActivelyPlayingBoardChanged?.invoke(isOnBoard)
        if (isOnBoard && room != null && room.status == SnakesLaddersRoomStatus.ACTIVE) {
            onActiveBoardSpectatableMatchChanged?.invoke(SpectatableGameSuite.SNAKES_LADDERS, room.roomId)
        } else {
            onActiveBoardSpectatableMatchChanged?.invoke(null, null)
        }
    }

    LaunchedEffect(uiState.statusNotice) {
        val msg = uiState.statusNotice
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            slViewModel.clearStatusNotice()
        }
    }

    BackHandler {
        slViewModel.navigateBack(onExitToMindArena)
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
                SnakesLaddersDestination.Lobby -> SnakesLaddersLobbyScreen(
                    profileState = uiState.profileState,
                    onlineCountState = uiState.onlineCountState,
                    statsState = uiState.statsState,
                    lobbyConfig = uiState.lobbyConfig,
                    activeRoom = uiState.activeRoom,
                    recoverableRoom = uiState.recoverableRoom,
                    selfUid = selfUid,
                    isBusy = uiState.isRoomBusy,
                    lobbyChatMessages = uiState.lobbyChatMessages,
                    lobbyChatInput = uiState.lobbyChatInput,
                    quickEmojisEnabled = uiState.settings.quickEmojisEnabled,
                    onSelectTab = slViewModel::selectTab,
                    onSelectCapacity = slViewModel::selectCapacity,
                    onSelectFinishRule = slViewModel::selectFinishRule,
                    onJoinCodeChange = slViewModel::updateJoinCodeInput,
                    onFindPublicMatch = slViewModel::findPublicMatch,
                    onCreatePrivateRoom = slViewModel::createPrivateRoom,
                    onJoinRoomByCode = slViewModel::joinRoomByCode,
                    onToggleReady = slViewModel::toggleReady,
                    onStartMatch = slViewModel::startMatch,
                    onLeaveOrCancelRoom = slViewModel::leaveOrCancelRoom,
                    onResumeRecoverableRoom = slViewModel::resumeRecoverableRoom,
                    onInviteFriends = {
                        if (onOpenSocialHub != null) onOpenSocialHub()
                        else slViewModel.navigateTo(SnakesLaddersDestination.Friends)
                    },
                    onOpenHistory = { slViewModel.navigateTo(SnakesLaddersDestination.History) },
                    onOpenRules = { slViewModel.navigateTo(SnakesLaddersDestination.Rules) },
                    onLobbyChatInputChange = slViewModel::updateLobbyChatInput,
                    onSendLobbyChatText = { slViewModel.sendChatMessage(LudoChatContext.LOBBY, it, false) },
                    onSendLobbyChatEmoji = { slViewModel.sendChatMessage(LudoChatContext.LOBBY, it, true) },
                    onBack = { slViewModel.navigateBack(onExitToMindArena) }
                )

                SnakesLaddersDestination.Board -> SnakesLaddersBoardScreen(
                    room = uiState.activeRoom,
                    gameState = uiState.gameState,
                    selfUid = selfUid,
                    isActionBusy = uiState.isMatchBusy,
                    isChatOpen = uiState.isChatOpen,
                    chatInputText = uiState.gameChatInput,
                    chatMessages = uiState.gameChatMessages,
                    unreadChatCount = uiState.unreadChatCount,
                    showExitDialog = uiState.showExitConfirmDialog,
                    settings = uiState.settings,
                    onRollDice = slViewModel::rollDice,
                    onToggleSound = slViewModel::toggleBoardSound,
                    onOpenRules = { slViewModel.navigateTo(SnakesLaddersDestination.Rules) },
                    onToggleChat = slViewModel::toggleChat,
                    onChatInputChange = slViewModel::updateGameChatInput,
                    onSendChatText = { slViewModel.sendChatMessage(LudoChatContext.GAME, it, false) },
                    onSendChatEmoji = { slViewModel.sendChatMessage(LudoChatContext.GAME, it, true) },
                    onRequestExit = { slViewModel.navigateBack(onExitToMindArena) },
                    onPauseReturnLobby = slViewModel::pauseAndReturnToLobby,
                    onAbandonMatch = slViewModel::abandonMatch,
                    onDismissExitDialog = slViewModel::dismissExitConfirmDialog,
                    spectatorCount = spectatorCount,
                    onOpenSpectatorList = onOpenSpectatorList
                )

                SnakesLaddersDestination.Friends -> RoyalLudoFriendsScreen(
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
                    onSearchQueryChange = slViewModel::updateFriendSearchQuery,
                    onSubmitSearch = slViewModel::submitFriendSearch,
                    onSendFriendRequest = slViewModel::sendFriendRequest,
                    onAcceptFriendRequest = slViewModel::acceptFriendRequest,
                    onDeclineFriendRequest = slViewModel::declineFriendRequest,
                    onInviteFriendToRoom = slViewModel::inviteFriendToRoom,
                    onRemoveFriend = slViewModel::removeFriend,
                    onBack = { slViewModel.navigateBack(onExitToMindArena) }
                )

                SnakesLaddersDestination.History -> SnakesLaddersHistoryScreen(
                    historyState = uiState.historyState,
                    statsState = uiState.statsState,
                    onBack = { slViewModel.navigateBack(onExitToMindArena) }
                )

                SnakesLaddersDestination.Rules -> SnakesLaddersRulesScreen(
                    rules = SnakesLaddersEngine.officialRules(),
                    onBack = { slViewModel.navigateBack(onExitToMindArena) }
                )

                SnakesLaddersDestination.Results -> SnakesLaddersResultsScreen(
                    room = uiState.activeRoom,
                    gameState = uiState.gameState,
                    selfUid = selfUid,
                    onPlayAgain = slViewModel::playAgainFromResults,
                    onExitToHub = onExitToMindArena
                )
            }

            val pendingInvite = uiState.activeInvitationDialog
            if (showInternalInvitationDialog && pendingInvite != null) {
                LudoInvitationDialog(
                    invitation = pendingInvite,
                    onAccept = { slViewModel.acceptInvitation(pendingInvite) },
                    onDecline = { slViewModel.declineInvitation(pendingInvite) }
                )
            }
        }
    }
}
