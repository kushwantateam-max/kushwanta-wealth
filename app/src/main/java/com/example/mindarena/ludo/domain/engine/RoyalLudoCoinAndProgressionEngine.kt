package com.example.mindarena.ludo.domain.engine

import com.example.mindarena.ludo.domain.model.LudoCoinPolicyConstants
import com.example.mindarena.ludo.domain.model.LudoCoinTransaction
import com.example.mindarena.ludo.domain.model.LudoCoinTransactionType
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoCoinWalletStatus
import com.example.mindarena.ludo.domain.model.LudoCosmeticItem
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Deterministic clock abstraction so both Firebase repositories and 72-hour
 * replenishment unit tests evaluate exact timestamps without real-time waiting.
 */
interface RoyalLudoClock {
    fun nowMillis(): Long
}

object SystemRoyalLudoClock : RoyalLudoClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}

/**
 * Centralized Royal Ludo coin configuration referencing Part 1 policy constants.
 * Conflict Resolution Section 5: ALL matches are 100% free to enter (0 Coins).
 * Coins are earned from Welcome Bonus (1,000), 72h Zero-Balance Recovery (500),
 * and System-Funded Match/Skill Rewards, and spent ONLY in the Cosmetic Store.
 */
object RoyalLudoCoinConfig {
    const val INITIAL_WELCOME_COINS: Long = LudoCoinPolicyConstants.INITIAL_WELCOME_COINS
    const val REPLENISH_COINS: Long = LudoCoinPolicyConstants.ZERO_BALANCE_REPLENISH_COINS
    const val REPLENISH_COOLDOWN_HOURS: Long = LudoCoinPolicyConstants.REPLENISH_COOLDOWN_HOURS
    const val REPLENISH_COOLDOWN_MILLIS: Long = LudoCoinPolicyConstants.REPLENISH_COOLDOWN_MILLIS
    const val CLASSIC_ENTRY_COST: Long = LudoCoinPolicyConstants.CLASSIC_ENTRY_COST
    const val QUICK_ENTRY_COST: Long = LudoCoinPolicyConstants.QUICK_ENTRY_COST
    const val ALLOW_WINNER_PAYOUTS: Boolean = true
    const val ALLOW_MATCH_ENTRY_FEES: Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun coinEntryCost(mode: LudoGameMode): Long = 0L

    @Suppress("UNUSED_PARAMETER")
    fun isCoinPlayConfigured(mode: LudoGameMode): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun entryCostForRoom(mode: LudoGameMode, playTier: LudoPlayTier): Long = 0L
}

data class PersistedCoinWalletRecord(
    val uid: String,
    val balance: Long,
    val firstBonusClaimed: Boolean,
    val firstBonusGrantedAt: Long?,
    val zeroBalanceSince: Long?,
    val replenishmentEligibleAt: Long?,
    val lastReplenishmentAt: Long?,
    val lastTransactionId: String?,
    val walletCreatedAt: Long,
    val updatedAt: Long,
    val totalCoinsEarned: Long = if (firstBonusClaimed) RoyalLudoCoinConfig.INITIAL_WELCOME_COINS else 0L,
    val totalCoinsSpent: Long = 0L,
    val recoveryBonusCount: Int = 0,
    val lastRecoveryCycleId: String? = null,
    val recoveryBonusEligible: Boolean = false
)

data class PersistedCoinTransactionRecord(
    val transactionId: String,
    val uid: String,
    val type: LudoCoinTransactionType,
    val amount: Long,
    val balanceBefore: Long,
    val balanceAfter: Long,
    val reason: String,
    val roomId: String? = null,
    val createdAt: Long,
    val idempotencyKey: String,
    val cosmeticId: String? = null
) {
    fun toDomain(): LudoCoinTransaction {
        val label = if (createdAt > 0L) {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(createdAt))
        } else {
            "Verified"
        }
        return LudoCoinTransaction(
            id = transactionId,
            title = when (type) {
                LudoCoinTransactionType.FIRST_TIME_BONUS -> "First-Time Welcome Bonus"
                LudoCoinTransactionType.REPLENISHMENT -> "72h Zero-Balance Recovery Bonus"
                LudoCoinTransactionType.MATCH_ENTRY_DEBIT -> "Legacy Coin Match Entry"
                LudoCoinTransactionType.COSMETIC_PURCHASE -> "Cosmetic Store Purchase"
                LudoCoinTransactionType.MATCH_BASE_REWARD -> "Match Placement Reward"
                LudoCoinTransactionType.SKILL_BONUS -> "Validated Skill Bonus"
            },
            amountDelta = amount,
            timestampLabel = label,
            playTierLabel = when (type) {
                LudoCoinTransactionType.MATCH_ENTRY_DEBIT -> "Legacy Entry"
                LudoCoinTransactionType.COSMETIC_PURCHASE -> "Cosmetic Store"
                LudoCoinTransactionType.MATCH_BASE_REWARD,
                LudoCoinTransactionType.SKILL_BONUS -> "System Match Reward"
                else -> "Royal Gold Credit"
            },
            note = reason,
            type = type,
            balanceBefore = balanceBefore,
            balanceAfter = balanceAfter,
            roomId = roomId,
            createdAt = createdAt,
            idempotencyKey = idempotencyKey,
            cosmeticId = cosmeticId
        )
    }
}

data class CoinSyncMutationResult(
    val wallet: PersistedCoinWalletRecord,
    val newTransaction: PersistedCoinTransactionRecord? = null,
    val grantedWelcomeBonus: Boolean = false,
    val grantedReplenishment: Boolean = false
)

sealed interface CoinDebitMutationResult {
    data class Applied(
        val wallet: PersistedCoinWalletRecord,
        val transaction: PersistedCoinTransactionRecord?,
        val alreadyProcessed: Boolean = false
    ) : CoinDebitMutationResult

    data class Rejected(
        val reason: String
    ) : CoinDebitMutationResult
}

sealed interface CosmeticPurchaseMutationResult {
    data class Applied(
        val wallet: PersistedCoinWalletRecord,
        val transaction: PersistedCoinTransactionRecord?,
        val alreadyOwned: Boolean = false
    ) : CosmeticPurchaseMutationResult

    data class Rejected(
        val reason: String
    ) : CosmeticPurchaseMutationResult
}

data class MatchRewardCreditMutationResult(
    val wallet: PersistedCoinWalletRecord,
    val transactions: List<PersistedCoinTransactionRecord>,
    val totalCredited: Long,
    val primaryTransactionId: String?,
    val alreadyProcessed: Boolean
)

/**
 * Pure deterministic state machine governing Royal Gold Coin wallet initialization,
 * 72-hour zero-balance cooldown & 500-coin recovery bonus, idempotent cosmetic purchases,
 * and idempotent system-funded match + skill rewards.
 */
object RoyalLudoCoinEngine {

    fun welcomeIdempotencyKey(uid: String): String = "welcome_$uid"

    fun replenishmentIdempotencyKey(uid: String, zeroBalanceSince: Long): String =
        "replenish_${uid}_$zeroBalanceSince"

    fun recoveryCycleId(zeroBalanceSince: Long): String = "cycle_$zeroBalanceSince"

    fun matchEntryIdempotencyKey(roomId: String, uid: String): String =
        "entry_${roomId}_$uid"

    fun cosmeticPurchaseIdempotencyKey(cosmeticId: String, uid: String): String =
        "cosmetic_${cosmeticId}_$uid"

    fun matchBaseRewardIdempotencyKey(matchId: String, uid: String): String =
        "match_base_${matchId}_$uid"

    fun skillBonusIdempotencyKey(matchId: String, uid: String): String =
        "match_skill_${matchId}_$uid"

    fun syncOnEntry(
        existing: PersistedCoinWalletRecord?,
        uid: String,
        nowMillis: Long,
        existingIdempotencyKeys: Set<String> = emptySet()
    ): CoinSyncMutationResult {
        require(uid.isNotBlank()) { "Authenticated UID required for wallet sync." }

        // 1. First-time wallet creation -> exactly 1,000 ROYAL GOLD COINS once per UID
        if (existing == null || !existing.firstBonusClaimed) {
            val welcomeKey = welcomeIdempotencyKey(uid)
            val alreadyGrantedViaLedger = welcomeKey in existingIdempotencyKeys
            if (existing != null && alreadyGrantedViaLedger) {
                val repaired = existing.copy(
                    firstBonusClaimed = true,
                    firstBonusGrantedAt = existing.firstBonusGrantedAt ?: nowMillis,
                    updatedAt = nowMillis
                )
                return CoinSyncMutationResult(wallet = repaired)
            }
            val startBalance = (existing?.balance ?: 0L).coerceAtLeast(0L)
            val newBalance = startBalance + RoyalLudoCoinConfig.INITIAL_WELCOME_COINS
            val tx = PersistedCoinTransactionRecord(
                transactionId = welcomeKey,
                uid = uid,
                type = LudoCoinTransactionType.FIRST_TIME_BONUS,
                amount = RoyalLudoCoinConfig.INITIAL_WELCOME_COINS,
                balanceBefore = startBalance,
                balanceAfter = newBalance,
                reason = "Welcome to Royal Ludo! Initial 1,000 Royal Gold Coins grant.",
                roomId = null,
                createdAt = nowMillis,
                idempotencyKey = welcomeKey
            )
            val createdWallet = PersistedCoinWalletRecord(
                uid = uid,
                balance = newBalance,
                firstBonusClaimed = true,
                firstBonusGrantedAt = nowMillis,
                zeroBalanceSince = null,
                replenishmentEligibleAt = null,
                lastReplenishmentAt = existing?.lastReplenishmentAt,
                lastTransactionId = tx.transactionId,
                walletCreatedAt = existing?.walletCreatedAt ?: nowMillis,
                updatedAt = nowMillis,
                totalCoinsEarned = (existing?.totalCoinsEarned ?: 0L) + RoyalLudoCoinConfig.INITIAL_WELCOME_COINS,
                totalCoinsSpent = existing?.totalCoinsSpent ?: 0L,
                recoveryBonusCount = existing?.recoveryBonusCount ?: 0,
                lastRecoveryCycleId = existing?.lastRecoveryCycleId,
                recoveryBonusEligible = false
            )
            return CoinSyncMutationResult(
                wallet = createdWallet,
                newTransaction = tx,
                grantedWelcomeBonus = true,
                grantedReplenishment = false
            )
        }

        val safeBalance = existing.balance.coerceAtLeast(0L)

        // 2. Positive balance -> cancel any pending recovery cooldown & never grant replenishment
        if (safeBalance > 0L) {
            val cleaned = if (
                existing.zeroBalanceSince != null ||
                existing.replenishmentEligibleAt != null ||
                existing.recoveryBonusEligible ||
                existing.balance < 0L
            ) {
                existing.copy(
                    balance = safeBalance,
                    zeroBalanceSince = null,
                    replenishmentEligibleAt = null,
                    recoveryBonusEligible = false,
                    updatedAt = nowMillis
                )
            } else {
                existing
            }
            return CoinSyncMutationResult(wallet = cleaned)
        }

        // 3. Zero-balance state -> preserve existing 72-hour cooldown timer or start one if absent
        val zeroSince = existing.zeroBalanceSince
        val eligibleAt = existing.replenishmentEligibleAt
        if (zeroSince == null || eligibleAt == null || zeroSince <= 0L) {
            val started = existing.copy(
                balance = 0L,
                zeroBalanceSince = nowMillis,
                replenishmentEligibleAt = nowMillis + RoyalLudoCoinConfig.REPLENISH_COOLDOWN_MILLIS,
                recoveryBonusEligible = false,
                updatedAt = nowMillis
            )
            return CoinSyncMutationResult(wallet = started)
        }

        // Cooldown not elapsed yet (< 72h): preserve exact original cooldown timestamps!
        if (nowMillis < eligibleAt) {
            return CoinSyncMutationResult(wallet = existing)
        }

        // 4. Cooldown elapsed (>= 72h) and balance still 0 -> idempotent one-time cycle grant (+500)
        val cycleId = recoveryCycleId(zeroSince)
        val replenishKey = replenishmentIdempotencyKey(uid, zeroSince)
        val alreadyReplenishedForCycle =
            replenishKey in existingIdempotencyKeys ||
                existing.lastTransactionId == replenishKey ||
                existing.lastRecoveryCycleId == cycleId ||
                (existing.lastReplenishmentAt != null && existing.lastReplenishmentAt >= zeroSince)

        if (alreadyReplenishedForCycle) {
            return CoinSyncMutationResult(
                wallet = existing.copy(
                    zeroBalanceSince = null,
                    replenishmentEligibleAt = null,
                    recoveryBonusEligible = false,
                    updatedAt = nowMillis
                )
            )
        }

        val replenishedBalance = RoyalLudoCoinConfig.REPLENISH_COINS
        val replenishTx = PersistedCoinTransactionRecord(
            transactionId = replenishKey,
            uid = uid,
            type = LudoCoinTransactionType.REPLENISHMENT,
            amount = RoyalLudoCoinConfig.REPLENISH_COINS,
            balanceBefore = 0L,
            balanceAfter = replenishedBalance,
            reason = "72-hour zero-balance automatic recovery bonus (+500 Royal Gold Coins).",
            roomId = null,
            createdAt = nowMillis,
            idempotencyKey = replenishKey
        )
        val updatedWallet = existing.copy(
            balance = replenishedBalance,
            zeroBalanceSince = null,
            replenishmentEligibleAt = null,
            lastReplenishmentAt = nowMillis,
            lastTransactionId = replenishTx.transactionId,
            updatedAt = nowMillis,
            totalCoinsEarned = existing.totalCoinsEarned + RoyalLudoCoinConfig.REPLENISH_COINS,
            recoveryBonusCount = existing.recoveryBonusCount + 1,
            lastRecoveryCycleId = cycleId,
            recoveryBonusEligible = false
        )
        return CoinSyncMutationResult(
            wallet = updatedWallet,
            newTransaction = replenishTx,
            grantedWelcomeBonus = false,
            grantedReplenishment = true
        )
    }

    fun purchaseCosmetic(
        existing: PersistedCoinWalletRecord?,
        uid: String,
        item: LudoCosmeticItem,
        ownedCosmeticIds: Set<String>,
        arenaLevel: Int,
        nowMillis: Long,
        existingIdempotencyKeys: Set<String> = emptySet()
    ): CosmeticPurchaseMutationResult {
        if (uid.isBlank()) {
            return CosmeticPurchaseMutationResult.Rejected("Sign in required to purchase cosmetics.")
        }
        if (existing == null || !existing.firstBonusClaimed) {
            return CosmeticPurchaseMutationResult.Rejected("Wallet is still syncing. Retry in a moment.")
        }
        if (arenaLevel < item.requiredArenaLevel) {
            return CosmeticPurchaseMutationResult.Rejected(
                "Requires Arena Level ${item.requiredArenaLevel} to unlock ${item.name}."
            )
        }
        val purchaseKey = cosmeticPurchaseIdempotencyKey(item.cosmeticId, uid)
        if (item.cosmeticId in ownedCosmeticIds || purchaseKey in existingIdempotencyKeys || existing.lastTransactionId == purchaseKey) {
            return CosmeticPurchaseMutationResult.Applied(
                wallet = existing,
                transaction = null,
                alreadyOwned = true
            )
        }

        val price = item.priceCoins.coerceAtLeast(0L)
        if (price == 0L) {
            val unlockTx = PersistedCoinTransactionRecord(
                transactionId = purchaseKey,
                uid = uid,
                type = LudoCoinTransactionType.COSMETIC_PURCHASE,
                amount = 0L,
                balanceBefore = existing.balance.coerceAtLeast(0L),
                balanceAfter = existing.balance.coerceAtLeast(0L),
                reason = "Unlocked ${item.name} (${item.category.shortTitle})",
                roomId = null,
                createdAt = nowMillis,
                idempotencyKey = purchaseKey,
                cosmeticId = item.cosmeticId
            )
            return CosmeticPurchaseMutationResult.Applied(
                wallet = existing.copy(lastTransactionId = unlockTx.transactionId, updatedAt = nowMillis),
                transaction = unlockTx,
                alreadyOwned = false
            )
        }

        val currentBalance = existing.balance.coerceAtLeast(0L)
        if (currentBalance < price) {
            return CosmeticPurchaseMutationResult.Rejected(
                "Insufficient Royal Gold Coins ($currentBalance available, $price required)."
            )
        }

        val nextBalance = currentBalance - price
        val hitZero = nextBalance == 0L
        val tx = PersistedCoinTransactionRecord(
            transactionId = purchaseKey,
            uid = uid,
            type = LudoCoinTransactionType.COSMETIC_PURCHASE,
            amount = -price,
            balanceBefore = currentBalance,
            balanceAfter = nextBalance,
            reason = "Purchased ${item.name} (${item.category.title})",
            roomId = null,
            createdAt = nowMillis,
            idempotencyKey = purchaseKey,
            cosmeticId = item.cosmeticId
        )
        val updatedWallet = existing.copy(
            balance = nextBalance,
            zeroBalanceSince = if (hitZero) nowMillis else existing.zeroBalanceSince,
            replenishmentEligibleAt = if (hitZero) {
                nowMillis + RoyalLudoCoinConfig.REPLENISH_COOLDOWN_MILLIS
            } else {
                existing.replenishmentEligibleAt
            },
            recoveryBonusEligible = false,
            lastTransactionId = tx.transactionId,
            updatedAt = nowMillis,
            totalCoinsSpent = existing.totalCoinsSpent + price
        )
        return CosmeticPurchaseMutationResult.Applied(
            wallet = updatedWallet,
            transaction = tx,
            alreadyOwned = false
        )
    }

    fun creditMatchRewards(
        existing: PersistedCoinWalletRecord?,
        uid: String,
        matchId: String,
        baseRewardCoins: Long,
        skillBonusCoins: Long,
        matchFormatLabel: String,
        nowMillis: Long,
        existingIdempotencyKeys: Set<String> = emptySet()
    ): MatchRewardCreditMutationResult {
        val baseWallet = existing ?: PersistedCoinWalletRecord(
            uid = uid,
            balance = 0L,
            firstBonusClaimed = false,
            firstBonusGrantedAt = null,
            zeroBalanceSince = null,
            replenishmentEligibleAt = null,
            lastReplenishmentAt = null,
            lastTransactionId = null,
            walletCreatedAt = nowMillis,
            updatedAt = nowMillis
        )
        if (uid.isBlank() || matchId.isBlank()) {
            return MatchRewardCreditMutationResult(
                wallet = baseWallet,
                transactions = emptyList(),
                totalCredited = 0L,
                primaryTransactionId = null,
                alreadyProcessed = true
            )
        }

        val baseKey = matchBaseRewardIdempotencyKey(matchId, uid)
        val skillKey = skillBonusIdempotencyKey(matchId, uid)
        val alreadyBase = baseKey in existingIdempotencyKeys
        val alreadySkill = skillKey in existingIdempotencyKeys

        val effectiveBase = if (alreadyBase) 0L else baseRewardCoins.coerceAtLeast(0L)
        val effectiveSkill = if (alreadySkill) 0L else skillBonusCoins.coerceAtLeast(0L)
        val totalToCredit = effectiveBase + effectiveSkill
        if (totalToCredit <= 0L) {
            return MatchRewardCreditMutationResult(
                wallet = baseWallet,
                transactions = emptyList(),
                totalCredited = 0L,
                primaryTransactionId = if (alreadyBase || alreadySkill) baseKey else null,
                alreadyProcessed = alreadyBase || alreadySkill
            )
        }

        val transactions = mutableListOf<PersistedCoinTransactionRecord>()
        var runningBalance = baseWallet.balance.coerceAtLeast(0L)

        if (effectiveBase > 0L) {
            val next = runningBalance + effectiveBase
            transactions.add(
                PersistedCoinTransactionRecord(
                    transactionId = baseKey,
                    uid = uid,
                    type = LudoCoinTransactionType.MATCH_BASE_REWARD,
                    amount = effectiveBase,
                    balanceBefore = runningBalance,
                    balanceAfter = next,
                    reason = "$matchFormatLabel Match Placement Reward (+$effectiveBase Coins)",
                    roomId = matchId,
                    createdAt = nowMillis,
                    idempotencyKey = baseKey
                )
            )
            runningBalance = next
        }

        if (effectiveSkill > 0L) {
            val next = runningBalance + effectiveSkill
            transactions.add(
                PersistedCoinTransactionRecord(
                    transactionId = skillKey,
                    uid = uid,
                    type = LudoCoinTransactionType.SKILL_BONUS,
                    amount = effectiveSkill,
                    balanceBefore = runningBalance,
                    balanceAfter = next,
                    reason = "$matchFormatLabel Validated Skill Bonus (+$effectiveSkill Coins)",
                    roomId = matchId,
                    createdAt = nowMillis + 1L,
                    idempotencyKey = skillKey
                )
            )
            runningBalance = next
        }

        // Positive balance after reward cancels any pending 72h zero-balance recovery cycle!
        val updatedWallet = baseWallet.copy(
            balance = runningBalance,
            zeroBalanceSince = if (runningBalance > 0L) null else baseWallet.zeroBalanceSince,
            replenishmentEligibleAt = if (runningBalance > 0L) null else baseWallet.replenishmentEligibleAt,
            recoveryBonusEligible = false,
            lastTransactionId = transactions.lastOrNull()?.transactionId ?: baseWallet.lastTransactionId,
            updatedAt = nowMillis,
            totalCoinsEarned = baseWallet.totalCoinsEarned + totalToCredit
        )
        return MatchRewardCreditMutationResult(
            wallet = updatedWallet,
            transactions = transactions,
            totalCredited = totalToCredit,
            primaryTransactionId = transactions.firstOrNull()?.transactionId,
            alreadyProcessed = false
        )
    }

    @Deprecated("All Royal Ludo matches have 0 entry fee per Section 5.")
    fun debitForMatchEntry(
        existing: PersistedCoinWalletRecord?,
        uid: String,
        roomId: String,
        mode: LudoGameMode,
        nowMillis: Long,
        existingIdempotencyKeys: Set<String> = emptySet()
    ): CoinDebitMutationResult {
        if (existing == null) {
            return CoinDebitMutationResult.Rejected("Wallet is still syncing.")
        }
        return CoinDebitMutationResult.Applied(
            wallet = existing,
            transaction = null,
            alreadyProcessed = true
        )
    }

    fun toDomainWallet(
        record: PersistedCoinWalletRecord?,
        transactions: List<LudoCoinTransaction>,
        nowMillis: Long,
        isAuthenticated: Boolean
    ): LudoCoinWallet {
        if (!isAuthenticated) {
            return LudoCoinWallet(
                balance = null,
                status = LudoCoinWalletStatus.UNAUTHENTICATED,
                initialGrantClaimed = null,
                cooldownRemainingMillis = 0L,
                transactions = emptyList()
            )
        }
        if (record == null) {
            return LudoCoinWallet(
                balance = null,
                status = LudoCoinWalletStatus.PENDING_PART3_SYNC,
                initialGrantClaimed = null,
                cooldownRemainingMillis = 0L,
                transactions = transactions
            )
        }
        val balance = record.balance.coerceAtLeast(0L)
        val remaining = if (balance == 0L && record.replenishmentEligibleAt != null) {
            (record.replenishmentEligibleAt - nowMillis).coerceAtLeast(0L)
        } else {
            0L
        }
        val status = when {
            balance > 0L -> LudoCoinWalletStatus.ACTIVE_BALANCE
            record.replenishmentEligibleAt != null && nowMillis >= record.replenishmentEligibleAt ->
                LudoCoinWalletStatus.ELIGIBLE_FOR_REPLENISH
            else -> LudoCoinWalletStatus.ZERO_BALANCE_COOLDOWN
        }
        return LudoCoinWallet(
            balance = balance,
            status = status,
            initialGrantClaimed = record.firstBonusClaimed,
            cooldownRemainingMillis = remaining,
            transactions = transactions,
            zeroBalanceSinceMillis = record.zeroBalanceSince,
            replenishmentEligibleAtMillis = record.replenishmentEligibleAt,
            lastReplenishmentAtMillis = record.lastReplenishmentAt,
            totalCoinsEarned = record.totalCoinsEarned,
            totalCoinsSpent = record.totalCoinsSpent,
            recoveryBonusCount = record.recoveryBonusCount,
            lastRecoveryCycleId = record.lastRecoveryCycleId
        )
    }
}

/**
 * Centralized Royal Ludo Arena XP & Level progression table.
 * Completely independent from KUSHWANTA's main ArenaProgressStore XP and level.
 * Section 8.1 Conflict Resolution XP Formula:
 * - Completed match participation (4P 3rd/4th, 2P loser, Team loser): +10 XP
 * - 2P Solo winner: +50 XP
 * - 4P Solo 1st place: +50 XP
 * - 4P Solo 2nd place: +25 XP
 * - Team match win (1v1 / 2v2): +40 XP
 * - Incomplete / Cancelled / Abandoned: 0 XP
 */
object RoyalLudoArenaConfig {
    const val MATCH_COMPLETION_XP: Long = 10L
    const val SOLO_2P_WIN_XP: Long = 50L
    const val SOLO_4P_FIRST_XP: Long = 50L
    const val SOLO_4P_SECOND_XP: Long = 25L
    const val TEAM_WIN_XP: Long = 40L
    const val DRAW_BONUS_XP: Long = 10L
    const val LEVEL_STEP_AFTER_TABLE_XP: Long = 600L

    data class LevelTier(
        val level: Int,
        val title: String,
        val floorXp: Long,
        val nextLevelXp: Long,
        val unlockBadgeId: String? = null
    )

    val BASE_TIERS: List<LevelTier> = listOf(
        LevelTier(1, "Bronze Pawn", 0L, 100L),
        LevelTier(2, "Silver Knight", 100L, 250L, "badge_silver_knight"),
        LevelTier(3, "Royal Vanguard", 250L, 450L, "badge_royal_vanguard"),
        LevelTier(4, "Cobalt Rook", 450L, 700L, "badge_cobalt_rook"),
        LevelTier(5, "Crimson Bishop", 700L, 1_000L, "badge_crimson_bishop"),
        LevelTier(6, "Imperial Queen", 1_000L, 1_400L, "badge_imperial_queen"),
        LevelTier(7, "Grand Sovereign", 1_400L, 1_900L, "badge_grand_sovereign")
    )
}

data class LudoArenaLevelInfo(
    val totalXp: Long,
    val level: Int,
    val title: String,
    val levelFloorXp: Long,
    val nextLevelXp: Long,
    val progressRatio: Float,
    val xpRemainingForNext: Long
)

enum class LudoMatchOutcome {
    WIN,
    LOSS,
    DRAW
}

data class LudoProgressionSnapshot(
    val uid: String,
    val arenaXp: Long,
    val arenaLevel: Int,
    val totalMatches: Int,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val lastArenaUpdateAt: Long
)

data class LudoProgressionUpdateResult(
    val applied: Boolean,
    val duplicateOrIncompleteReason: String? = null,
    val xpEarned: Long = 0L,
    val previousLevel: Int = 1,
    val newLevel: Int = 1,
    val didLevelUp: Boolean = false,
    val levelInfo: LudoArenaLevelInfo,
    val updatedSnapshot: LudoProgressionSnapshot
)

object RoyalLudoProgressionEngine {

    fun xpForMatchPlacement(
        matchFormat: LudoMatchFormat,
        finalRank: Int,
        isWinner: Boolean,
        isCompletedMatch: Boolean
    ): Long {
        if (!isCompletedMatch) return 0L
        return when (matchFormat) {
            LudoMatchFormat.SOLO_2P ->
                if (isWinner || finalRank == 1) RoyalLudoArenaConfig.SOLO_2P_WIN_XP
                else RoyalLudoArenaConfig.MATCH_COMPLETION_XP
            LudoMatchFormat.SOLO_4P -> when (finalRank) {
                1 -> RoyalLudoArenaConfig.SOLO_4P_FIRST_XP
                2 -> RoyalLudoArenaConfig.SOLO_4P_SECOND_XP
                else -> RoyalLudoArenaConfig.MATCH_COMPLETION_XP
            }
            LudoMatchFormat.TEAM_1V1,
            LudoMatchFormat.TEAM_2V2 ->
                if (isWinner) RoyalLudoArenaConfig.TEAM_WIN_XP
                else RoyalLudoArenaConfig.MATCH_COMPLETION_XP
        }
    }

    fun xpForOutcome(outcome: LudoMatchOutcome): Long = when (outcome) {
        LudoMatchOutcome.WIN -> RoyalLudoArenaConfig.SOLO_2P_WIN_XP
        LudoMatchOutcome.DRAW -> RoyalLudoArenaConfig.MATCH_COMPLETION_XP + RoyalLudoArenaConfig.DRAW_BONUS_XP
        LudoMatchOutcome.LOSS -> RoyalLudoArenaConfig.MATCH_COMPLETION_XP
    }

    fun calculateLevelInfo(totalXp: Long): LudoArenaLevelInfo {
        val safeXp = totalXp.coerceAtLeast(0L)
        val matchedBase = RoyalLudoArenaConfig.BASE_TIERS.firstOrNull { tier ->
            safeXp >= tier.floorXp && safeXp < tier.nextLevelXp
        }
        val tier = if (matchedBase != null) {
            matchedBase
        } else {
            val highestBase = RoyalLudoArenaConfig.BASE_TIERS.last()
            val overflow = (safeXp - highestBase.nextLevelXp).coerceAtLeast(0L)
            val extraLevels = (overflow / RoyalLudoArenaConfig.LEVEL_STEP_AFTER_TABLE_XP).toInt()
            val level = highestBase.level + 1 + extraLevels
            val floor = highestBase.nextLevelXp + extraLevels * RoyalLudoArenaConfig.LEVEL_STEP_AFTER_TABLE_XP
            val next = floor + RoyalLudoArenaConfig.LEVEL_STEP_AFTER_TABLE_XP
            RoyalLudoArenaConfig.LevelTier(
                level = level,
                title = "Mythic Monarch",
                floorXp = floor,
                nextLevelXp = next
            )
        }
        val span = (tier.nextLevelXp - tier.floorXp).coerceAtLeast(1L)
        val gainedInTier = (safeXp - tier.floorXp).coerceAtLeast(0L)
        val progress = (gainedInTier.toFloat() / span.toFloat()).coerceIn(0f, 1f)
        val remaining = (tier.nextLevelXp - safeXp).coerceAtLeast(0L)
        return LudoArenaLevelInfo(
            totalXp = safeXp,
            level = tier.level,
            title = tier.title,
            levelFloorXp = tier.floorXp,
            nextLevelXp = tier.nextLevelXp,
            progressRatio = progress,
            xpRemainingForNext = remaining
        )
    }

    fun applyCompletedMatchProgression(
        current: LudoProgressionSnapshot,
        matchId: String,
        isMatchCompleted: Boolean,
        outcome: LudoMatchOutcome,
        processedMatchIds: Set<String>,
        nowMillis: Long,
        explicitXpOverride: Long? = null
    ): LudoProgressionUpdateResult {
        val beforeInfo = calculateLevelInfo(current.arenaXp)
        if (!isMatchCompleted) {
            return LudoProgressionUpdateResult(
                applied = false,
                duplicateOrIncompleteReason = "Match is incomplete — no Arena XP awarded.",
                previousLevel = beforeInfo.level,
                newLevel = beforeInfo.level,
                didLevelUp = false,
                levelInfo = beforeInfo,
                updatedSnapshot = current
            )
        }
        if (matchId.isBlank() || matchId in processedMatchIds) {
            return LudoProgressionUpdateResult(
                applied = false,
                duplicateOrIncompleteReason = "Match result already processed.",
                previousLevel = beforeInfo.level,
                newLevel = beforeInfo.level,
                didLevelUp = false,
                levelInfo = beforeInfo,
                updatedSnapshot = current
            )
        }

        val earned = (explicitXpOverride ?: xpForOutcome(outcome)).coerceAtLeast(0L)
        val newXp = current.arenaXp.coerceAtLeast(0L) + earned
        val afterInfo = calculateLevelInfo(newXp)
        val updated = current.copy(
            arenaXp = newXp,
            arenaLevel = afterInfo.level,
            totalMatches = current.totalMatches + 1,
            wins = current.wins + if (outcome == LudoMatchOutcome.WIN) 1 else 0,
            losses = current.losses + if (outcome == LudoMatchOutcome.LOSS) 1 else 0,
            draws = current.draws + if (outcome == LudoMatchOutcome.DRAW) 1 else 0,
            lastArenaUpdateAt = nowMillis
        )
        return LudoProgressionUpdateResult(
            applied = true,
            xpEarned = earned,
            previousLevel = beforeInfo.level,
            newLevel = afterInfo.level,
            didLevelUp = afterInfo.level > beforeInfo.level,
            levelInfo = afterInfo,
            updatedSnapshot = updated
        )
    }
}
