package com.example.mindarena.ludo.domain.engine

import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoRoyalCrownState
import com.example.mindarena.ludo.domain.model.LudoTokenColor

/**
 * Centralized, transparent Royal Ludo match reward & skill bonus configuration (Sections 6 & 7).
 * Strictly system-funded (zero player-to-player transfers, zero loser coin deductions, zero entry fees).
 */
object RoyalLudoMatchRewardConfig {
    const val SOLO_TWO_PLAYER_FIRST_REWARD: Long = 100L
    const val SOLO_FOUR_PLAYER_FIRST_REWARD: Long = 150L
    const val SOLO_FOUR_PLAYER_SECOND_REWARD: Long = 75L
    const val TEAM_ONE_VS_ONE_WINNER_REWARD: Long = 100L
    const val TEAM_TWO_VS_TWO_TOTAL_WINNER_REWARD: Long = 200L
    const val TEAM_TWO_VS_TWO_SPLIT_WINNER_REWARD: Long = TEAM_TWO_VS_TWO_TOTAL_WINNER_REWARD / 2L
    const val MAXIMUM_SKILL_BONUS_PER_PLAYER: Long = 20L
}

data class LudoValidatedPlayerReward(
    val uid: String,
    val finalRank: Int,
    val teamId: String?,
    val isWinner: Boolean,
    val isEligibleRewardRecipient: Boolean,
    val finishedTokens: Int,
    val opponentCaptures: Int,
    val safeMoves: Int,
    val validMoves: Int,
    val skillScore: Int,
    val baseRewardCoins: Long,
    val skillBonusCoins: Long,
    val totalCoinReward: Long,
    val xpReward: Long
)

data class LudoMatchRewardBreakdown(
    val matchId: String,
    val matchFormat: LudoMatchFormat,
    val gameMode: LudoGameMode,
    val isCompletedMatch: Boolean,
    val winningTeamId: String?,
    val perPlayerRewards: Map<String, LudoValidatedPlayerReward>
)

/**
 * Pure deterministic reward, skill bonus, and XP evaluator derived strictly from
 * validated gameplay events recorded in [LudoEngineState].
 */
object RoyalLudoRewardEngine {

    fun baseRewardCoinsForPlacement(
        format: LudoMatchFormat,
        finalRank: Int,
        isWinningTeamMember: Boolean,
        isCompletedMatch: Boolean
    ): Long {
        if (!isCompletedMatch) return 0L
        return when (format) {
            LudoMatchFormat.SOLO_2P ->
                if (finalRank == 1) RoyalLudoMatchRewardConfig.SOLO_TWO_PLAYER_FIRST_REWARD else 0L
            LudoMatchFormat.SOLO_4P -> when (finalRank) {
                1 -> RoyalLudoMatchRewardConfig.SOLO_FOUR_PLAYER_FIRST_REWARD
                2 -> RoyalLudoMatchRewardConfig.SOLO_FOUR_PLAYER_SECOND_REWARD
                else -> 0L
            }
            LudoMatchFormat.TEAM_1V1 ->
                if (isWinningTeamMember || finalRank == 1) {
                    RoyalLudoMatchRewardConfig.TEAM_ONE_VS_ONE_WINNER_REWARD
                } else {
                    0L
                }
            LudoMatchFormat.TEAM_2V2 ->
                if (isWinningTeamMember) {
                    RoyalLudoMatchRewardConfig.TEAM_TWO_VS_TWO_SPLIT_WINNER_REWARD
                } else {
                    0L
                }
        }
    }

    fun calculateValidatedSkillScore(
        gameMode: LudoGameMode,
        matchFormat: LudoMatchFormat,
        finishedTokens: Int,
        opponentCaptures: Int,
        safeMoves: Int,
        validMoves: Int,
        isWinningTeamMember: Boolean
    ): Int {
        val safeFinished = finishedTokens.coerceAtLeast(0)
        val safeCaptures = opponentCaptures.coerceAtLeast(0)
        val safeSafeMoves = safeMoves.coerceAtLeast(0)
        val safeValidMoves = validMoves.coerceAtLeast(0)

        if (safeFinished == 0 && safeCaptures == 0 && safeSafeMoves == 0 && safeValidMoves == 0) {
            return 0
        }

        val tokenPoints = when (gameMode) {
            LudoGameMode.CLASSIC -> safeFinished.coerceAtMost(4) * 12
            LudoGameMode.QUICK -> safeFinished.coerceAtMost(1) * 40
        }
        val capturePoints = when (gameMode) {
            LudoGameMode.CLASSIC -> safeCaptures.coerceAtMost(3) * 10
            LudoGameMode.QUICK -> safeCaptures.coerceAtMost(2) * 18
        }
        val safeMovePoints = safeSafeMoves.coerceAtMost(7) * 2
        val validActionPoints = (safeValidMoves.coerceAtMost(6) * 2).coerceAtMost(10)
        val teamContributionPoints = if (matchFormat.isTeamFormat && isWinningTeamMember && safeValidMoves >= 1) {
            10
        } else {
            0
        }

        return (tokenPoints + capturePoints + safeMovePoints + validActionPoints + teamContributionPoints)
            .coerceIn(0, 100)
    }

    fun skillBonusFromScore(
        skillScore: Int,
        isEligibleRewardRecipient: Boolean,
        isCompletedMatch: Boolean
    ): Long {
        if (!isCompletedMatch || !isEligibleRewardRecipient) return 0L
        val clampedScore = skillScore.coerceIn(0, 100)
        if (clampedScore <= 0) return 0L
        val raw = (clampedScore * RoyalLudoMatchRewardConfig.MAXIMUM_SKILL_BONUS_PER_PLAYER) / 100L
        return raw.coerceIn(1L, RoyalLudoMatchRewardConfig.MAXIMUM_SKILL_BONUS_PER_PLAYER)
    }

    fun evaluateMatchRewards(
        matchId: String,
        state: LudoEngineState,
        isCompletedMatch: Boolean
    ): LudoMatchRewardBreakdown {
        val orderedUids = if (state.placements.isNotEmpty()) {
            (state.placements + state.turnOrderUids).distinct()
        } else {
            state.turnOrderUids
        }
        val winningTeamId = state.winningTeamId ?: state.winnerUid?.let { state.teamAssignments[it] }
        val perPlayer = linkedMapOf<String, LudoValidatedPlayerReward>()

        orderedUids.forEachIndexed { idx, uid ->
            val rank = idx + 1
            val teamId = state.teamAssignments[uid]
            val isWinner = when {
                !isCompletedMatch -> false
                state.matchFormat.isTeamFormat && winningTeamId != null -> teamId == winningTeamId
                else -> rank == 1 || uid == state.winnerUid
            }
            val baseReward = baseRewardCoinsForPlacement(
                format = state.matchFormat,
                finalRank = rank,
                isWinningTeamMember = isWinner,
                isCompletedMatch = isCompletedMatch
            )
            // Skill bonus granted ONLY to eligible reward recipients (baseReward > 0)
            val isEligible = isCompletedMatch && baseReward > 0L

            val finishedCount = state.finishedTokensByUid[uid]
                ?: state.tokens[uid].orEmpty().count { it == RoyalLudoEngine.HOME_FINISHED_PROGRESS }
            val captures = state.capturesByUid[uid] ?: 0
            val safeMoves = state.safeMovesByUid[uid] ?: 0
            val validMoves = state.validMovesByUid[uid] ?: 0

            val skillScore = calculateValidatedSkillScore(
                gameMode = state.gameMode,
                matchFormat = state.matchFormat,
                finishedTokens = finishedCount,
                opponentCaptures = captures,
                safeMoves = safeMoves,
                validMoves = validMoves,
                isWinningTeamMember = isWinner
            )
            val skillBonus = skillBonusFromScore(
                skillScore = skillScore,
                isEligibleRewardRecipient = isEligible,
                isCompletedMatch = isCompletedMatch
            )
            val xpReward = RoyalLudoProgressionEngine.xpForMatchPlacement(
                matchFormat = state.matchFormat,
                finalRank = rank,
                isWinner = isWinner,
                isCompletedMatch = isCompletedMatch
            )
            perPlayer[uid] = LudoValidatedPlayerReward(
                uid = uid,
                finalRank = rank,
                teamId = teamId,
                isWinner = isWinner,
                isEligibleRewardRecipient = isEligible,
                finishedTokens = finishedCount,
                opponentCaptures = captures,
                safeMoves = safeMoves,
                validMoves = validMoves,
                skillScore = skillScore,
                baseRewardCoins = baseReward,
                skillBonusCoins = skillBonus,
                totalCoinReward = baseReward + skillBonus,
                xpReward = xpReward
            )
        }

        return LudoMatchRewardBreakdown(
            matchId = matchId,
            matchFormat = state.matchFormat,
            gameMode = state.gameMode,
            isCompletedMatch = isCompletedMatch,
            winningTeamId = winningTeamId,
            perPlayerRewards = perPlayer
        )
    }
}

/**
 * Pure deterministic Royal Crown 7-Day Streak evaluator.
 * Reads existing KUSHWANTA AppPreferences streak count without mutating or duplicating it.
 */
object RoyalLudoCrownEngine {
    const val REQUIRED_STREAK_DAYS = 7
    const val CROWN_REWARD_ID = "crown_sovereign_7d_v1"

    fun evaluateEligibility(
        existing: LudoRoyalCrownState?,
        uid: String,
        appStreakDays: Int,
        nowMillis: Long
    ): LudoRoyalCrownState {
        val safeStreak = appStreakDays.coerceAtLeast(0)
        val meetsStreak = safeStreak >= REQUIRED_STREAK_DAYS
        val alreadyClaimed = existing?.crownClaimed == true
        val wasEligible = existing?.crownEligible == true
        val eligible = alreadyClaimed || wasEligible || meetsStreak
        val unlockedAt = existing?.crownUnlockedAt ?: if (eligible) nowMillis else null
        return LudoRoyalCrownState(
            uid = uid,
            currentAppStreakDays = safeStreak,
            requiredStreakDays = REQUIRED_STREAK_DAYS,
            crownEligible = eligible,
            crownUnlockedAt = unlockedAt,
            crownClaimed = alreadyClaimed,
            crownClaimedAt = existing?.crownClaimedAt,
            crownRewardId = existing?.crownRewardId ?: if (alreadyClaimed) CROWN_REWARD_ID else null
        )
    }

    fun claimCrown(
        existing: LudoRoyalCrownState?,
        uid: String,
        appStreakDays: Int,
        nowMillis: Long
    ): Pair<Boolean, LudoRoyalCrownState> {
        val evaluated = evaluateEligibility(existing, uid, appStreakDays, nowMillis)
        if (!evaluated.crownEligible || evaluated.crownClaimed) {
            return false to evaluated
        }
        return true to evaluated.copy(
            crownClaimed = true,
            crownClaimedAt = nowMillis,
            crownRewardId = CROWN_REWARD_ID
        )
    }
}
