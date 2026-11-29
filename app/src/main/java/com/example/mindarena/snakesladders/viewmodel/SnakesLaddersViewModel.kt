package com.example.mindarena.snakesladders.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoFriendsRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoPresenceRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoRegistrationRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoRoomRepository
import com.example.mindarena.ludo.data.repository.LocalRoyalLudoSettingsRepository
import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoChatMessageType
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoFriend
import com.example.mindarena.ludo.domain.model.LudoFriendRequest
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoInvitationStatus
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoSettingsState
import com.example.mindarena.shared.audio.RoyalArenaFeedbackManager
import com.example.mindarena.snakesladders.data.FirebaseSnakesLaddersRepository
import com.example.mindarena.snakesladders.domain.SnakesLaddersCapacity
import com.example.mindarena.snakesladders.domain.SnakesLaddersEngine
import com.example.mindarena.snakesladders.domain.SnakesLaddersFinishRule
import com.example.mindarena.snakesladders.domain.SnakesLaddersHistoryItem
import com.example.mindarena.snakesladders.domain.SnakesLaddersMoveKind
import com.example.mindarena.snakesladders.domain.SnakesLaddersPreviewConfig
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomStatus
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomType
import com.example.mindarena.snakesladders.domain.SnakesLaddersState
import com.example.mindarena.snakesladders.domain.SnakesLaddersStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SnakesLaddersDestination {
    data object Lobby : SnakesLaddersDestination
    data object Board : SnakesLaddersDestination
    data object Friends : SnakesLaddersDestination
    data object History : SnakesLaddersDestination
    data object Rules : SnakesLaddersDestination
    data object Results : SnakesLaddersDestination
}

data class SnakesLaddersUiState(
    val backStack: List<SnakesLaddersDestination> = listOf(SnakesLaddersDestination.Lobby),
    val profileState: LudoDataState<LudoProfile> = LudoDataState.Loading,
    val onlineCountState: LudoDataState<Int> = LudoDataState.Loading,
    val lobbyConfig: SnakesLaddersPreviewConfig = SnakesLaddersPreviewConfig(),
    val activeRoom: SnakesLaddersRoom? = null,
    val recoverableRoom: SnakesLaddersRoom? = null,
    val gameState: SnakesLaddersState? = null,
    val isRoomBusy: Boolean = false,
    val isMatchBusy: Boolean = false,
    val lobbyChatMessages: List<LudoChatMessage> = emptyList(),
    val lobbyChatInput: String = "",
    val gameChatMessages: List<LudoChatMessage> = emptyList(),
    val gameChatInput: String = "",
    val isChatOpen: Boolean = false,
    val unreadChatCount: Int = 0,
    val showExitConfirmDialog: Boolean = false,
    val friendsState: LudoDataState<List<LudoFriend>> = LudoDataState.Loading,
    val incomingFriendRequestsState: LudoDataState<List<LudoFriendRequest>> = LudoDataState.Loading,
    val friendSearchQuery: String = "",
    val friendSearchLoading: Boolean = false,
    val friendSearchResult: LudoFriend? = null,
    val friendSearchStatusMessage: String? = null,
    val incomingInvitations: List<LudoInvitation> = emptyList(),
    val historyState: LudoDataState<List<SnakesLaddersHistoryItem>> = LudoDataState.Loading,
    val statsState: LudoDataState<SnakesLaddersStats> = LudoDataState.Ready(SnakesLaddersStats()),
    val settings: LudoSettingsState = LudoSettingsState(),
    val statusNotice: String? = null
) {
    val currentDestination: SnakesLaddersDestination
        get() = backStack.lastOrNull() ?: SnakesLaddersDestination.Lobby

    val activeInvitationDialog: LudoInvitation?
        get() = if (currentDestination is SnakesLaddersDestination.Board) null else incomingInvitations.firstOrNull()
}

class SnakesLaddersViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val rtdbProvider = RoyalLudoRtdbProvider(application)
    private val presenceRepo = FirebaseRoyalLudoPresenceRepository(application, rtdbProvider)
    private val profileRepo = FirebaseRoyalLudoRegistrationRepository(application, rtdbProvider)
    private val sharedLudoRoomRepo = FirebaseRoyalLudoRoomRepository(application, presenceRepo, rtdbProvider)
    private val friendsRepo = FirebaseRoyalLudoFriendsRepository(application, sharedLudoRoomRepo, rtdbProvider)
    private val settingsRepo = LocalRoyalLudoSettingsRepository(application)
    private val slRepo = FirebaseSnakesLaddersRepository(application, rtdbProvider)

    private val _uiState = MutableStateFlow(
        SnakesLaddersUiState(settings = settingsRepo.loadSettings())
    )
    val uiState: StateFlow<SnakesLaddersUiState> = _uiState.asStateFlow()

    private var roomJob: Job? = null
    private var gameStateJob: Job? = null
    private var lobbyChatJob: Job? = null
    private var gameChatJob: Job? = null
    private var observedRoomId: String? = null
    private var lastAnnouncedActionSeq: Long = -1L
    private var lastCompletedRoomId: String? = null
    private var lastReadGameChatCount: Int = 0
    private var hasCheckedRecoveryForUid: String? = null
    private var lastReportedLiveRoomId: String? = null

    init {
        observeCoreStreams()
    }

    private fun observeCoreStreams() {
        viewModelScope.launch {
            profileRepo.observeProfile().collect { pState ->
                _uiState.update { it.copy(profileState = pState) }
                val ready = (pState as? LudoDataState.Ready)?.data
                if (ready?.uid != null && hasCheckedRecoveryForUid != ready.uid) {
                    hasCheckedRecoveryForUid = ready.uid
                    checkRecovery(ready.uid)
                }
            }
        }
        viewModelScope.launch {
            presenceRepo.observeOnlinePlayerCount().collect { c ->
                _uiState.update { it.copy(onlineCountState = c) }
            }
        }
        viewModelScope.launch {
            friendsRepo.observeFriends().collect { f ->
                _uiState.update { it.copy(friendsState = f) }
            }
        }
        viewModelScope.launch {
            friendsRepo.observeIncomingFriendRequests().collect { r ->
                _uiState.update { it.copy(incomingFriendRequestsState = r) }
            }
        }
        viewModelScope.launch {
            friendsRepo.observeIncomingInvitationsForSuite("SNAKES_LADDERS").collect { state ->
                if (state is LudoDataState.Ready) {
                    _uiState.update { it.copy(incomingInvitations = state.data) }
                }
            }
        }
        viewModelScope.launch {
            slRepo.observeHistory().collect { h ->
                _uiState.update { it.copy(historyState = h) }
            }
        }
        viewModelScope.launch {
            slRepo.observeStats().collect { s ->
                _uiState.update { it.copy(statsState = s) }
            }
        }
    }

    fun onAppForegroundChanged(isForeground: Boolean) {
        presenceRepo.setForeground(isForeground)
        if (isForeground) {
            val room = _uiState.value.activeRoom
            val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
            if (room != null && profile != null && room.status == SnakesLaddersRoomStatus.ACTIVE) {
                viewModelScope.launch {
                    slRepo.joinRoomById(profile, room.roomId)
                }
            }
        }
    }

    fun refreshProfile() {
        viewModelScope.launch {
            profileRepo.ensurePlayerRegistered()
        }
    }

    private suspend fun checkRecovery(uid: String) {
        if (_uiState.value.activeRoom != null) return
        val recoverable = slRepo.findRecoverableRoom(uid)
        _uiState.update { it.copy(recoverableRoom = recoverable) }
    }

    fun resumeRecoverableRoom() {
        val room = _uiState.value.recoverableRoom ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        _uiState.update { it.copy(recoverableRoom = null, activeRoom = room) }
        attachRoomObservers(room.roomId)
        if (profile != null) {
            viewModelScope.launch {
                slRepo.joinRoomById(profile, room.roomId)
            }
        }
        if (room.status == SnakesLaddersRoomStatus.ACTIVE) {
            navigateTo(SnakesLaddersDestination.Board)
        } else {
            navigateTo(SnakesLaddersDestination.Lobby)
        }
    }

    fun navigateTo(dest: SnakesLaddersDestination) {
        _uiState.update { state ->
            if (state.currentDestination == dest) state
            else state.copy(backStack = state.backStack + dest)
        }
    }

    fun navigateBack(onExitToMindArena: () -> Unit) {
        val state = _uiState.value
        when (state.currentDestination) {
            SnakesLaddersDestination.Board -> {
                val gs = state.gameState
                if (gs != null && gs.status == SnakesLaddersRoomStatus.ACTIVE) {
                    _uiState.update { it.copy(showExitConfirmDialog = true) }
                } else {
                    _uiState.update { it.copy(backStack = listOf(SnakesLaddersDestination.Lobby)) }
                }
            }
            SnakesLaddersDestination.Lobby -> {
                if (state.activeRoom != null && state.activeRoom.status.isActivePreMatch) {
                    leaveOrCancelRoom()
                }
                onExitToMindArena()
            }
            else -> {
                _uiState.update { s ->
                    val popped = if (s.backStack.size > 1) s.backStack.dropLast(1) else listOf(SnakesLaddersDestination.Lobby)
                    s.copy(backStack = popped)
                }
            }
        }
    }

    fun dismissExitConfirmDialog() {
        _uiState.update { it.copy(showExitConfirmDialog = false) }
    }

    fun pauseAndReturnToLobby() {
        lastReportedLiveRoomId = null
        viewModelScope.launch {
            presenceRepo.updateGameActivity(
                roomId = null,
                gameSuite = null,
                gameLabel = null,
                isLiveMatch = false
            )
        }
        _uiState.update {
            it.copy(
                showExitConfirmDialog = false,
                backStack = listOf(SnakesLaddersDestination.Lobby)
            )
        }
    }

    fun abandonMatch() {
        val room = _uiState.value.activeRoom ?: return
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true, showExitConfirmDialog = false) }
            slRepo.markRoomAbandoned(room, uid)
            detachRoomObservers()
            _uiState.update {
                it.copy(
                    isRoomBusy = false,
                    activeRoom = null,
                    gameState = null,
                    recoverableRoom = null,
                    backStack = listOf(SnakesLaddersDestination.Lobby),
                    statusNotice = "Left Snakes & Ladders match."
                )
            }
        }
    }

    fun selectTab(tab: LobbyEntryTab) {
        _uiState.update { it.copy(lobbyConfig = it.lobbyConfig.copy(activeTab = tab)) }
    }

    fun selectCapacity(capacity: SnakesLaddersCapacity) {
        val room = _uiState.value.activeRoom
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        _uiState.update { it.copy(lobbyConfig = it.lobbyConfig.copy(capacity = capacity)) }
        if (room != null && uid == room.hostUid && room.status.isActivePreMatch) {
            viewModelScope.launch {
                val res = slRepo.updateRoomSettings(room, uid, capacity, _uiState.value.lobbyConfig.finishRule)
                if (res is LudoOperationResult.Error) {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun selectFinishRule(rule: SnakesLaddersFinishRule) {
        val room = _uiState.value.activeRoom
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid
        _uiState.update { it.copy(lobbyConfig = it.lobbyConfig.copy(finishRule = rule)) }
        if (room != null && uid == room.hostUid && room.status.isActivePreMatch) {
            viewModelScope.launch {
                val res = slRepo.updateRoomSettings(room, uid, _uiState.value.lobbyConfig.capacity, rule)
                if (res is LudoOperationResult.Error) {
                    _uiState.update { it.copy(statusNotice = res.message) }
                }
            }
        }
    }

    fun updateJoinCodeInput(raw: String) {
        val clean = raw.uppercase().filter { it.isLetterOrDigit() }.take(6)
        _uiState.update { it.copy(lobbyConfig = it.lobbyConfig.copy(joinCodeInput = clean)) }
    }

    private suspend fun ensureRegisteredProfile(): LudoProfile? {
        val current = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        if (current != null && !current.uid.isNullOrBlank() && !current.playerId.rawCode.isNullOrBlank()) {
            return current
        }
        return when (val ensured = profileRepo.ensurePlayerRegistered()) {
            is LudoOperationResult.Success -> ensured.data
            is LudoOperationResult.Error -> {
                _uiState.update { it.copy(statusNotice = ensured.message) }
                null
            }
        }
    }

    fun findPublicMatch() {
        val cfg = _uiState.value.lobbyConfig
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val profile = ensureRegisteredProfile()
            if (profile == null) {
                _uiState.update { it.copy(isRoomBusy = false) }
                return@launch
            }
            val res = slRepo.findOrCreatePublicMatch(profile, cfg.capacity, cfg.finishRule)
            when (res) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            recoverableRoom = null
                        )
                    }
                    attachRoomObservers(res.data.roomId)
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
                }
            }
        }
    }

    fun createPrivateRoom() {
        val cfg = _uiState.value.lobbyConfig
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val profile = ensureRegisteredProfile()
            if (profile == null) {
                _uiState.update { it.copy(isRoomBusy = false) }
                return@launch
            }
            val res = slRepo.createRoom(profile, SnakesLaddersRoomType.PRIVATE, cfg.capacity, cfg.finishRule)
            when (res) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            recoverableRoom = null,
                            statusNotice = "Private room ${res.data.roomCode} created!"
                        )
                    }
                    attachRoomObservers(res.data.roomId)
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
                }
            }
        }
    }

    fun joinRoomByCode() {
        val code = _uiState.value.lobbyConfig.joinCodeInput
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val profile = ensureRegisteredProfile()
            if (profile == null) {
                _uiState.update { it.copy(isRoomBusy = false) }
                return@launch
            }
            val res = slRepo.joinRoomByCode(profile, code)
            when (res) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            recoverableRoom = null,
                            statusNotice = "Joined room ${res.data.roomCode}!"
                        )
                    }
                    attachRoomObservers(res.data.roomId)
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
                }
            }
        }
    }

    fun joinInvitedRoomById(roomId: String) {
        val cleanId = roomId.trim()
        if (cleanId.isBlank()) return
        val existing = _uiState.value.activeRoom
        if (existing?.roomId == cleanId) {
            val dest = if (existing.status == SnakesLaddersRoomStatus.ACTIVE) {
                SnakesLaddersDestination.Board
            } else {
                SnakesLaddersDestination.Lobby
            }
            navigateTo(dest)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val profile = ensureRegisteredProfile()
            if (profile == null) {
                _uiState.update { it.copy(isRoomBusy = false) }
                return@launch
            }
            when (val res = slRepo.joinRoomById(profile, cleanId)) {
                is LudoOperationResult.Success -> {
                    val dest = if (res.data.status == SnakesLaddersRoomStatus.ACTIVE) {
                        SnakesLaddersDestination.Board
                    } else {
                        SnakesLaddersDestination.Lobby
                    }
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            recoverableRoom = null,
                            backStack = listOf(dest),
                            statusNotice = "Joined Snakes & Ladders room ${res.data.roomCode}!"
                        )
                    }
                    attachRoomObservers(res.data.roomId)
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
                }
            }
        }
    }

    fun toggleReady() {
        val room = _uiState.value.activeRoom ?: return
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val res = slRepo.toggleReady(room, uid)
            _uiState.update {
                it.copy(
                    isRoomBusy = false,
                    statusNotice = (res as? LudoOperationResult.Error)?.message
                )
            }
        }
    }

    fun startMatch() {
        val room = _uiState.value.activeRoom ?: return
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val res = slRepo.startMatch(room, uid)
            when (res) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            gameState = res.data
                        )
                    }
                    navigateTo(SnakesLaddersDestination.Board)
                }
                is LudoOperationResult.Error -> {
                    _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
                }
            }
        }
    }

    fun leaveOrCancelRoom() {
        val room = _uiState.value.activeRoom ?: return
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            slRepo.leaveOrCancelRoom(room, uid, cancelWholeRoom = room.hostUid == uid)
            detachRoomObservers()
            _uiState.update {
                it.copy(
                    activeRoom = null,
                    gameState = null,
                    statusNotice = "Left room ${room.roomCode}."
                )
            }
        }
    }

    fun rollDice() {
        val room = _uiState.value.activeRoom ?: return
        val gs = _uiState.value.gameState ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data ?: return
        val uid = profile.uid ?: return
        if (gs.currentTurnUid != uid || _uiState.value.isMatchBusy || gs.status != SnakesLaddersRoomStatus.ACTIVE) return

        val rolled = SnakesLaddersEngine.rollDice()
        val settings = _uiState.value.settings
        RoyalArenaFeedbackManager.playDiceRoll(
            getApplication(),
            soundEnabled = settings.boardSoundEnabled,
            hapticEnabled = settings.diceHapticsEnabled
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isMatchBusy = true) }
            val res = slRepo.rollDiceAndAdvance(
                roomId = room.roomId,
                actorUid = uid,
                actorName = profile.displayName,
                diceRoll = rolled
            )
            _uiState.update {
                it.copy(
                    isMatchBusy = false,
                    statusNotice = (res as? LudoOperationResult.Error)?.message
                )
            }
        }
    }

    fun toggleBoardSound() {
        val next = _uiState.value.settings.copy(boardSoundEnabled = !_uiState.value.settings.boardSoundEnabled)
        settingsRepo.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun toggleChat(open: Boolean) {
        _uiState.update { s ->
            if (open) lastReadGameChatCount = s.gameChatMessages.size
            s.copy(
                isChatOpen = open,
                unreadChatCount = if (open) 0 else s.unreadChatCount
            )
        }
    }

    fun updateLobbyChatInput(text: String) {
        _uiState.update { it.copy(lobbyChatInput = text.take(180)) }
    }

    fun updateGameChatInput(text: String) {
        _uiState.update { it.copy(gameChatInput = text.take(180)) }
    }

    fun sendChatMessage(context: LudoChatContext, overrideText: String? = null, isEmoji: Boolean = false) {
        val roomId = _uiState.value.activeRoom?.roomId ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data ?: return
        val raw = overrideText ?: if (context == LudoChatContext.LOBBY) _uiState.value.lobbyChatInput else _uiState.value.gameChatInput
        if (raw.isBlank()) return
        viewModelScope.launch {
            val res = slRepo.sendChatMessage(
                roomId = roomId,
                context = context,
                sender = profile,
                text = raw,
                type = if (isEmoji) LudoChatMessageType.EMOJI else LudoChatMessageType.TEXT
            )
            if (res is LudoOperationResult.Success && overrideText == null) {
                _uiState.update {
                    if (context == LudoChatContext.LOBBY) it.copy(lobbyChatInput = "") else it.copy(gameChatInput = "")
                }
            }
        }
    }

    // Friends & Cross-game invites
    fun updateFriendSearchQuery(query: String) {
        _uiState.update { it.copy(friendSearchQuery = query, friendSearchStatusMessage = null) }
    }

    fun submitFriendSearch() {
        val query = _uiState.value.friendSearchQuery.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(friendSearchLoading = true, friendSearchResult = null, friendSearchStatusMessage = null) }
            when (val res = friendsRepo.findPlayerById(query)) {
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
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data ?: return
        viewModelScope.launch {
            val res = friendsRepo.sendFriendRequest(profile, target)
            _uiState.update {
                it.copy(
                    friendSearchStatusMessage = when (res) {
                        is LudoOperationResult.Success -> "Friend request sent to ${target.displayName}!"
                        is LudoOperationResult.Error -> res.message
                    }
                )
            }
        }
    }

    fun acceptFriendRequest(req: LudoFriendRequest) {
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data ?: return
        viewModelScope.launch { friendsRepo.acceptFriendRequest(profile, req) }
    }

    fun declineFriendRequest(req: LudoFriendRequest) {
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch { friendsRepo.declineFriendRequest(uid, req.requestId, req.senderUid) }
    }

    fun removeFriend(friend: LudoFriend) {
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch { friendsRepo.removeFriend(uid, friend.uid) }
    }

    fun inviteFriendToRoom(friend: LudoFriend) {
        val room = _uiState.value.activeRoom ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data ?: return
        viewModelScope.launch {
            val res = friendsRepo.sendCrossGameRoomInvitation(
                sender = profile,
                friend = friend,
                roomId = room.roomId,
                roomCode = room.roomCode,
                maxPlayersCount = room.maxPlayers.playerCount,
                gameSuite = "SNAKES_LADDERS",
                gameVariantLabel = "Snakes & Ladders • ${room.finishRule.title}"
            )
            _uiState.update {
                it.copy(
                    statusNotice = when (res) {
                        is LudoOperationResult.Success -> "Invited ${friend.displayName} to Room ${room.roomCode}!"
                        is LudoOperationResult.Error -> res.message
                    }
                )
            }
        }
    }

    fun acceptInvitation(invitation: LudoInvitation) {
        viewModelScope.launch {
            val profile = ensureRegisteredProfile() ?: return@launch
            val uid = profile.uid ?: return@launch
            _uiState.update { it.copy(isRoomBusy = true) }
            when (val res = slRepo.joinRoomById(profile, invitation.roomId)) {
                is LudoOperationResult.Success -> {
                    friendsRepo.markInvitationStatus(uid, invitation.invitationId, LudoInvitationStatus.ACCEPTED)
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            recoverableRoom = null,
                            backStack = listOf(SnakesLaddersDestination.Lobby),
                            statusNotice = "Joined Snakes & Ladders Room ${res.data.roomCode}!"
                        )
                    }
                    attachRoomObservers(res.data.roomId)
                }
                is LudoOperationResult.Error -> {
                    friendsRepo.markInvitationStatus(uid, invitation.invitationId, LudoInvitationStatus.EXPIRED)
                    _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
                }
            }
        }
    }

    fun declineInvitation(invitation: LudoInvitation) {
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            friendsRepo.declineRoomInvitation(uid, invitation.invitationId)
        }
    }

    fun playAgainFromResults() {
        detachRoomObservers()
        _uiState.update {
            it.copy(
                activeRoom = null,
                gameState = null,
                recoverableRoom = null,
                backStack = listOf(SnakesLaddersDestination.Lobby)
            )
        }
    }

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    private fun attachRoomObservers(roomId: String) {
        if (observedRoomId == roomId) return
        detachRoomObservers()
        observedRoomId = roomId
        val selfUid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid

        if (!selfUid.isNullOrBlank()) {
            presenceRepo.startLifecycleTracking()
            viewModelScope.launch {
                presenceRepo.updateCurrentRoomId(roomId)
            }
        }

        roomJob = viewModelScope.launch {
            slRepo.observeRoom(roomId).collect { state ->
                if (state is LudoDataState.Ready) {
                    val room = state.data
                    _uiState.update { it.copy(activeRoom = room) }
                    if (room?.status == SnakesLaddersRoomStatus.ACTIVE &&
                        _uiState.value.currentDestination == SnakesLaddersDestination.Lobby
                    ) {
                        navigateTo(SnakesLaddersDestination.Board)
                    } else if (room?.status == SnakesLaddersRoomStatus.CANCELLED &&
                        _uiState.value.currentDestination != SnakesLaddersDestination.Results
                    ) {
                        _uiState.update {
                            it.copy(
                                activeRoom = null,
                                gameState = null,
                                backStack = listOf(SnakesLaddersDestination.Lobby),
                                statusNotice = "Room ${room.roomCode} was closed."
                            )
                        }
                        detachRoomObservers()
                    }
                }
            }
        }

        gameStateJob = viewModelScope.launch {
            slRepo.observeGameState(roomId).collect { state ->
                if (state is LudoDataState.Ready) {
                    val gs = state.data
                    _uiState.update { it.copy(gameState = gs) }
                    if (gs != null) {
                        if (gs.status == SnakesLaddersRoomStatus.ACTIVE) {
                            if (lastReportedLiveRoomId != roomId) {
                                lastReportedLiveRoomId = roomId
                                viewModelScope.launch {
                                    presenceRepo.updateGameActivity(
                                        roomId = roomId,
                                        gameSuite = "SNAKES_LADDERS",
                                        gameLabel = "Playing Snakes & Ladders",
                                        isLiveMatch = true
                                    )
                                }
                            }
                        } else if (lastReportedLiveRoomId == roomId) {
                            lastReportedLiveRoomId = null
                            viewModelScope.launch {
                                presenceRepo.updateGameActivity(
                                    roomId = null,
                                    gameSuite = null,
                                    gameLabel = null,
                                    isLiveMatch = false
                                )
                            }
                        }
                        handleGameStateFeedback(gs)
                    }
                }
            }
        }

        lobbyChatJob = viewModelScope.launch {
            slRepo.observeChat(roomId, LudoChatContext.LOBBY, selfUid).collect { state ->
                if (state is LudoDataState.Ready) {
                    _uiState.update { it.copy(lobbyChatMessages = state.data) }
                }
            }
        }

        gameChatJob = viewModelScope.launch {
            slRepo.observeChat(roomId, LudoChatContext.GAME, selfUid).collect { state ->
                if (state is LudoDataState.Ready) {
                    val msgs = state.data
                    val open = _uiState.value.isChatOpen
                    if (open) lastReadGameChatCount = msgs.size
                    val unread = if (open) 0 else (msgs.size - lastReadGameChatCount).coerceAtLeast(0)
                    _uiState.update { it.copy(gameChatMessages = msgs, unreadChatCount = unread) }
                }
            }
        }
    }

    private fun handleGameStateFeedback(gs: SnakesLaddersState) {
        val settings = _uiState.value.settings
        val ctx = getApplication<Application>()
        if (gs.actionSequence > lastAnnouncedActionSeq && lastAnnouncedActionSeq >= 0L) {
            when (gs.lastMoveKind) {
                SnakesLaddersMoveKind.LADDER_CLIMB ->
                    RoyalArenaFeedbackManager.playLadderClimb(ctx, settings.boardSoundEnabled, settings.diceHapticsEnabled)
                SnakesLaddersMoveKind.SNAKE_SLIDE ->
                    RoyalArenaFeedbackManager.playSnakeSlide(ctx, settings.boardSoundEnabled, settings.diceHapticsEnabled)
                SnakesLaddersMoveKind.VICTORY ->
                    RoyalArenaFeedbackManager.playMatchWin(ctx, settings.boardSoundEnabled, settings.diceHapticsEnabled)
                SnakesLaddersMoveKind.NORMAL_STEP,
                SnakesLaddersMoveKind.BOUNCE_MOVE ->
                    RoyalArenaFeedbackManager.playTokenStep(ctx, settings.boardSoundEnabled, settings.diceHapticsEnabled)
                else -> Unit
            }
        }
        lastAnnouncedActionSeq = gs.actionSequence

        if (gs.status == SnakesLaddersRoomStatus.COMPLETED && lastCompletedRoomId != gs.roomId) {
            lastCompletedRoomId = gs.roomId
            val room = _uiState.value.activeRoom
            val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
            if (room != null && profile != null) {
                viewModelScope.launch {
                    slRepo.recordCompletedMatch(room, gs, profile)
                }
            }
            if (_uiState.value.currentDestination == SnakesLaddersDestination.Board) {
                navigateTo(SnakesLaddersDestination.Results)
            }
        }
    }

    private fun detachRoomObservers() {
        roomJob?.cancel()
        gameStateJob?.cancel()
        lobbyChatJob?.cancel()
        gameChatJob?.cancel()
        roomJob = null
        gameStateJob = null
        lobbyChatJob = null
        gameChatJob = null
        observedRoomId = null
        lastReportedLiveRoomId = null
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                presenceRepo.updateGameActivity(
                    roomId = null,
                    gameSuite = null,
                    gameLabel = null,
                    isLiveMatch = false
                )
                presenceRepo.updateCurrentRoomId(null)
            }
        }
        lastAnnouncedActionSeq = -1L
        lastReadGameChatCount = 0
    }

    override fun onCleared() {
        detachRoomObservers()
        presenceRepo.stopLifecycleTracking()
        super.onCleared()
    }
}
