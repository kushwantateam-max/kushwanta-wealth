package com.example.mindarena.cardgames.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mindarena.cardgames.data.FirebaseCardGamesRepository
import com.example.mindarena.cardgames.domain.CardGameStats
import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardLobbyConfig
import com.example.mindarena.cardgames.domain.CardMatchHistoryItem
import com.example.mindarena.cardgames.domain.CardRank
import com.example.mindarena.cardgames.domain.CardRoom
import com.example.mindarena.cardgames.domain.CardRoomStatus
import com.example.mindarena.cardgames.domain.CardRoomType
import com.example.mindarena.cardgames.domain.CardSuit
import com.example.mindarena.cardgames.domain.CardTableState
import com.example.mindarena.cardgames.domain.PlayingCard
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CardGamesDestination {
    data object Selector : CardGamesDestination
    data object Lobby : CardGamesDestination
    data object Table : CardGamesDestination
    data object Friends : CardGamesDestination
    data object History : CardGamesDestination
    data object Rules : CardGamesDestination
    data object Results : CardGamesDestination
}

data class CardGamesUiState(
    val backStack: List<CardGamesDestination> = listOf(CardGamesDestination.Selector),
    val profileState: LudoDataState<LudoProfile> = LudoDataState.Loading,
    val onlineCountState: LudoDataState<Int> = LudoDataState.Loading,
    val lobbyConfig: CardLobbyConfig = CardLobbyConfig(),
    val activeRoom: CardRoom? = null,
    val recoverableRoom: CardRoom? = null,
    val tableState: CardTableState? = null,
    val privateHand: List<PlayingCard> = emptyList(),
    val selectedGoFishTargetUid: String? = null,
    val selectedGoFishRank: CardRank? = null,
    val pendingEightCardForSuitPick: PlayingCard? = null,
    val isRoomBusy: Boolean = false,
    val isActionBusy: Boolean = false,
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
    val historyState: LudoDataState<List<CardMatchHistoryItem>> = LudoDataState.Loading,
    val allStatsState: LudoDataState<Map<CardGameType, CardGameStats>> = LudoDataState.Ready(emptyMap()),
    val settings: LudoSettingsState = LudoSettingsState(),
    val statusNotice: String? = null
) {
    val currentDestination: CardGamesDestination
        get() = backStack.lastOrNull() ?: CardGamesDestination.Selector

    val activeInvitationDialog: LudoInvitation?
        get() = if (currentDestination is CardGamesDestination.Table) null else incomingInvitations.firstOrNull()
}

class CardGamesViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val rtdbProvider = RoyalLudoRtdbProvider(application)
    private val presenceRepo = FirebaseRoyalLudoPresenceRepository(application, rtdbProvider)
    private val profileRepo = FirebaseRoyalLudoRegistrationRepository(application, rtdbProvider)
    private val sharedLudoRoomRepo = FirebaseRoyalLudoRoomRepository(application, presenceRepo, rtdbProvider)
    private val friendsRepo = FirebaseRoyalLudoFriendsRepository(application, sharedLudoRoomRepo, rtdbProvider)
    private val settingsRepo = LocalRoyalLudoSettingsRepository(application)
    private val cardRepo = FirebaseCardGamesRepository(application, rtdbProvider)

    private val _uiState = MutableStateFlow(CardGamesUiState(settings = settingsRepo.loadSettings()))
    val uiState: StateFlow<CardGamesUiState> = _uiState.asStateFlow()

    private var roomJob: Job? = null
    private var tableJob: Job? = null
    private var handJob: Job? = null
    private var lobbyChatJob: Job? = null
    private var gameChatJob: Job? = null
    private var observedRoomId: String? = null
    private var handledAskId: String? = null
    private var handledTransferId: String? = null
    private var lastRequestedGoFishRank: CardRank? = null
    private var handledMismatchSeq: Long = -1L
    private var lastEmptyHandRefillSeq: Long = -1L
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
                    val rec = cardRepo.findRecoverableRoom(ready.uid)
                    _uiState.update { it.copy(recoverableRoom = rec) }
                }
            }
        }
        viewModelScope.launch {
            presenceRepo.observeOnlinePlayerCount().collect { c ->
                _uiState.update { it.copy(onlineCountState = c) }
            }
        }
        viewModelScope.launch {
            friendsRepo.observeFriends().collect { f -> _uiState.update { it.copy(friendsState = f) } }
        }
        viewModelScope.launch {
            friendsRepo.observeIncomingFriendRequests().collect { r ->
                _uiState.update { it.copy(incomingFriendRequestsState = r) }
            }
        }
        viewModelScope.launch {
            friendsRepo.observeIncomingInvitationsForSuite("CARD_GAMES").collect { s ->
                if (s is LudoDataState.Ready) {
                    _uiState.update { it.copy(incomingInvitations = s.data) }
                }
            }
        }
        viewModelScope.launch {
            cardRepo.observeHistory().collect { h -> _uiState.update { it.copy(historyState = h) } }
        }
        viewModelScope.launch {
            cardRepo.observeAllGameStats().collect { st -> _uiState.update { it.copy(allStatsState = st) } }
        }
    }

    fun onAppForegroundChanged(isForeground: Boolean) {
        presenceRepo.setForeground(isForeground)
        if (isForeground) {
            val room = _uiState.value.activeRoom
            val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
            if (room != null && profile != null && room.status == CardRoomStatus.ACTIVE) {
                viewModelScope.launch {
                    cardRepo.joinRoomById(profile, room.roomId)
                }
            }
        }
    }

    fun refreshProfile() {
        viewModelScope.launch { profileRepo.ensurePlayerRegistered() }
    }

    fun selectGameAndOpenLobby(gameType: CardGameType) {
        val clamped = _uiState.value.lobbyConfig.maxPlayers.coerceIn(gameType.minPlayers, gameType.maxPlayers)
        _uiState.update {
            it.copy(
                lobbyConfig = it.lobbyConfig.copy(selectedGameType = gameType, maxPlayers = clamped),
                backStack = listOf(CardGamesDestination.Selector, CardGamesDestination.Lobby)
            )
        }
    }

    fun resumeRecoverableRoom() {
        val rec = _uiState.value.recoverableRoom ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        _uiState.update {
            it.copy(
                recoverableRoom = null,
                activeRoom = rec,
                lobbyConfig = it.lobbyConfig.copy(selectedGameType = rec.gameType, maxPlayers = rec.maxPlayers)
            )
        }
        attachRoomObservers(rec.roomId)
        if (profile != null) {
            viewModelScope.launch {
                cardRepo.joinRoomById(profile, rec.roomId)
            }
        }
        if (rec.status == CardRoomStatus.ACTIVE) {
            navigateTo(CardGamesDestination.Table)
        } else {
            navigateTo(CardGamesDestination.Lobby)
        }
    }

    fun navigateTo(dest: CardGamesDestination) {
        _uiState.update { s ->
            if (s.currentDestination == dest) s else s.copy(backStack = s.backStack + dest)
        }
    }

    fun navigateBack(onExitToMindArena: () -> Unit) {
        val state = _uiState.value
        when (state.currentDestination) {
            CardGamesDestination.Selector -> onExitToMindArena()
            CardGamesDestination.Table -> {
                val ts = state.tableState
                if (ts != null && ts.status == CardRoomStatus.ACTIVE) {
                    _uiState.update { it.copy(showExitConfirmDialog = true) }
                } else {
                    _uiState.update { it.copy(backStack = listOf(CardGamesDestination.Selector, CardGamesDestination.Lobby)) }
                }
            }
            CardGamesDestination.Lobby -> {
                if (state.activeRoom != null && state.activeRoom.status.isActivePreMatch) {
                    leaveOrCancelRoom()
                }
                _uiState.update { it.copy(backStack = listOf(CardGamesDestination.Selector)) }
            }
            else -> {
                _uiState.update { s ->
                    val popped = if (s.backStack.size > 1) s.backStack.dropLast(1) else listOf(CardGamesDestination.Selector)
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
                backStack = listOf(CardGamesDestination.Selector, CardGamesDestination.Lobby)
            )
        }
    }

    fun abandonMatch() {
        val room = _uiState.value.activeRoom ?: return
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true, showExitConfirmDialog = false) }
            cardRepo.markRoomAbandoned(room, uid)
            detachRoomObservers()
            _uiState.update {
                it.copy(
                    isRoomBusy = false,
                    activeRoom = null,
                    tableState = null,
                    privateHand = emptyList(),
                    recoverableRoom = null,
                    backStack = listOf(CardGamesDestination.Selector),
                    statusNotice = "Left card table."
                )
            }
        }
    }

    fun selectTab(tab: LobbyEntryTab) {
        _uiState.update { it.copy(lobbyConfig = it.lobbyConfig.copy(activeTab = tab)) }
    }

    fun selectMaxPlayers(count: Int) {
        val gt = _uiState.value.lobbyConfig.selectedGameType
        val clamped = count.coerceIn(gt.minPlayers, gt.maxPlayers)
        _uiState.update { it.copy(lobbyConfig = it.lobbyConfig.copy(maxPlayers = clamped)) }
    }

    fun toggleQueenSkipsTurn() {
        _uiState.update { it.copy(lobbyConfig = it.lobbyConfig.copy(queenSkipsTurn = !it.lobbyConfig.queenSkipsTurn)) }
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
            val profile = ensureRegisteredProfile() ?: run {
                _uiState.update { it.copy(isRoomBusy = false) }
                return@launch
            }
            when (val res = cardRepo.findOrCreatePublicMatch(profile, cfg.selectedGameType, cfg.maxPlayers, cfg.queenSkipsTurn)) {
                is LudoOperationResult.Success -> {
                    _uiState.update { it.copy(isRoomBusy = false, activeRoom = res.data, recoverableRoom = null) }
                    attachRoomObservers(res.data.roomId)
                }
                is LudoOperationResult.Error -> _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
            }
        }
    }

    fun createPrivateRoom() {
        val cfg = _uiState.value.lobbyConfig
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val profile = ensureRegisteredProfile() ?: run {
                _uiState.update { it.copy(isRoomBusy = false) }
                return@launch
            }
            when (val res = cardRepo.createRoom(profile, CardRoomType.PRIVATE, cfg.selectedGameType, cfg.maxPlayers, cfg.queenSkipsTurn)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            recoverableRoom = null,
                            statusNotice = "Private room ${res.data.roomCode} ready!"
                        )
                    }
                    attachRoomObservers(res.data.roomId)
                }
                is LudoOperationResult.Error -> _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
            }
        }
    }

    fun joinRoomByCode() {
        val code = _uiState.value.lobbyConfig.joinCodeInput
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val profile = ensureRegisteredProfile() ?: run {
                _uiState.update { it.copy(isRoomBusy = false) }
                return@launch
            }
            when (val res = cardRepo.joinRoomByCode(profile, code)) {
                is LudoOperationResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            lobbyConfig = it.lobbyConfig.copy(selectedGameType = res.data.gameType, maxPlayers = res.data.maxPlayers),
                            statusNotice = "Joined ${res.data.gameType.title} room ${res.data.roomCode}!"
                        )
                    }
                    attachRoomObservers(res.data.roomId)
                }
                is LudoOperationResult.Error -> _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
            }
        }
    }

    fun joinInvitedRoomById(roomId: String) {
        val cleanId = roomId.trim()
        if (cleanId.isBlank()) return
        val existing = _uiState.value.activeRoom
        if (existing?.roomId == cleanId) {
            val dest = if (existing.status == CardRoomStatus.ACTIVE) {
                CardGamesDestination.Table
            } else {
                CardGamesDestination.Lobby
            }
            navigateTo(dest)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            val profile = ensureRegisteredProfile() ?: run {
                _uiState.update { it.copy(isRoomBusy = false) }
                return@launch
            }
            when (val res = cardRepo.joinRoomById(profile, cleanId)) {
                is LudoOperationResult.Success -> {
                    val dest = if (res.data.status == CardRoomStatus.ACTIVE) {
                        CardGamesDestination.Table
                    } else {
                        CardGamesDestination.Lobby
                    }
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            recoverableRoom = null,
                            lobbyConfig = it.lobbyConfig.copy(selectedGameType = res.data.gameType, maxPlayers = res.data.maxPlayers),
                            backStack = listOf(CardGamesDestination.Selector, dest),
                            statusNotice = "Joined ${res.data.gameType.title} room ${res.data.roomCode}!"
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
            val res = cardRepo.toggleReady(room, uid)
            _uiState.update {
                it.copy(isRoomBusy = false, statusNotice = (res as? LudoOperationResult.Error)?.message)
            }
        }
    }

    fun startMatch() {
        val room = _uiState.value.activeRoom ?: return
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRoomBusy = true) }
            when (val res = cardRepo.startMatch(room, uid)) {
                is LudoOperationResult.Success -> {
                    _uiState.update { it.copy(isRoomBusy = false, tableState = res.data) }
                    navigateTo(CardGamesDestination.Table)
                }
                is LudoOperationResult.Error -> _uiState.update { it.copy(isRoomBusy = false, statusNotice = res.message) }
            }
        }
    }

    fun leaveOrCancelRoom() {
        val room = _uiState.value.activeRoom ?: return
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        viewModelScope.launch {
            cardRepo.leaveOrCancelRoom(room, uid, cancelWholeRoom = room.hostUid == uid)
            detachRoomObservers()
            _uiState.update {
                it.copy(activeRoom = null, tableState = null, privateHand = emptyList())
            }
        }
    }

    // --- GO FISH UI INTENTS ---

    fun selectGoFishTarget(uid: String) {
        _uiState.update { it.copy(selectedGoFishTargetUid = uid) }
    }

    fun selectGoFishRank(rank: CardRank) {
        _uiState.update { it.copy(selectedGoFishRank = rank) }
    }

    fun submitGoFishAsk() {
        val room = _uiState.value.activeRoom ?: return
        val uid = (_uiState.value.profileState as? LudoDataState.Ready)?.data?.uid ?: return
        val targetUid = _uiState.value.selectedGoFishTargetUid
            ?: room.members.firstOrNull { it.uid != uid }?.uid
            ?: return
        val rank = _uiState.value.selectedGoFishRank ?: return
        lastRequestedGoFishRank = rank

        RoyalArenaFeedbackManager.playCardFlip(getApplication(), _uiState.value.settings.boardSoundEnabled, _uiState.value.settings.diceHapticsEnabled)
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = cardRepo.submitGoFishAsk(room.roomId, uid, _uiState.value.privateHand, targetUid, rank)
            _uiState.update {
                it.copy(isActionBusy = false, statusNotice = (res as? LudoOperationResult.Error)?.message)
            }
        }
    }

    // --- CRAZY EIGHTS UI INTENTS ---

    fun onCrazyEightCardClick(card: PlayingCard) {
        if (card.rank == CardRank.EIGHT) {
            _uiState.update { it.copy(pendingEightCardForSuitPick = card) }
        } else {
            playCrazyEightCardInternal(card, null)
        }
    }

    fun pickSuitForCrazyEight(suit: CardSuit) {
        val card = _uiState.value.pendingEightCardForSuitPick ?: return
        _uiState.update { it.copy(pendingEightCardForSuitPick = null) }
        playCrazyEightCardInternal(card, suit)
    }

    fun cancelSuitPickDialog() {
        _uiState.update { it.copy(pendingEightCardForSuitPick = null) }
    }

    private fun playCrazyEightCardInternal(card: PlayingCard, declaredSuit: CardSuit?) {
        val room = _uiState.value.activeRoom ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data ?: return
        val uid = profile.uid ?: return
        RoyalArenaFeedbackManager.playCardFlip(getApplication(), _uiState.value.settings.boardSoundEnabled, _uiState.value.settings.diceHapticsEnabled)
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = cardRepo.playCrazyEightCard(room.roomId, uid, profile.displayName, _uiState.value.privateHand, card, declaredSuit)
            _uiState.update {
                it.copy(isActionBusy = false, statusNotice = (res as? LudoOperationResult.Error)?.message)
            }
        }
    }

    fun drawCrazyEightCard() {
        val room = _uiState.value.activeRoom ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data ?: return
        val uid = profile.uid ?: return
        RoyalArenaFeedbackManager.playCardFlip(getApplication(), _uiState.value.settings.boardSoundEnabled, _uiState.value.settings.diceHapticsEnabled)
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = cardRepo.drawCrazyEightCard(room.roomId, uid, profile.displayName, _uiState.value.privateHand)
            _uiState.update {
                it.copy(isActionBusy = false, statusNotice = (res as? LudoOperationResult.Error)?.message)
            }
        }
    }

    // --- MEMORY MATCH UI INTENTS ---

    fun flipMemoryCard(slotIndex: Int) {
        val room = _uiState.value.activeRoom ?: return
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data ?: return
        val uid = profile.uid ?: return
        RoyalArenaFeedbackManager.playCardFlip(getApplication(), _uiState.value.settings.boardSoundEnabled, _uiState.value.settings.diceHapticsEnabled)
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            val res = cardRepo.flipMemoryCard(room.roomId, uid, profile.displayName, slotIndex)
            _uiState.update {
                it.copy(isActionBusy = false, statusNotice = (res as? LudoOperationResult.Error)?.message)
            }
        }
    }

    // --- SETTINGS / CHAT / FRIENDS / INVITES ---

    fun toggleBoardSound() {
        val next = _uiState.value.settings.copy(boardSoundEnabled = !_uiState.value.settings.boardSoundEnabled)
        settingsRepo.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun toggleChat(open: Boolean) {
        _uiState.update { s ->
            if (open) lastReadGameChatCount = s.gameChatMessages.size
            s.copy(isChatOpen = open, unreadChatCount = if (open) 0 else s.unreadChatCount)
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
            val res = cardRepo.sendChatMessage(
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

    fun updateFriendSearchQuery(query: String) {
        _uiState.update { it.copy(friendSearchQuery = query, friendSearchStatusMessage = null) }
    }

    fun submitFriendSearch() {
        val query = _uiState.value.friendSearchQuery.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(friendSearchLoading = true, friendSearchResult = null, friendSearchStatusMessage = null) }
            when (val res = friendsRepo.findPlayerById(query)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(
                        friendSearchLoading = false,
                        friendSearchResult = res.data,
                        friendSearchStatusMessage = "Found ${res.data.displayName} (${res.data.playerId})"
                    )
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(friendSearchLoading = false, friendSearchResult = null, friendSearchStatusMessage = res.message)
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
                        is LudoOperationResult.Success -> "Friend request sent!"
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
                maxPlayersCount = room.maxPlayers,
                gameSuite = "CARD_GAMES",
                gameVariantLabel = "${room.gameType.title} • ${room.maxPlayers}P Casual"
            )
            _uiState.update {
                it.copy(
                    statusNotice = when (res) {
                        is LudoOperationResult.Success -> "Invited ${friend.displayName} to ${room.gameType.title}!"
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
            when (val res = cardRepo.joinRoomById(profile, invitation.roomId)) {
                is LudoOperationResult.Success -> {
                    friendsRepo.markInvitationStatus(uid, invitation.invitationId, LudoInvitationStatus.ACCEPTED)
                    _uiState.update {
                        it.copy(
                            isRoomBusy = false,
                            activeRoom = res.data,
                            lobbyConfig = it.lobbyConfig.copy(selectedGameType = res.data.gameType, maxPlayers = res.data.maxPlayers),
                            backStack = listOf(CardGamesDestination.Selector, CardGamesDestination.Lobby),
                            statusNotice = "Joined ${res.data.gameType.title} Room ${res.data.roomCode}!"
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
        viewModelScope.launch { friendsRepo.declineRoomInvitation(uid, invitation.invitationId) }
    }

    fun playAgainFromResults() {
        detachRoomObservers()
        _uiState.update {
            it.copy(
                activeRoom = null,
                tableState = null,
                privateHand = emptyList(),
                backStack = listOf(CardGamesDestination.Selector, CardGamesDestination.Lobby)
            )
        }
    }

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    // --- ROOM OBSERVATION & SYNC ---

    private fun attachRoomObservers(roomId: String) {
        if (observedRoomId == roomId) return
        detachRoomObservers()
        observedRoomId = roomId
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        val selfUid = profile?.uid

        if (!selfUid.isNullOrBlank()) {
            presenceRepo.startLifecycleTracking()
            viewModelScope.launch {
                presenceRepo.updateCurrentRoomId(roomId)
            }
            handJob = viewModelScope.launch {
                cardRepo.observePrivateHand(roomId, selfUid).collect { cards ->
                    _uiState.update { s ->
                        val nextSelectedRank = s.selectedGoFishRank?.takeIf { r -> cards.any { it.rank == r } }
                            ?: cards.firstOrNull()?.rank
                        s.copy(privateHand = cards, selectedGoFishRank = nextSelectedRank)
                    }
                }
            }
        }

        roomJob = viewModelScope.launch {
            cardRepo.observeRoom(roomId).collect { state ->
                if (state is LudoDataState.Ready) {
                    val room = state.data
                    _uiState.update { s ->
                        val defaultTarget = s.selectedGoFishTargetUid
                            ?.takeIf { u -> room?.members?.any { it.uid == u && it.uid != selfUid } == true }
                            ?: room?.members?.firstOrNull { it.uid != selfUid }?.uid
                        s.copy(activeRoom = room, selectedGoFishTargetUid = defaultTarget)
                    }
                    if (room?.status == CardRoomStatus.ACTIVE &&
                        _uiState.value.currentDestination == CardGamesDestination.Lobby
                    ) {
                        navigateTo(CardGamesDestination.Table)
                    } else if (room?.status == CardRoomStatus.CANCELLED &&
                        _uiState.value.currentDestination != CardGamesDestination.Results
                    ) {
                        _uiState.update {
                            it.copy(
                                activeRoom = null,
                                tableState = null,
                                privateHand = emptyList(),
                                backStack = listOf(CardGamesDestination.Selector),
                                statusNotice = "Card room ${room.roomCode} was cancelled."
                            )
                        }
                        detachRoomObservers()
                    }
                }
            }
        }

        tableJob = viewModelScope.launch {
            cardRepo.observeTableState(roomId).collect { state ->
                if (state is LudoDataState.Ready) {
                    val table = state.data
                    _uiState.update { it.copy(tableState = table) }
                    if (table != null) {
                        if (table.status == CardRoomStatus.ACTIVE) {
                            if (lastReportedLiveRoomId != roomId) {
                                lastReportedLiveRoomId = roomId
                                viewModelScope.launch {
                                    presenceRepo.updateGameActivity(
                                        roomId = roomId,
                                        gameSuite = table.gameType.name,
                                        gameLabel = "Playing ${table.gameType.title}",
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
                        handleTableSyncEvents(table)
                    }
                }
            }
        }

        lobbyChatJob = viewModelScope.launch {
            cardRepo.observeChat(roomId, LudoChatContext.LOBBY, selfUid).collect { s ->
                if (s is LudoDataState.Ready) _uiState.update { it.copy(lobbyChatMessages = s.data) }
            }
        }

        gameChatJob = viewModelScope.launch {
            cardRepo.observeChat(roomId, LudoChatContext.GAME, selfUid).collect { s ->
                if (s is LudoDataState.Ready) {
                    val msgs = s.data
                    val open = _uiState.value.isChatOpen
                    if (open) lastReadGameChatCount = msgs.size
                    val unread = if (open) 0 else (msgs.size - lastReadGameChatCount).coerceAtLeast(0)
                    _uiState.update { it.copy(gameChatMessages = msgs, unreadChatCount = unread) }
                }
            }
        }
    }

    private fun handleTableSyncEvents(table: CardTableState) {
        val profile = (_uiState.value.profileState as? LudoDataState.Ready)?.data
        val selfUid = profile?.uid
        val settings = _uiState.value.settings
        val ctx = getApplication<Application>()

        if (table.actionSequence > lastAnnouncedActionSeq && lastAnnouncedActionSeq >= 0L) {
            if (table.status == CardRoomStatus.COMPLETED) {
                RoyalArenaFeedbackManager.playMatchWin(ctx, settings.boardSoundEnabled, settings.diceHapticsEnabled)
            } else if (table.currentTurnUid == selfUid) {
                RoyalArenaFeedbackManager.playTurnNotice(ctx, settings.boardSoundEnabled, settings.diceHapticsEnabled)
            }
        }
        lastAnnouncedActionSeq = table.actionSequence

        // Go Fish Step A: If opponent asked ME for a rank, fulfill privately & safely
        val pendingAsk = table.pendingGoFishAsk
        if (pendingAsk != null && !selfUid.isNullOrBlank() && pendingAsk.targetUid == selfUid && handledAskId != pendingAsk.requestId) {
            handledAskId = pendingAsk.requestId
            viewModelScope.launch {
                val res = cardRepo.fulfillGoFishAskAsTarget(
                    roomId = table.roomId,
                    targetUid = selfUid,
                    targetName = profile.displayName,
                    ask = pendingAsk
                )
                if (res is LudoOperationResult.Error && handledAskId == pendingAsk.requestId) {
                    handledAskId = null
                }
            }
        }

        // Go Fish Step B: If a transfer / Go Fish draw response targets ME, merge privately & update table
        val pendingTransfer = table.pendingTransfer
        if (pendingTransfer != null && !selfUid.isNullOrBlank() && pendingTransfer.recipientUid == selfUid && handledTransferId != pendingTransfer.transferId) {
            handledTransferId = pendingTransfer.transferId
            viewModelScope.launch {
                val res = cardRepo.completeGoFishTransferAsAsker(
                    roomId = table.roomId,
                    askerUid = selfUid,
                    askerName = profile.displayName,
                    requestedRank = lastRequestedGoFishRank,
                    transfer = pendingTransfer
                )
                if (res is LudoOperationResult.Error && handledTransferId == pendingTransfer.transferId) {
                    handledTransferId = null
                }
            }
        }

        // Go Fish empty-hand refill if deck still has cards (guarded per actionSequence)
        if (table.gameType == CardGameType.GO_FISH &&
            table.status == CardRoomStatus.ACTIVE &&
            table.pendingGoFishAsk == null &&
            table.pendingTransfer == null &&
            !selfUid.isNullOrBlank() &&
            (table.handCounts[selfUid] ?: -1) == 0 &&
            _uiState.value.privateHand.isEmpty() &&
            table.stockCount > 0 &&
            lastEmptyHandRefillSeq != table.actionSequence
        ) {
            val refillSeq = table.actionSequence
            lastEmptyHandRefillSeq = refillSeq
            viewModelScope.launch {
                val res = cardRepo.drawEmergencyGoFishHandIfEmpty(table.roomId, selfUid)
                if (res is LudoOperationResult.Error && lastEmptyHandRefillSeq == refillSeq) {
                    lastEmptyHandRefillSeq = -1L
                }
            }
        }

        // Memory Match auto-reset mismatched cards after short reveal pause
        if (table.awaitingMismatchReset && !selfUid.isNullOrBlank() && table.currentTurnUid == selfUid && handledMismatchSeq != table.actionSequence) {
            val mismatchSeq = table.actionSequence
            handledMismatchSeq = mismatchSeq
            viewModelScope.launch {
                delay(950L)
                val res = cardRepo.resolveMemoryMismatch(table.roomId)
                if (res is LudoOperationResult.Error && handledMismatchSeq == mismatchSeq) {
                    handledMismatchSeq = -1L
                }
            }
        }

        // Completion recording
        if (table.status == CardRoomStatus.COMPLETED && lastCompletedRoomId != table.roomId) {
            lastCompletedRoomId = table.roomId
            val room = _uiState.value.activeRoom
            if (room != null && profile != null) {
                viewModelScope.launch {
                    cardRepo.recordCompletedMatch(room, table, profile)
                }
            }
            if (_uiState.value.currentDestination == CardGamesDestination.Table) {
                navigateTo(CardGamesDestination.Results)
            }
        }
    }

    private fun detachRoomObservers() {
        roomJob?.cancel()
        tableJob?.cancel()
        handJob?.cancel()
        lobbyChatJob?.cancel()
        gameChatJob?.cancel()
        roomJob = null
        tableJob = null
        handJob = null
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
        handledAskId = null
        handledTransferId = null
        handledMismatchSeq = -1L
        lastEmptyHandRefillSeq = -1L
        lastAnnouncedActionSeq = -1L
        lastReadGameChatCount = 0
    }

    override fun onCleared() {
        detachRoomObservers()
        presenceRepo.stopLifecycleTracking()
        super.onCleared()
    }
}
