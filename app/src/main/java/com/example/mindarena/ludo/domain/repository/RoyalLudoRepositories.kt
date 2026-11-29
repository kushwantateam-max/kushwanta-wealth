package com.example.mindarena.ludo.domain.repository

import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.engine.LudoValidatedPlayerReward
import com.example.mindarena.ludo.domain.model.LudoAdminMonitoringSnapshot
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoChatMessageType
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoCosmeticItem
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoFinalizedMatchRecord
import com.example.mindarena.ludo.domain.model.LudoFriend
import com.example.mindarena.ludo.domain.model.LudoFriendRequest
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoLeaderboardPreviewEntry
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoMatchHistoryItem
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoPlayer
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoPlayerStatistics
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoProfileCosmeticSlot
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoyalCrownState
import com.example.mindarena.ludo.domain.model.LudoRuleSection
import com.example.mindarena.ludo.domain.model.LudoSettingsState
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Clean repository boundaries for Royal Ludo Online (Parts 1, 2, 3 & Final Stage).
 */
interface RoyalLudoProfileRepository {
    fun observeProfile(): Flow<LudoDataState<LudoProfile>>
    fun refresh()
    suspend fun ensurePlayerRegistered(): LudoOperationResult<LudoProfile> =
        LudoOperationResult.Error("Player registration requires live Firebase backend.")

    fun observeRoyalCrownState(): Flow<LudoDataState<LudoRoyalCrownState>> =
        flowOf(LudoDataState.Ready(LudoRoyalCrownState()))

    suspend fun claimRoyalCrown(): LudoOperationResult<LudoRoyalCrownState> =
        LudoOperationResult.Error("Requires live Firebase backend.")
}

interface RoyalLudoPresenceRepository {
    fun observeOnlinePlayerCount(): Flow<LudoDataState<Int>>
    fun startLifecycleTracking()
    fun stopLifecycleTracking()
    fun setForeground(isForeground: Boolean)
    suspend fun updateCurrentRoomId(roomId: String?)
    suspend fun fetchCurrentRoomId(): String?
    suspend fun updateGameActivity(
        roomId: String?,
        gameSuite: String?,
        gameLabel: String?,
        isLiveMatch: Boolean = true
    ) {
        updateCurrentRoomId(roomId)
    }
    suspend fun updateSpectatingActivity(
        matchId: String?,
        gameLabel: String?
    ) {
        Unit
    }
}

data class LudoWalletSyncOutcome(
    val wallet: LudoCoinWallet,
    val grantedWelcomeBonus: Boolean = false,
    val grantedReplenishment: Boolean = false
)

data class LudoMatchCompletionSummary(
    val alreadyProcessed: Boolean,
    val xpEarned: Long,
    val previousArenaLevel: Int,
    val newArenaLevel: Int,
    val didLevelUp: Boolean,
    val updatedArenaXp: Long,
    val updatedStats: LudoPlayerStatistics,
    val matchId: String = "",
    val baseRewardCoins: Long = 0L,
    val skillScore: Int = 0,
    val skillBonusCoins: Long = 0L,
    val totalCoinsAwarded: Long = 0L,
    val updatedCoinBalance: Long? = null,
    val rewardTransactionId: String? = null,
    val winningTeamId: String? = null,
    val perPlayerRewards: Map<String, LudoValidatedPlayerReward> = emptyMap()
)

interface RoyalLudoCoinRepository {
    fun observeWallet(): Flow<LudoDataState<LudoCoinWallet>>
    suspend fun syncWalletOnEntry(): LudoOperationResult<LudoWalletSyncOutcome> =
        LudoOperationResult.Error("Requires Firebase Coin Repository.")

    @Deprecated("All Royal Ludo matches are 0-coin free entry per Section 5.")
    suspend fun debitMatchEntryCost(
        roomId: String,
        mode: LudoGameMode
    ): LudoOperationResult<LudoCoinWallet> =
        LudoOperationResult.Error("Match entry fees are permanently disabled (0 coins).")

    fun observeCosmeticsState(): Flow<LudoDataState<LudoPlayerCosmeticsState>> =
        flowOf(LudoDataState.Ready(LudoPlayerCosmeticsState()))

    suspend fun purchaseCosmetic(
        item: LudoCosmeticItem,
        arenaLevel: Int
    ): LudoOperationResult<LudoPlayerCosmeticsState> =
        LudoOperationResult.Error("Requires Firebase Coin Repository.")

    suspend fun equipCosmetic(
        item: LudoCosmeticItem
    ): LudoOperationResult<LudoPlayerCosmeticsState> =
        LudoOperationResult.Error("Requires Firebase Coin Repository.")

    suspend fun unequipProfileCosmetic(
        slot: LudoProfileCosmeticSlot
    ): LudoOperationResult<LudoPlayerCosmeticsState> =
        LudoOperationResult.Error("Requires Firebase Coin Repository.")
}

interface RoyalLudoRoomRepository {
    fun observeOnlinePlayerCount(): Flow<LudoDataState<Int>>
    fun buildTableSlots(
        hostProfile: LudoProfile?,
        hostColor: LudoTokenColor,
        capacity: LudoMatchCapacity,
        hostReady: Boolean
    ): List<LudoPlayer>

    fun observeRoom(roomId: String): Flow<LudoDataState<LudoRoom?>> = flowOf(LudoDataState.Ready(null))
    fun observeGameState(roomId: String): Flow<LudoDataState<LudoEngineState?>> = flowOf(LudoDataState.Ready(null))

    suspend fun createPrivateRoom(
        profile: LudoProfile,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        preferredColor: LudoTokenColor,
        playTier: LudoPlayTier = LudoPlayTier.FREE_PLAY,
        matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, capacity)
    ): LudoOperationResult<LudoRoom> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun joinRoomByCode(
        profile: LudoProfile,
        roomCode: String
    ): LudoOperationResult<LudoRoom> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun joinRoomById(
        profile: LudoProfile,
        roomId: String
    ): LudoOperationResult<LudoRoom> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun joinOrCreatePublicMatch(
        profile: LudoProfile,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        preferredColor: LudoTokenColor,
        playTier: LudoPlayTier = LudoPlayTier.FREE_PLAY,
        matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, capacity)
    ): LudoOperationResult<LudoRoom> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun cancelPublicMatchmaking(
        uid: String,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        playTier: LudoPlayTier = LudoPlayTier.FREE_PLAY,
        matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, capacity)
    ): LudoOperationResult<Unit> = LudoOperationResult.Success(Unit)

    suspend fun updateRoomSettings(
        roomId: String,
        requesterUid: String,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        playTier: LudoPlayTier = LudoPlayTier.FREE_PLAY,
        matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, capacity)
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun selectTokenColor(
        roomId: String,
        uid: String,
        desiredColor: LudoTokenColor
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun assignMemberTeam(
        roomId: String,
        requesterUid: String,
        targetUid: String,
        teamId: String
    ): LudoOperationResult<Unit> = LudoOperationResult.Success(Unit)

    suspend fun setReadyState(
        roomId: String,
        uid: String,
        isReady: Boolean
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun kickMember(
        roomId: String,
        hostUid: String,
        targetUid: String
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun cancelRoom(
        roomId: String,
        hostUid: String
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun abandonLiveMatch(
        roomId: String,
        uid: String
    ): LudoOperationResult<Unit> = LudoOperationResult.Success(Unit)

    suspend fun leaveRoom(
        roomId: String,
        uid: String
    ): LudoOperationResult<Unit> = LudoOperationResult.Success(Unit)

    suspend fun updateMemberConnectionStatus(
        roomId: String,
        uid: String,
        isOnline: Boolean
    ): LudoOperationResult<Unit> = LudoOperationResult.Success(Unit)

    suspend fun startMatch(
        roomId: String,
        hostUid: String
    ): LudoOperationResult<LudoEngineState> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun rollDice(
        roomId: String,
        actorUid: String,
        diceRoll: Int
    ): LudoOperationResult<LudoEngineState> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun moveToken(
        roomId: String,
        actorUid: String,
        tokenIndex: Int
    ): LudoOperationResult<LudoEngineState> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun fetchRoomSnapshot(roomId: String): LudoRoom? = null
}

interface RoyalLudoFriendsRepository {
    fun observeFriends(): Flow<LudoDataState<List<LudoFriend>>>
    fun observeIncomingRequests(): Flow<LudoDataState<List<LudoFriend>>>

    fun observeIncomingFriendRequests(): Flow<LudoDataState<List<LudoFriendRequest>>> =
        flowOf(LudoDataState.Ready(emptyList()))

    fun observeIncomingInvitations(): Flow<LudoDataState<List<LudoInvitation>>> =
        flowOf(LudoDataState.Ready(emptyList()))

    suspend fun findPlayerById(query: String): LudoOperationResult<LudoFriend> =
        LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun sendFriendRequest(
        sender: LudoProfile,
        target: LudoFriend
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun acceptFriendRequest(
        receiver: LudoProfile,
        request: LudoFriendRequest
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun declineFriendRequest(
        receiverUid: String,
        requestId: String,
        senderUid: String
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun removeFriend(
        selfUid: String,
        friendUid: String
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun sendRoomInvitation(
        sender: LudoProfile,
        friend: LudoFriend,
        room: LudoRoom
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun acceptRoomInvitation(
        receiver: LudoProfile,
        invitation: LudoInvitation
    ): LudoOperationResult<LudoRoom> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")

    suspend fun declineRoomInvitation(
        receiverUid: String,
        invitationId: String
    ): LudoOperationResult<Unit> = LudoOperationResult.Error("Requires Part 2 RTDB repository.")
}

interface RoyalLudoChatRepository {
    fun observeMessages(
        roomId: String,
        context: LudoChatContext,
        selfUid: String?,
        limit: Int = 60
    ): Flow<LudoDataState<List<LudoChatMessage>>>

    suspend fun loadOlderMessages(
        roomId: String,
        context: LudoChatContext,
        selfUid: String?,
        beforeTimestamp: Long,
        pageSize: Int = 40
    ): LudoOperationResult<List<LudoChatMessage>>

    suspend fun sendMessage(
        roomId: String,
        context: LudoChatContext,
        sender: LudoProfile,
        rawText: String,
        type: LudoChatMessageType
    ): LudoOperationResult<Unit>

    suspend fun reportMessage(
        roomId: String,
        context: LudoChatContext,
        reporterUid: String,
        message: LudoChatMessage,
        reason: String
    ): LudoOperationResult<Unit>
}

interface RoyalLudoMatchRepository {
    fun observeMatchHistory(pageSize: Int = 25): Flow<LudoDataState<List<LudoMatchHistoryItem>>>
    suspend fun loadOlderMatchHistory(
        beforeTimestamp: Long,
        pageSize: Int = 25
    ): LudoOperationResult<List<LudoMatchHistoryItem>> = LudoOperationResult.Success(emptyList())

    fun observeArenaLeaderboard(): Flow<LudoDataState<List<LudoLeaderboardPreviewEntry>>>
    fun getOfficialRules(): List<LudoRuleSection>
    suspend fun recordCompletedMatch(
        room: LudoRoom,
        engineState: LudoEngineState,
        localProfile: LudoProfile
    ): LudoOperationResult<LudoMatchCompletionSummary> = LudoOperationResult.Error("Requires Part 3 match repository.")

    suspend fun recordCompletedMatchIdempotently(
        room: LudoRoom,
        engineState: LudoEngineState,
        localProfile: LudoProfile
    ): LudoOperationResult<Unit> = LudoOperationResult.Success(Unit)

    suspend fun fetchFinalizedMatch(matchId: String): LudoFinalizedMatchRecord? = null
}

interface RoyalLudoAdminRepository {
    fun observeIsCurrentUserAdmin(): Flow<Boolean>
    suspend fun loadMonitoringSnapshot(): LudoOperationResult<LudoAdminMonitoringSnapshot>
}

interface RoyalLudoSettingsRepository {
    fun loadSettings(): LudoSettingsState
    fun saveSettings(settings: LudoSettingsState)
}
