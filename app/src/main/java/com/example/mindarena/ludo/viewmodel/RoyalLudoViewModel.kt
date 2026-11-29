package com.example.mindarena.ludo.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mindarena.ludo.config.RoyalLudoAccessConfig
import com.example.mindarena.ludo.config.RoyalLudoAccessState
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoChatRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoCoinRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoFriendsRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoMatchRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoPresenceRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoRegistrationRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoRoomRepository
import com.example.mindarena.ludo.data.repository.LocalRoyalLudoSettingsRepository
import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.engine.LudoEngineStatus
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoProgressionEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoRewardEngine
import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoChatMessageType
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoConnectionState
import com.example.mindarena.ludo.domain.model.LudoCosmeticCategory
import com.example.mindarena.ludo.domain.model.LudoCosmeticItem
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoFriend
import com.example.mindarena.ludo.domain.model.LudoFriendRequest
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoLeaderboardCategory
import com.example.mindarena.ludo.domain.model.LudoLeaderboardPreviewEntry
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoMatchHistoryItem
import com.example.mindarena.ludo.domain.model.LudoMatchResult
import com.example.mindarena.ludo.domain.model.LudoMatchStanding
import com.example.mindarena.ludo.domain.model.LudoMatchmakingStatus
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoPlayer
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoProfileCosmeticSlot
import com.example.mindarena.ludo.domain.model.LudoRegistrationStatus
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomPreview
import com.example.mindarena.ludo.domain.model.LudoRoomStatus
import com.example.mindarena.ludo.domain.model.LudoRoyalCrownState
import com.example.mindarena.ludo.domain.model.LudoRuleSection
import com.example.mindarena.ludo.domain.model.LudoSettingsState
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.domain.model.MatchmakingPhase
import com.example.mindarena.ludo.domain.repository.RoyalLudoChatRepository
import com.example.mindarena.ludo.domain.repository.RoyalLudoCoinRepository
import com.example.mindarena.ludo.domain.repository.RoyalLudoFriendsRepository
import com.example.mindarena.ludo.domain.repository.RoyalLudoPresenceRepository
import com.example.mindarena.ludo.domain.repository.RoyalLudoProfileRepository
import com.example.mindarena.ludo.domain.repository.RoyalLudoRoomRepository
import com.example.mindarena.ludo.domain.repository.RoyalLudoSettingsRepository
import com.example.mindarena.ludo.navigation.LudoBottomTab
import com.example.mindarena.ludo.navigation.LudoDestination
import com.example.mindarena.shared.audio.RoyalArenaFeedbackManager
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LudoLevelUpBanner(
    val previousLevel: Int,
    val newLevel: Int,
    val newTitle: String,
    val updatedXp: Long
)

data class RoyalLudoUiState(
    val backStack: List<LudoDestination> = listOf(LudoDestination.Home),
    val accessState: RoyalLudoAccessState = RoyalLudoAccessConfig.evaluateAccess(
        isAuthenticated = false,
        arenaLevel = 1
    ),
    val profileState: LudoDataState<LudoProfile> = LudoDataState.Loading,
    val isRegisteringPlayerId: Boolean = false,
    val registrationError: String? = null,
    val walletState: LudoDataState<LudoCoinWallet> = LudoDataState.Loading,
    val cosmeticsState: LudoPlayerCosmeticsState = LudoPlayerCosmeticsState(),
    val crownState: LudoRoyalCrownState = LudoRoyalCrownState(),
    val isClaimingCrown: Boolean = false,
    val isPurchasingCosmetic: Boolean = false,
    val pendingCosmeticPurchaseItem: LudoCosmeticItem? = null,
    val selectedCosmeticCategory: LudoCosmeticCategory = LudoCosmeticCategory.BOARD_SKIN,
    val selectedLeaderboardCategory: LudoLeaderboardCategory = LudoLeaderboardCategory.XP,
    val welcomeBonusBannerMessage: String? = null,
    val replenishSuccessBannerMessage: String? = null,
    val onlineCountState: LudoDataState<Int> = LudoDataState.Loading,
    val friendsState: LudoDataState<List<LudoFriend>> = LudoDataState.Loading,
    val incomingFriendRequestsState: LudoDataState<List<LudoFriendRequest>> = LudoDataState.Loading,
    val friendSearchQuery: String = "",
    val friendSearchLoading: Boolean = false,
    val friendSearchResult: LudoFriend? = null,
    val friendSearchStatusMessage: String? = null,
    val incomingInvitations: List<LudoInvitation> = emptyList(),
    val matchHistoryState: LudoDataState<List<LudoMatchHistoryItem>> = LudoDataState.Loading,
    val isLoadingOlderHistory: Boolean = false,
    val hasMoreHistory: Boolean = true,
    val leaderboardState: LudoDataState<List<LudoLeaderboardPreviewEntry>> = LudoDataState.Loading,
    val ruleSections: List<LudoRuleSection> = emptyList(),
    val settings: LudoSettingsState = LudoSettingsState(),
    val lobbyPreview: LudoRoomPreview = LudoRoomPreview(roomCode = null, isPart2BackendLive = true),
    val matchmakingStatus: LudoMatchmakingStatus = LudoMatchmakingStatus(),
    val activeRoom: LudoRoom? = null,
    val recoverableRoom: LudoRoom? = null,
    val engineState: LudoEngineState? = null,
    val isRoomActionBusy: Boolean = false,
    val isMatchActionBusy: Boolean = false,
    val isChatOpen: Boolean = false,
    val lobbyChatInput: String = "",
    val gameChatInput: String = "",
    val lobbyChatMessages: List<LudoChatMessage> = emptyList(),
    val gameChatMessages: List<LudoChatMessage> = emptyList(),
    val unreadGameChatCount: Int = 0,
    val isLoadingOlderChat: Boolean = false,
    val showBoardExitConfirm: Boolean = false,
    val completedMatchResult: LudoMatchResult? = null,
    val levelUpCelebration: LudoLevelUpBanner? = null,
    val statusNotice: String? = null
) {
    val currentDestination: LudoDestination
        get() = backStack.lastOrNull() ?: LudoDestination.Home

    val activeInvitationDialog: LudoInvitation?
        get() = if (currentDestination is LudoDestination.Board) null else incomingInvitations.firstOrNull()
}

/**
 * MVVM ViewModel coordinating Firebase RTDB registration, Royal Gold Coin wallet,
 * 72h replenishment, presence, matchmaking/private rooms, friends/invitations,
 * real-time Ludo gameplay, Arena XP progression, Match History, and Zero-Ad enforcement.
 */
class RoyalLudoViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val rtdbProvider = RoyalLudoRtdbProvider(application)
    private val presenceRepository: RoyalLudoPresenceRepository =
        FirebaseRoyalLudoPresenceRepository(application, rtdbProvider)
    private val profileRepository: RoyalLudoProfileRepository =
        FirebaseRoyalLudoRegistrationRepository(application, rtdbProvider)
    private val concreteCoinRepository =
        FirebaseRoyalLudoCoinRepository(application, rtdbProvider)
    private val coinRepository: RoyalLudoCoinRepository = concreteCoinRepository
    private val roomRepository: RoyalLudoRoomRepository =
        FirebaseRoyalLudoRoomRepository(application, presenceRepository, rtdbProvider)
    private val friendsRepository: RoyalLudoFriendsRepository =
        FirebaseRoyalLudoFriendsRepository(application, roomRepository, rtdbProvider)
    private val chatRepository: RoyalLudoChatRepository =
        FirebaseRoyalLudoChatRepository(application, rtdbProvider)
    private val matchRepository: FirebaseRoyalLudoMatchRepository =
        FirebaseRoyalLudoMatchRepository(application, rtdbProvider, coinRepository = concreteCoinRepository)
    private val settingsRepository: RoyalLudoSettingsRepository =
        LocalRoyalLudoSettingsRepository(application)

    private val _uiState = MutableStateFlow(
        RoyalLudoUiState(
            ruleSections = matchRepository.getOfficialRules(),
            settings = settingsRepository.loadSettings()
        )
    )
    val uiState: StateFlow<RoyalLudoUiState> = _uiState.asStateFlow()

    private var activeRoomJob: Job? = null
    private var activeGameStateJob: Job? = null
    private var activeLobbyChatJob: Job? = null
    private var activeGameChatJob: Job? = null
    private var observedRoomId: String? = null
    private var currentObservedUid: String? = null
    private var lastAutoRegistrationUid: String? = null
    private var lastReconnectCheckUid: String? = null
    private var lastWalletSyncUid: String? = null
    private var olderLobbyMessages: List<LudoChatMessage> = emptyList()
    private var olderGameMessages: List<LudoChatMessage> = emptyList()
    private var olderHistoryItems: List<LudoMatchHistoryItem> = emptyList()
    private var seenGameMessageIds: MutableSet<String> = mutableSetOf()
    private var recordedCompletedRoomIds: MutableSet<String> = mutableSetOf()
    private var lastReportedLiveRoomId: String? = null

    init {
        val savedSettings = settingsRepository.loadSettings()
        _uiState.update { state ->
            state.copy(
                settings = savedSettings,
                lobbyPreview = state.lobbyPreview.copy(
                    selectedHostColor = savedSettings.preferredTokenColor,
                    isPart2BackendLive = true
                )
            )
        }
        presenceRepository.startLifecycleTracking()
        observeCoreStreams()
    }

    override fun onCleared() {
        super.onCleared()
        markActiveRoomMemberOfflineNonBlocking()
        presenceRepository.setForeground(false)
        presenceRepository.stopLifecycleTracking()
        cancelRoomObservers()
    }

    private fun markActiveRoomMemberOfflineNonBlocking() {
        val roomId = observedRoomId ?: _uiState.value.activeRoom?.roomId
        val uid = currentObservedUid ?: (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        if (roomId.isNullOrBlank() || uid.isNullOrBlank()) return
        val db = rtdbProvider.databaseOrNull() ?: return
        runCatching {
            val memberRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS)
                .child(roomId)
                .child(uid)
            memberRef.child("uid").get().addOnSuccessListener { snap ->
                if (snap.exists()) {
                    memberRef.updateChildren(
                        mapOf(
                            "isOnline" to false,
                            "connectionStatus" to "offline",
                            "connectionState" to LudoConnectionState.OFFLINE.name,
                            "lastSeen" to ServerValue.TIMESTAMP,
                            "lastSeenAt" to ServerValue.TIMESTAMP
                        )
                    )
                }
            }
        }
    }

    fun onAppForegroundChanged(isForeground: Boolean) {
        presenceRepository.setForeground(isForeground)
        val roomId = observedRoomId ?: _uiState.value.activeRoom?.roomId
        val uid = currentObservedUid ?: (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        if (!roomId.isNullOrBlank() && !uid.isNullOrBlank()) {
            viewModelScope.launch {
                roomRepository.updateMemberConnectionStatus(roomId, uid, isOnline = isForeground)
            }
        }
        if (isForeground) {
            profileRepository.refresh()
            if (!roomId.isNullOrBlank()) {
                val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
                if (profile != null && _uiState.value.activeRoom?.status == LudoRoomStatus.IN_PROGRESS) {
                    viewModelScope.launch {
                        roomRepository.joinRoomById(profile, roomId)
                    }
                }
            }
        }
    }

    private fun observeCoreStreams() {
        viewModelScope.launch {
            profileRepository.observeProfile().collect { profileResult ->
                val readyProfile = (profileResult as? LudoDataState.Ready)?.data
                val nextUid = readyProfile?.uid?.takeIf { readyProfile.isAuthenticated && it.isNotBlank() }
                if (nextUid != currentObservedUid) {
                    currentObservedUid = nextUid
                    resetPerUserSessionState(resetBackStackToHome = nextUid == null)
                }
                _uiState.update { state ->
                    val access = RoyalLudoAccessConfig.evaluateAccess(
                        isAuthenticated = readyProfile?.isAuthenticated ?: false,
                        arenaLevel = readyProfile?.arenaLevel ?: 1
                    )
                    val updatedActiveRoom = state.activeRoom?.let { room ->
                        overlayLiveSelfProfile(room, readyProfile)
                    }
                    val refreshedSlots = if (updatedActiveRoom == null) {
                        buildTeamAwareTableSlots(
                            hostProfile = readyProfile,
                            hostColor = state.lobbyPreview.selectedHostColor,
                            capacity = state.lobbyPreview.capacity,
                            format = state.lobbyPreview.matchFormat,
                            hostReady = state.lobbyPreview.hostIsReady
                        )
                    } else {
                        buildSlotsFromLiveRoom(updatedActiveRoom)
                    }
                    state.copy(
                        profileState = profileResult,
                        accessState = access,
                        activeRoom = updatedActiveRoom,
                        lobbyPreview = state.lobbyPreview.copy(slots = refreshedSlots)
                    )
                }

                if (readyProfile != null && readyProfile.isAuthenticated && !readyProfile.uid.isNullOrBlank()) {
                    presenceRepository.startLifecycleTracking()
                    if (
                        readyProfile.playerId.status != LudoRegistrationStatus.REGISTERED &&
                        lastAutoRegistrationUid != readyProfile.uid
                    ) {
                        lastAutoRegistrationUid = readyProfile.uid
                        triggerPlayerRegistration()
                    }
                    if (lastWalletSyncUid != readyProfile.uid) {
                        lastWalletSyncUid = readyProfile.uid
                        syncWalletForSession()
                    }
                    if (lastReconnectCheckUid != readyProfile.uid) {
                        lastReconnectCheckUid = readyProfile.uid
                        checkForRecoverableRoom(readyProfile)
                    }
                } else {
                    presenceRepository.stopLifecycleTracking()
                    lastAutoRegistrationUid = null
                    lastReconnectCheckUid = null
                    lastWalletSyncUid = null
                }
            }
        }

        viewModelScope.launch {
            coinRepository.observeWallet().collect { wallet ->
                _uiState.update { it.copy(walletState = wallet) }
            }
        }

        viewModelScope.launch {
            coinRepository.observeCosmeticsState().collect { cosState ->
                if (cosState is LudoDataState.Ready) {
                    _uiState.update { it.copy(cosmeticsState = cosState.data) }
                }
            }
        }

        viewModelScope.launch {
            profileRepository.observeRoyalCrownState().collect { crownRes ->
                if (crownRes is LudoDataState.Ready) {
                    _uiState.update { it.copy(crownState = crownRes.data) }
                }
            }
        }

        viewModelScope.launch {
            roomRepository.observeOnlinePlayerCount().collect { onlineCount ->
                _uiState.update { it.copy(onlineCountState = onlineCount) }
            }
        }

        viewModelScope.launch {
            friendsRepository.observeFriends().collect { friends ->
                _uiState.update { it.copy(friendsState = friends) }
            }
        }

        viewModelScope.launch {
            friendsRepository.observeIncomingFriendRequests().collect { reqs ->
                _uiState.update { it.copy(incomingFriendRequestsState = reqs) }
            }
        }

        viewModelScope.launch {
            friendsRepository.observeIncomingInvitations().collect { invitesState ->
                if (invitesState is LudoDataState.Ready) {
                    _uiState.update { it.copy(incomingInvitations = invitesState.data) }
                }
            }
        }

        viewModelScope.launch {
            matchRepository.observeMatchHistory(pageSize = 25).collect { historyState ->
                when (historyState) {
                    is LudoDataState.Ready -> {
                        val merged = (historyState.data + olderHistoryItems)
                            .distinctBy { it.matchId }
                            .sortedByDescending { it.completedAt }
                        _uiState.update {
                            it.copy(
                                matchHistoryState = LudoDataState.Ready(merged),
                                hasMoreHistory = historyState.data.size >= 25 || olderHistoryItems.isNotEmpty()
                            )
                        }
                    }
                    else -> _uiState.update { it.copy(matchHistoryState = historyState) }
                }
            }
        }

        viewModelScope.launch {
            matchRepository.observeArenaLeaderboard().collect { board ->
                _uiState.update { it.copy(leaderboardState = board) }
            }
        }
    }

    fun syncWalletForSession() {
        viewModelScope.launch {
            when (val res = coinRepository.syncWalletOnEntry()) {
                is LudoOperationResult.Success -> {
                    val outcome = res.data
                    _uiState.update { state ->
                        val welcomeMsg = if (outcome.grantedWelcomeBonus) {
                            "Welcome to Royal Ludo! You have received 1,000 Royal Gold Coins."
                        } else {
                            state.welcomeBonusBannerMessage
                        }
                        val replenishMsg = if (outcome.grantedReplenishment) {
                            "500 Royal Gold Coins have been added to your wallet."
                        } else {
                            state.replenishSuccessBannerMessage
                        }
                        val notice = when {
                            outcome.grantedWelcomeBonus -> "Welcome to Royal Ludo! You have received 1,000 Royal Gold Coins."
                            outcome.grantedReplenishment -> "500 Royal Gold Coins have been added to your wallet."
                            else -> state.statusNotice
                        }
                        state.copy(
                            walletState = LudoDataState.Ready(outcome.wallet),
                            welcomeBonusBannerMessage = welcomeMsg,
                            replenishSuccessBannerMessage = replenishMsg,
                            statusNotice = notice
                        )
                    }
                }
                is LudoOperationResult.Error -> Unit
            }
        }
    }

    fun dismissWalletBanners() {
        _uiState.update {
            it.copy(
                welcomeBonusBannerMessage = null,
                replenishSuccessBannerMessage = null
            )
        }
    }

    fun loadOlderMatchHistory() {
        val currentItems = (_uiState.value.matchHistoryState as? LudoDataState.Ready)?.data ?: return
        val earliest = currentItems.minOfOrNull { it.completedAt } ?: return
        if (earliest <= 0L || _uiState.value.isLoadingOlderHistory) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOlderHistory = true) }
            when (val res = matchRepository.loadOlderMatchHistory(earliest, pageSize = 25)) {
                is LudoOperationResult.Success -> {
                    olderHistoryItems = (olderHistoryItems + res.data).distinctBy { it.matchId }
                    val merged = (currentItems + olderHistoryItems)
                        .distinctBy { it.matchId }
                        .sortedByDescending { it.completedAt }
                    _uiState.update {
                        it.copy(
                            isLoadingOlderHistory = false,
                            hasMoreHistory = res.data.size >= 25,
                            matchHistoryState = LudoDataState.Ready(merged)
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(isLoadingOlderHistory = false, statusNotice = res.message) }
                }
            }
        }
    }

    fun triggerPlayerRegistration() {
        if (_uiState.value.isRegisteringPlayerId) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRegisteringPlayerId = true, registrationError = null) }
            when (val res = profileRepository.ensurePlayerRegistered()) {
                is LudoOperationResult.Success -> {
                    _uiState.update { it.copy(isRegisteringPlayerId = false, registrationError = null) }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isRegisteringPlayerId = false,
                            registrationError = res.message
                        )
                    }
                }
            }
        }
    }

    private fun checkForRecoverableRoom(profile: LudoProfile) {
        viewModelScope.launch {
            val savedRoomId = presenceRepository.fetchCurrentRoomId() ?: return@launch
            if (savedRoomId == observedRoomId) return@launch
            val room = roomRepository.fetchRoomSnapshot(savedRoomId)
            val uid = profile.uid
            if (
                room != null &&
                uid != null &&
                room.members.any { it.uid == uid } &&
                (room.status == LudoRoomStatus.IN_PROGRESS || room.status.isActivePreMatch)
            ) {
                _uiState.update { it.copy(recoverableRoom = room) }
            } else {
                presenceRepository.updateCurrentRoomId(null)
            }
        }
    }

    fun resumeRecoverableRoom() {
        val room = _uiState.value.recoverableRoom ?: return
        val profile = readyProfileOrNotify() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            when (val res = roomRepository.joinRoomById(profile, room.roomId)) {
                is LudoOperationResult.Success -> {
                    val restored = res.data
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            recoverableRoom = null,
                            statusNotice = "Reconnected to room ${restored.roomCode}."
                        )
                    }
                    attachToRoom(restored)
                    val dest = if (restored.status == LudoRoomStatus.IN_PROGRESS) {
                        LudoDestination.Board
                    } else {
                        LudoDestination.Lobby(LobbyEntryTab.PRIVATE_ROOM)
                    }
                    navigateTo(dest)
                }
                is LudoOperationResult.Error -> {
                    presenceRepository.updateCurrentRoomId(null)
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            recoverableRoom = null,
                            statusNotice = res.message
                        )
                    }
                }
            }
        }
    }

    fun refreshProfile() {
        profileRepository.refresh()
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        if (profile != null && profile.isAuthenticated && profile.playerId.status != LudoRegistrationStatus.REGISTERED) {
            triggerPlayerRegistration()
        }
    }

    // ---- Navigation ----

    fun navigateTo(destination: LudoDestination) {
        _uiState.update { state ->
            val current = state.currentDestination
            if (current.routeId == destination.routeId) {
                return@update state
            }
            val updatedLobby = if (destination is LudoDestination.Lobby) {
                state.lobbyPreview.copy(activeTab = destination.entryTab)
            } else {
                state.lobbyPreview
            }
            state.copy(
                backStack = state.backStack + destination,
                lobbyPreview = updatedLobby,
                isChatOpen = false,
                showBoardExitConfirm = false
            )
        }
    }

    fun selectBottomTab(tab: LudoBottomTab) {
        _uiState.update { state ->
            if (tab == LudoBottomTab.HOME) {
                state.copy(
                    backStack = listOf(LudoDestination.Home),
                    isChatOpen = false,
                    showBoardExitConfirm = false
                )
            } else {
                val target = tab.destination
                if (state.currentDestination.routeId == target.routeId) {
                    state
                } else {
                    state.copy(
                        backStack = listOf(LudoDestination.Home, target),
                        isChatOpen = false,
                        showBoardExitConfirm = false
                    )
                }
            }
        }
    }

    fun navigateBack(onExitToMindArena: () -> Unit) {
        val current = _uiState.value.currentDestination
        if (current is LudoDestination.Board) {
            if (_uiState.value.isChatOpen) {
                _uiState.update { it.copy(isChatOpen = false) }
                return
            }
            if (!_uiState.value.showBoardExitConfirm) {
                _uiState.update { it.copy(showBoardExitConfirm = true) }
                return
            }
        }
        popDestinationOrExit(onExitToMindArena)
    }

    fun confirmExitBoard() {
        val activeRoom = _uiState.value.activeRoom
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        lastReportedLiveRoomId = null
        if (activeRoom != null && !uid.isNullOrBlank()) {
            viewModelScope.launch {
                roomRepository.leaveRoom(activeRoom.roomId, uid)
                presenceRepository.updateGameActivity(
                    roomId = null,
                    gameSuite = null,
                    gameLabel = null,
                    isLiveMatch = false
                )
            }
        }
        _uiState.update { state ->
            val recoverable = if (activeRoom?.status == LudoRoomStatus.IN_PROGRESS) activeRoom else null
            state.copy(
                backStack = listOf(LudoDestination.Home),
                showBoardExitConfirm = false,
                isChatOpen = false,
                recoverableRoom = recoverable,
                statusNotice = if (recoverable != null) {
                    "Match paused locally. Tap Resume Match on Home to reconnect anytime."
                } else null
            )
        }
    }

    fun dismissExitBoardDialog() {
        _uiState.update { it.copy(showBoardExitConfirm = false) }
    }

    fun abandonActiveMatch() {
        val activeRoom = _uiState.value.activeRoom
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        if (activeRoom != null && !uid.isNullOrBlank()) {
            viewModelScope.launch {
                roomRepository.abandonLiveMatch(activeRoom.roomId, uid)
                matchRepository.recordAbandonedOrCancelledStatsOnly(activeRoom, uid, isAbandoned = true)
            }
        }
        detachFromRoom()
        _uiState.update {
            it.copy(
                backStack = listOf(LudoDestination.Home),
                showBoardExitConfirm = false,
                isChatOpen = false,
                recoverableRoom = null,
                matchmakingStatus = LudoMatchmakingStatus(),
                statusNotice = "Match abandoned. Incomplete matches award 0 coins and 0 XP."
            )
        }
    }

    private fun popDestinationOrExit(onExitToMindArena: () -> Unit) {
        val stack = _uiState.value.backStack
        if (stack.size > 1) {
            _uiState.update {
                it.copy(
                    backStack = stack.dropLast(1),
                    isChatOpen = false,
                    showBoardExitConfirm = false
                )
            }
        } else {
            onExitToMindArena()
        }
    }

    // ---- Lobby & Matchmaking Controls ----

    fun selectLobbyTab(tab: LobbyEntryTab) {
        _uiState.update { state ->
            state.copy(
                lobbyPreview = state.lobbyPreview.copy(activeTab = tab)
            )
        }
    }

    fun setLobbyMode(mode: LudoGameMode) {
        val active = _uiState.value.activeRoom
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        if (active != null && !selfUid.isNullOrBlank() && active.hostUid == selfUid && active.status.isActivePreMatch) {
            viewModelScope.launch {
                when (
                    val res = roomRepository.updateRoomSettings(
                        active.roomId,
                        selfUid,
                        mode,
                        active.maxPlayers,
                        active.playTier,
                        active.matchFormat
                    )
                ) {
                    is LudoOperationResult.Error -> _uiState.update { it.copy(statusNotice = res.message) }
                    is LudoOperationResult.Success -> Unit
                }
            }
        }
        _uiState.update { state ->
            state.copy(lobbyPreview = state.lobbyPreview.copy(mode = mode))
        }
    }

    fun setLobbyCapacity(capacity: LudoMatchCapacity) {
        val currentFormat = _uiState.value.lobbyPreview.matchFormat
        val nextFormat = when (capacity) {
            LudoMatchCapacity.TWO_PLAYER ->
                if (currentFormat.isTeamFormat) LudoMatchFormat.TEAM_1V1 else LudoMatchFormat.SOLO_2P
            LudoMatchCapacity.FOUR_PLAYER ->
                if (currentFormat.isTeamFormat) LudoMatchFormat.TEAM_2V2 else LudoMatchFormat.SOLO_4P
        }
        setLobbyMatchFormat(nextFormat)
    }

    fun setLobbyMatchFormat(format: LudoMatchFormat) {
        val capacity = format.capacity
        val active = _uiState.value.activeRoom
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        if (active != null && !selfUid.isNullOrBlank() && active.hostUid == selfUid && active.status.isActivePreMatch) {
            viewModelScope.launch {
                when (
                    val res = roomRepository.updateRoomSettings(
                        active.roomId,
                        selfUid,
                        active.gameMode,
                        capacity,
                        active.playTier,
                        format
                    )
                ) {
                    is LudoOperationResult.Error -> _uiState.update { it.copy(statusNotice = res.message) }
                    is LudoOperationResult.Success -> Unit
                }
            }
            return
        }
        _uiState.update { state ->
            val hostProfile = (state.profileState as? LudoDataState.Ready)?.data
            val newSlots = buildTeamAwareTableSlots(
                hostProfile = hostProfile,
                hostColor = state.lobbyPreview.selectedHostColor,
                capacity = capacity,
                format = format,
                hostReady = state.lobbyPreview.hostIsReady
            )
            state.copy(
                lobbyPreview = state.lobbyPreview.copy(
                    capacity = capacity,
                    matchFormat = format,
                    slots = newSlots
                )
            )
        }
    }

    fun assignLobbyTeam(targetUid: String, teamId: String) {
        val active = _uiState.value.activeRoom ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            when (val res = roomRepository.assignMemberTeam(active.roomId, selfUid, targetUid, teamId)) {
                is LudoOperationResult.Error -> _uiState.update { it.copy(statusNotice = res.message) }
                is LudoOperationResult.Success -> Unit
            }
        }
    }

    fun setLobbyPlayTier(tier: LudoPlayTier) {
        val active = _uiState.value.activeRoom
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        if (active != null && !selfUid.isNullOrBlank() && active.hostUid == selfUid && active.status.isActivePreMatch) {
            viewModelScope.launch {
                when (
                    val res = roomRepository.updateRoomSettings(
                        active.roomId,
                        selfUid,
                        active.gameMode,
                        active.maxPlayers,
                        tier,
                        active.matchFormat
                    )
                ) {
                    is LudoOperationResult.Error -> _uiState.update { it.copy(statusNotice = res.message) }
                    is LudoOperationResult.Success -> Unit
                }
            }
        }
        _uiState.update { state ->
            state.copy(lobbyPreview = state.lobbyPreview.copy(playTier = tier))
        }
    }

    fun setHostTokenColor(color: LudoTokenColor) {
        val active = _uiState.value.activeRoom
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        if (active != null && !selfUid.isNullOrBlank() && active.status.isActivePreMatch) {
            viewModelScope.launch {
                when (val res = roomRepository.selectTokenColor(active.roomId, selfUid, color)) {
                    is LudoOperationResult.Error -> _uiState.update { it.copy(statusNotice = res.message) }
                    is LudoOperationResult.Success -> Unit
                }
            }
            return
        }

        _uiState.update { state ->
            val hostProfile = (state.profileState as? LudoDataState.Ready)?.data
            val newSlots = buildTeamAwareTableSlots(
                hostProfile = hostProfile,
                hostColor = color,
                capacity = state.lobbyPreview.capacity,
                format = state.lobbyPreview.matchFormat,
                hostReady = state.lobbyPreview.hostIsReady
            )
            state.copy(
                lobbyPreview = state.lobbyPreview.copy(
                    selectedHostColor = color,
                    slots = newSlots
                )
            )
        }
    }

    fun updateJoinRoomCodeInput(raw: String) {
        val cleaned = raw.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(10)
        _uiState.update { state ->
            state.copy(lobbyPreview = state.lobbyPreview.copy(joinCodeInput = cleaned))
        }
    }

    fun findPublicMatch() {
        val profile = readyProfileOrNotify() ?: return
        val lobby = _uiState.value.lobbyPreview
        executeFindPublicMatch(profile, lobby)
    }

    private fun executeFindPublicMatch(profile: LudoProfile, lobby: LudoRoomPreview) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRoomActionBusy = true,
                    matchmakingStatus = LudoMatchmakingStatus(
                        phase = MatchmakingPhase.SEARCHING,
                        mode = lobby.mode,
                        capacity = lobby.capacity,
                        playTier = lobby.playTier,
                        matchFormat = lobby.matchFormat,
                        message = "Searching Firebase Realtime Database for ${lobby.mode.title} (${lobby.matchFormat.shortLabel})..."
                    )
                )
            }
            when (
                val res = roomRepository.joinOrCreatePublicMatch(
                    profile = profile,
                    mode = lobby.mode,
                    capacity = lobby.capacity,
                    preferredColor = lobby.selectedHostColor,
                    playTier = lobby.playTier,
                    matchFormat = lobby.matchFormat
                )
            ) {
                is LudoOperationResult.Success -> {
                    val room = res.data
                    attachToRoom(room)
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            recoverableRoom = null,
                            matchmakingStatus = LudoMatchmakingStatus(
                                phase = MatchmakingPhase.JOINED,
                                mode = room.gameMode,
                                capacity = room.maxPlayers,
                                playTier = room.playTier,
                                activeRoomId = room.roomId,
                                matchFormat = room.matchFormat,
                                message = if (room.isFull) {
                                    "Table filled! Tap Ready so the host can start."
                                } else {
                                    "Seated in public room ${room.roomCode}. Waiting for real players..."
                                }
                            )
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            matchmakingStatus = LudoMatchmakingStatus(
                                phase = MatchmakingPhase.ERROR,
                                message = res.message
                            ),
                            statusNotice = res.message
                        )
                    }
                }
            }
        }
    }

    fun cancelPublicMatchmaking() {
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        val room = _uiState.value.activeRoom
        val lobby = _uiState.value.lobbyPreview
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            if (profile?.uid != null) {
                roomRepository.cancelPublicMatchmaking(
                    profile.uid,
                    lobby.mode,
                    lobby.capacity,
                    lobby.playTier,
                    lobby.matchFormat
                )
                if (room != null && room.status.isActivePreMatch) {
                    roomRepository.leaveRoom(room.roomId, profile.uid)
                }
            }
            detachFromRoom()
            _uiState.update {
                it.copy(
                    isRoomActionBusy = false,
                    matchmakingStatus = LudoMatchmakingStatus(phase = MatchmakingPhase.IDLE)
                )
            }
        }
    }

    fun createPrivateRoom() {
        val profile = readyProfileOrNotify() ?: return
        val lobby = _uiState.value.lobbyPreview
        executeCreatePrivateRoom(profile, lobby)
    }

    private fun executeCreatePrivateRoom(profile: LudoProfile, lobby: LudoRoomPreview) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            when (
                val res = roomRepository.createPrivateRoom(
                    profile = profile,
                    mode = lobby.mode,
                    capacity = lobby.capacity,
                    preferredColor = lobby.selectedHostColor,
                    playTier = lobby.playTier,
                    matchFormat = lobby.matchFormat
                )
            ) {
                is LudoOperationResult.Success -> {
                    val room = res.data
                    attachToRoom(room)
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            recoverableRoom = null,
                            statusNotice = "Private room ${room.roomCode} created (${room.matchFormat.shortLabel})."
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            statusNotice = res.message
                        )
                    }
                }
            }
        }
    }

    fun joinPrivateRoomByCode() {
        val profile = readyProfileOrNotify() ?: return
        val code = _uiState.value.lobbyPreview.joinCodeInput
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            when (val res = roomRepository.joinRoomByCode(profile = profile, roomCode = code)) {
                is LudoOperationResult.Success -> {
                    val room = res.data
                    attachToRoom(room)
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            recoverableRoom = null,
                            lobbyPreview = it.lobbyPreview.copy(activeTab = LobbyEntryTab.PRIVATE_ROOM),
                            statusNotice = "Joined room ${room.roomCode}!"
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            statusNotice = res.message
                        )
                    }
                }
            }
        }
    }

    fun joinInvitedRoomById(roomId: String) {
        val cleanId = roomId.trim()
        if (cleanId.isBlank()) return
        val existing = _uiState.value.activeRoom
        if (existing?.roomId == cleanId) {
            val dest = if (existing.status == LudoRoomStatus.IN_PROGRESS) {
                LudoDestination.Board
            } else {
                LudoDestination.Lobby(LobbyEntryTab.PRIVATE_ROOM)
            }
            navigateTo(dest)
            return
        }
        val profile = readyProfileOrNotify() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            when (val res = roomRepository.joinRoomById(profile, cleanId)) {
                is LudoOperationResult.Success -> {
                    val room = res.data
                    attachToRoom(room)
                    val dest = if (room.status == LudoRoomStatus.IN_PROGRESS) {
                        LudoDestination.Board
                    } else {
                        LudoDestination.Lobby(LobbyEntryTab.PRIVATE_ROOM)
                    }
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            recoverableRoom = null,
                            backStack = listOf(LudoDestination.Home, dest),
                            statusNotice = "Joined Royal Ludo room ${room.roomCode}!"
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(isRoomActionBusy = false, statusNotice = res.message)
                    }
                }
            }
        }
    }

    fun toggleReady() {
        val active = _uiState.value.activeRoom
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        if (active == null || uid.isNullOrBlank()) {
            _uiState.update { it.copy(statusNotice = "Create or join a room before toggling Ready.") }
            return
        }
        val currentMember = active.members.firstOrNull { it.uid == uid } ?: return
        viewModelScope.launch {
            when (val res = roomRepository.setReadyState(active.roomId, uid, !currentMember.isReady)) {
                is LudoOperationResult.Error -> _uiState.update { it.copy(statusNotice = res.message) }
                is LudoOperationResult.Success -> Unit
            }
        }
    }

    fun kickLobbyMember(targetUid: String) {
        val active = _uiState.value.activeRoom ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            when (val res = roomRepository.kickMember(active.roomId, selfUid, targetUid)) {
                is LudoOperationResult.Error -> _uiState.update { it.copy(statusNotice = res.message) }
                is LudoOperationResult.Success -> _uiState.update { it.copy(statusNotice = "Player removed from lobby.") }
            }
        }
    }

    fun cancelActiveRoom() {
        val active = _uiState.value.activeRoom ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            when (val res = roomRepository.cancelRoom(active.roomId, selfUid)) {
                is LudoOperationResult.Success -> {
                    detachFromRoom()
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            matchmakingStatus = LudoMatchmakingStatus(),
                            statusNotice = "Room ${active.roomCode} cancelled."
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(isRoomActionBusy = false, statusNotice = res.message)
                    }
                }
            }
        }
    }

    fun leaveActiveLobby() {
        val active = _uiState.value.activeRoom ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            roomRepository.leaveRoom(active.roomId, selfUid)
            detachFromRoom()
            _uiState.update {
                it.copy(
                    isRoomActionBusy = false,
                    matchmakingStatus = LudoMatchmakingStatus(),
                    statusNotice = "Left room ${active.roomCode}."
                )
            }
        }
    }

    fun startActiveMatch() {
        val active = _uiState.value.activeRoom ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            when (val res = roomRepository.startMatch(active.roomId, selfUid)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            engineState = res.data
                        )
                    }
                    navigateTo(LudoDestination.Board)
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            statusNotice = res.message
                        )
                    }
                }
            }
        }
    }

    // ---- Live Gameplay (Dice & Token Moves) ----

    fun rollLiveDice() {
        val active = _uiState.value.activeRoom ?: return
        val engine = _uiState.value.engineState ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        if (_uiState.value.isMatchActionBusy) return
        if (engine.currentTurnUid != selfUid || engine.diceRolled) return

        val rolledValue = RoyalLudoEngine.rollRandomDice()
        val settings = _uiState.value.settings
        RoyalArenaFeedbackManager.playDiceRoll(
            context = getApplication(),
            soundEnabled = settings.boardSoundEnabled,
            hapticEnabled = settings.diceHapticsEnabled
        )
        viewModelScope.launch {
            _uiState.update { it.copy(isMatchActionBusy = true) }
            when (val res = roomRepository.rollDice(active.roomId, selfUid, rolledValue)) {
                is LudoOperationResult.Success -> {
                    _uiState.update { it.copy(isMatchActionBusy = false, engineState = res.data) }
                }
                is LudoOperationResult.Error -> {
                    RoyalArenaFeedbackManager.playError(
                        context = getApplication(),
                        soundEnabled = settings.boardSoundEnabled,
                        hapticEnabled = settings.diceHapticsEnabled
                    )
                    _uiState.update { it.copy(isMatchActionBusy = false, statusNotice = res.message) }
                }
            }
        }
    }

    fun moveLiveToken(tokenIndex: Int) {
        val active = _uiState.value.activeRoom ?: return
        val engine = _uiState.value.engineState ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        if (_uiState.value.isMatchActionBusy) return
        if (engine.currentTurnUid != selfUid || !engine.diceRolled) return
        if (tokenIndex !in engine.legalMovableTokenIndices(selfUid)) return

        val prevCaptures = engine.capturesByUid[selfUid] ?: 0
        val settings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update { it.copy(isMatchActionBusy = true) }
            when (val res = roomRepository.moveToken(active.roomId, selfUid, tokenIndex)) {
                is LudoOperationResult.Success -> {
                    val newCaptures = res.data.capturesByUid[selfUid] ?: 0
                    when {
                        res.data.status == LudoEngineStatus.COMPLETED -> RoyalArenaFeedbackManager.playMatchWin(
                            context = getApplication(),
                            soundEnabled = settings.boardSoundEnabled,
                            hapticEnabled = settings.diceHapticsEnabled
                        )
                        newCaptures > prevCaptures -> RoyalArenaFeedbackManager.playCapture(
                            context = getApplication(),
                            soundEnabled = settings.boardSoundEnabled,
                            hapticEnabled = settings.diceHapticsEnabled
                        )
                        else -> RoyalArenaFeedbackManager.playTokenStep(
                            context = getApplication(),
                            soundEnabled = settings.boardSoundEnabled,
                            hapticEnabled = settings.diceHapticsEnabled
                        )
                    }
                    _uiState.update { it.copy(isMatchActionBusy = false, engineState = res.data) }
                }
                is LudoOperationResult.Error -> {
                    RoyalArenaFeedbackManager.playError(
                        context = getApplication(),
                        soundEnabled = settings.boardSoundEnabled,
                        hapticEnabled = settings.diceHapticsEnabled
                    )
                    _uiState.update { it.copy(isMatchActionBusy = false, statusNotice = res.message) }
                }
            }
        }
    }

    // ---- Chat (Separated Lobby vs Live Game) ----

    fun setGameChatOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isChatOpen = open,
                unreadGameChatCount = if (open) 0 else it.unreadGameChatCount
            )
        }
    }

    fun updateLobbyChatInput(text: String) {
        _uiState.update { it.copy(lobbyChatInput = text.take(RoyalLudoEngine.MAX_CHAT_MESSAGE_LENGTH)) }
    }

    fun updateGameChatInput(text: String) {
        _uiState.update { it.copy(gameChatInput = text.take(RoyalLudoEngine.MAX_CHAT_MESSAGE_LENGTH)) }
    }

    fun sendChatMessage(
        context: LudoChatContext,
        textOverride: String? = null,
        isEmoji: Boolean = false
    ) {
        val room = _uiState.value.activeRoom ?: run {
            _uiState.update { it.copy(statusNotice = "Create or join a room to chat with players.") }
            return
        }
        val profile = readyProfileOrNotify() ?: return
        val raw = textOverride ?: if (context == LudoChatContext.LOBBY) {
            _uiState.value.lobbyChatInput
        } else {
            _uiState.value.gameChatInput
        }
        val clean = RoyalLudoEngine.validateChatMessageText(raw) ?: return

        viewModelScope.launch {
            if (textOverride == null) {
                _uiState.update { state ->
                    if (context == LudoChatContext.LOBBY) {
                        state.copy(lobbyChatInput = "")
                    } else {
                        state.copy(gameChatInput = "")
                    }
                }
            }
            val type = if (isEmoji) LudoChatMessageType.EMOJI else LudoChatMessageType.TEXT
            when (val res = chatRepository.sendMessage(room.roomId, context, profile, clean, type)) {
                is LudoOperationResult.Error -> _uiState.update { it.copy(statusNotice = res.message) }
                is LudoOperationResult.Success -> Unit
            }
        }
    }

    fun loadOlderChatMessages(context: LudoChatContext) {
        val room = _uiState.value.activeRoom ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        val currentList = if (context == LudoChatContext.LOBBY) {
            _uiState.value.lobbyChatMessages
        } else {
            _uiState.value.gameChatMessages
        }
        val earliest = currentList.minOfOrNull { it.createdAt } ?: return
        if (earliest <= 0L || _uiState.value.isLoadingOlderChat) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOlderChat = true) }
            when (val res = chatRepository.loadOlderMessages(room.roomId, context, selfUid, earliest)) {
                is LudoOperationResult.Success -> {
                    if (context == LudoChatContext.LOBBY) {
                        olderLobbyMessages = RoyalLudoEngine.mergeAndDeduplicateMessages(
                            olderLobbyMessages,
                            res.data
                        )
                        _uiState.update { state ->
                            state.copy(
                                isLoadingOlderChat = false,
                                lobbyChatMessages = RoyalLudoEngine.mergeAndDeduplicateMessages(
                                    olderLobbyMessages,
                                    state.lobbyChatMessages
                                )
                            )
                        }
                    } else {
                        olderGameMessages = RoyalLudoEngine.mergeAndDeduplicateMessages(
                            olderGameMessages,
                            res.data
                        )
                        _uiState.update { state ->
                            state.copy(
                                isLoadingOlderChat = false,
                                gameChatMessages = RoyalLudoEngine.mergeAndDeduplicateMessages(
                                    olderGameMessages,
                                    state.gameChatMessages
                                )
                            )
                        }
                    }
                    if (res.data.isEmpty()) {
                        _uiState.update { it.copy(statusNotice = "Reached start of chat history.") }
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(isLoadingOlderChat = false, statusNotice = res.message)
                    }
                }
            }
        }
    }

    fun reportChatMessage(
        context: LudoChatContext,
        message: LudoChatMessage,
        reason: String = "Inappropriate conduct"
    ) {
        val room = _uiState.value.activeRoom ?: return
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            when (val res = chatRepository.reportMessage(room.roomId, context, selfUid, message, reason)) {
                is LudoOperationResult.Success -> {
                    _uiState.update { it.copy(statusNotice = "Message reported for review.") }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    // ---- Friends & Real-Time Room Invitations ----

    fun updateFriendSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                friendSearchQuery = query.uppercase().take(12),
                friendSearchResult = null,
                friendSearchStatusMessage = null
            )
        }
    }

    fun submitFriendSearch() {
        val query = _uiState.value.friendSearchQuery
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    friendSearchLoading = true,
                    friendSearchResult = null,
                    friendSearchStatusMessage = null
                )
            }
            when (val res = friendsRepository.findPlayerById(query)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            friendSearchLoading = false,
                            friendSearchResult = res.data,
                            friendSearchStatusMessage = "Found ${res.data.displayName} (${res.data.playerId})"
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            friendSearchLoading = false,
                            friendSearchResult = null,
                            friendSearchStatusMessage = res.message
                        )
                    }
                }
            }
        }
    }

    fun sendFriendRequest(target: LudoFriend) {
        val self = readyProfileOrNotify() ?: return
        viewModelScope.launch {
            when (val res = friendsRepository.sendFriendRequest(self, target)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            friendSearchResult = null,
                            friendSearchStatusMessage = "Friend request sent to ${target.displayName}!",
                            statusNotice = "Friend request sent to ${target.displayName}."
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun acceptFriendRequest(request: LudoFriendRequest) {
        val self = readyProfileOrNotify() ?: return
        viewModelScope.launch {
            when (val res = friendsRepository.acceptFriendRequest(self, request)) {
                is LudoOperationResult.Success -> {
                    _uiState.update { it.copy(statusNotice = "${request.senderName} added to Royal Friends!") }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun declineFriendRequest(request: LudoFriendRequest) {
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            when (val res = friendsRepository.declineFriendRequest(selfUid, request.requestId, request.senderUid)) {
                is LudoOperationResult.Success -> {
                    _uiState.update { it.copy(statusNotice = "Friend request declined.") }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun removeFriend(friend: LudoFriend) {
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            when (val res = friendsRepository.removeFriend(selfUid, friend.uid)) {
                is LudoOperationResult.Success -> {
                    _uiState.update { it.copy(statusNotice = "Removed ${friend.displayName} from Friends.") }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun inviteFriendToActiveRoom(friend: LudoFriend) {
        val self = readyProfileOrNotify() ?: return
        val room = _uiState.value.activeRoom
        if (room == null || !room.status.isJoinable) {
            _uiState.update {
                it.copy(statusNotice = "Create a Private Room in the Lobby first to invite ${friend.displayName}.")
            }
            return
        }
        viewModelScope.launch {
            when (val res = friendsRepository.sendRoomInvitation(self, friend, room)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(statusNotice = "Match invite sent to ${friend.displayName} (Room ${room.roomCode}).")
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun acceptIncomingInvitation(invitation: LudoInvitation) {
        val self = readyProfileOrNotify() ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomActionBusy = true) }
            when (val res = friendsRepository.acceptRoomInvitation(self, invitation)) {
                is LudoOperationResult.Success -> {
                    val room = res.data
                    attachToRoom(room)
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            recoverableRoom = null,
                            incomingInvitations = it.incomingInvitations.filterNot { inv -> inv.invitationId == invitation.invitationId },
                            statusNotice = "Joined ${invitation.senderName}'s room (${room.roomCode})!"
                        )
                    }
                    navigateTo(LudoDestination.Lobby(LobbyEntryTab.PRIVATE_ROOM))
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isRoomActionBusy = false,
                            incomingInvitations = it.incomingInvitations.filterNot { inv -> inv.invitationId == invitation.invitationId },
                            statusNotice = res.message
                        )
                    }
                }
            }
        }
    }

    fun declineIncomingInvitation(invitation: LudoInvitation) {
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            friendsRepository.declineRoomInvitation(selfUid, invitation.invitationId)
            _uiState.update {
                it.copy(
                    incomingInvitations = it.incomingInvitations.filterNot { inv -> inv.invitationId == invitation.invitationId }
                )
            }
        }
    }

    // ---- Cosmetic Store, Royal Crown, Leaderboard Category & Admin Monitoring ----

    fun selectCosmeticCategory(category: LudoCosmeticCategory) {
        _uiState.update { it.copy(selectedCosmeticCategory = category) }
    }

    fun requestCosmeticPurchase(item: LudoCosmeticItem) {
        _uiState.update { it.copy(pendingCosmeticPurchaseItem = item) }
    }

    fun dismissCosmeticPurchase() {
        _uiState.update { it.copy(pendingCosmeticPurchaseItem = null) }
    }

    fun confirmCosmeticPurchase() {
        val item = _uiState.value.pendingCosmeticPurchaseItem ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        val arenaLevel = profile?.arenaLevel ?: 1
        if (_uiState.value.isPurchasingCosmetic) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPurchasingCosmetic = true) }
            when (val res = coinRepository.purchaseCosmetic(item, arenaLevel)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isPurchasingCosmetic = false,
                            pendingCosmeticPurchaseItem = null,
                            cosmeticsState = res.data,
                            statusNotice = "${item.name} unlocked and ready to equip!"
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isPurchasingCosmetic = false,
                            pendingCosmeticPurchaseItem = null,
                            statusNotice = res.message
                        )
                    }
                }
            }
        }
    }

    fun equipCosmetic(item: LudoCosmeticItem) {
        viewModelScope.launch {
            when (val res = coinRepository.equipCosmetic(item)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            cosmeticsState = res.data,
                            statusNotice = "Equipped ${item.name}."
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun unequipProfileCosmetic(slot: LudoProfileCosmeticSlot) {
        viewModelScope.launch {
            when (val res = coinRepository.unequipProfileCosmetic(slot)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            cosmeticsState = res.data,
                            statusNotice = "Updated profile customization."
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun claimRoyalCrown() {
        if (_uiState.value.isClaimingCrown) return
        viewModelScope.launch {
            _uiState.update { it.copy(isClaimingCrown = true) }
            when (val res = profileRepository.claimRoyalCrown()) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isClaimingCrown = false,
                            crownState = res.data,
                            statusNotice = "Royal Crown Sovereign badge & title claimed!"
                        )
                    }
                }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isClaimingCrown = false,
                            statusNotice = res.message
                        )
                    }
                }
            }
        }
    }

    fun selectLeaderboardCategory(category: LudoLeaderboardCategory) {
        _uiState.update { it.copy(selectedLeaderboardCategory = category) }
    }

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    fun dismissLevelUpCelebration() {
        _uiState.update { it.copy(levelUpCelebration = null) }
    }

    fun updateSettings(transform: (LudoSettingsState) -> LudoSettingsState) {
        _uiState.update { state ->
            val updated = transform(state.settings)
            settingsRepository.saveSettings(updated)
            val hostProfile = (state.profileState as? LudoDataState.Ready)?.data
            val refreshedSlots = if (state.activeRoom == null) {
                buildTeamAwareTableSlots(
                    hostProfile = hostProfile,
                    hostColor = updated.preferredTokenColor,
                    capacity = state.lobbyPreview.capacity,
                    format = state.lobbyPreview.matchFormat,
                    hostReady = state.lobbyPreview.hostIsReady
                )
            } else {
                state.lobbyPreview.slots
            }
            state.copy(
                settings = updated,
                lobbyPreview = state.lobbyPreview.copy(
                    selectedHostColor = updated.preferredTokenColor,
                    slots = refreshedSlots
                )
            )
        }
    }

    fun playAgainFromResults() {
        detachFromRoom()
        _uiState.update {
            it.copy(
                completedMatchResult = null,
                matchmakingStatus = LudoMatchmakingStatus(),
                backStack = listOf(
                    LudoDestination.Home,
                    LudoDestination.Lobby(LobbyEntryTab.ONLINE_MATCHMAKING)
                )
            )
        }
    }

    fun returnToLobbyFromResults() {
        val tab = _uiState.value.lobbyPreview.activeTab
        detachFromRoom()
        _uiState.update {
            it.copy(
                completedMatchResult = null,
                matchmakingStatus = LudoMatchmakingStatus(),
                backStack = listOf(
                    LudoDestination.Home,
                    LudoDestination.Lobby(tab)
                )
            )
        }
    }

    // ---- Internal Room / Chat / Match Observer Attachment ----

    private fun attachToRoom(room: LudoRoom) {
        if (observedRoomId == room.roomId) {
            _uiState.update { syncUiWithRoom(it, room) }
            return
        }
        cancelRoomObservers()
        observedRoomId = room.roomId
        olderLobbyMessages = emptyList()
        olderGameMessages = emptyList()
        seenGameMessageIds = mutableSetOf()

        _uiState.update {
            syncUiWithRoom(
                it.copy(
                    lobbyChatMessages = emptyList(),
                    gameChatMessages = emptyList(),
                    unreadGameChatCount = 0,
                    completedMatchResult = null
                ),
                room
            )
        }

        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid

        activeRoomJob = viewModelScope.launch {
            roomRepository.observeRoom(room.roomId).collect { roomState ->
                if (roomState !is LudoDataState.Ready) return@collect
                val liveRoom = roomState.data
                val currentUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid

                if (liveRoom == null || liveRoom.status == LudoRoomStatus.CANCELLED) {
                    val codeLabel = liveRoom?.roomCode ?: room.roomCode
                    detachFromRoom()
                    viewModelScope.launch { presenceRepository.updateCurrentRoomId(null) }
                    _uiState.update { state ->
                        val nextBackStack = if (state.currentDestination is LudoDestination.Board) {
                            listOf(LudoDestination.Home)
                        } else {
                            state.backStack
                        }
                        state.copy(
                            backStack = nextBackStack,
                            recoverableRoom = if (state.recoverableRoom?.roomId == room.roomId) null else state.recoverableRoom,
                            matchmakingStatus = LudoMatchmakingStatus(),
                            statusNotice = "Room $codeLabel was closed."
                        )
                    }
                    return@collect
                }

                // Detect host kick if player is removed before start
                if (!currentUid.isNullOrBlank() &&
                    liveRoom.status.isActivePreMatch &&
                    liveRoom.members.none { it.uid == currentUid }
                ) {
                    detachFromRoom()
                    viewModelScope.launch { presenceRepository.updateCurrentRoomId(null) }
                    _uiState.update {
                        it.copy(
                            matchmakingStatus = LudoMatchmakingStatus(),
                            statusNotice = "You were removed from room ${liveRoom.roomCode}."
                        )
                    }
                    return@collect
                }

                _uiState.update { state -> syncUiWithRoom(state, liveRoom) }
            }
        }

        activeGameStateJob = viewModelScope.launch {
            roomRepository.observeGameState(room.roomId).collect { gsState ->
                if (gsState !is LudoDataState.Ready) return@collect
                val engine = gsState.data ?: return@collect
                _uiState.update { it.copy(engineState = engine) }

                val currentDest = _uiState.value.currentDestination
                val currentRoom = _uiState.value.activeRoom

                if (engine.status == LudoEngineStatus.IN_PROGRESS) {
                    if (lastReportedLiveRoomId != room.roomId) {
                        lastReportedLiveRoomId = room.roomId
                        viewModelScope.launch {
                            presenceRepository.updateGameActivity(
                                roomId = room.roomId,
                                gameSuite = "ROYAL_LUDO",
                                gameLabel = "Playing Royal Ludo Online",
                                isLiveMatch = true
                            )
                        }
                    }
                    if (currentDest is LudoDestination.Lobby) {
                        navigateTo(LudoDestination.Board)
                    }
                } else if (engine.status == LudoEngineStatus.COMPLETED && currentRoom != null) {
                    lastReportedLiveRoomId = null
                    viewModelScope.launch {
                        presenceRepository.updateGameActivity(
                            roomId = null,
                            gameSuite = null,
                            gameLabel = null,
                            isLiveMatch = false
                        )
                    }
                    val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
                    val walletBalance = (_uiState.value.walletState as? LudoDataState.Ready)?.data?.balance
                    val initialResult = buildMatchResult(currentRoom, engine, profile?.uid, walletBalance)
                    _uiState.update {
                        it.copy(
                            completedMatchResult = initialResult,
                            recoverableRoom = if (it.recoverableRoom?.roomId == currentRoom.roomId) null else it.recoverableRoom
                        )
                    }

                    if (profile != null && currentRoom.roomId !in recordedCompletedRoomIds) {
                        recordedCompletedRoomIds.add(currentRoom.roomId)
                        viewModelScope.launch {
                            val summaryRes = matchRepository.recordCompletedMatch(currentRoom, engine, profile)
                            if (summaryRes is LudoOperationResult.Success) {
                                val summary = summaryRes.data
                                val levelInfo = RoyalLudoProgressionEngine.calculateLevelInfo(summary.updatedArenaXp)
                                val latestBalance = summary.updatedCoinBalance
                                    ?: (_uiState.value.walletState as? LudoDataState.Ready)?.data?.balance
                                _uiState.update { state ->
                                    val updatedStandings = state.completedMatchResult?.standings?.map { standing ->
                                        val rewardInfo = summary.perPlayerRewards[standing.uid]
                                        if (rewardInfo != null) {
                                            standing.copy(
                                                placement = rewardInfo.finalRank,
                                                teamId = rewardInfo.teamId,
                                                baseRewardCoins = rewardInfo.baseRewardCoins,
                                                skillScore = rewardInfo.skillScore,
                                                skillBonusCoins = rewardInfo.skillBonusCoins,
                                                totalCoinsAwarded = rewardInfo.totalCoinReward,
                                                coinDelta = rewardInfo.totalCoinReward,
                                                xpEarned = rewardInfo.xpReward,
                                                finishedTokensCount = rewardInfo.finishedTokens,
                                                capturesCount = rewardInfo.opponentCaptures
                                            )
                                        } else {
                                            standing
                                        }
                                    }.orEmpty()

                                    state.copy(
                                        completedMatchResult = state.completedMatchResult?.copy(
                                            matchId = summary.matchId.ifBlank { state.completedMatchResult.matchId },
                                            winningTeamLabel = summary.winningTeamId?.let {
                                                LudoMatchFormat.teamDisplayName(it)
                                            } ?: state.completedMatchResult.winningTeamLabel,
                                            baseRewardCoinsForSelf = summary.baseRewardCoins,
                                            skillScoreForSelf = summary.skillScore,
                                            skillBonusCoinsForSelf = summary.skillBonusCoins,
                                            totalCoinsAwardedForSelf = summary.totalCoinsAwarded,
                                            rewardTransactionId = summary.rewardTransactionId,
                                            updatedStats = summary.updatedStats,
                                            xpEarnedForSelf = summary.xpEarned,
                                            didLevelUp = !summary.alreadyProcessed && summary.didLevelUp,
                                            previousArenaLevel = summary.previousArenaLevel,
                                            newArenaLevel = summary.newArenaLevel,
                                            updatedArenaXp = summary.updatedArenaXp,
                                            updatedCoinBalance = latestBalance,
                                            standings = if (updatedStandings.isNotEmpty()) {
                                                updatedStandings
                                            } else {
                                                state.completedMatchResult.standings
                                            }
                                        ),
                                        levelUpCelebration = if (!summary.alreadyProcessed && summary.didLevelUp) {
                                            LudoLevelUpBanner(
                                                previousLevel = summary.previousArenaLevel,
                                                newLevel = summary.newArenaLevel,
                                                newTitle = levelInfo.title,
                                                updatedXp = summary.updatedArenaXp
                                            )
                                        } else {
                                            state.levelUpCelebration
                                        }
                                    )
                                }
                            } else {
                                recordedCompletedRoomIds.remove(currentRoom.roomId)
                            }
                            presenceRepository.updateCurrentRoomId(null)
                        }
                    }

                    if (currentDest is LudoDestination.Board || currentDest is LudoDestination.Lobby) {
                        _uiState.update { state ->
                            state.copy(
                                isChatOpen = false,
                                showBoardExitConfirm = false,
                                backStack = listOf(LudoDestination.Home, LudoDestination.Results)
                            )
                        }
                    }
                }
            }
        }

        activeLobbyChatJob = viewModelScope.launch {
            chatRepository.observeMessages(room.roomId, LudoChatContext.LOBBY, selfUid).collect { chatState ->
                if (chatState is LudoDataState.Ready) {
                    val merged = RoyalLudoEngine.mergeAndDeduplicateMessages(
                        olderLobbyMessages,
                        chatState.data
                    )
                    _uiState.update { it.copy(lobbyChatMessages = merged) }
                }
            }
        }

        activeGameChatJob = viewModelScope.launch {
            chatRepository.observeMessages(room.roomId, LudoChatContext.GAME, selfUid).collect { chatState ->
                if (chatState is LudoDataState.Ready) {
                    val merged = RoyalLudoEngine.mergeAndDeduplicateMessages(
                        olderGameMessages,
                        chatState.data
                    )
                    val newIncoming = if (seenGameMessageIds.isEmpty()) {
                        seenGameMessageIds.addAll(merged.map { it.id })
                        0
                    } else {
                        val added = merged.filter { it.id !in seenGameMessageIds }
                        seenGameMessageIds.addAll(added.map { it.id })
                        if (_uiState.value.isChatOpen) 0 else added.count { !it.isSelf }
                    }
                    _uiState.update {
                        it.copy(
                            gameChatMessages = merged,
                            unreadGameChatCount = if (it.isChatOpen) 0 else it.unreadGameChatCount + newIncoming
                        )
                    }
                }
            }
        }
    }

    private fun syncUiWithRoom(state: RoyalLudoUiState, room: LudoRoom): RoyalLudoUiState {
        val readyProfile = (state.profileState as? LudoDataState.Ready)?.data
        val syncedRoom = overlayLiveSelfProfile(room, readyProfile)
        val selfUid = readyProfile?.uid
        val selfMember = syncedRoom.members.firstOrNull { it.uid == selfUid }
        val slots = buildSlotsFromLiveRoom(syncedRoom)
        return state.copy(
            activeRoom = syncedRoom,
            lobbyPreview = state.lobbyPreview.copy(
                roomCode = syncedRoom.roomCode,
                mode = syncedRoom.gameMode,
                capacity = syncedRoom.maxPlayers,
                matchFormat = syncedRoom.matchFormat,
                playTier = syncedRoom.playTier,
                selectedHostColor = selfMember?.tokenColor ?: state.lobbyPreview.selectedHostColor,
                hostIsReady = selfMember?.isReady ?: false,
                slots = slots,
                isPart2BackendLive = true
            )
        )
    }

    private fun overlayLiveSelfProfile(room: LudoRoom, profile: LudoProfile?): LudoRoom {
        val selfUid = profile?.uid?.takeIf { it.isNotBlank() } ?: return room
        var changed = false
        val updatedMembers = room.members.map { member ->
            if (member.uid == selfUid) {
                val targetName = profile.displayName.takeIf { it.isNotBlank() } ?: member.displayName
                val targetPhoto = profile.photoUrl?.takeIf { it.isNotBlank() } ?: member.photoUrl
                if (member.displayName != targetName || member.photoUrl != targetPhoto) {
                    changed = true
                    member.copy(displayName = targetName, photoUrl = targetPhoto)
                } else {
                    member
                }
            } else {
                member
            }
        }
        return if (changed) room.copy(members = updatedMembers) else room
    }

    private fun buildTeamAwareTableSlots(
        hostProfile: LudoProfile?,
        hostColor: LudoTokenColor,
        capacity: LudoMatchCapacity,
        format: LudoMatchFormat,
        hostReady: Boolean
    ): List<LudoPlayer> {
        return roomRepository.buildTableSlots(
            hostProfile = hostProfile,
            hostColor = hostColor,
            capacity = capacity,
            hostReady = hostReady
        ).mapIndexed { idx, slot ->
            slot.copy(
                teamId = LudoMatchFormat.defaultTeamIdForSeatColor(
                    format = format,
                    color = slot.tokenColor,
                    seatIndex = idx
                )
            )
        }
    }

    private fun buildSlotsFromLiveRoom(room: LudoRoom): List<LudoPlayer> {
        val seated = room.members.sortedBy { it.seatIndex }.mapIndexed { idx, m ->
            LudoPlayer(
                slotIndex = idx,
                uid = m.uid,
                displayName = m.displayName,
                photoUrl = m.photoUrl,
                playerIdLabel = m.playerId,
                tokenColor = m.tokenColor,
                isHost = m.uid == room.hostUid,
                isOnline = m.isOnline,
                isReady = m.isReady,
                isEmptySlot = false,
                teamId = m.teamId ?: room.teamAssignments[m.uid]
                    ?: LudoMatchFormat.defaultTeamIdForSeatColor(room.matchFormat, m.tokenColor, idx)
            )
        }
        val takenColors = seated.map { it.tokenColor }
        val openColors = RoyalLudoEngine.availableColorsForCapacity(room.maxPlayers, takenColors)
        val openSlotsCount = (room.maxPlayers.playerCount - seated.size).coerceAtLeast(0)
        val openSlots = (0 until openSlotsCount).map { offset ->
            val seatColor = openColors.getOrElse(offset) {
                RoyalLudoEngine.CLOCKWISE_TABLE_COLORS[(seated.size + offset) % 4]
            }
            LudoPlayer(
                slotIndex = seated.size + offset,
                uid = null,
                displayName = "Open Seat ${seated.size + offset + 1}",
                photoUrl = null,
                playerIdLabel = "Waiting for player",
                tokenColor = seatColor,
                isHost = false,
                isOnline = false,
                isReady = false,
                isEmptySlot = true,
                teamId = LudoMatchFormat.defaultTeamIdForSeatColor(
                    room.matchFormat,
                    seatColor,
                    seated.size + offset
                )
            )
        }
        return seated + openSlots
    }

    private fun buildMatchResult(
        room: LudoRoom,
        engine: LudoEngineState,
        selfUid: String?,
        coinBalance: Long?
    ): LudoMatchResult {
        val memberByUid = room.members.associateBy { it.uid }
        val isCompleted = engine.status == LudoEngineStatus.COMPLETED
        val breakdown = RoyalLudoRewardEngine.evaluateMatchRewards(
            matchId = room.roomId,
            state = engine,
            isCompletedMatch = isCompleted
        )
        val isDraw = engine.winnerUid.isNullOrBlank() && breakdown.winningTeamId.isNullOrBlank()
        val winnerUid = engine.winnerUid ?: engine.placements.firstOrNull()
        val winnerMember = winnerUid?.let { memberByUid[it] }
        val winningTeamLabel = breakdown.winningTeamId?.let { LudoMatchFormat.teamDisplayName(it) }
        val durationMillis = ((room.endedAt ?: System.currentTimeMillis()) - (room.startedAt ?: room.createdAt))
            .coerceAtLeast(1000L)
        val secs = (durationMillis / 1000L).toInt()
        val durationLabel = "${secs / 60}m ${secs % 60}s"

        val orderedUids = if (engine.placements.isNotEmpty()) {
            (engine.placements + engine.turnOrderUids).distinct()
        } else {
            room.members.map { it.uid }
        }
        val standings = orderedUids.mapIndexed { idx, uid ->
            val m = memberByUid[uid]
            val reward = breakdown.perPlayerRewards[uid]
            val xp = reward?.xpReward ?: RoyalLudoProgressionEngine.xpForMatchPlacement(
                matchFormat = engine.matchFormat,
                finalRank = idx + 1,
                isWinner = !isDraw && uid == winnerUid,
                isCompletedMatch = isCompleted
            )
            val totalCoins = reward?.totalCoinReward ?: 0L
            LudoMatchStanding(
                placement = reward?.finalRank ?: (idx + 1),
                displayName = m?.displayName ?: "Player",
                photoUrl = m?.photoUrl,
                playerIdLabel = m?.playerId ?: "KSH-000000",
                tokenColor = m?.tokenColor ?: engine.seatColors[uid] ?: LudoTokenColor.BLUE,
                xpEarned = xp,
                coinDelta = totalCoins,
                isLocalPlayer = !selfUid.isNullOrBlank() && uid == selfUid,
                uid = uid,
                teamId = reward?.teamId ?: m?.teamId,
                baseRewardCoins = reward?.baseRewardCoins ?: 0L,
                skillScore = reward?.skillScore ?: 0,
                skillBonusCoins = reward?.skillBonusCoins ?: 0L,
                totalCoinsAwarded = totalCoins,
                finishedTokensCount = reward?.finishedTokens ?: 0,
                capturesCount = reward?.opponentCaptures ?: 0
            )
        }
        val selfStanding = standings.firstOrNull { it.isLocalPlayer }
        val selfReward = selfUid?.let { breakdown.perPlayerRewards[it] }

        return LudoMatchResult(
            winnerName = when {
                winningTeamLabel != null -> winningTeamLabel
                isDraw -> "Draw Match"
                else -> winnerMember?.displayName ?: "Champion"
            },
            winnerPhotoUrl = if (isDraw) null else winnerMember?.photoUrl,
            winnerTokenColor = winnerMember?.tokenColor ?: LudoTokenColor.YELLOW,
            mode = room.gameMode,
            playTier = room.playTier,
            durationLabel = durationLabel,
            standings = standings,
            isUiPreviewTemplate = false,
            roomId = room.roomId,
            xpEarnedForSelf = selfReward?.xpReward ?: (selfStanding?.xpEarned ?: 0L),
            updatedCoinBalance = coinBalance,
            coinEntryCost = 0L,
            isDraw = isDraw,
            matchId = room.roomId,
            matchFormat = engine.matchFormat,
            winningTeamLabel = winningTeamLabel,
            baseRewardCoinsForSelf = selfReward?.baseRewardCoins ?: (selfStanding?.baseRewardCoins ?: 0L),
            skillScoreForSelf = selfReward?.skillScore ?: (selfStanding?.skillScore ?: 0),
            skillBonusCoinsForSelf = selfReward?.skillBonusCoins ?: (selfStanding?.skillBonusCoins ?: 0L),
            totalCoinsAwardedForSelf = selfReward?.totalCoinReward ?: (selfStanding?.totalCoinsAwarded ?: 0L)
        )
    }

    private fun cancelRoomObservers() {
        activeRoomJob?.cancel()
        activeGameStateJob?.cancel()
        activeLobbyChatJob?.cancel()
        activeGameChatJob?.cancel()
        activeRoomJob = null
        activeGameStateJob = null
        activeLobbyChatJob = null
        activeGameChatJob = null
    }

    private fun detachFromRoom() {
        cancelRoomObservers()
        observedRoomId = null
        lastReportedLiveRoomId = null
        viewModelScope.launch {
            presenceRepository.updateGameActivity(
                roomId = null,
                gameSuite = null,
                gameLabel = null,
                isLiveMatch = false
            )
        }
        olderLobbyMessages = emptyList()
        olderGameMessages = emptyList()
        seenGameMessageIds.clear()
        _uiState.update { state ->
            val hostProfile = (state.profileState as? LudoDataState.Ready)?.data
            val resetSlots = buildTeamAwareTableSlots(
                hostProfile = hostProfile,
                hostColor = state.settings.preferredTokenColor,
                capacity = state.lobbyPreview.capacity,
                format = state.lobbyPreview.matchFormat,
                hostReady = false
            )
            state.copy(
                activeRoom = null,
                engineState = null,
                lobbyChatMessages = emptyList(),
                gameChatMessages = emptyList(),
                unreadGameChatCount = 0,
                lobbyPreview = state.lobbyPreview.copy(
                    roomCode = null,
                    hostIsReady = false,
                    slots = resetSlots
                )
            )
        }
    }

    private fun resetPerUserSessionState(resetBackStackToHome: Boolean) {
        cancelRoomObservers()
        observedRoomId = null
        lastAutoRegistrationUid = null
        lastReconnectCheckUid = null
        lastWalletSyncUid = null
        olderLobbyMessages = emptyList()
        olderGameMessages = emptyList()
        olderHistoryItems = emptyList()
        seenGameMessageIds.clear()
        recordedCompletedRoomIds.clear()
        _uiState.update { state ->
            state.copy(
                backStack = if (resetBackStackToHome) listOf(LudoDestination.Home) else state.backStack,
                cosmeticsState = LudoPlayerCosmeticsState(),
                crownState = LudoRoyalCrownState(),
                isRegisteringPlayerId = false,
                registrationError = null,
                isClaimingCrown = false,
                isPurchasingCosmetic = false,
                pendingCosmeticPurchaseItem = null,
                welcomeBonusBannerMessage = null,
                replenishSuccessBannerMessage = null,
                friendSearchQuery = "",
                friendSearchLoading = false,
                friendSearchResult = null,
                friendSearchStatusMessage = null,
                incomingInvitations = emptyList(),
                hasMoreHistory = false,
                isLoadingOlderHistory = false,
                activeRoom = null,
                recoverableRoom = null,
                engineState = null,
                matchmakingStatus = LudoMatchmakingStatus(),
                isRoomActionBusy = false,
                isMatchActionBusy = false,
                isChatOpen = false,
                lobbyChatInput = "",
                gameChatInput = "",
                lobbyChatMessages = emptyList(),
                gameChatMessages = emptyList(),
                unreadGameChatCount = 0,
                showBoardExitConfirm = false,
                completedMatchResult = null,
                levelUpCelebration = null
            )
        }
    }

    private fun readyProfileOrNotify(): LudoProfile? {
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        if (profile == null || !profile.isAuthenticated || profile.uid.isNullOrBlank()) {
            _uiState.update {
                it.copy(statusNotice = "Sign in with Google or Email first to play Royal Ludo Online.")
            }
            return null
        }
        if (!profile.playerId.isRegistered) {
            triggerPlayerRegistration()
            _uiState.update {
                it.copy(statusNotice = "Registering your permanent KSH Player ID. Try again in a moment.")
            }
            return null
        }
        return profile
    }
}
