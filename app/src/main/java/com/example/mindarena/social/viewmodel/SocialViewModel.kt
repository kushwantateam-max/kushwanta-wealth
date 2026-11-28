package com.example.mindarena.social.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoPresenceRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoRegistrationRepository
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.social.data.FirebaseSocialRepository
import com.example.mindarena.social.data.FirebaseSocialSpectatorAndSafetyRepository
import com.example.mindarena.social.domain.LiveSpectatorState
import com.example.mindarena.social.domain.PendingSocialGameJoin
import com.example.mindarena.social.domain.PlayInviteGameOption
import com.example.mindarena.social.domain.SocialBlockedUser
import com.example.mindarena.social.domain.SocialConversationSummary
import com.example.mindarena.social.domain.SocialDeliveryStatus
import com.example.mindarena.social.domain.SocialDestination
import com.example.mindarena.social.domain.SocialDirectMessage
import com.example.mindarena.social.domain.SocialFriend
import com.example.mindarena.social.domain.SocialFriendRequest
import com.example.mindarena.social.domain.SocialHubTab
import com.example.mindarena.social.domain.SocialMutedConversation
import com.example.mindarena.social.domain.SocialNotification
import com.example.mindarena.social.domain.SocialNotificationType
import com.example.mindarena.social.domain.SocialPrivacySettings
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.domain.SocialReportReason
import com.example.mindarena.social.domain.SocialSpectatorPrivacy
import com.example.mindarena.social.domain.SocialUserSummary
import com.example.mindarena.social.domain.SpectatableGameSuite
import com.example.mindarena.social.domain.SpectatorViewer
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ActiveSocialGameRoomContext(
    val roomId: String,
    val roomCode: String,
    val maxPlayers: Int,
    val gameSuite: String,
    val variantLabel: String
)

data class SocialReportTarget(
    val uid: String,
    val displayName: String,
    val contextType: String = "DIRECT_CHAT",
    val relatedMessageId: String? = null
)

data class SocialUiState(
    val isHubOpen: Boolean = false,
    val backStack: List<SocialDestination> = listOf(SocialDestination.Hub),
    val selectedTab: SocialHubTab = SocialHubTab.FRIENDS,
    val profile: LudoProfile? = null,
    val isAuthenticated: Boolean = false,
    val friendsLoading: Boolean = true,
    val friends: List<SocialFriend> = emptyList(),
    val incomingRequests: List<SocialFriendRequest> = emptyList(),
    val sentRequests: List<SocialFriendRequest> = emptyList(),
    val searchQuery: String = "",
    val searchLoading: Boolean = false,
    val searchResult: SocialUserSummary? = null,
    val searchMessage: String? = null,
    val conversations: List<SocialConversationSummary> = emptyList(),
    val activeChatMessages: List<SocialDirectMessage> = emptyList(),
    val failedLocalMessages: List<SocialDirectMessage> = emptyList(),
    val chatDraft: String = "",
    val isSendingMessage: Boolean = false,
    val isOtherTyping: Boolean = false,
    val notifications: List<SocialNotification> = emptyList(),
    val privacySettings: SocialPrivacySettings = SocialPrivacySettings(),
    val blockedUsers: List<SocialBlockedUser> = emptyList(),
    val mutedConversations: List<SocialMutedConversation> = emptyList(),
    val incomingInvitations: List<LudoInvitation> = emptyList(),
    val invitePickerFriend: SocialFriend? = null,
    val activeRoomContext: ActiveSocialGameRoomContext? = null,
    val pendingGameJoin: PendingSocialGameJoin? = null,
    val spectatorState: LiveSpectatorState? = null,
    val activeMatchViewers: List<SpectatorViewer> = emptyList(),
    val activeMatchSuiteForViewers: SpectatableGameSuite? = null,
    val activeMatchRoomIdForViewers: String = "",
    val isSpectatorListSheetOpen: Boolean = false,
    val reportTarget: SocialReportTarget? = null,
    val isActionBusy: Boolean = false,
    val statusMessage: String? = null
) {
    val currentDestination: SocialDestination
        get() = backStack.lastOrNull() ?: SocialDestination.Hub

    val unreadNotificationCount: Int
        get() = notifications.count { !it.isRead }

    val unreadChatMessageCount: Int
        get() = conversations.sumOf { it.unreadCount }

    val totalBadgeCount: Int
        get() = unreadNotificationCount + incomingRequests.size + unreadChatMessageCount

    val topPendingInvite: LudoInvitation?
        get() = incomingInvitations.firstOrNull()
}

@OptIn(ExperimentalCoroutinesApi::class)
class SocialViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val rtdbProvider = RoyalLudoRtdbProvider(application)
    val presenceRepo = FirebaseRoyalLudoPresenceRepository(application, rtdbProvider)
    private val profileRepo = FirebaseRoyalLudoRegistrationRepository(application, rtdbProvider)
    val socialRepo = FirebaseSocialRepository(application, rtdbProvider, presenceRepo)
    val spectatorAndSafetyRepo = FirebaseSocialSpectatorAndSafetyRepository(socialRepo, presenceRepo)

    private val _uiState = MutableStateFlow(SocialUiState())
    val uiState: StateFlow<SocialUiState> = _uiState.asStateFlow()

    private var chatMessagesJob: Job? = null
    private var chatTypingObserverJob: Job? = null
    private var typingDebounceJob: Job? = null
    private var spectatorObserverJob: Job? = null
    private var matchViewersObserverJob: Job? = null
    private var activeTypingOtherUid: String? = null
    private val latestFriendsFlow = MutableStateFlow<List<SocialFriend>>(emptyList())

    init {
        observeCoreSocialStreams()
    }

    private fun observeCoreSocialStreams() {
        viewModelScope.launch {
            socialRepo.observeAuthUid().collect { uid ->
                _uiState.update { it.copy(isAuthenticated = !uid.isNullOrBlank()) }
                if (!uid.isNullOrBlank()) {
                    presenceRepo.startLifecycleTracking()
                } else {
                    presenceRepo.stopLifecycleTracking()
                    cleanupActiveChatObservers()
                    cleanupSpectatorObserver()
                }
            }
        }

        viewModelScope.launch {
            profileRepo.observeProfile().collect { state ->
                val prof = (state as? LudoDataState.Ready)?.data
                _uiState.update { it.copy(profile = prof) }
                if (prof != null && !prof.uid.isNullOrBlank() && !prof.playerId.isRegistered) {
                    runCatching { profileRepo.ensurePlayerRegistered() }
                }
            }
        }

        viewModelScope.launch {
            socialRepo.observeFriends().collect { state ->
                when (state) {
                    is LudoDataState.Loading -> _uiState.update { it.copy(friendsLoading = true) }
                    is LudoDataState.Ready -> {
                        latestFriendsFlow.value = state.data
                        _uiState.update { it.copy(friendsLoading = false, friends = state.data) }
                    }
                    is LudoDataState.Unavailable -> _uiState.update {
                        it.copy(friendsLoading = false)
                    }
                }
            }
        }

        viewModelScope.launch {
            socialRepo.observeIncomingRequests().collect { state ->
                if (state is LudoDataState.Ready) {
                    _uiState.update { it.copy(incomingRequests = state.data) }
                }
            }
        }

        viewModelScope.launch {
            socialRepo.observeSentRequests().collect { state ->
                if (state is LudoDataState.Ready) {
                    _uiState.update { it.copy(sentRequests = state.data) }
                }
            }
        }

        viewModelScope.launch {
            latestFriendsFlow.flatMapLatest { friends ->
                socialRepo.observeConversations(friends)
            }.collect { convs ->
                _uiState.update { it.copy(conversations = convs) }
                val selfUid = _uiState.value.profile?.uid
                if (!selfUid.isNullOrBlank()) {
                    convs.filter { it.unreadCount > 0 }.forEach { conv ->
                        launch { socialRepo.markConversationDeliveredById(conv.conversationId, selfUid) }
                    }
                }
            }
        }

        viewModelScope.launch {
            socialRepo.observeIncomingInvitationsAllSuites().collect { invites ->
                _uiState.update { it.copy(incomingInvitations = invites) }
            }
        }

        viewModelScope.launch {
            socialRepo.observeNotifications().collect { notifs ->
                _uiState.update { it.copy(notifications = notifs) }
            }
        }

        viewModelScope.launch {
            spectatorAndSafetyRepo.observePrivacySettings().collect { priv ->
                _uiState.update { it.copy(privacySettings = priv) }
            }
        }

        viewModelScope.launch {
            spectatorAndSafetyRepo.observeBlockedUsers().collect { blocked ->
                _uiState.update { it.copy(blockedUsers = blocked) }
            }
        }

        viewModelScope.launch {
            spectatorAndSafetyRepo.observeMutedConversations().collect { muted ->
                _uiState.update { it.copy(mutedConversations = muted) }
            }
        }
    }

    fun setAppForeground(isForeground: Boolean) {
        if (_uiState.value.isAuthenticated) {
            presenceRepo.setForeground(isForeground)
        }
    }

    fun refreshProfile() {
        viewModelScope.launch {
            profileRepo.ensurePlayerRegistered()
        }
    }

    // ---- Navigation ----

    fun openHub(initialTab: SocialHubTab = SocialHubTab.FRIENDS) {
        _uiState.update {
            it.copy(
                isHubOpen = true,
                backStack = listOf(SocialDestination.Hub),
                selectedTab = initialTab
            )
        }
    }

    fun openNotificationsScreen() {
        _uiState.update {
            it.copy(
                isHubOpen = true,
                backStack = listOf(SocialDestination.Hub, SocialDestination.Notifications)
            )
        }
    }

    fun closeHub() {
        val currentSpec = _uiState.value.spectatorState
        if (currentSpec != null) {
            stopSpectating()
        }
        cleanupActiveChatObservers()
        _uiState.update {
            it.copy(
                isHubOpen = false,
                backStack = listOf(SocialDestination.Hub),
                invitePickerFriend = null,
                reportTarget = null
            )
        }
    }

    fun selectHubTab(tab: SocialHubTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun navigateTo(dest: SocialDestination) {
        when (dest) {
            is SocialDestination.DirectChat -> {
                startChatObservers(dest.otherUid)
            }
            else -> {
                if (_uiState.value.currentDestination is SocialDestination.DirectChat) {
                    cleanupActiveChatObservers()
                }
            }
        }
        _uiState.update { state ->
            val clean = if (state.backStack.lastOrNull() == dest) state.backStack else state.backStack + dest
            state.copy(backStack = clean)
        }
    }

    fun navigateBack() {
        val current = _uiState.value.currentDestination
        if (current is SocialDestination.SpectatorView) {
            stopSpectating()
        }
        if (current is SocialDestination.DirectChat) {
            cleanupActiveChatObservers()
        }
        val stack = _uiState.value.backStack
        if (stack.size <= 1) {
            closeHub()
        } else {
            val nextStack = stack.dropLast(1)
            val prev = nextStack.lastOrNull()
            if (prev is SocialDestination.DirectChat) {
                startChatObservers(prev.otherUid)
            }
            _uiState.update { it.copy(backStack = nextStack) }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun setActiveRoomContext(context: ActiveSocialGameRoomContext?) {
        _uiState.update { it.copy(activeRoomContext = context) }
    }

    fun consumePendingGameJoin() {
        _uiState.update { it.copy(pendingGameJoin = null) }
    }

    // ---- Search & Friend Requests ----

    fun updateSearchQuery(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query.uppercase().take(12),
                searchMessage = null
            )
        }
    }

    fun submitSearch() {
        val query = _uiState.value.searchQuery
        viewModelScope.launch {
            _uiState.update { it.copy(searchLoading = true, searchResult = null, searchMessage = null) }
            when (val res = socialRepo.searchPlayerByKshId(query)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(searchLoading = false, searchResult = res.data)
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(searchLoading = false, searchMessage = res.message)
                }
            }
        }
    }

    fun sendFriendRequest(target: SocialUserSummary) {
        val prof = _uiState.value.profile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = socialRepo.sendFriendRequest(prof, target)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(
                        isActionBusy = false,
                        searchMessage = "Friend request sent to ${target.displayName} (${target.playerId})",
                        statusMessage = "Friend request sent to ${target.displayName}."
                    )
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, searchMessage = res.message, statusMessage = res.message)
                }
            }
        }
    }

    fun acceptFriendRequest(request: SocialFriendRequest) {
        val prof = _uiState.value.profile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = socialRepo.acceptFriendRequest(prof, request)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(
                        isActionBusy = false,
                        statusMessage = "${request.senderName} is now your friend!"
                    )
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun declineFriendRequest(request: SocialFriendRequest) {
        val uid = _uiState.value.profile?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = socialRepo.declineFriendRequest(uid, request)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = "Friend request declined.")
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun cancelSentRequest(request: SocialFriendRequest) {
        val uid = _uiState.value.profile?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = socialRepo.cancelSentFriendRequest(uid, request)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = "Cancelled request to ${request.receiverName}.")
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun removeFriend(friend: SocialFriend) {
        val selfUid = _uiState.value.profile?.uid ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = socialRepo.removeFriend(selfUid, friend.uid)) {
                is LudoOperationResult.Success -> {
                    val dest = _uiState.value.currentDestination
                    if ((dest is SocialDestination.FriendProfile && dest.uid == friend.uid) ||
                        (dest is SocialDestination.DirectChat && dest.otherUid == friend.uid)
                    ) {
                        navigateBack()
                    }
                    _uiState.update {
                        it.copy(isActionBusy = false, statusMessage = "Removed ${friend.displayName} from friends.")
                    }
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    // ---- 1:1 Direct Messaging ----

    fun openDirectChat(otherUid: String) {
        navigateTo(SocialDestination.DirectChat(otherUid))
    }

    private fun startChatObservers(otherUid: String) {
        cleanupActiveChatObservers()
        activeTypingOtherUid = otherUid
        chatMessagesJob = viewModelScope.launch {
            socialRepo.observeDirectMessages(otherUid).collect { state ->
                if (state is LudoDataState.Ready) {
                    val selfUid = _uiState.value.profile?.uid
                    val serverIds = state.data.map { it.messageId }.toSet()
                    _uiState.update { current ->
                        current.copy(
                            activeChatMessages = state.data,
                            failedLocalMessages = current.failedLocalMessages.filterNot { it.messageId in serverIds }
                        )
                    }
                    if (!selfUid.isNullOrBlank()) {
                        val convId = SocialPureRules.conversationId(selfUid, otherUid)
                        socialRepo.markConversationRead(convId, selfUid, state.data)
                    }
                }
            }
        }
        chatTypingObserverJob = viewModelScope.launch {
            socialRepo.observeOtherUserTyping(otherUid).collect { typing ->
                _uiState.update { it.copy(isOtherTyping = typing) }
            }
        }
    }

    private fun cleanupActiveChatObservers() {
        chatMessagesJob?.cancel()
        chatTypingObserverJob?.cancel()
        typingDebounceJob?.cancel()
        chatMessagesJob = null
        chatTypingObserverJob = null
        typingDebounceJob = null
        val prevOther = activeTypingOtherUid
        activeTypingOtherUid = null
        if (!prevOther.isNullOrBlank()) {
            viewModelScope.launch { socialRepo.setTypingStatus(prevOther, false) }
        }
        _uiState.update {
            it.copy(
                activeChatMessages = emptyList(),
                chatDraft = "",
                isOtherTyping = false
            )
        }
    }

    fun updateChatDraft(otherUid: String, draft: String) {
        val clipped = draft.take(SocialPureRules.MAX_DIRECT_MESSAGE_LENGTH)
        _uiState.update { it.copy(chatDraft = clipped) }
        typingDebounceJob?.cancel()
        if (clipped.isNotBlank()) {
            typingDebounceJob = viewModelScope.launch {
                socialRepo.setTypingStatus(otherUid, true)
                delay(3_200L)
                socialRepo.setTypingStatus(otherUid, false)
            }
        } else {
            viewModelScope.launch { socialRepo.setTypingStatus(otherUid, false) }
        }
    }

    fun sendDirectMessage(otherUid: String) {
        val prof = _uiState.value.profile ?: return
        val selfUid = prof.uid ?: return
        val friend = _uiState.value.friends.firstOrNull { it.uid == otherUid }
            ?: run {
                _uiState.update { it.copy(statusMessage = "You can only direct message accepted friends.") }
                return
            }
        val rawText = _uiState.value.chatDraft.trim()
        if (rawText.isEmpty()) return

        val tempId = UUID.randomUUID().toString()
        val convId = SocialPureRules.conversationId(selfUid, otherUid)
        typingDebounceJob?.cancel()
        _uiState.update { it.copy(chatDraft = "", isSendingMessage = true) }

        viewModelScope.launch {
            when (val res = socialRepo.sendDirectMessage(prof, friend, rawText, messageIdOverride = tempId)) {
                is LudoOperationResult.Success -> _uiState.update { it.copy(isSendingMessage = false) }
                is LudoOperationResult.Error -> {
                    val failedMsg = SocialDirectMessage(
                        messageId = tempId,
                        clientTempId = tempId,
                        conversationId = convId,
                        senderUid = selfUid,
                        receiverUid = otherUid,
                        text = rawText,
                        createdAt = System.currentTimeMillis(),
                        status = SocialDeliveryStatus.FAILED,
                        errorMessage = res.message
                    )
                    _uiState.update {
                        it.copy(
                            isSendingMessage = false,
                            failedLocalMessages = it.failedLocalMessages + failedMsg,
                            statusMessage = res.message
                        )
                    }
                }
            }
        }
    }

    fun retryFailedMessage(failedMsg: SocialDirectMessage) {
        val prof = _uiState.value.profile ?: return
        val friend = _uiState.value.friends.firstOrNull { it.uid == failedMsg.receiverUid } ?: return
        _uiState.update { state ->
            state.copy(
                failedLocalMessages = state.failedLocalMessages.filterNot { it.messageId == failedMsg.messageId },
                isSendingMessage = true
            )
        }
        viewModelScope.launch {
            when (val res = socialRepo.sendDirectMessage(prof, friend, failedMsg.text, messageIdOverride = failedMsg.messageId)) {
                is LudoOperationResult.Success -> _uiState.update { it.copy(isSendingMessage = false) }
                is LudoOperationResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSendingMessage = false,
                            failedLocalMessages = it.failedLocalMessages + failedMsg.copy(errorMessage = res.message),
                            statusMessage = res.message
                        )
                    }
                }
            }
        }
    }

    // ---- Play Invitations ----

    fun openPlayInvitePicker(friend: SocialFriend) {
        _uiState.update { it.copy(invitePickerFriend = friend) }
    }

    fun dismissPlayInvitePicker() {
        _uiState.update { it.copy(invitePickerFriend = null) }
    }

    fun inviteFriendToActiveRoom(friend: SocialFriend) {
        val ctx = _uiState.value.activeRoomContext ?: return
        val prof = _uiState.value.profile ?: return
        val pId = prof.playerId.rawCode ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true, invitePickerFriend = null) }
            when (
                val res = socialRepo.sendInviteToExistingRoom(
                    sender = prof,
                    senderPlayerId = pId,
                    friend = friend,
                    roomId = ctx.roomId,
                    roomCode = ctx.roomCode,
                    maxPlayers = ctx.maxPlayers,
                    gameSuite = ctx.gameSuite,
                    variantLabel = ctx.variantLabel
                )
            ) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(
                        isActionBusy = false,
                        statusMessage = "Invited ${friend.displayName} to Room ${ctx.roomCode}."
                    )
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun createRoomAndInviteFriend(option: PlayInviteGameOption) {
        val friend = _uiState.value.invitePickerFriend ?: return
        val prof = _uiState.value.profile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true, invitePickerFriend = null) }
            when (val res = socialRepo.createRoomAndSendPlayInvite(prof, friend, option)) {
                is LudoOperationResult.Success -> {
                    closeHub()
                    _uiState.update {
                        it.copy(
                            isActionBusy = false,
                            pendingGameJoin = res.data,
                            statusMessage = "Room ${res.data.roomCode} created & invite sent to ${friend.displayName}."
                        )
                    }
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun acceptPlayInvitation(invitation: LudoInvitation) {
        val prof = _uiState.value.profile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = socialRepo.acceptPlayInvitation(prof, invitation)) {
                is LudoOperationResult.Success -> {
                    closeHub()
                    _uiState.update {
                        it.copy(
                            isActionBusy = false,
                            pendingGameJoin = res.data,
                            statusMessage = "Joining ${invitation.senderName}'s room ${res.data.roomCode}..."
                        )
                    }
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun declinePlayInvitation(invitation: LudoInvitation) {
        val prof = _uiState.value.profile ?: return
        viewModelScope.launch {
            socialRepo.declinePlayInvitation(prof, invitation)
            _uiState.update { it.copy(statusMessage = "Invitation declined.") }
        }
    }

    // ---- Notifications ----

    fun markNotificationRead(notification: SocialNotification) {
        viewModelScope.launch {
            socialRepo.markNotificationRead(notification.notificationId)
        }
    }

    fun markAllNotificationsRead() {
        val current = _uiState.value.notifications
        viewModelScope.launch {
            socialRepo.markAllNotificationsRead(current)
        }
    }

    fun onNotificationClicked(notification: SocialNotification) {
        markNotificationRead(notification)
        when (notification.type) {
            SocialNotificationType.FRIEND_REQUEST_RECEIVED -> {
                _uiState.update {
                    it.copy(
                        backStack = listOf(SocialDestination.Hub),
                        selectedTab = SocialHubTab.REQUESTS
                    )
                }
            }
            SocialNotificationType.FRIEND_REQUEST_ACCEPTED -> {
                if (notification.actorUid.isNotBlank()) {
                    navigateTo(SocialDestination.FriendProfile(notification.actorUid))
                } else {
                    _uiState.update {
                        it.copy(backStack = listOf(SocialDestination.Hub), selectedTab = SocialHubTab.FRIENDS)
                    }
                }
            }
            SocialNotificationType.NEW_DIRECT_MESSAGE -> {
                if (notification.actorUid.isNotBlank()) {
                    openDirectChat(notification.actorUid)
                }
            }
            SocialNotificationType.PLAY_INVITATION_RECEIVED -> {
                val matched = _uiState.value.incomingInvitations.firstOrNull {
                    it.invitationId == notification.relatedId
                }
                if (matched != null) {
                    acceptPlayInvitation(matched)
                } else {
                    _uiState.update { it.copy(statusMessage = "This match invitation has already expired or been handled.") }
                }
            }
            SocialNotificationType.PLAY_INVITATION_RESPONSE,
            SocialNotificationType.SPECTATOR_JOINED,
            SocialNotificationType.SPECTATOR_LEFT,
            SocialNotificationType.SPECTATOR_PERMISSION_CHANGED -> Unit
        }
    }

    // ---- Privacy, Blocking, Muting, Reporting ----

    fun updatePrivacySettings(settings: SocialPrivacySettings) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = spectatorAndSafetyRepo.updatePrivacySettings(settings)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = "Privacy preferences saved.")
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun blockUser(uid: String, displayName: String, playerId: String, photoUrl: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = spectatorAndSafetyRepo.blockUser(uid, displayName, playerId, photoUrl)) {
                is LudoOperationResult.Success -> {
                    val dest = _uiState.value.currentDestination
                    if ((dest is SocialDestination.DirectChat && dest.otherUid == uid) ||
                        (dest is SocialDestination.FriendProfile && dest.uid == uid)
                    ) {
                        navigateBack()
                    }
                    _uiState.update {
                        it.copy(isActionBusy = false, statusMessage = "Blocked $displayName.")
                    }
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun unblockUser(targetUid: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = spectatorAndSafetyRepo.unblockUser(targetUid)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = "User unblocked.")
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    fun toggleMuteFriend(friend: SocialFriend) {
        viewModelScope.launch {
            val res = if (friend.isMuted) {
                spectatorAndSafetyRepo.unmuteConversation(friend.uid)
            } else {
                spectatorAndSafetyRepo.muteConversation(friend)
            }
            when (res) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(
                        statusMessage = if (friend.isMuted) {
                            "Unmuted ${friend.displayName}."
                        } else {
                            "Muted notifications from ${friend.displayName}."
                        }
                    )
                }
                is LudoOperationResult.Error -> _uiState.update { it.copy(statusMessage = res.message) }
            }
        }
    }

    fun unmuteConversation(otherUid: String) {
        viewModelScope.launch {
            when (val res = spectatorAndSafetyRepo.unmuteConversation(otherUid)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(statusMessage = "Conversation unmuted.")
                }
                is LudoOperationResult.Error -> _uiState.update { it.copy(statusMessage = res.message) }
            }
        }
    }

    fun openReportModal(target: SocialReportTarget) {
        _uiState.update { it.copy(reportTarget = target) }
    }

    fun dismissReportModal() {
        _uiState.update { it.copy(reportTarget = null) }
    }

    fun submitReport(reason: SocialReportReason, details: String) {
        val prof = _uiState.value.profile ?: return
        val target = _uiState.value.reportTarget ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (
                val res = spectatorAndSafetyRepo.submitReport(
                    reporter = prof,
                    reportedUid = target.uid,
                    reportedName = target.displayName,
                    reason = reason,
                    details = details,
                    relatedMessageId = target.relatedMessageId,
                    contextType = target.contextType
                )
            ) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(
                        isActionBusy = false,
                        reportTarget = null,
                        statusMessage = "Report submitted for ${target.displayName}."
                    )
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    // ---- Live Read-Only Spectator Mode ----

    fun startSpectatingFriend(friend: SocialFriend) {
        val prof = _uiState.value.profile ?: return
        val selfUid = prof.uid ?: return
        val suite = SpectatableGameSuite.fromRaw(friend.presence.currentGameSuite)
        val roomId = friend.presence.currentRoomId
        if (!friend.canSpectate || suite == null || roomId.isBlank()) {
            _uiState.update {
                it.copy(statusMessage = friend.spectateReason ?: "Friend cannot be spectated right now.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isActionBusy = true) }
            when (val res = spectatorAndSafetyRepo.joinSpectatorSession(prof, friend.uid, suite, roomId)) {
                is LudoOperationResult.Success -> {
                    startObservingSpectatorSession(suite, roomId, friend.uid, selfUid)
                    _uiState.update { state ->
                        val nextDest = SocialDestination.SpectatorView(friend.uid, suite, roomId)
                        state.copy(
                            isActionBusy = false,
                            isHubOpen = true,
                            backStack = state.backStack + nextDest
                        )
                    }
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(isActionBusy = false, statusMessage = res.message)
                }
            }
        }
    }

    private fun startObservingSpectatorSession(
        suite: SpectatableGameSuite,
        roomId: String,
        targetFriendUid: String,
        selfUid: String
    ) {
        spectatorObserverJob?.cancel()
        spectatorObserverJob = viewModelScope.launch {
            spectatorAndSafetyRepo.observeSpectatorSessionState(suite, roomId, targetFriendUid, selfUid)
                .collect { specState ->
                    _uiState.update { it.copy(spectatorState = specState) }
                }
        }
    }

    fun stopSpectating() {
        val spec = _uiState.value.spectatorState
        val prof = _uiState.value.profile
        cleanupSpectatorObserver()
        if (spec != null) {
            val participants = when {
                spec.ludoRoom != null -> spec.ludoRoom.members.map { it.uid }
                spec.slRoom != null -> spec.slRoom.members.map { it.uid }
                spec.cardRoom != null -> spec.cardRoom.members.map { it.uid }
                else -> emptyList()
            }
            viewModelScope.launch {
                spectatorAndSafetyRepo.leaveSpectatorSession(prof, spec.suite, spec.roomId, participants)
            }
        }
    }

    private fun cleanupSpectatorObserver() {
        spectatorObserverJob?.cancel()
        spectatorObserverJob = null
        _uiState.update { it.copy(spectatorState = null) }
    }

    // ---- Seated Player Live Match Spectator Controls ----

    fun bindSeatedMatchViewers(suite: SpectatableGameSuite?, roomId: String?) {
        if (suite == null || !suite.supportsSpectator || roomId.isNullOrBlank()) {
            matchViewersObserverJob?.cancel()
            matchViewersObserverJob = null
            _uiState.update {
                it.copy(
                    activeMatchViewers = emptyList(),
                    activeMatchSuiteForViewers = null,
                    activeMatchRoomIdForViewers = "",
                    isSpectatorListSheetOpen = false
                )
            }
            return
        }
        if (_uiState.value.activeMatchSuiteForViewers == suite &&
            _uiState.value.activeMatchRoomIdForViewers == roomId &&
            matchViewersObserverJob?.isActive == true
        ) {
            return
        }
        matchViewersObserverJob?.cancel()
        _uiState.update {
            it.copy(activeMatchSuiteForViewers = suite, activeMatchRoomIdForViewers = roomId)
        }
        matchViewersObserverJob = viewModelScope.launch {
            spectatorAndSafetyRepo.observeActiveMatchViewers(suite, roomId).collect { viewers ->
                _uiState.update { it.copy(activeMatchViewers = viewers) }
            }
        }
    }

    fun openMatchViewerSheet() {
        _uiState.update { it.copy(isSpectatorListSheetOpen = true) }
    }

    fun dismissMatchViewerSheet() {
        _uiState.update { it.copy(isSpectatorListSheetOpen = false) }
    }

    fun removeMatchViewer(viewerUid: String) {
        val prof = _uiState.value.profile ?: return
        val suite = _uiState.value.activeMatchSuiteForViewers ?: return
        val roomId = _uiState.value.activeMatchRoomIdForViewers
        if (roomId.isBlank()) return
        viewModelScope.launch {
            when (val res = spectatorAndSafetyRepo.removeViewerFromMatch(prof, suite, roomId, viewerUid)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(statusMessage = "Viewer removed from match.")
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(statusMessage = res.message)
                }
            }
        }
    }

    fun updateActiveMatchSpectatorPrivacy(privacy: SocialSpectatorPrivacy) {
        val prof = _uiState.value.profile ?: return
        val suite = _uiState.value.activeMatchSuiteForViewers ?: return
        val roomId = _uiState.value.activeMatchRoomIdForViewers
        if (roomId.isBlank()) return
        val viewers = _uiState.value.activeMatchViewers
        viewModelScope.launch {
            when (val res = spectatorAndSafetyRepo.updateMatchSpectatorPrivacy(prof, suite, roomId, privacy, viewers)) {
                is LudoOperationResult.Success -> _uiState.update {
                    it.copy(statusMessage = "Match spectators set to ${privacy.label}.")
                }
                is LudoOperationResult.Error -> _uiState.update {
                    it.copy(statusMessage = res.message)
                }
            }
        }
    }

    override fun onCleared() {
        cleanupActiveChatObservers()
        cleanupSpectatorObserver()
        matchViewersObserverJob?.cancel()
        presenceRepo.stopLifecycleTracking()
        super.onCleared()
    }
}
