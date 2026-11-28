package com.example.mindarena.snakesladders.domain

import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoConnectionState

enum class SnakesLaddersCapacity(
    val playerCount: Int,
    val label: String,
    val shortLabel: String
) {
    TWO_PLAYER(2, "2 Players", "2P"),
    THREE_PLAYER(3, "3 Players", "3P"),
    FOUR_PLAYER(4, "4 Players", "4P")
}

enum class SnakesLaddersFinishRule(
    val id: String,
    val title: String,
    val description: String
) {
    EXACT_ROLL_REQUIRED(
        id = "EXACT",
        title = "Exact 100 Finish",
        description = "Must roll exact number to land on 100; overshooting stays put."
    ),
    BOUNCE_BACK(
        id = "BOUNCE",
        title = "Bounce Back 100",
        description = "Overshooting 100 bounces backward; snakes/ladders on bounced square apply."
    );

    companion object {
        fun fromId(raw: String?): SnakesLaddersFinishRule =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: EXACT_ROLL_REQUIRED
    }
}

enum class SnakesLaddersColor(
    val displayName: String,
    val primaryHex: Long
) {
    CYAN("Cyan", 0xFF00E5FF),
    GOLD("Gold", 0xFFFFD700),
    CORAL("Coral", 0xFFFF4D6D),
    EMERALD("Emerald", 0xFF22C55E)
}

enum class SnakesLaddersRoomStatus {
    WAITING,
    READY,
    STARTING,
    ACTIVE,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    val isJoinable: Boolean
        get() = this == WAITING || this == READY

    val isActivePreMatch: Boolean
        get() = this == WAITING || this == READY || this == STARTING
}

enum class SnakesLaddersRoomType {
    PUBLIC,
    PRIVATE
}

data class SnakeOrLadderLink(
    val id: String,
    val startCell: Int,
    val endCell: Int,
    val isLadder: Boolean
)

data class SnakesLaddersMember(
    val uid: String,
    val displayName: String,
    val photoUrl: String?,
    val playerId: String,
    val seatIndex: Int,
    val tokenColor: SnakesLaddersColor,
    val isHost: Boolean,
    val isReady: Boolean,
    val isOnline: Boolean,
    val connectionState: LudoConnectionState = LudoConnectionState.ONLINE
)

data class SnakesLaddersRoom(
    val roomId: String,
    val roomCode: String,
    val roomType: SnakesLaddersRoomType,
    val status: SnakesLaddersRoomStatus,
    val maxPlayers: SnakesLaddersCapacity,
    val finishRule: SnakesLaddersFinishRule,
    val hostUid: String,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val startedAt: Long? = null,
    val completedAt: Long? = null,
    val boardVersion: Int = 1,
    val members: List<SnakesLaddersMember> = emptyList()
) {
    val isFull: Boolean
        get() = members.size >= maxPlayers.playerCount
}

enum class SnakesLaddersMoveKind {
    NONE,
    NORMAL_STEP,
    LADDER_CLIMB,
    SNAKE_SLIDE,
    OVERSHOOT_STAY,
    BOUNCE_MOVE,
    VICTORY
}

data class SnakesLaddersState(
    val roomId: String,
    val boardVersion: Int = 1,
    val finishRule: SnakesLaddersFinishRule = SnakesLaddersFinishRule.EXACT_ROLL_REQUIRED,
    val turnOrderUids: List<String>,
    val seatColors: Map<String, SnakesLaddersColor>,
    val positions: Map<String, Int>,
    val currentTurnUid: String,
    val lastDiceRoll: Int? = null,
    val lastActorUid: String? = null,
    val lastFromCell: Int = 0,
    val lastLandedCell: Int = 0,
    val lastFinalCell: Int = 0,
    val lastMoveKind: SnakesLaddersMoveKind = SnakesLaddersMoveKind.NONE,
    val turnNumber: Int = 1,
    val actionSequence: Long = 0L,
    val processedActionIds: Set<String> = emptySet(),
    val status: SnakesLaddersRoomStatus = SnakesLaddersRoomStatus.ACTIVE,
    val winnerUid: String? = null,
    val placements: List<String> = emptyList(),
    val rollsByUid: Map<String, Int> = emptyMap(),
    val laddersByUid: Map<String, Int> = emptyMap(),
    val snakesByUid: Map<String, Int> = emptyMap(),
    val lastActionSummary: String = "Match started. Roll the die to advance from Square 1!",
    val turnUpdatedAt: Long = 0L
)

data class SnakesLaddersHistoryItem(
    val matchId: String,
    val roomId: String,
    val roomCode: String,
    val playerCount: Int,
    val finishRule: SnakesLaddersFinishRule,
    val placement: Int,
    val resultLabel: String,
    val winnerName: String,
    val participantNames: List<String>,
    val rollsCount: Int,
    val laddersClimbed: Int,
    val snakesSlid: Int,
    val finalCell: Int,
    val durationLabel: String,
    val dateLabel: String,
    val completedAt: Long
)

data class SnakesLaddersStats(
    val matchesPlayed: Int = 0,
    val matchesWon: Int = 0,
    val totalLaddersClimbed: Int = 0,
    val totalSnakesHit: Int = 0,
    val totalRolls: Int = 0
) {
    val winRatePercent: Int
        get() = if (matchesPlayed <= 0) 0 else ((matchesWon * 100) / matchesPlayed).coerceIn(0, 100)
}

data class SnakesLaddersPreviewConfig(
    val activeTab: LobbyEntryTab = LobbyEntryTab.ONLINE_MATCHMAKING,
    val capacity: SnakesLaddersCapacity = SnakesLaddersCapacity.TWO_PLAYER,
    val finishRule: SnakesLaddersFinishRule = SnakesLaddersFinishRule.EXACT_ROLL_REQUIRED,
    val joinCodeInput: String = ""
)
