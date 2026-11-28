package com.example.mindarena.ludo.domain.model

/**
 * Core domain models & permanent economy/identity rules for Royal Ludo Online.
 */

enum class LudoTokenColor(
    val displayName: String,
    val primaryHex: Long,
    val glowHex: Long,
    val darkTintHex: Long
) {
    BLUE("Royal Blue", 0xFF2979FF, 0xFF60A5FA, 0xFF102A5C),
    RED("Crimson Red", 0xFFFF3B45, 0xFFFF7880, 0xFF5A1419),
    GREEN("Emerald Green", 0xFF00C987, 0xFF4ADEA8, 0xFF0B4632),
    YELLOW("Imperial Gold", 0xFFFFC928, 0xFFFFE066, 0xFF574208)
}

enum class LudoGameMode(
    val id: String,
    val title: String,
    val subtitle: String,
    val tokensPerPlayer: Int,
    val fixedCoinEntryCost: Long
) {
    CLASSIC(
        id = "classic",
        title = "Classic Royal",
        subtitle = "4 Tokens • Full Tactical Match",
        tokensPerPlayer = 4,
        fixedCoinEntryCost = LudoCoinPolicyConstants.CLASSIC_ENTRY_COST
    ),
    QUICK(
        id = "quick",
        title = "Quick Blitz",
        subtitle = "1 Token • Fast 5-Min Duel",
        tokensPerPlayer = 1,
        fixedCoinEntryCost = LudoCoinPolicyConstants.QUICK_ENTRY_COST
    )
}

enum class LudoMatchCapacity(
    val playerCount: Int,
    val label: String,
    val shortLabel: String
) {
    TWO_PLAYER(2, "2 Players (1v1 Duel)", "2P"),
    FOUR_PLAYER(4, "4 Players (Royal Table)", "4P")
}

enum class LudoMatchFormat(
    val id: String,
    val label: String,
    val shortLabel: String,
    val capacity: LudoMatchCapacity,
    val isTeamFormat: Boolean,
    val isSoloFormat: Boolean
) {
    SOLO_2P(
        id = "SOLO_2P",
        label = "2P Solo Duel",
        shortLabel = "2P Solo",
        capacity = LudoMatchCapacity.TWO_PLAYER,
        isTeamFormat = false,
        isSoloFormat = true
    ),
    SOLO_4P(
        id = "SOLO_4P",
        label = "4P Solo Table",
        shortLabel = "4P Solo",
        capacity = LudoMatchCapacity.FOUR_PLAYER,
        isTeamFormat = false,
        isSoloFormat = true
    ),
    TEAM_1V1(
        id = "TEAM_1V1",
        label = "1v1 Team Match",
        shortLabel = "1v1 Team",
        capacity = LudoMatchCapacity.TWO_PLAYER,
        isTeamFormat = true,
        isSoloFormat = false
    ),
    TEAM_2V2(
        id = "TEAM_2V2",
        label = "2v2 Team Match",
        shortLabel = "2v2 Team",
        capacity = LudoMatchCapacity.FOUR_PLAYER,
        isTeamFormat = true,
        isSoloFormat = false
    );

    companion object {
        const val TEAM_ALPHA = "TEAM_ALPHA"
        const val TEAM_BETA = "TEAM_BETA"

        fun fromRawOrCapacity(raw: String?, capacity: LudoMatchCapacity): LudoMatchFormat {
            val matched = entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) }
            if (matched != null) return matched
            return when (capacity) {
                LudoMatchCapacity.TWO_PLAYER -> SOLO_2P
                LudoMatchCapacity.FOUR_PLAYER -> SOLO_4P
            }
        }

        fun defaultTeamIdForSeatColor(format: LudoMatchFormat, color: LudoTokenColor, seatIndex: Int): String? {
            if (!format.isTeamFormat) return null
            return when (format) {
                TEAM_1V1 -> if (seatIndex % 2 == 0) TEAM_ALPHA else TEAM_BETA
                TEAM_2V2 -> when (color) {
                    // Diagonally opposite Ludo board partners team up!
                    LudoTokenColor.RED, LudoTokenColor.YELLOW -> TEAM_ALPHA
                    LudoTokenColor.GREEN, LudoTokenColor.BLUE -> TEAM_BETA
                }
                else -> null
            }
        }

        fun teamDisplayName(teamId: String?): String = when (teamId) {
            TEAM_ALPHA -> "Team Alpha (Crimson & Gold)"
            TEAM_BETA -> "Team Beta (Emerald & Cobalt)"
            else -> "Solo"
        }
    }
}

enum class LudoPlayTier(
    val label: String,
    val description: String
) {
    FREE_PLAY(
        label = "Free Entry",
        description = "0 Coins required • All Solo & Team matches are 100% free to play"
    ),
    COIN_PLAY(
        label = "Royal Rewards",
        description = "0 Coins entry fee • Earn Royal Gold Coins & Skill Bonus on wins"
    )
}

enum class LudoRegistrationStatus {
    UNAUTHENTICATED,
    PENDING_PART2_REGISTRATION,
    REGISTERED
}

data class LudoPlayerId(
    val rawCode: String?,
    val status: LudoRegistrationStatus
) {
    val isRegistered: Boolean
        get() = status == LudoRegistrationStatus.REGISTERED && isValidFormat(rawCode)

    val displayCode: String
        get() = when {
            isRegistered -> rawCode!!
            status == LudoRegistrationStatus.PENDING_PART2_REGISTRATION -> "KSH-•••••• (Pending)"
            else -> "Sign in to register"
        }

    companion object {
        private val KSH_ID_REGEX = Regex("^KSH-\\d{6}$")

        fun isValidFormat(candidate: String?): Boolean {
            if (candidate.isNullOrBlank()) return false
            return KSH_ID_REGEX.matches(candidate.trim().uppercase())
        }
    }
}

data class LudoPlayerStatistics(
    val matchesPlayed: Int = 0,
    val matchesWon: Int = 0,
    val matchesLost: Int = 0,
    val matchesDrawn: Int = 0,
    val completedMatches: Int = matchesPlayed,
    val cancelledMatches: Int = 0,
    val abandonedMatches: Int = 0,
    val soloMatches: Int = 0,
    val soloWins: Int = 0,
    val teamMatches: Int = 0,
    val teamWins: Int = 0,
    val currentWinStreak: Int = 0,
    val bestWinStreak: Int = 0,
    val highestRank: Int? = null,
    val totalTokensFinished: Int = 0,
    val totalCaptures: Int = 0,
    val totalCoinsEarned: Long = 0L,
    val totalCoinsSpent: Long = 0L,
    val recoveryBonusesReceived: Int = 0,
    val baseRewardsReceived: Long = 0L,
    val skillBonusesReceived: Long = 0L,
    val cosmeticPurchasesCount: Int = 0,
    val highestLevel: Int = 1,
    val unlockedBadges: List<String> = emptyList(),
    val unlockedTitles: List<String> = emptyList()
) {
    val winRatePercent: Int
        get() = if (matchesPlayed <= 0) 0 else ((matchesWon * 100f) / matchesPlayed).toInt().coerceIn(0, 100)
}

data class LudoProfile(
    val uid: String?,
    val displayName: String,
    val photoUrl: String?,
    val authProviderLabel: String,
    val playerId: LudoPlayerId,
    val arenaRank: Int?,
    val arenaLevel: Int,
    val arenaTitle: String,
    val xp: Long,
    val levelFloorXp: Long,
    val nextLevelXp: Long,
    val xpProgressRatio: Float,
    val statistics: LudoPlayerStatistics,
    val isOnline: Boolean,
    val isAuthenticated: Boolean,
    val equippedFrameId: String? = null,
    val equippedTitle: String? = null,
    val equippedBadgeId: String? = null,
    val equippedProfileEffectId: String? = null,
    val royalCrownUnlocked: Boolean = false,
    val royalCrownClaimed: Boolean = false,
    val streakDays: Int = 0
)

/**
 * Permanent virtual currency rules for Royal Gold Coins.
 * Strictly non-purchasable (no IAP), non-transferable, ad-free, and 0-coin match entry.
 */
object LudoCoinPolicyConstants {
    const val CURRENCY_DISPLAY_NAME = "ROYAL GOLD COINS"
    const val INITIAL_WELCOME_COINS = 1_000L
    const val ZERO_BALANCE_REPLENISH_COINS = 500L
    const val REPLENISH_COOLDOWN_HOURS = 72L
    const val REPLENISH_COOLDOWN_MILLIS = REPLENISH_COOLDOWN_HOURS * 3_600_000L
    // Conflict Resolution Section 5: ALL matches are 100% free to enter (0 Coins).
    const val CLASSIC_ENTRY_COST = 0L
    const val QUICK_ENTRY_COST = 0L
    const val ALLOW_MATCH_ENTRY_FEES = false
    const val ALLOW_IN_APP_PURCHASE = false
    const val ALLOW_PEER_TRANSFERS = false
    const val ALLOW_REWARDED_ADS_FOR_COINS = false
    const val ALLOW_REAL_MONEY_PRIZES = false
}

enum class LudoCoinWalletStatus {
    PENDING_PART3_SYNC,
    ACTIVE_BALANCE,
    ZERO_BALANCE_COOLDOWN,
    ELIGIBLE_FOR_REPLENISH,
    UNAUTHENTICATED
}

enum class LudoCoinTransactionType(val label: String) {
    FIRST_TIME_BONUS("Welcome Bonus"),
    REPLENISHMENT("72h Recovery Bonus"),
    MATCH_ENTRY_DEBIT("Legacy Match Entry"),
    COSMETIC_PURCHASE("Cosmetic Purchase"),
    MATCH_BASE_REWARD("Match Reward"),
    SKILL_BONUS("Skill Bonus")
}

data class LudoCoinTransaction(
    val id: String,
    val title: String,
    val amountDelta: Long,
    val timestampLabel: String,
    val playTierLabel: String,
    val note: String,
    val type: LudoCoinTransactionType = LudoCoinTransactionType.FIRST_TIME_BONUS,
    val balanceBefore: Long = 0L,
    val balanceAfter: Long = 0L,
    val roomId: String? = null,
    val createdAt: Long = 0L,
    val idempotencyKey: String = id,
    val cosmeticId: String? = null
)

data class LudoCoinWallet(
    val balance: Long?,
    val status: LudoCoinWalletStatus,
    val initialGrantClaimed: Boolean?,
    val cooldownRemainingMillis: Long,
    val transactions: List<LudoCoinTransaction> = emptyList(),
    val zeroBalanceSinceMillis: Long? = null,
    val replenishmentEligibleAtMillis: Long? = null,
    val lastReplenishmentAtMillis: Long? = null,
    val totalCoinsEarned: Long = 0L,
    val totalCoinsSpent: Long = 0L,
    val recoveryBonusCount: Int = 0,
    val lastRecoveryCycleId: String? = null
) {
    @Suppress("UNUSED_PARAMETER")
    fun canJoinCoinPlay(mode: LudoGameMode): Boolean {
        // Section 5: All matches require 0 coins even when balance == 0.
        return true
    }

    fun canAffordCoins(cost: Long): Boolean {
        val currentBalance = balance ?: return false
        return currentBalance >= cost.coerceAtLeast(0L)
    }

    fun formatCooldownRemaining(): String {
        if (cooldownRemainingMillis <= 0L) return "Ready on next entry"
        val totalSeconds = cooldownRemainingMillis / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "${hours}h ${minutes}m remaining"
        } else {
            "${minutes}m ${seconds}s remaining"
        }
    }
}

enum class LudoCosmeticCategory(
    val id: String,
    val title: String,
    val shortTitle: String
) {
    BOARD_SKIN("BOARD_SKIN", "Board Skins", "Boards"),
    DICE_SKIN("DICE_SKIN", "Dice Skins", "Dice"),
    TOKEN_SKIN("TOKEN_SKIN", "Token Skins", "Tokens"),
    PROFILE_CUSTOMIZATION("PROFILE_CUSTOMIZATION", "Profile Customization", "Profile"),
    ROOM_CUSTOMIZATION("ROOM_CUSTOMIZATION", "Room Customization", "Rooms"),
    CELEBRATION_EFFECT("CELEBRATION_EFFECT", "Celebration Effects", "Victory")
}

enum class LudoProfileCosmeticSlot {
    NONE,
    FRAME,
    TITLE,
    BADGE,
    EFFECT
}

data class LudoCosmeticItem(
    val cosmeticId: String,
    val name: String,
    val description: String,
    val category: LudoCosmeticCategory,
    val profileSlot: LudoProfileCosmeticSlot = LudoProfileCosmeticSlot.NONE,
    val priceCoins: Long,
    val primaryHex: Long,
    val secondaryHex: Long,
    val isDefaultFree: Boolean = false,
    val requiredArenaLevel: Int = 1,
    val badgeLabel: String? = null
)

data class LudoOwnedCosmeticRecord(
    val cosmeticId: String,
    val uid: String,
    val category: LudoCosmeticCategory,
    val pricePaid: Long,
    val purchasedAt: Long,
    val transactionId: String,
    val source: String = "STORE"
)

data class LudoPlayerCosmeticsState(
    val ownedIds: Set<String> = emptySet(),
    val equippedBoardSkinId: String = "board_classic_royal",
    val equippedDiceSkinId: String = "dice_classic_ivory",
    val equippedTokenSkinId: String = "token_classic_gem",
    val equippedProfileFrameId: String? = null,
    val equippedProfileTitleId: String? = null,
    val equippedProfileBadgeId: String? = null,
    val equippedProfileEffectId: String? = null,
    val equippedRoomThemeId: String = "room_default_arena",
    val equippedCelebrationEffectId: String = "celebration_classic_confetti"
) {
    fun isOwned(cosmeticId: String, catalogItem: LudoCosmeticItem? = null): Boolean {
        return (catalogItem?.isDefaultFree == true && catalogItem.requiredArenaLevel <= 1) || cosmeticId in ownedIds
    }

    fun isEquipped(item: LudoCosmeticItem): Boolean = when (item.category) {
        LudoCosmeticCategory.BOARD_SKIN -> equippedBoardSkinId == item.cosmeticId
        LudoCosmeticCategory.DICE_SKIN -> equippedDiceSkinId == item.cosmeticId
        LudoCosmeticCategory.TOKEN_SKIN -> equippedTokenSkinId == item.cosmeticId
        LudoCosmeticCategory.ROOM_CUSTOMIZATION -> equippedRoomThemeId == item.cosmeticId
        LudoCosmeticCategory.CELEBRATION_EFFECT -> equippedCelebrationEffectId == item.cosmeticId
        LudoCosmeticCategory.PROFILE_CUSTOMIZATION -> when (item.profileSlot) {
            LudoProfileCosmeticSlot.FRAME -> equippedProfileFrameId == item.cosmeticId
            LudoProfileCosmeticSlot.TITLE -> equippedProfileTitleId == item.cosmeticId
            LudoProfileCosmeticSlot.BADGE -> equippedProfileBadgeId == item.cosmeticId
            LudoProfileCosmeticSlot.EFFECT -> equippedProfileEffectId == item.cosmeticId
            LudoProfileCosmeticSlot.NONE -> false
        }
    }
}

data class LudoRoyalCrownState(
    val uid: String = "",
    val currentAppStreakDays: Int = 0,
    val requiredStreakDays: Int = 7,
    val crownEligible: Boolean = false,
    val crownUnlockedAt: Long? = null,
    val crownClaimed: Boolean = false,
    val crownClaimedAt: Long? = null,
    val crownRewardId: String? = null
)

data class LudoPlayer(
    val slotIndex: Int,
    val uid: String?,
    val displayName: String,
    val photoUrl: String?,
    val playerIdLabel: String,
    val tokenColor: LudoTokenColor,
    val isHost: Boolean,
    val isOnline: Boolean,
    val isReady: Boolean,
    val isEmptySlot: Boolean,
    val teamId: String? = null
)

enum class LobbyEntryTab(val title: String) {
    ONLINE_MATCHMAKING("Online Match"),
    PRIVATE_ROOM("Private Room"),
    JOIN_ROOM("Join Room")
}

data class LudoRoomPreview(
    val roomCode: String?,
    val activeTab: LobbyEntryTab = LobbyEntryTab.ONLINE_MATCHMAKING,
    val mode: LudoGameMode = LudoGameMode.CLASSIC,
    val capacity: LudoMatchCapacity = LudoMatchCapacity.FOUR_PLAYER,
    val matchFormat: LudoMatchFormat = LudoMatchFormat.SOLO_4P,
    val playTier: LudoPlayTier = LudoPlayTier.FREE_PLAY,
    val selectedHostColor: LudoTokenColor = LudoTokenColor.BLUE,
    val joinCodeInput: String = "",
    val hostIsReady: Boolean = false,
    val slots: List<LudoPlayer> = emptyList(),
    val isPart2BackendLive: Boolean = true
)

data class LudoFriend(
    val uid: String,
    val displayName: String,
    val photoUrl: String?,
    val playerId: String,
    val arenaLevel: Int,
    val isOnline: Boolean,
    val isPendingIncomingRequest: Boolean = false
)

data class LudoInvitation(
    val invitationId: String,
    val senderUid: String,
    val senderName: String,
    val senderPhotoUrl: String?,
    val senderPlayerId: String,
    val mode: LudoGameMode,
    val capacity: LudoMatchCapacity,
    val playTier: LudoPlayTier,
    val roomCode: String,
    val isUiPreviewOnly: Boolean = false,
    val roomId: String = "",
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L,
    val statusName: String = "PENDING",
    val matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, capacity),
    val gameSuite: String = "ROYAL_LUDO",
    val gameVariantLabel: String = ""
)

data class LudoChatMessage(
    val id: String,
    val senderUid: String,
    val senderName: String,
    val senderPhotoUrl: String?,
    val messageText: String,
    val timestampLabel: String,
    val isSelf: Boolean,
    val senderPlayerId: String = "",
    val messageTypeName: String = "TEXT",
    val createdAt: Long = 0L
)

data class LudoMatchHistoryItem(
    val matchId: String,
    val mode: LudoGameMode,
    val playTier: LudoPlayTier,
    val placement: Int,
    val playerCount: Int,
    val xpEarned: Long,
    val coinDelta: Long,
    val durationLabel: String,
    val dateLabel: String,
    val roomId: String = "",
    val opponentNames: List<String> = emptyList(),
    val playerColors: List<LudoTokenColor> = emptyList(),
    val resultLabel: String = if (placement == 1) "WIN" else "LOSS",
    val coinEntryCost: Long = 0L,
    val completedAt: Long = 0L,
    val matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, if (playerCount <= 2) LudoMatchCapacity.TWO_PLAYER else LudoMatchCapacity.FOUR_PLAYER),
    val completionStatus: String = "COMPLETED",
    val baseRewardCoins: Long = 0L,
    val skillScore: Int = 0,
    val skillBonusCoins: Long = 0L,
    val totalCoinsAwarded: Long = coinDelta.coerceAtLeast(0L),
    val rewardTransactionId: String? = null,
    val teamLabel: String? = null,
    val isTeamWin: Boolean = false
)

data class LudoMatchStanding(
    val placement: Int,
    val displayName: String,
    val photoUrl: String?,
    val playerIdLabel: String,
    val tokenColor: LudoTokenColor,
    val xpEarned: Long,
    val coinDelta: Long,
    val isLocalPlayer: Boolean,
    val uid: String = "",
    val teamId: String? = null,
    val baseRewardCoins: Long = 0L,
    val skillScore: Int = 0,
    val skillBonusCoins: Long = 0L,
    val totalCoinsAwarded: Long = coinDelta.coerceAtLeast(0L),
    val finishedTokensCount: Int = 0,
    val capturesCount: Int = 0
)

data class LudoMatchResult(
    val winnerName: String,
    val winnerPhotoUrl: String?,
    val winnerTokenColor: LudoTokenColor,
    val mode: LudoGameMode,
    val playTier: LudoPlayTier,
    val durationLabel: String,
    val standings: List<LudoMatchStanding>,
    val isUiPreviewTemplate: Boolean = false,
    val roomId: String = "",
    val xpEarnedForSelf: Long = 0L,
    val didLevelUp: Boolean = false,
    val previousArenaLevel: Int = 1,
    val newArenaLevel: Int = 1,
    val updatedArenaXp: Long = 0L,
    val updatedCoinBalance: Long? = null,
    val coinEntryCost: Long = 0L,
    val isDraw: Boolean = false,
    val matchId: String = roomId,
    val matchFormat: LudoMatchFormat = LudoMatchFormat.SOLO_4P,
    val winningTeamLabel: String? = null,
    val baseRewardCoinsForSelf: Long = 0L,
    val skillScoreForSelf: Int = 0,
    val skillBonusCoinsForSelf: Long = 0L,
    val totalCoinsAwardedForSelf: Long = 0L,
    val rewardTransactionId: String? = null,
    val updatedStats: LudoPlayerStatistics? = null
)

data class LudoRuleSection(
    val id: String,
    val title: String,
    val badge: String,
    val summary: String,
    val bulletPoints: List<String>
)

data class LudoSettingsState(
    val boardSoundEnabled: Boolean = true,
    val diceHapticsEnabled: Boolean = true,
    val showTurnTimerIndicator: Boolean = true,
    val quickEmojisEnabled: Boolean = true,
    val preferredTokenColor: LudoTokenColor = LudoTokenColor.BLUE
)

enum class LudoLeaderboardCategory(val label: String) {
    XP("XP"),
    LEVEL("Level"),
    SOLO_WINS("Solo Wins"),
    TEAM_WINS("Team Wins"),
    BEST_WIN_STREAK("Best Streak")
}

data class LudoLeaderboardPreviewEntry(
    val uid: String,
    val rank: Int,
    val displayName: String,
    val photoUrl: String?,
    val level: Int,
    val xp: Long,
    val isOnline: Boolean,
    val isCurrentUser: Boolean,
    val playerId: String = "",
    val matchesWon: Int = 0,
    val matchesPlayed: Int = 0,
    val winRatePercent: Int = 0,
    val soloWins: Int = 0,
    val teamWins: Int = 0,
    val bestWinStreak: Int = 0,
    val equippedBadgeId: String? = null,
    val equippedFrameId: String? = null,
    val equippedTitle: String? = null
)

sealed interface LudoDataState<out T> {
    data object Loading : LudoDataState<Nothing>
    data class Ready<T>(val data: T) : LudoDataState<T>
    data class Unavailable(val reason: String) : LudoDataState<Nothing>
}
