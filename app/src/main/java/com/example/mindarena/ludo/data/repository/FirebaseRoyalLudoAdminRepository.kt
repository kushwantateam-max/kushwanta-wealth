package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.domain.engine.RoyalLudoCoinConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoProgressionEngine
import com.example.mindarena.ludo.domain.model.LudoAdminMonitoringSnapshot
import com.example.mindarena.ludo.domain.model.LudoAdminPlayerDirectoryItem
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoChatReport
import com.example.mindarena.ludo.domain.model.LudoCoinTransaction
import com.example.mindarena.ludo.domain.model.LudoCoinTransactionType
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.repository.RoyalLudoAdminRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * Firebase RTDB Admin Monitoring Repository (Section 14).
 *
 * Security design:
 * - Authorization is derived EXCLUSIVELY from server-protected RTDB node `/ludoAdmins/{uid} === true`
 *   (`.write: false` in database.rules.json, never client-writable).
 * - Read-only monitoring dashboard: never mutates players, wallets, matches, or general room chat.
 * - Never exposes general `lobbyChat` or `gameChat` messages—only reported messages from `/ludoChatReports`.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FirebaseRoyalLudoAdminRepository(
    context: Context,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context)
) : RoyalLudoAdminRepository {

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

    override fun observeIsCurrentUserAdmin(): Flow<Boolean> {
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(false)
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(false)
            } else {
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_ADMINS).child(uid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val authorized = snapshot.getValue(Boolean::class.java) == true
                            trySend(authorized)
                        }

                        override fun onCancelled(error: DatabaseError) {
                            trySend(false)
                        }
                    }
                    ref.addValueEventListener(listener)
                    awaitClose { ref.removeEventListener(listener) }
                }
            }
        }
    }

    override suspend fun loadMonitoringSnapshot(): LudoOperationResult<LudoAdminMonitoringSnapshot> {
        val user = rtdbProvider.currentAuthenticatedUser()
            ?: return LudoOperationResult.Error("Sign in required.")
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase Realtime Database unavailable.")

        return try {
            val adminFlagSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_ADMINS)
                .child(user.uid)
                .get()
                .awaitResult()
            if (adminFlagSnap.getValue(Boolean::class.java) != true) {
                return LudoOperationResult.Error("Unauthorized: Admin UID not registered in /ludoAdmins.")
            }

            val profilesSnap = runCatching { db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).get().awaitResult() }.getOrNull()
            val statsSnap = runCatching { db.getReference(RoyalLudoRtdbPaths.LUDO_STATISTICS).get().awaitResult() }.getOrNull()
            val walletsSnap = runCatching { db.getReference(RoyalLudoRtdbPaths.LUDO_WALLETS).get().awaitResult() }.getOrNull()
            val presenceSnap = runCatching { db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).get().awaitResult() }.getOrNull()
            val cosmeticsSnap = runCatching { db.getReference(RoyalLudoRtdbPaths.LUDO_OWNED_COSMETICS).get().awaitResult() }.getOrNull()
            val matchesSnap = runCatching {
                db.getReference(RoyalLudoRtdbPaths.LUDO_MATCHES).orderByChild("finalizedAt").limitToLast(60).get().awaitResult()
            }.getOrNull()
            val txRootSnap = runCatching { db.getReference(RoyalLudoRtdbPaths.LUDO_COIN_TRANSACTIONS).get().awaitResult() }.getOrNull()
            val reportsSnap = runCatching { db.getReference(RoyalLudoRtdbPaths.LUDO_CHAT_REPORTS).limitToLast(50).get().awaitResult() }.getOrNull()

            val onlineSet = mutableSetOf<String>()
            presenceSnap?.children?.forEach { child ->
                val u = child.key ?: return@forEach
                if (child.child("isOnline").getValue(Boolean::class.java) == true) {
                    onlineSet.add(u)
                }
            }

            var totalEarnedAll = 0L
            var totalSpentAll = 0L
            var totalBaseAll = 0L
            var totalSkillAll = 0L
            var totalRecoveryAll = 0L
            var cooldownPlayers = 0

            val players = mutableListOf<LudoAdminPlayerDirectoryItem>()
            profilesSnap?.children?.forEach { pChild ->
                val uid = pChild.child("uid").getValue(String::class.java) ?: pChild.key ?: return@forEach
                val xp = pChild.child("arenaXp").getValue(Long::class.java)
                    ?: pChild.child("xp").getValue(Long::class.java) ?: 0L
                val lvlInfo = RoyalLudoProgressionEngine.calculateLevelInfo(xp)
                val sChild = statsSnap?.child(uid)
                val wChild = walletsSnap?.child(uid)
                val cChild = cosmeticsSnap?.child(uid)

                val matchesPlayed = sChild?.child("matchesPlayed")?.getValue(Int::class.java)
                    ?: pChild.child("totalMatches").getValue(Int::class.java) ?: 0
                val matchesWon = sChild?.child("matchesWon")?.getValue(Int::class.java)
                    ?: pChild.child("wins").getValue(Int::class.java) ?: 0
                val walletBalance = wChild?.child("balance")?.getValue(Long::class.java)
                val earned = wChild?.child("totalCoinsEarned")?.getValue(Long::class.java)
                    ?: sChild?.child("totalCoinsEarned")?.getValue(Long::class.java) ?: 0L
                val spent = wChild?.child("totalCoinsSpent")?.getValue(Long::class.java)
                    ?: sChild?.child("totalCoinsSpent")?.getValue(Long::class.java) ?: 0L
                val recoveryCount = wChild?.child("recoveryBonusCount")?.getValue(Int::class.java)
                    ?: sChild?.child("recoveryBonusesReceived")?.getValue(Int::class.java) ?: 0
                val baseRewards = sChild?.child("baseRewardsReceived")?.getValue(Long::class.java) ?: 0L
                val skillBonuses = sChild?.child("skillBonusesReceived")?.getValue(Long::class.java) ?: 0L
                val zeroSince = wChild?.child("zeroBalanceSince")?.getValue(Long::class.java)
                val eligibleAt = wChild?.child("replenishmentEligibleAt")?.getValue(Long::class.java)
                if (walletBalance == 0L && zeroSince != null) {
                    cooldownPlayers++
                }
                totalEarnedAll += earned
                totalSpentAll += spent
                totalBaseAll += baseRewards
                totalSkillAll += skillBonuses
                totalRecoveryAll += recoveryCount * RoyalLudoCoinConfig.REPLENISH_COINS

                players.add(
                    LudoAdminPlayerDirectoryItem(
                        uid = uid,
                        playerId = pChild.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                        displayName = pChild.child("displayName").getValue(String::class.java) ?: "Player",
                        arenaLevel = lvlInfo.level,
                        arenaTitle = lvlInfo.title,
                        xp = xp,
                        matchesPlayed = matchesPlayed,
                        matchesWon = matchesWon,
                        walletBalance = walletBalance,
                        totalCoinsEarned = earned,
                        totalCoinsSpent = spent,
                        recoveryBonusCount = recoveryCount,
                        zeroBalanceSince = zeroSince,
                        recoveryEligibleAt = eligibleAt,
                        ownedCosmeticsCount = cChild?.childrenCount?.toInt() ?: 0,
                        isOnline = uid in onlineSet,
                        crownClaimed = pChild.child("crownClaimed").getValue(Boolean::class.java) ?: false
                    )
                )
            }

            val recentMatches = matchesSnap?.children
                ?.mapNotNull { FirebaseRoyalLudoMatchRepository.parseFinalizedMatchSnapshot(it) }
                ?.sortedByDescending { it.finalizedAt }
                .orEmpty()

            val allParticipantRewards = recentMatches.flatMap { it.participants.values }
            val avgSkillScore = if (allParticipantRewards.isEmpty()) {
                0.0
            } else {
                allParticipantRewards.map { it.skillScore }.average()
            }
            val eligibleSkillRewards = allParticipantRewards.filter { it.baseRewardCoins > 0L }
            val avgSkillBonus = if (eligibleSkillRewards.isEmpty()) {
                0.0
            } else {
                eligibleSkillRewards.map { it.skillBonusCoins }.average()
            }

            val txList = mutableListOf<LudoCoinTransaction>()
            txRootSnap?.children?.forEach { userTxNode ->
                userTxNode.children.forEach { txSnap ->
                    val txId = txSnap.child("transactionId").getValue(String::class.java) ?: txSnap.key ?: return@forEach
                    val typeName = txSnap.child("type").getValue(String::class.java)
                    val txType = LudoCoinTransactionType.entries.firstOrNull { it.name == typeName }
                        ?: LudoCoinTransactionType.FIRST_TIME_BONUS
                    val createdAt = txSnap.child("createdAt").getValue(Long::class.java) ?: 0L
                    val amount = txSnap.child("amount").getValue(Long::class.java) ?: 0L
                    val before = txSnap.child("balanceBefore").getValue(Long::class.java) ?: 0L
                    val after = txSnap.child("balanceAfter").getValue(Long::class.java) ?: 0L
                    val label = if (createdAt > 0L) {
                        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(createdAt))
                    } else {
                        "Synced"
                    }
                    txList.add(
                        LudoCoinTransaction(
                            id = txId,
                            title = txType.label,
                            amountDelta = amount,
                            timestampLabel = label,
                            playTierLabel = txSnap.child("uid").getValue(String::class.java).orEmpty(),
                            note = txSnap.child("reason").getValue(String::class.java) ?: txType.label,
                            type = txType,
                            balanceBefore = before,
                            balanceAfter = after,
                            roomId = txSnap.child("roomId").getValue(String::class.java),
                            createdAt = createdAt,
                            idempotencyKey = txSnap.child("idempotencyKey").getValue(String::class.java) ?: txId,
                            cosmeticId = txSnap.child("cosmeticId").getValue(String::class.java)
                        )
                    )
                }
            }
            val sortedTxs = txList.sortedByDescending { it.createdAt }.take(80)

            val reports = reportsSnap?.children?.mapNotNull { r ->
                val reportId = r.child("reportId").getValue(String::class.java) ?: r.key ?: return@mapNotNull null
                val ctxName = r.child("chatContext").getValue(String::class.java)
                val ctx = LudoChatContext.entries.firstOrNull { it.name == ctxName } ?: LudoChatContext.GAME
                LudoChatReport(
                    reportId = reportId,
                    roomId = r.child("roomId").getValue(String::class.java).orEmpty(),
                    chatContext = ctx,
                    messageId = r.child("messageId").getValue(String::class.java).orEmpty(),
                    reportedUid = r.child("reportedUid").getValue(String::class.java).orEmpty(),
                    reporterUid = r.child("reporterUid").getValue(String::class.java).orEmpty(),
                    reason = r.child("reason").getValue(String::class.java).orEmpty(),
                    messageExcerpt = r.child("messageExcerpt").getValue(String::class.java).orEmpty(),
                    createdAt = r.child("createdAt").getValue(Long::class.java) ?: 0L
                )
            }?.sortedByDescending { it.createdAt }.orEmpty()

            LudoOperationResult.Success(
                LudoAdminMonitoringSnapshot(
                    isAuthorized = true,
                    totalRegisteredPlayers = players.size,
                    activeOnlinePlayers = onlineSet.size,
                    totalMatchesRecorded = recentMatches.size,
                    completedMatchesCount = recentMatches.count { it.completionStatus == "COMPLETED" },
                    cancelledMatchesCount = recentMatches.count { it.completionStatus != "COMPLETED" },
                    soloMatchesCount = recentMatches.count { it.matchFormat.isSoloFormat },
                    teamMatchesCount = recentMatches.count { it.matchFormat.isTeamFormat },
                    totalCoinsDistributed = totalEarnedAll,
                    totalBaseRewardsDistributed = totalBaseAll,
                    totalSkillBonusesDistributed = totalSkillAll,
                    totalRecoveryBonusesDistributed = totalRecoveryAll,
                    totalCoinsSpentOnCosmetics = totalSpentAll,
                    activeZeroBalanceCooldownCount = cooldownPlayers,
                    averageSkillScore = avgSkillScore,
                    averageSkillBonusCoins = avgSkillBonus,
                    players = players.sortedByDescending { it.xp },
                    recentMatches = recentMatches,
                    recentTransactions = sortedTxs,
                    reports = reports,
                    loadedAtMillis = rtdbProvider.serverAdjustedNowMillis()
                )
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to load admin monitoring data.")
        }
    }
}
