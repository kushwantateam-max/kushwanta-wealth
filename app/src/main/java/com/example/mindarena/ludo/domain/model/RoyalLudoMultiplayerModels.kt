package com.example.mindarena.ludo.domain.model

/**
 * Multiplayer, Presence, Rooms, Invitations, Friends, Economy Monitoring, and Chat Domain Models.
 */

enum class LudoRoomType {
    PUBLIC,
    PRIVATE
}

enum class LudoRoomStatus {
    WAITING,
    READY,
    STARTING,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    val isActivePreMatch: Boolean
        get() = this == WAITING || this == READY || this == STARTING

    val isJoinable: Boolean
        get() = this == WAITING || this == READY

    val isTerminal: Boolean
        get() = this == COMPLETED || this == CANCELLED || this == EXPIRED
}

enum class LudoConnectionState {
    ONLINE,
    BACKGROUNDED,
    RECONNECTING,
    OFFLINE
}

data class LudoPresenceInfo(
    val uid: String,
    val isOnline: Boolean,
    val lastSeenAt: Long,
    val currentRoomId: String? = null,
    val connectionState: LudoConnectionState = LudoConnectionState.OFFLINE
)

data class LudoRoomMember(
    val uid: String,
    val displayName: String,
    val photoUrl: String?,
    val playerId: String,
    val tokenColor: LudoTokenColor,
    val seatIndex: Int,
    val isHost: Boolean,
    val isReady: Boolean,
    val isOnline: Boolean,
    val lastSeenAt: Long = 0L,
    val joinedAt: Long = 0L,
    val connectionState: LudoConnectionState = LudoConnectionState.ONLINE,
    val teamId: String? = null
)

data class LudoRoom(
    val roomId: String,
    val roomCode: String,
    val roomType: LudoRoomType,
    val status: LudoRoomStatus,
    val gameMode: LudoGameMode,
    val maxPlayers: LudoMatchCapacity,
    val hostUid: String,
    val createdAt: Long,
    val updatedAt: Long,
    val startedAt: Long? = null,
    val endedAt: Long? = null,
    val winnerUid: String? = null,
    val playTier: LudoPlayTier = LudoPlayTier.FREE_PLAY,
    val coinEntryCost: Long = 0L,
    val members: List<LudoRoomMember> = emptyList(),
    val matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, maxPlayers),
    val teamAssignments: Map<String, String> = emptyMap(),
    val winningTeamId: String? = null
) {
    val playerCount: Int get() = members.size
    val isFull: Boolean get() = members.size >= maxPlayers.playerCount
}

enum class MatchmakingPhase {
    IDLE,
    SEARCHING,
    JOINED,
    ERROR
}

data class LudoMatchmakingStatus(
    val phase: MatchmakingPhase = MatchmakingPhase.IDLE,
    val mode: LudoGameMode = LudoGameMode.CLASSIC,
    val capacity: LudoMatchCapacity = LudoMatchCapacity.FOUR_PLAYER,
    val playTier: LudoPlayTier = LudoPlayTier.FREE_PLAY,
    val message: String? = null,
    val activeRoomId: String? = null,
    val matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, capacity)
)

enum class LudoFriendRequestStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    CANCELLED
}

data class LudoFriendRequest(
    val requestId: String,
    val senderUid: String,
    val senderName: String,
    val senderPhotoUrl: String?,
    val senderPlayerId: String,
    val senderArenaLevel: Int = 1,
    val receiverUid: String,
    val status: LudoFriendRequestStatus = LudoFriendRequestStatus.PENDING,
    val createdAt: Long = 0L
)

enum class LudoInvitationStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    EXPIRED,
    CANCELLED
}

enum class LudoChatContext {
    LOBBY,
    GAME
}

enum class LudoChatMessageType {
    TEXT,
    EMOJI
}

data class LudoChatReport(
    val reportId: String,
    val roomId: String,
    val chatContext: LudoChatContext,
    val messageId: String,
    val reportedUid: String,
    val reporterUid: String,
    val reason: String,
    val messageExcerpt: String,
    val createdAt: Long
)

data class LudoFinalizedParticipantRecord(
    val uid: String,
    val playerId: String,
    val displayName: String,
    val tokenColor: LudoTokenColor,
    val teamId: String? = null,
    val finalRank: Int,
    val finishedTokens: Int = 0,
    val opponentCaptures: Int = 0,
    val safeMoves: Int = 0,
    val validMoves: Int = 0,
    val skillScore: Int = 0,
    val baseRewardCoins: Long = 0L,
    val skillBonusCoins: Long = 0L,
    val totalCoinReward: Long = 0L,
    val xpReward: Long = 0L,
    val finalWalletBalance: Long? = null,
    val rewardTransactionId: String? = null
)

data class LudoFinalizedMatchRecord(
    val matchId: String,
    val roomId: String,
    val roomType: LudoRoomType,
    val gameMode: LudoGameMode,
    val matchFormat: LudoMatchFormat,
    val participantUids: List<String>,
    val participantPlayerIds: List<String>,
    val teamAssignments: Map<String, String> = emptyMap(),
    val startedAt: Long,
    val endedAt: Long,
    val durationMillis: Long,
    val completionStatus: String,
    val winnerUid: String? = null,
    val winningTeamId: String? = null,
    val finalRankingUids: List<String> = emptyList(),
    val participants: Map<String, LudoFinalizedParticipantRecord> = emptyMap(),
    val finalizedAt: Long
)

data class LudoAdminPlayerDirectoryItem(
    val uid: String,
    val playerId: String,
    val displayName: String,
    val arenaLevel: Int,
    val arenaTitle: String,
    val xp: Long,
    val matchesPlayed: Int,
    val matchesWon: Int,
    val walletBalance: Long?,
    val totalCoinsEarned: Long,
    val totalCoinsSpent: Long,
    val recoveryBonusCount: Int,
    val zeroBalanceSince: Long?,
    val recoveryEligibleAt: Long?,
    val ownedCosmeticsCount: Int,
    val isOnline: Boolean,
    val crownClaimed: Boolean
)

data class LudoAdminMonitoringSnapshot(
    val isAuthorized: Boolean = false,
    val totalRegisteredPlayers: Int = 0,
    val activeOnlinePlayers: Int = 0,
    val totalMatchesRecorded: Int = 0,
    val completedMatchesCount: Int = 0,
    val cancelledMatchesCount: Int = 0,
    val soloMatchesCount: Int = 0,
    val teamMatchesCount: Int = 0,
    val totalCoinsDistributed: Long = 0L,
    val totalBaseRewardsDistributed: Long = 0L,
    val totalSkillBonusesDistributed: Long = 0L,
    val totalRecoveryBonusesDistributed: Long = 0L,
    val totalCoinsSpentOnCosmetics: Long = 0L,
    val activeZeroBalanceCooldownCount: Int = 0,
    val averageSkillScore: Double = 0.0,
    val averageSkillBonusCoins: Double = 0.0,
    val players: List<LudoAdminPlayerDirectoryItem> = emptyList(),
    val recentMatches: List<LudoFinalizedMatchRecord> = emptyList(),
    val recentTransactions: List<LudoCoinTransaction> = emptyList(),
    val reports: List<LudoChatReport> = emptyList(),
    val loadedAtMillis: Long = 0L
)

sealed interface LudoOperationResult<out T> {
    data class Success<T>(val data: T) : LudoOperationResult<T>
    data class Error(val message: String) : LudoOperationResult<Nothing>
}
