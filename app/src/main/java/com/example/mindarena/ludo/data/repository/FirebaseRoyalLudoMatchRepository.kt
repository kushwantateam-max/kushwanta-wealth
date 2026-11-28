package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.data.firebase.runTransactionSuspend
import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.engine.LudoEngineStatus
import com.example.mindarena.ludo.domain.engine.LudoMatchOutcome
import com.example.mindarena.ludo.domain.engine.LudoProgressionSnapshot
import com.example.mindarena.ludo.domain.engine.RoyalLudoArenaConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoClock
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoProgressionEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoRewardEngine
import com.example.mindarena.ludo.domain.engine.SystemRoyalLudoClock
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoFinalizedMatchRecord
import com.example.mindarena.ludo.domain.model.LudoFinalizedParticipantRecord
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoLeaderboardPreviewEntry
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoMatchHistoryItem
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoPlayerStatistics
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomType
import com.example.mindarena.ludo.domain.model.LudoRuleSection
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.domain.repository.LudoMatchCompletionSummary
import com.example.mindarena.ludo.domain.repository.RoyalLudoMatchRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ServerValue
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * Firebase RTDB repository for Royal Ludo's own leaderboard (/ludoLeaderboard),
 * expanded statistics (/ludoStatistics), Royal Ludo XP/Level (/ludoProfiles & /ludoXpLedger),
 * authoritative finalized matches (/ludoMatches), bounded match history (/ludoMatchHistory),
 * and idempotent completion recording (/ludoProcessedMatches).
 *
 * Completely isolated from KUSHWANTA's main /leaderboard/{uid} and main XP system.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FirebaseRoyalLudoMatchRepository(
    context: Context,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context),
    private val clock: RoyalLudoClock = SystemRoyalLudoClock,
    private val coinRepository: FirebaseRoyalLudoCoinRepository = FirebaseRoyalLudoCoinRepository(context, rtdbProvider, clock)
) : RoyalLudoMatchRepository {

    private val appContext = context.applicationContext

    private fun effectiveNow(): Long =
        if (clock !== SystemRoyalLudoClock) clock.nowMillis() else rtdbProvider.serverAdjustedNowMillis()

    private fun observeAuthUid(): Flow<String?> = callbackFlow {
        if (!rtdbProvider.isFirebaseAvailable()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val auth = FirebaseAuth.getInstance()
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.takeIf { !it.isAnonymous }?.uid)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.takeIf { !it.isAnonymous }?.uid)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    override fun observeMatchHistory(pageSize: Int): Flow<LudoDataState<List<LudoMatchHistoryItem>>> {
        val db = rtdbProvider.databaseOrNull()
        val boundedLimit = pageSize.coerceIn(5, 50)
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank() || db == null) {
                flowOf(LudoDataState.Ready(emptyList()))
            } else {
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_MATCH_HISTORY)
                        .child(uid)
                        .orderByChild("endedAt")
                        .limitToLast(boundedLimit)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val items = snapshot.children.mapNotNull { parseHistoryItem(it) }
                                .sortedByDescending { it.completedAt }
                            trySend(LudoDataState.Ready(items))
                        }

                        override fun onCancelled(error: DatabaseError) {
                            trySend(LudoDataState.Unavailable(error.message))
                        }
                    }
                    ref.addValueEventListener(listener)
                    awaitClose { ref.removeEventListener(listener) }
                }
            }
        }
    }

    override suspend fun loadOlderMatchHistory(
        beforeTimestamp: Long,
        pageSize: Int
    ): LudoOperationResult<List<LudoMatchHistoryItem>> {
        val user = rtdbProvider.currentAuthenticatedUser()
            ?: return LudoOperationResult.Error("Sign in to load match archive.")
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val boundedLimit = pageSize.coerceIn(5, 50)
        return try {
            val queryEnd = (beforeTimestamp - 1L).coerceAtLeast(0L)
            val snap = db.getReference(RoyalLudoRtdbPaths.LUDO_MATCH_HISTORY)
                .child(user.uid)
                .orderByChild("endedAt")
                .endAt(queryEnd.toDouble())
                .limitToLast(boundedLimit)
                .get()
                .awaitResult()
            val items = snap.children.mapNotNull { parseHistoryItem(it) }
                .sortedByDescending { it.completedAt }
            LudoOperationResult.Success(items)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to load older matches.")
        }
    }

    override fun observeArenaLeaderboard(): Flow<LudoDataState<List<LudoLeaderboardPreviewEntry>>> {
        val db = rtdbProvider.databaseOrNull()
        if (db == null) {
            return flowOf(LudoDataState.Unavailable("Firebase Realtime Database unavailable."))
        }
        val leaderboardFlow = callbackFlow<List<RawLeaderboardRow>> {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_LEADERBOARD)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val rows = snapshot.children.mapNotNull { child ->
                        val uid = child.child("uid").getValue(String::class.java)
                            ?: child.key ?: return@mapNotNull null
                        val xp = child.child("arenaXp").getValue(Long::class.java)
                            ?: child.child("xp").getValue(Long::class.java) ?: 0L
                        val level = child.child("arenaLevel").getValue(Int::class.java)
                            ?: RoyalLudoProgressionEngine.calculateLevelInfo(xp).level
                        val wins = child.child("wins").getValue(Int::class.java)
                            ?: child.child("matchesWon").getValue(Int::class.java) ?: 0
                        val played = child.child("totalMatches").getValue(Int::class.java)
                            ?: child.child("matchesPlayed").getValue(Int::class.java) ?: 0
                        val soloWins = child.child("soloWins").getValue(Int::class.java) ?: wins
                        val teamWins = child.child("teamWins").getValue(Int::class.java) ?: 0
                        val bestStreak = child.child("bestWinStreak").getValue(Int::class.java) ?: 0
                        RawLeaderboardRow(
                            uid = uid,
                            displayName = child.child("displayName").getValue(String::class.java) ?: "Player",
                            photoUrl = child.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            playerId = child.child("playerId").getValue(String::class.java).orEmpty(),
                            level = level,
                            xp = xp,
                            matchesWon = wins,
                            matchesPlayed = played,
                            soloWins = soloWins,
                            teamWins = teamWins,
                            bestWinStreak = bestStreak,
                            equippedBadgeId = child.child("equippedBadgeId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            equippedFrameId = child.child("equippedFrameId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            equippedTitle = child.child("equippedTitle").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                        )
                    }
                    trySend(rows)
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(emptyList())
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }

        val presenceFlow = callbackFlow<Map<String, Boolean>> {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val map = mutableMapOf<String, Boolean>()
                    snapshot.children.forEach { child ->
                        val uid = child.key ?: return@forEach
                        map[uid] = child.child("isOnline").getValue(Boolean::class.java) ?: false
                    }
                    trySend(map)
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(emptyMap())
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }

        return combine(leaderboardFlow, presenceFlow, observeAuthUid()) { rows, presence, selfUid ->
            val sorted = rows.sortedWith(
                compareByDescending<RawLeaderboardRow> { it.xp }
                    .thenByDescending { it.matchesWon }
                    .thenByDescending { it.matchesPlayed }
                    .thenBy { it.displayName }
            )
            LudoDataState.Ready(
                sorted.mapIndexed { idx, row ->
                    val winRate = if (row.matchesPlayed <= 0) {
                        0
                    } else {
                        ((row.matchesWon * 100f) / row.matchesPlayed).toInt().coerceIn(0, 100)
                    }
                    LudoLeaderboardPreviewEntry(
                        uid = row.uid,
                        rank = idx + 1,
                        displayName = row.displayName,
                        photoUrl = row.photoUrl,
                        level = row.level,
                        xp = row.xp,
                        isOnline = presence[row.uid] == true,
                        isCurrentUser = !selfUid.isNullOrBlank() && row.uid == selfUid,
                        playerId = row.playerId,
                        matchesWon = row.matchesWon,
                        matchesPlayed = row.matchesPlayed,
                        winRatePercent = winRate,
                        soloWins = row.soloWins,
                        teamWins = row.teamWins,
                        bestWinStreak = row.bestWinStreak,
                        equippedBadgeId = row.equippedBadgeId,
                        equippedFrameId = row.equippedFrameId,
                        equippedTitle = row.equippedTitle
                    )
                }
            )
        }
    }

    override fun getOfficialRules(): List<LudoRuleSection> = RoyalLudoEngine.officialRules()

    override suspend fun recordCompletedMatch(
        room: LudoRoom,
        engineState: LudoEngineState,
        localProfile: LudoProfile
    ): LudoOperationResult<LudoMatchCompletionSummary> {
        val uid = localProfile.uid
        if (uid.isNullOrBlank()) {
            return LudoOperationResult.Error("Authenticated user required.")
        }
        if (engineState.status != LudoEngineStatus.COMPLETED) {
            return LudoOperationResult.Error("Incomplete match cannot be recorded or awarded XP or coins.")
        }
        if (room.members.none { it.uid == uid }) {
            return LudoOperationResult.Error("Local user is not seated in room ${room.roomId}.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")

        return try {
            val matchId = room.roomId
            val now = effectiveNow()
            val breakdown = RoyalLudoRewardEngine.evaluateMatchRewards(
                matchId = matchId,
                state = engineState,
                isCompletedMatch = true
            )
            val selfReward = breakdown.perPlayerRewards[uid]
                ?: return LudoOperationResult.Error("Unable to evaluate participant reward.")

            val processedRef = db.getReference(RoyalLudoRtdbPaths.LUDO_PROCESSED_MATCHES)
                .child(uid)
                .child(matchId)

            var alreadyRecorded = false
            val guardOutcome = processedRef.runTransactionSuspend { mutable ->
                if (mutable.value != null) {
                    alreadyRecorded = true
                    Transaction.abort()
                } else {
                    mutable.value = mapOf(
                        "matchId" to matchId,
                        "roomId" to room.roomId,
                        "winnerUid" to (engineState.winnerUid ?: ""),
                        "winningTeamId" to (breakdown.winningTeamId ?: ""),
                        "recordedAt" to now
                    )
                    Transaction.success(mutable)
                }
            }

            if (alreadyRecorded || !guardOutcome.committed || guardOutcome.error != null) {
                val persistedMatch = fetchFinalizedMatch(matchId)
                val persistedParticipant = persistedMatch?.participants?.get(uid)
                return LudoOperationResult.Success(
                    LudoMatchCompletionSummary(
                        alreadyProcessed = true,
                        xpEarned = persistedParticipant?.xpReward ?: 0L,
                        previousArenaLevel = localProfile.arenaLevel,
                        newArenaLevel = localProfile.arenaLevel,
                        didLevelUp = false,
                        updatedArenaXp = localProfile.xp,
                        updatedStats = localProfile.statistics,
                        matchId = matchId,
                        baseRewardCoins = persistedParticipant?.baseRewardCoins ?: selfReward.baseRewardCoins,
                        skillScore = persistedParticipant?.skillScore ?: selfReward.skillScore,
                        skillBonusCoins = persistedParticipant?.skillBonusCoins ?: selfReward.skillBonusCoins,
                        totalCoinsAwarded = persistedParticipant?.totalCoinReward ?: selfReward.totalCoinReward,
                        updatedCoinBalance = persistedParticipant?.finalWalletBalance,
                        rewardTransactionId = persistedParticipant?.rewardTransactionId,
                        winningTeamId = persistedMatch?.winningTeamId ?: breakdown.winningTeamId,
                        perPlayerRewards = breakdown.perPlayerRewards
                    )
                )
            }

            // 1. System-funded Coin Reward + Individual Skill Bonus (idempotent by matchId + uid)
            val creditOutcome = coinRepository.creditMatchRewardsIdempotently(
                uid = uid,
                matchId = matchId,
                baseRewardCoins = selfReward.baseRewardCoins,
                skillBonusCoins = selfReward.skillBonusCoins,
                matchFormatLabel = breakdown.matchFormat.shortLabel
            )
            val updatedCoinBalance = creditOutcome?.wallet?.balance
            val rewardTxId = creditOutcome?.transactions?.firstOrNull()?.transactionId
                ?: if (selfReward.totalCoinReward > 0L) "match_reward_${matchId}_$uid" else null

            val isDraw = engineState.winnerUid.isNullOrBlank() && breakdown.winningTeamId.isNullOrBlank()
            val outcome = when {
                isDraw -> LudoMatchOutcome.DRAW
                selfReward.isWinner -> LudoMatchOutcome.WIN
                else -> LudoMatchOutcome.LOSS
            }
            val resultLabel = outcome.name
            val xpGain = selfReward.xpReward

            val endedAt = room.endedAt ?: now
            val startedAt = room.startedAt ?: room.createdAt
            val durationMillis = (endedAt - startedAt).coerceAtLeast(1000L)
            val durationSecs = (durationMillis / 1000L).toInt()
            val durationLabel = "${durationSecs / 60}m ${durationSecs % 60}s"

            // 2. Update expanded /ludoStatistics/{uid} transactionally
            val statsRef = db.getReference(RoyalLudoRtdbPaths.LUDO_STATISTICS).child(uid)
            val nextLevelPreview = RoyalLudoProgressionEngine.calculateLevelInfo(localProfile.xp + xpGain).level
            val unlockBadge = RoyalLudoArenaConfig.BASE_TIERS
                .firstOrNull { it.level == nextLevelPreview }?.unlockBadgeId

            var finalStats = localProfile.statistics
            val statsOutcome = statsRef.runTransactionSuspend { mutable ->
                val played = (mutable.child("matchesPlayed").getValue(Int::class.java) ?: 0) + 1
                val completed = (mutable.child("completedMatches").getValue(Int::class.java) ?: 0) + 1
                val cancelled = mutable.child("cancelledMatches").getValue(Int::class.java) ?: 0
                val abandoned = mutable.child("abandonedMatches").getValue(Int::class.java) ?: 0
                val won = (mutable.child("matchesWon").getValue(Int::class.java) ?: 0) +
                    if (outcome == LudoMatchOutcome.WIN) 1 else 0
                val lost = (mutable.child("matchesLost").getValue(Int::class.java) ?: 0) +
                    if (outcome == LudoMatchOutcome.LOSS) 1 else 0
                val drawn = (mutable.child("matchesDrawn").getValue(Int::class.java) ?: 0) +
                    if (outcome == LudoMatchOutcome.DRAW) 1 else 0

                val soloM = (mutable.child("soloMatches").getValue(Int::class.java) ?: 0) +
                    if (breakdown.matchFormat.isSoloFormat) 1 else 0
                val soloW = (mutable.child("soloWins").getValue(Int::class.java) ?: 0) +
                    if (breakdown.matchFormat.isSoloFormat && outcome == LudoMatchOutcome.WIN) 1 else 0
                val teamM = (mutable.child("teamMatches").getValue(Int::class.java) ?: 0) +
                    if (breakdown.matchFormat.isTeamFormat) 1 else 0
                val teamW = (mutable.child("teamWins").getValue(Int::class.java) ?: 0) +
                    if (breakdown.matchFormat.isTeamFormat && outcome == LudoMatchOutcome.WIN) 1 else 0

                val prevStreak = mutable.child("currentWinStreak").getValue(Int::class.java) ?: 0
                val currStreak = if (outcome == LudoMatchOutcome.WIN) prevStreak + 1 else 0
                val prevBest = mutable.child("bestWinStreak").getValue(Int::class.java) ?: 0
                val bestStreak = maxOf(prevBest, currStreak)

                val prevHighestRank = mutable.child("highestRank").getValue(Int::class.java)
                val highestRank = if (prevHighestRank == null) selfReward.finalRank else minOf(prevHighestRank, selfReward.finalRank)

                val tokensFinished = (mutable.child("totalTokensFinished").getValue(Int::class.java) ?: 0) +
                    selfReward.finishedTokens
                val captures = (mutable.child("totalCaptures").getValue(Int::class.java) ?: 0) +
                    selfReward.opponentCaptures

                val baseSum = (mutable.child("baseRewardsReceived").getValue(Long::class.java) ?: 0L) +
                    selfReward.baseRewardCoins
                val skillSum = (mutable.child("skillBonusesReceived").getValue(Long::class.java) ?: 0L) +
                    selfReward.skillBonusCoins
                val earnedTotal = creditOutcome?.wallet?.totalCoinsEarned
                    ?: ((mutable.child("totalCoinsEarned").getValue(Long::class.java) ?: 0L) + selfReward.totalCoinReward)
                val spentTotal = creditOutcome?.wallet?.totalCoinsSpent
                    ?: (mutable.child("totalCoinsSpent").getValue(Long::class.java) ?: 0L)
                val recoveryCount = creditOutcome?.wallet?.recoveryBonusCount
                    ?: (mutable.child("recoveryBonusesReceived").getValue(Int::class.java) ?: 0)
                val cosmeticCount = mutable.child("cosmeticPurchasesCount").getValue(Int::class.java) ?: 0
                val prevHighLvl = mutable.child("highestLevel").getValue(Int::class.java) ?: 1
                val highLevel = maxOf(prevHighLvl, nextLevelPreview)

                val badges = mutable.child("unlockedBadges").children
                    .mapNotNull { it.getValue(String::class.java) }
                    .toMutableList()
                if (unlockBadge != null && unlockBadge !in badges) badges.add(unlockBadge)
                if (won >= 1 && "first_victory" !in badges) badges.add("first_victory")
                val titles = mutable.child("unlockedTitles").children
                    .mapNotNull { it.getValue(String::class.java) }
                    .toMutableList()

                mutable.value = buildMap<String, Any?> {
                    put("uid", uid)
                    put("matchesPlayed", played)
                    put("completedMatches", completed)
                    put("cancelledMatches", cancelled)
                    put("abandonedMatches", abandoned)
                    put("matchesWon", won)
                    put("matchesLost", lost)
                    put("matchesDrawn", drawn)
                    put("soloMatches", soloM)
                    put("soloWins", soloW)
                    put("teamMatches", teamM)
                    put("teamWins", teamW)
                    put("currentWinStreak", currStreak)
                    put("bestWinStreak", bestStreak)
                    put("highestRank", highestRank)
                    put("totalTokensFinished", tokensFinished)
                    put("totalCaptures", captures)
                    put("totalCoinsEarned", earnedTotal)
                    put("totalCoinsSpent", spentTotal)
                    put("recoveryBonusesReceived", recoveryCount)
                    put("baseRewardsReceived", baseSum)
                    put("skillBonusesReceived", skillSum)
                    put("cosmeticPurchasesCount", cosmeticCount)
                    put("highestLevel", highLevel)
                    put("unlockedBadges", badges)
                    put("unlockedTitles", titles)
                    put("updatedAt", now)
                }
                finalStats = LudoPlayerStatistics(
                    matchesPlayed = played,
                    matchesWon = won,
                    matchesLost = lost,
                    matchesDrawn = drawn,
                    completedMatches = completed,
                    cancelledMatches = cancelled,
                    abandonedMatches = abandoned,
                    soloMatches = soloM,
                    soloWins = soloW,
                    teamMatches = teamM,
                    teamWins = teamW,
                    currentWinStreak = currStreak,
                    bestWinStreak = bestStreak,
                    highestRank = highestRank,
                    totalTokensFinished = tokensFinished,
                    totalCaptures = captures,
                    totalCoinsEarned = earnedTotal,
                    totalCoinsSpent = spentTotal,
                    recoveryBonusesReceived = recoveryCount,
                    baseRewardsReceived = baseSum,
                    skillBonusesReceived = skillSum,
                    cosmeticPurchasesCount = cosmeticCount,
                    highestLevel = highLevel,
                    unlockedBadges = badges,
                    unlockedTitles = titles
                )
                Transaction.success(mutable)
            }

            if (statsOutcome.snapshot?.exists() == true) {
                val s = statsOutcome.snapshot!!
                finalStats = finalStats.copy(
                    matchesPlayed = s.child("matchesPlayed").getValue(Int::class.java) ?: finalStats.matchesPlayed,
                    matchesWon = s.child("matchesWon").getValue(Int::class.java) ?: finalStats.matchesWon,
                    matchesLost = s.child("matchesLost").getValue(Int::class.java) ?: finalStats.matchesLost,
                    matchesDrawn = s.child("matchesDrawn").getValue(Int::class.java) ?: finalStats.matchesDrawn,
                    soloWins = s.child("soloWins").getValue(Int::class.java) ?: finalStats.soloWins,
                    teamWins = s.child("teamWins").getValue(Int::class.java) ?: finalStats.teamWins,
                    bestWinStreak = s.child("bestWinStreak").getValue(Int::class.java) ?: finalStats.bestWinStreak
                )
            }

            // 3. Update Royal Ludo Arena XP & Level strictly on /ludoProfiles/{uid}
            var prevLevel = localProfile.arenaLevel
            var newLevel = localProfile.arenaLevel
            var updatedArenaXp = localProfile.xp + xpGain
            var previousXp = localProfile.xp

            val profileRef = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid)
            val profileOutcome = profileRef.runTransactionSuspend { mutable ->
                val existingXp = (mutable.child("arenaXp").getValue(Long::class.java)
                    ?: mutable.child("xp").getValue(Long::class.java)
                    ?: 0L).coerceAtLeast(0L)
                previousXp = existingXp
                val existingPlayed = mutable.child("totalMatches").getValue(Int::class.java) ?: 0
                val existingWins = mutable.child("wins").getValue(Int::class.java) ?: 0
                val existingLosses = mutable.child("losses").getValue(Int::class.java) ?: 0
                val existingDraws = mutable.child("draws").getValue(Int::class.java) ?: 0

                val progressionEval = RoyalLudoProgressionEngine.applyCompletedMatchProgression(
                    current = LudoProgressionSnapshot(
                        uid = uid,
                        arenaXp = existingXp,
                        arenaLevel = RoyalLudoProgressionEngine.calculateLevelInfo(existingXp).level,
                        totalMatches = existingPlayed,
                        wins = existingWins,
                        losses = existingLosses,
                        draws = existingDraws,
                        lastArenaUpdateAt = now
                    ),
                    matchId = matchId,
                    isMatchCompleted = true,
                    outcome = outcome,
                    processedMatchIds = emptySet(),
                    nowMillis = now,
                    explicitXpOverride = xpGain
                )
                prevLevel = progressionEval.previousLevel
                newLevel = progressionEval.newLevel
                updatedArenaXp = progressionEval.updatedSnapshot.arenaXp

                mutable.child("uid").value = uid
                mutable.child("arenaXp").value = updatedArenaXp
                mutable.child("arenaLevel").value = newLevel
                mutable.child("totalMatches").value = finalStats.matchesPlayed
                mutable.child("wins").value = finalStats.matchesWon
                mutable.child("losses").value = finalStats.matchesLost
                mutable.child("draws").value = finalStats.matchesDrawn
                mutable.child("soloWins").value = finalStats.soloWins
                mutable.child("teamWins").value = finalStats.teamWins
                mutable.child("bestWinStreak").value = finalStats.bestWinStreak
                if (newLevel > prevLevel) {
                    mutable.child("lastLevelUpAt").value = now
                }
                mutable.child("lastArenaUpdateAt").value = now
                mutable.child("updatedAt").value = now
                Transaction.success(mutable)
            }

            if (!profileOutcome.committed || profileOutcome.error != null) {
                return LudoOperationResult.Error(
                    profileOutcome.error?.message ?: "Failed to commit Arena progression."
                )
            }

            // 4. Write idempotent /ludoXpLedger/{uid}/{xpTxId}
            val xpTxId = "xp_${matchId}_$uid"
            db.getReference(RoyalLudoRtdbPaths.LUDO_XP_LEDGER).child(uid).child(xpTxId)
                .runTransactionSuspend { mutable ->
                    if (mutable.value != null) {
                        Transaction.success(mutable)
                    } else {
                        mutable.value = mapOf(
                            "transactionId" to xpTxId,
                            "uid" to uid,
                            "matchId" to matchId,
                            "matchFormat" to breakdown.matchFormat.id,
                            "finalRank" to selfReward.finalRank,
                            "xpDelta" to xpGain,
                            "previousXp" to previousXp,
                            "updatedXp" to updatedArenaXp,
                            "previousLevel" to prevLevel,
                            "newLevel" to newLevel,
                            "createdAt" to now
                        )
                        Transaction.success(mutable)
                    }
                }

            // 5. Update Royal Ludo /ludoLeaderboard/{uid} without touching KUSHWANTA's /leaderboard
            db.getReference(RoyalLudoRtdbPaths.LUDO_LEADERBOARD).child(uid).updateChildren(
                buildMap<String, Any?> {
                    put("uid", uid)
                    put("displayName", localProfile.displayName)
                    put("photoUrl", localProfile.photoUrl ?: "")
                    put("playerId", localProfile.playerId.rawCode ?: "")
                    put("arenaLevel", newLevel)
                    put("arenaXp", updatedArenaXp)
                    put("xp", updatedArenaXp)
                    put("wins", finalStats.matchesWon)
                    put("totalMatches", finalStats.matchesPlayed)
                    put("matchesPlayed", finalStats.matchesPlayed)
                    put("matchesWon", finalStats.matchesWon)
                    put("soloWins", finalStats.soloWins)
                    put("teamWins", finalStats.teamWins)
                    put("bestWinStreak", finalStats.bestWinStreak)
                    localProfile.equippedBadgeId?.let { put("equippedBadgeId", it) }
                    localProfile.equippedFrameId?.let { put("equippedFrameId", it) }
                    localProfile.equippedTitle?.let { put("equippedTitle", it) }
                    put("lastUpdatedAt", ServerValue.TIMESTAMP)
                    put("updatedAt", ServerValue.TIMESTAMP)
                }
            ).awaitResult()

            // 6. Write authoritative finalized match record under /ludoMatches/{matchId}
            val orderedMembers = room.members.sortedBy { it.seatIndex }
            writeFinalizedMatchRecord(
                db = db,
                matchId = matchId,
                room = room,
                engineState = engineState,
                breakdown = breakdown,
                selfUid = uid,
                selfFinalWalletBalance = updatedCoinBalance,
                selfRewardTxId = rewardTxId,
                startedAt = startedAt,
                endedAt = endedAt,
                durationMillis = durationMillis,
                finalizedAt = now
            )

            // 7. Write rich match history record under /ludoMatchHistory/{uid}/{matchId}
            val opponentNames = orderedMembers.filter { it.uid != uid }.map { it.displayName }
            val teamLabel = selfReward.teamId?.let { LudoMatchFormat.teamDisplayName(it) }

            db.getReference(RoyalLudoRtdbPaths.LUDO_MATCH_HISTORY)
                .child(uid)
                .child(matchId)
                .setValue(
                    buildMap<String, Any?> {
                        put("matchId", matchId)
                        put("roomId", room.roomId)
                        put("gameMode", room.gameMode.name)
                        put("matchFormat", breakdown.matchFormat.id)
                        put("playerCapacity", room.maxPlayers.playerCount)
                        put("playTier", room.playTier.name)
                        put("matchType", room.roomType.name)
                        put("completionStatus", "COMPLETED")
                        put("playerUids", orderedMembers.map { it.uid })
                        put("playerNames", orderedMembers.map { it.displayName })
                        put("opponentNames", opponentNames)
                        put("playerIds", orderedMembers.map { it.playerId })
                        put("playerColors", orderedMembers.map { it.tokenColor.name })
                        put("winnerUid", engineState.winnerUid ?: "")
                        put("winningTeamId", breakdown.winningTeamId ?: "")
                        put("finalPositions", engineState.placements)
                        put("placement", selfReward.finalRank)
                        put("playerCount", orderedMembers.size.coerceAtLeast(2))
                        put("result", resultLabel)
                        put("matchDuration", durationMillis)
                        put("durationLabel", durationLabel)
                        put("startedAt", startedAt)
                        put("completedAt", endedAt)
                        put("endedAt", endedAt)
                        put("arenaXpEarned", xpGain)
                        put("xpEarned", xpGain)
                        put("baseRewardCoins", selfReward.baseRewardCoins)
                        put("skillScore", selfReward.skillScore)
                        put("skillBonusCoins", selfReward.skillBonusCoins)
                        put("totalCoinsAwarded", selfReward.totalCoinReward)
                        if (!rewardTxId.isNullOrBlank()) put("rewardTransactionId", rewardTxId)
                        if (!teamLabel.isNullOrBlank()) put("teamLabel", teamLabel)
                        put("isTeamWin", breakdown.matchFormat.isTeamFormat && selfReward.isWinner)
                        put("coinEntryCost", 0L)
                    }
                ).awaitResult()

            LudoOperationResult.Success(
                LudoMatchCompletionSummary(
                    alreadyProcessed = false,
                    xpEarned = xpGain,
                    previousArenaLevel = prevLevel,
                    newArenaLevel = newLevel,
                    didLevelUp = newLevel > prevLevel,
                    updatedArenaXp = updatedArenaXp,
                    updatedStats = finalStats,
                    matchId = matchId,
                    baseRewardCoins = selfReward.baseRewardCoins,
                    skillScore = selfReward.skillScore,
                    skillBonusCoins = selfReward.skillBonusCoins,
                    totalCoinsAwarded = selfReward.totalCoinReward,
                    updatedCoinBalance = updatedCoinBalance,
                    rewardTransactionId = rewardTxId,
                    winningTeamId = breakdown.winningTeamId,
                    perPlayerRewards = breakdown.perPlayerRewards
                )
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to record match summary.")
        }
    }

    suspend fun recordAbandonedOrCancelledStatsOnly(
        room: LudoRoom,
        uid: String,
        isAbandoned: Boolean
    ) {
        if (uid.isBlank()) return
        val db = rtdbProvider.databaseOrNull() ?: return
        runCatching {
            val statsRef = db.getReference(RoyalLudoRtdbPaths.LUDO_STATISTICS).child(uid)
            statsRef.runTransactionSuspend { mutable ->
                val played = mutable.child("matchesPlayed").getValue(Int::class.java) ?: 0
                val won = mutable.child("matchesWon").getValue(Int::class.java) ?: 0
                val lost = mutable.child("matchesLost").getValue(Int::class.java) ?: 0
                val cancelled = (mutable.child("cancelledMatches").getValue(Int::class.java) ?: 0) +
                    if (!isAbandoned) 1 else 0
                val abandoned = (mutable.child("abandonedMatches").getValue(Int::class.java) ?: 0) +
                    if (isAbandoned) 1 else 0
                mutable.child("uid").value = uid
                mutable.child("matchesPlayed").value = played
                mutable.child("matchesWon").value = won
                mutable.child("matchesLost").value = lost
                mutable.child("cancelledMatches").value = cancelled
                mutable.child("abandonedMatches").value = abandoned
                mutable.child("updatedAt").value = effectiveNow()
                Transaction.success(mutable)
            }
        }
    }

    override suspend fun fetchFinalizedMatch(matchId: String): LudoFinalizedMatchRecord? {
        if (matchId.isBlank()) return null
        val db = rtdbProvider.databaseOrNull() ?: return null
        return runCatching {
            val snap = db.getReference(RoyalLudoRtdbPaths.LUDO_MATCHES).child(matchId).get().awaitResult()
            if (!snap.exists()) null else parseFinalizedMatchSnapshot(snap)
        }.getOrNull()
    }

    private suspend fun writeFinalizedMatchRecord(
        db: com.google.firebase.database.FirebaseDatabase,
        matchId: String,
        room: LudoRoom,
        engineState: LudoEngineState,
        breakdown: com.example.mindarena.ludo.domain.engine.LudoMatchRewardBreakdown,
        selfUid: String,
        selfFinalWalletBalance: Long?,
        selfRewardTxId: String?,
        startedAt: Long,
        endedAt: Long,
        durationMillis: Long,
        finalizedAt: Long
    ) {
        val matchRef = db.getReference(RoyalLudoRtdbPaths.LUDO_MATCHES).child(matchId)
        val memberByUid = room.members.associateBy { it.uid }
        val participantsPayload = breakdown.perPlayerRewards.mapValues { (u, reward) ->
            val m = memberByUid[u]
            buildMap<String, Any?> {
                put("uid", u)
                put("playerId", m?.playerId ?: "KSH-000000")
                put("displayName", m?.displayName ?: "Player")
                put("tokenColor", (m?.tokenColor ?: engineState.seatColors[u] ?: LudoTokenColor.BLUE).name)
                if (reward.teamId != null) put("teamId", reward.teamId)
                put("finalRank", reward.finalRank)
                put("finishedTokens", reward.finishedTokens)
                put("opponentCaptures", reward.opponentCaptures)
                put("safeMoves", reward.safeMoves)
                put("validMoves", reward.validMoves)
                put("skillScore", reward.skillScore)
                put("baseRewardCoins", reward.baseRewardCoins)
                put("skillBonusCoins", reward.skillBonusCoins)
                put("totalCoinReward", reward.totalCoinReward)
                put("xpReward", reward.xpReward)
                if (u == selfUid) {
                    if (selfFinalWalletBalance != null) put("finalWalletBalance", selfFinalWalletBalance)
                    if (!selfRewardTxId.isNullOrBlank()) put("rewardTransactionId", selfRewardTxId)
                }
            }
        }

        matchRef.runTransactionSuspend { mutable ->
            if (mutable.value == null) {
                mutable.value = buildMap<String, Any?> {
                    put("matchId", matchId)
                    put("roomId", room.roomId)
                    put("roomType", room.roomType.name)
                    put("gameMode", room.gameMode.name)
                    put("matchFormat", breakdown.matchFormat.id)
                    put("participantUids", room.members.map { it.uid })
                    put("participantPlayerIds", room.members.map { it.playerId })
                    put("teamAssignments", engineState.teamAssignments)
                    put("startedAt", startedAt)
                    put("endedAt", endedAt)
                    put("durationMillis", durationMillis)
                    put("completionStatus", "COMPLETED")
                    put("winnerUid", engineState.winnerUid ?: "")
                    put("winningTeamId", breakdown.winningTeamId ?: "")
                    put("finalRankingUids", engineState.placements)
                    put("participants", participantsPayload)
                    put("finalizedAt", finalizedAt)
                }
            } else {
                // Attach local player's final balance & tx ID to already-created authoritative record
                if (selfFinalWalletBalance != null) {
                    mutable.child("participants").child(selfUid).child("finalWalletBalance").value = selfFinalWalletBalance
                }
                if (!selfRewardTxId.isNullOrBlank()) {
                    mutable.child("participants").child(selfUid).child("rewardTransactionId").value = selfRewardTxId
                }
            }
            Transaction.success(mutable)
        }
    }

    override suspend fun recordCompletedMatchIdempotently(
        room: LudoRoom,
        engineState: LudoEngineState,
        localProfile: LudoProfile
    ): LudoOperationResult<Unit> {
        return when (val res = recordCompletedMatch(room, engineState, localProfile)) {
            is LudoOperationResult.Success -> LudoOperationResult.Success(Unit)
            is LudoOperationResult.Error -> res
        }
    }

    private fun parseHistoryItem(child: DataSnapshot): LudoMatchHistoryItem? {
        val matchId = child.child("matchId").getValue(String::class.java)
            ?: child.key ?: return null
        val roomId = child.child("roomId").getValue(String::class.java) ?: matchId
        val modeName = child.child("gameMode").getValue(String::class.java)
        val mode = LudoGameMode.entries.firstOrNull { it.name == modeName } ?: LudoGameMode.CLASSIC
        val tierName = child.child("playTier").getValue(String::class.java)
        val playTier = LudoPlayTier.entries.firstOrNull { it.name == tierName } ?: LudoPlayTier.FREE_PLAY
        val placement = child.child("placement").getValue(Int::class.java) ?: 1
        val playerCount = child.child("playerCapacity").getValue(Int::class.java)
            ?: child.child("playerCount").getValue(Int::class.java) ?: 2
        val capEnum = if (playerCount <= 2) LudoMatchCapacity.TWO_PLAYER else LudoMatchCapacity.FOUR_PLAYER
        val matchFormat = LudoMatchFormat.fromRawOrCapacity(
            child.child("matchFormat").getValue(String::class.java),
            capEnum
        )
        val xpEarned = child.child("arenaXpEarned").getValue(Long::class.java)
            ?: child.child("xpEarned").getValue(Long::class.java) ?: 0L
        val baseReward = child.child("baseRewardCoins").getValue(Long::class.java) ?: 0L
        val skillScore = child.child("skillScore").getValue(Int::class.java) ?: 0
        val skillBonus = child.child("skillBonusCoins").getValue(Long::class.java) ?: 0L
        val totalAwarded = child.child("totalCoinsAwarded").getValue(Long::class.java)
            ?: (baseReward + skillBonus)
        val coinCost = child.child("coinEntryCost").getValue(Long::class.java) ?: 0L
        val durationLabel = child.child("durationLabel").getValue(String::class.java) ?: "Match"
        val endedAt = child.child("completedAt").getValue(Long::class.java)
            ?: child.child("endedAt").getValue(Long::class.java) ?: 0L
        val resultLabel = child.child("result").getValue(String::class.java)
            ?: if (placement == 1) "WIN" else "LOSS"

        val opponents = child.child("opponentNames").children
            .mapNotNull { it.getValue(String::class.java)?.takeIf { name -> name.isNotBlank() } }
            .ifEmpty {
                child.child("playerNames").children
                    .mapNotNull { it.getValue(String::class.java)?.takeIf { name -> name.isNotBlank() } }
            }

        val colors = child.child("playerColors").children.mapNotNull { cNode ->
            val raw = cNode.getValue(String::class.java)
            LudoTokenColor.entries.firstOrNull { it.name == raw }
        }

        val dateLabel = if (endedAt > 0L) {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(endedAt))
        } else {
            "Recent"
        }

        return LudoMatchHistoryItem(
            matchId = matchId,
            mode = mode,
            playTier = playTier,
            placement = placement,
            playerCount = playerCount,
            xpEarned = xpEarned,
            coinDelta = totalAwarded,
            durationLabel = durationLabel,
            dateLabel = dateLabel,
            roomId = roomId,
            opponentNames = opponents,
            playerColors = colors,
            resultLabel = resultLabel,
            coinEntryCost = coinCost,
            completedAt = endedAt,
            matchFormat = matchFormat,
            completionStatus = child.child("completionStatus").getValue(String::class.java) ?: "COMPLETED",
            baseRewardCoins = baseReward,
            skillScore = skillScore,
            skillBonusCoins = skillBonus,
            totalCoinsAwarded = totalAwarded,
            rewardTransactionId = child.child("rewardTransactionId").getValue(String::class.java),
            teamLabel = child.child("teamLabel").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            isTeamWin = child.child("isTeamWin").getValue(Boolean::class.java) ?: false
        )
    }

    private data class RawLeaderboardRow(
        val uid: String,
        val displayName: String,
        val photoUrl: String?,
        val playerId: String,
        val level: Int,
        val xp: Long,
        val matchesWon: Int,
        val matchesPlayed: Int,
        val soloWins: Int,
        val teamWins: Int,
        val bestWinStreak: Int,
        val equippedBadgeId: String?,
        val equippedFrameId: String?,
        val equippedTitle: String?
    )

    companion object {
        fun parseFinalizedMatchSnapshot(snap: DataSnapshot): LudoFinalizedMatchRecord? {
            val matchId = snap.child("matchId").getValue(String::class.java) ?: snap.key ?: return null
            val roomId = snap.child("roomId").getValue(String::class.java) ?: matchId
            val typeName = snap.child("roomType").getValue(String::class.java)
            val roomType = LudoRoomType.entries.firstOrNull { it.name == typeName } ?: LudoRoomType.PUBLIC
            val modeName = snap.child("gameMode").getValue(String::class.java)
            val gameMode = LudoGameMode.entries.firstOrNull { it.name == modeName } ?: LudoGameMode.CLASSIC
            val participantUids = snap.child("participantUids").children.mapNotNull { it.getValue(String::class.java) }
            val cap = if (participantUids.size <= 2) LudoMatchCapacity.TWO_PLAYER else LudoMatchCapacity.FOUR_PLAYER
            val matchFormat = LudoMatchFormat.fromRawOrCapacity(
                snap.child("matchFormat").getValue(String::class.java),
                cap
            )
            val participantPlayerIds = snap.child("participantPlayerIds").children.mapNotNull { it.getValue(String::class.java) }
            val teamAssignments = mutableMapOf<String, String>()
            snap.child("teamAssignments").children.forEach { child ->
                val k = child.key ?: return@forEach
                val v = child.getValue(String::class.java) ?: return@forEach
                teamAssignments[k] = v
            }
            val rankingUids = snap.child("finalRankingUids").children.mapNotNull { it.getValue(String::class.java) }
            val participants = mutableMapOf<String, LudoFinalizedParticipantRecord>()
            snap.child("participants").children.forEach { child ->
                val u = child.child("uid").getValue(String::class.java) ?: child.key ?: return@forEach
                val colorName = child.child("tokenColor").getValue(String::class.java)
                val color = LudoTokenColor.entries.firstOrNull { it.name == colorName } ?: LudoTokenColor.BLUE
                participants[u] = LudoFinalizedParticipantRecord(
                    uid = u,
                    playerId = child.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                    displayName = child.child("displayName").getValue(String::class.java) ?: "Player",
                    tokenColor = color,
                    teamId = child.child("teamId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                    finalRank = child.child("finalRank").getValue(Int::class.java) ?: 1,
                    finishedTokens = child.child("finishedTokens").getValue(Int::class.java) ?: 0,
                    opponentCaptures = child.child("opponentCaptures").getValue(Int::class.java) ?: 0,
                    safeMoves = child.child("safeMoves").getValue(Int::class.java) ?: 0,
                    validMoves = child.child("validMoves").getValue(Int::class.java) ?: 0,
                    skillScore = child.child("skillScore").getValue(Int::class.java) ?: 0,
                    baseRewardCoins = child.child("baseRewardCoins").getValue(Long::class.java) ?: 0L,
                    skillBonusCoins = child.child("skillBonusCoins").getValue(Long::class.java) ?: 0L,
                    totalCoinReward = child.child("totalCoinReward").getValue(Long::class.java) ?: 0L,
                    xpReward = child.child("xpReward").getValue(Long::class.java) ?: 0L,
                    finalWalletBalance = child.child("finalWalletBalance").getValue(Long::class.java),
                    rewardTransactionId = child.child("rewardTransactionId").getValue(String::class.java)
                )
            }
            return LudoFinalizedMatchRecord(
                matchId = matchId,
                roomId = roomId,
                roomType = roomType,
                gameMode = gameMode,
                matchFormat = matchFormat,
                participantUids = participantUids,
                participantPlayerIds = participantPlayerIds,
                teamAssignments = teamAssignments,
                startedAt = snap.child("startedAt").getValue(Long::class.java) ?: 0L,
                endedAt = snap.child("endedAt").getValue(Long::class.java) ?: 0L,
                durationMillis = snap.child("durationMillis").getValue(Long::class.java) ?: 0L,
                completionStatus = snap.child("completionStatus").getValue(String::class.java) ?: "COMPLETED",
                winnerUid = snap.child("winnerUid").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                winningTeamId = snap.child("winningTeamId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                finalRankingUids = rankingUids,
                participants = participants,
                finalizedAt = snap.child("finalizedAt").getValue(Long::class.java) ?: 0L
            )
        }
    }
}
