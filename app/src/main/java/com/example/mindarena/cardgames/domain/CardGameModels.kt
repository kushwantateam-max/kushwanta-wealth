package com.example.mindarena.cardgames.domain

import com.example.mindarena.ludo.domain.model.LobbyEntryTab
import com.example.mindarena.ludo.domain.model.LudoConnectionState

object CardGamesPolicy {
    const val ALLOW_BETTING = false
    const val ALLOW_ENTRY_FEE = false
    const val ALLOW_COIN_WAGERS = false
    const val ALLOW_ADS = false
}

enum class CardGameType(
    val id: String,
    val title: String,
    val subtitle: String,
    val minPlayers: Int,
    val maxPlayers: Int,
    val badge: String
) {
    GO_FISH(
        id = "GO_FISH",
        title = "Go Fish",
        subtitle = "Ask opponents for ranks & collect 4-of-a-kind books",
        minPlayers = 2,
        maxPlayers = 4,
        badge = "2–4 PLAYERS"
    ),
    CRAZY_EIGHT(
        id = "CRAZY_EIGHT",
        title = "Crazy Eights",
        subtitle = "Match suit or rank; 8s are wild suit-changers!",
        minPlayers = 2,
        maxPlayers = 4,
        badge = "2–4 PLAYERS"
    ),
    MEMORY_MATCH(
        id = "MEMORY_MATCH",
        title = "Memory Match Cards",
        subtitle = "2-player 4x4 card pair flip duel synced live",
        minPlayers = 2,
        maxPlayers = 2,
        badge = "2 PLAYERS"
    );

    companion object {
        fun fromId(raw: String?): CardGameType =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: GO_FISH
    }
}

enum class CardSuit(val symbol: String, val label: String, val isRed: Boolean) {
    SPADES("♠", "Spades", false),
    HEARTS("♥", "Hearts", true),
    DIAMONDS("♦", "Diamonds", true),
    CLUBS("♣", "Clubs", false);

    companion object {
        fun fromName(raw: String?): CardSuit =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SPADES
    }
}

enum class CardRank(val shortLabel: String, val displayName: String, val orderValue: Int) {
    ACE("A", "Ace", 1),
    TWO("2", "2", 2),
    THREE("3", "3", 3),
    FOUR("4", "4", 4),
    FIVE("5", "5", 5),
    SIX("6", "6", 6),
    SEVEN("7", "7", 7),
    EIGHT("8", "8", 8),
    NINE("9", "9", 9),
    TEN("10", "10", 10),
    JACK("J", "Jack", 11),
    QUEEN("Q", "Queen", 12),
    KING("K", "King", 13);

    companion object {
        fun fromName(raw: String?): CardRank? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) || it.shortLabel.equals(raw, ignoreCase = true) }
    }
}

data class PlayingCard(
    val suit: CardSuit,
    val rank: CardRank
) {
    val cardId: String get() = "${rank.name}_${suit.name}"
    val shortText: String get() = "${rank.shortLabel}${suit.symbol}"

    companion object {
        fun fromId(id: String): PlayingCard? {
            val parts = id.split("_")
            if (parts.size != 2) return null
            val rank = CardRank.fromName(parts[0]) ?: return null
            val suit = CardSuit.entries.firstOrNull { it.name == parts[1] } ?: return null
            return PlayingCard(suit = suit, rank = rank)
        }
    }
}

enum class CardRoomStatus {
    WAITING,
    READY,
    ACTIVE,
    COMPLETED,
    CANCELLED;

    val isJoinable: Boolean get() = this == WAITING || this == READY
    val isActivePreMatch: Boolean get() = this == WAITING || this == READY
}

enum class CardRoomType { PUBLIC, PRIVATE }

data class CardRoomMember(
    val uid: String,
    val displayName: String,
    val photoUrl: String?,
    val playerId: String,
    val seatIndex: Int,
    val isHost: Boolean,
    val isReady: Boolean,
    val isOnline: Boolean,
    val connectionState: LudoConnectionState = LudoConnectionState.ONLINE
)

data class CardRoom(
    val roomId: String,
    val roomCode: String,
    val roomType: CardRoomType,
    val gameType: CardGameType,
    val status: CardRoomStatus,
    val maxPlayers: Int,
    val queenSkipsTurn: Boolean = false,
    val hostUid: String,
    val createdAt: Long = 0L,
    val startedAt: Long? = null,
    val completedAt: Long? = null,
    val members: List<CardRoomMember> = emptyList()
) {
    val isFull: Boolean get() = members.size >= maxPlayers
}

data class GoFishPendingAsk(
    val requestId: String,
    val askerUid: String,
    val targetUid: String,
    val requestedRank: CardRank,
    val createdAt: Long = 0L
)

data class GoFishCardTransfer(
    val transferId: String,
    val recipientUid: String,
    val cardIds: List<String>
)

data class MemoryMatchSlot(
    val index: Int,
    val card: PlayingCard,
    val isFaceUp: Boolean = false,
    val isMatched: Boolean = false,
    val matchedByUid: String? = null
)

data class CardTableState(
    val roomId: String,
    val gameType: CardGameType,
    val turnOrderUids: List<String>,
    val currentTurnUid: String,
    val handCounts: Map<String, Int> = emptyMap(),
    val stockCount: Int = 0,
    val discardPileIds: List<String> = emptyList(),
    val activeSuit: CardSuit = CardSuit.SPADES,
    val queenSkipsTurn: Boolean = false,
    val completedBooksByUid: Map<String, List<String>> = emptyMap(),
    val pendingGoFishAsk: GoFishPendingAsk? = null,
    val pendingTransfer: GoFishCardTransfer? = null,
    val memorySlots: List<MemoryMatchSlot> = emptyList(),
    val memoryScores: Map<String, Int> = emptyMap(),
    val firstPickIndex: Int? = null,
    val secondPickIndex: Int? = null,
    val awaitingMismatchReset: Boolean = false,
    val actionSequence: Long = 0L,
    val status: CardRoomStatus = CardRoomStatus.ACTIVE,
    val winnerUid: String? = null,
    val isTie: Boolean = false,
    val placements: List<String> = emptyList(),
    val lastActionSummary: String = "Match ready!",
    val turnUpdatedAt: Long = 0L
) {
    val topDiscardCard: PlayingCard?
        get() = discardPileIds.lastOrNull()?.let { PlayingCard.fromId(it) }
}

data class CardMatchHistoryItem(
    val matchId: String,
    val roomId: String,
    val roomCode: String,
    val gameType: CardGameType,
    val playerCount: Int,
    val placement: Int,
    val resultLabel: String,
    val winnerName: String,
    val scoreSummary: String,
    val durationLabel: String,
    val dateLabel: String,
    val completedAt: Long
)

data class CardGameStats(
    val gameType: CardGameType,
    val matchesPlayed: Int = 0,
    val matchesWon: Int = 0,
    val totalBooksOrPairs: Int = 0
) {
    val winRatePercent: Int
        get() = if (matchesPlayed <= 0) 0 else ((matchesWon * 100) / matchesPlayed).coerceIn(0, 100)
}

data class CardLobbyConfig(
    val selectedGameType: CardGameType = CardGameType.GO_FISH,
    val activeTab: LobbyEntryTab = LobbyEntryTab.ONLINE_MATCHMAKING,
    val maxPlayers: Int = 2,
    val queenSkipsTurn: Boolean = false,
    val joinCodeInput: String = ""
)
