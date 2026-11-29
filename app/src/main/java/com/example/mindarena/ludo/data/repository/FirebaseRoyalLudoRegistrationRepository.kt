package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.data.prefs.AppPreferences
import com.example.domain.util.AvatarResolver
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.data.firebase.runTransactionSuspend
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.engine.RoyalLudoCrownEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoProgressionEngine
import com.example.mindarena.ludo.domain.model.LudoCosmeticCategory
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoPlayerId
import com.example.mindarena.ludo.domain.model.LudoPlayerStatistics
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRegistrationStatus
import com.example.mindarena.ludo.domain.model.LudoRoyalCrownState
import com.example.mindarena.ludo.domain.repository.RoyalLudoProfileRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ServerValue
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Firebase RTDB-backed player identity, permanent KSH-XXXXXX registration,
 * Royal Ludo-specific Arena XP / Level / Rank / Expanded Stats, and Royal Crown 7-day integration.
 * - Reads & writes Royal Ludo progression strictly under /ludoProfiles/{uid},
 *   /ludoStatistics/{uid}, /ludoLeaderboard/{uid}, and /ludoCrown/{uid}.
 * - Reads AppPreferences.streakCount directly without mutating or resetting existing streak logic.
 * - Completely isolated from KUSHWANTA's main XP, /users/{uid}, and /leaderboard/{uid}.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FirebaseRoyalLudoRegistrationRepository(
    context: Context,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context)
) : RoyalLudoProfileRepository {

    private val appContext = context.applicationContext
    private val appPrefs = AppPreferences(appContext)
    private val pendingIdPrefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val refreshNonce = MutableStateFlow(0)
    private val registrationMutex = Mutex()
    private val crownMutex = Mutex()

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
        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    private fun observeRtdbProfileNode(uid: String?): Flow<RtdbLudoProfileRecord?> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(null)
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists()) {
                        trySend(null)
                        return
                    }
                    val playerId = snapshot.child("playerId").getValue(String::class.java)
                    val displayName = snapshot.child("displayName").getValue(String::class.java)
                    val photoUrl = snapshot.child("photoUrl").getValue(String::class.java)
                    val arenaXp = snapshot.child("arenaXp").getValue(Long::class.java)
                        ?: snapshot.child("xp").getValue(Long::class.java)
                        ?: 0L
                    val totalMatches = snapshot.child("totalMatches").getValue(Int::class.java) ?: 0
                    val wins = snapshot.child("wins").getValue(Int::class.java) ?: 0
                    val losses = snapshot.child("losses").getValue(Int::class.java) ?: 0
                    val draws = snapshot.child("draws").getValue(Int::class.java) ?: 0
                    val equippedFrameId = snapshot.child("equippedFrameId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                    val equippedTitle = snapshot.child("equippedTitle").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                    val equippedBadgeId = snapshot.child("equippedBadgeId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                    val equippedEffectId = snapshot.child("equippedProfileEffectId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                    val crownEligible = snapshot.child("crownEligible").getValue(Boolean::class.java) ?: false
                    val crownClaimed = snapshot.child("crownClaimed").getValue(Boolean::class.java) ?: false
                    trySend(
                        RtdbLudoProfileRecord(
                            playerId = playerId,
                            displayName = displayName,
                            photoUrl = photoUrl,
                            arenaXp = arenaXp.coerceAtLeast(0L),
                            totalMatches = totalMatches.coerceAtLeast(0),
                            wins = wins.coerceAtLeast(0),
                            losses = losses.coerceAtLeast(0),
                            draws = draws.coerceAtLeast(0),
                            equippedFrameId = equippedFrameId,
                            equippedTitle = equippedTitle,
                            equippedBadgeId = equippedBadgeId,
                            equippedEffectId = equippedEffectId,
                            crownEligible = crownEligible,
                            crownClaimed = crownClaimed
                        )
                    )
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    private fun observeRtdbStatsNode(uid: String?): Flow<LudoPlayerStatistics> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(LudoPlayerStatistics())
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_STATISTICS).child(uid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val played = snapshot.child("matchesPlayed").getValue(Int::class.java) ?: 0
                    val won = snapshot.child("matchesWon").getValue(Int::class.java) ?: 0
                    val lost = snapshot.child("matchesLost").getValue(Int::class.java) ?: 0
                    val drawn = snapshot.child("matchesDrawn").getValue(Int::class.java) ?: 0
                    val completed = snapshot.child("completedMatches").getValue(Int::class.java) ?: played
                    val cancelled = snapshot.child("cancelledMatches").getValue(Int::class.java) ?: 0
                    val abandoned = snapshot.child("abandonedMatches").getValue(Int::class.java) ?: 0
                    val soloMatches = snapshot.child("soloMatches").getValue(Int::class.java) ?: 0
                    val soloWins = snapshot.child("soloWins").getValue(Int::class.java) ?: 0
                    val teamMatches = snapshot.child("teamMatches").getValue(Int::class.java) ?: 0
                    val teamWins = snapshot.child("teamWins").getValue(Int::class.java) ?: 0
                    val currentStreak = snapshot.child("currentWinStreak").getValue(Int::class.java) ?: 0
                    val bestStreak = snapshot.child("bestWinStreak").getValue(Int::class.java) ?: 0
                    val highestRank = snapshot.child("highestRank").getValue(Int::class.java)
                    val totalFinished = snapshot.child("totalTokensFinished").getValue(Int::class.java) ?: 0
                    val totalCaptures = snapshot.child("totalCaptures").getValue(Int::class.java) ?: 0
                    val totalEarned = snapshot.child("totalCoinsEarned").getValue(Long::class.java) ?: 0L
                    val totalSpent = snapshot.child("totalCoinsSpent").getValue(Long::class.java) ?: 0L
                    val recoveryCount = snapshot.child("recoveryBonusesReceived").getValue(Int::class.java) ?: 0
                    val baseRewards = snapshot.child("baseRewardsReceived").getValue(Long::class.java) ?: 0L
                    val skillBonuses = snapshot.child("skillBonusesReceived").getValue(Long::class.java) ?: 0L
                    val cosmeticCount = snapshot.child("cosmeticPurchasesCount").getValue(Int::class.java) ?: 0
                    val highestLevel = snapshot.child("highestLevel").getValue(Int::class.java) ?: 1
                    val badges = snapshot.child("unlockedBadges").children.mapNotNull { it.getValue(String::class.java) }
                    val titles = snapshot.child("unlockedTitles").children.mapNotNull { it.getValue(String::class.java) }
                    trySend(
                        LudoPlayerStatistics(
                            matchesPlayed = played.coerceAtLeast(0),
                            matchesWon = won.coerceAtLeast(0),
                            matchesLost = lost.coerceAtLeast(0),
                            matchesDrawn = drawn.coerceAtLeast(0),
                            completedMatches = completed.coerceAtLeast(0),
                            cancelledMatches = cancelled.coerceAtLeast(0),
                            abandonedMatches = abandoned.coerceAtLeast(0),
                            soloMatches = soloMatches.coerceAtLeast(0),
                            soloWins = soloWins.coerceAtLeast(0),
                            teamMatches = teamMatches.coerceAtLeast(0),
                            teamWins = teamWins.coerceAtLeast(0),
                            currentWinStreak = currentStreak.coerceAtLeast(0),
                            bestWinStreak = bestStreak.coerceAtLeast(0),
                            highestRank = highestRank,
                            totalTokensFinished = totalFinished.coerceAtLeast(0),
                            totalCaptures = totalCaptures.coerceAtLeast(0),
                            totalCoinsEarned = totalEarned.coerceAtLeast(0L),
                            totalCoinsSpent = totalSpent.coerceAtLeast(0L),
                            recoveryBonusesReceived = recoveryCount.coerceAtLeast(0),
                            baseRewardsReceived = baseRewards.coerceAtLeast(0L),
                            skillBonusesReceived = skillBonuses.coerceAtLeast(0L),
                            cosmeticPurchasesCount = cosmeticCount.coerceAtLeast(0),
                            highestLevel = highestLevel.coerceAtLeast(1),
                            unlockedBadges = badges,
                            unlockedTitles = titles
                        )
                    )
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(LudoPlayerStatistics())
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    private fun observeCrownNode(uid: String?): Flow<LudoRoyalCrownState?> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(null)
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_CROWN).child(uid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists()) {
                        trySend(null)
                        return
                    }
                    trySend(
                        LudoRoyalCrownState(
                            uid = uid,
                            currentAppStreakDays = snapshot.child("streakDaysAtSync").getValue(Int::class.java) ?: 0,
                            requiredStreakDays = RoyalLudoCrownEngine.REQUIRED_STREAK_DAYS,
                            crownEligible = snapshot.child("crownEligible").getValue(Boolean::class.java) ?: false,
                            crownUnlockedAt = snapshot.child("crownUnlockedAt").getValue(Long::class.java),
                            crownClaimed = snapshot.child("crownClaimed").getValue(Boolean::class.java) ?: false,
                            crownClaimedAt = snapshot.child("crownClaimedAt").getValue(Long::class.java),
                            crownRewardId = snapshot.child("crownRewardId").getValue(String::class.java)
                        )
                    )
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    override fun observeRoyalCrownState(): Flow<LudoDataState<LudoRoyalCrownState>> {
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(LudoDataState.Ready(LudoRoyalCrownState(currentAppStreakDays = appPrefs.streakCount.value)))
            } else {
                combine(observeCrownNode(uid), appPrefs.streakCount) { remoteCrown, streak ->
                    val evaluated = RoyalLudoCrownEngine.evaluateEligibility(
                        existing = remoteCrown,
                        uid = uid,
                        appStreakDays = streak,
                        nowMillis = rtdbProvider.serverAdjustedNowMillis()
                    )
                    LudoDataState.Ready(evaluated)
                }
            }
        }
    }

    override suspend fun claimRoyalCrown(): LudoOperationResult<LudoRoyalCrownState> {
        return crownMutex.withLock {
            val user = rtdbProvider.currentAuthenticatedUser()
                ?: return@withLock LudoOperationResult.Error("Sign in required to claim Royal Crown.")
            val db = rtdbProvider.databaseOrNull()
                ?: return@withLock LudoOperationResult.Error("Firebase database is unavailable.")

            val uid = user.uid
            val streakDays = appPrefs.streakCount.value
            val now = rtdbProvider.serverAdjustedNowMillis()
            val crownRef = db.getReference(RoyalLudoRtdbPaths.LUDO_CROWN).child(uid)
            return@withLock try {
                val snap = crownRef.get().awaitResult()
                val existing = if (!snap.exists()) null else LudoRoyalCrownState(
                    uid = uid,
                    currentAppStreakDays = streakDays,
                    crownEligible = snap.child("crownEligible").getValue(Boolean::class.java) ?: false,
                    crownUnlockedAt = snap.child("crownUnlockedAt").getValue(Long::class.java),
                    crownClaimed = snap.child("crownClaimed").getValue(Boolean::class.java) ?: false,
                    crownClaimedAt = snap.child("crownClaimedAt").getValue(Long::class.java),
                    crownRewardId = snap.child("crownRewardId").getValue(String::class.java)
                )
                val (claimedNow, nextState) = RoyalLudoCrownEngine.claimCrown(existing, uid, streakDays, now)
                if (!nextState.crownEligible) {
                    return@withLock LudoOperationResult.Error(
                        "Reach a ${RoyalLudoCrownEngine.REQUIRED_STREAK_DAYS}-day KUSHWANTA streak to unlock the Royal Crown (${streakDays}/7 days)."
                    )
                }
                if (!claimedNow) {
                    return@withLock LudoOperationResult.Success(nextState)
                }

                crownRef.setValue(
                    mapOf(
                        "uid" to uid,
                        "crownEligible" to nextState.crownEligible,
                        "crownUnlockedAt" to nextState.crownUnlockedAt,
                        "crownClaimed" to nextState.crownClaimed,
                        "crownClaimedAt" to nextState.crownClaimedAt,
                        "crownRewardId" to nextState.crownRewardId,
                        "streakDaysAtSync" to streakDays,
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                ).awaitResult()

                db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).updateChildren(
                    mapOf(
                        "crownEligible" to true,
                        "crownClaimed" to true,
                        "crownUnlockedAt" to nextState.crownUnlockedAt,
                        "crownClaimedAt" to nextState.crownClaimedAt,
                        "crownRewardId" to nextState.crownRewardId,
                        "equippedTitleId" to RoyalLudoCosmeticCatalog.ROYAL_CROWN_TITLE_ID,
                        "equippedTitle" to "Crown Sovereign",
                        "equippedBadgeId" to RoyalLudoCosmeticCatalog.ROYAL_CROWN_BADGE_ID
                    )
                ).awaitResult()

                db.getReference(RoyalLudoRtdbPaths.LUDO_OWNED_COSMETICS).child(uid)
                    .child(RoyalLudoCosmeticCatalog.ROYAL_CROWN_TITLE_ID)
                    .setValue(
                        mapOf(
                            "cosmeticId" to RoyalLudoCosmeticCatalog.ROYAL_CROWN_TITLE_ID,
                            "uid" to uid,
                            "category" to LudoCosmeticCategory.PROFILE_CUSTOMIZATION.name,
                            "pricePaid" to 0L,
                            "purchasedAt" to now,
                            "transactionId" to "crown_7d_$uid",
                            "source" to "ROYAL_CROWN_7DAY"
                        )
                    ).awaitResult()
                LudoOperationResult.Success(nextState)
            } catch (e: Exception) {
                LudoOperationResult.Error(e.message ?: "Unable to claim Royal Crown.")
            }
        }
    }

    private fun observeLudoRank(uid: String?): Flow<Int?> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(null)
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_LEADERBOARD)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val rows = snapshot.children.mapNotNull { child ->
                        val entryUid = child.child("uid").getValue(String::class.java)
                            ?: child.key ?: return@mapNotNull null
                        val wins = child.child("wins").getValue(Int::class.java)
                            ?: child.child("matchesWon").getValue(Int::class.java) ?: 0
                        val total = child.child("totalMatches").getValue(Int::class.java)
                            ?: child.child("matchesPlayed").getValue(Int::class.java) ?: 0
                        val xp = child.child("arenaXp").getValue(Long::class.java)
                            ?: child.child("xp").getValue(Long::class.java) ?: 0L
                        val name = child.child("displayName").getValue(String::class.java) ?: "Player"
                        RankSortRow(entryUid, wins, total, xp, name)
                    }.sortedWith(
                        compareByDescending<RankSortRow> { it.arenaXp }
                            .thenByDescending { it.wins }
                            .thenByDescending { it.totalMatches }
                            .thenBy { it.displayName }
                    )
                    val idx = rows.indexOfFirst { it.uid == uid }
                    trySend(if (idx >= 0) idx + 1 else null)
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    private fun observePresenceOnlineFlag(uid: String?): Flow<Boolean?> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(null)
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).child(uid).child("isOnline")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    trySend(snapshot.getValue(Boolean::class.java))
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    override fun observeProfile(): Flow<LudoDataState<LudoProfile>> {
        val authUidFlow = observeAuthUid()
        val rtdbRecordFlow = authUidFlow.flatMapLatest { observeRtdbProfileNode(it) }
        val rtdbStatsFlow = authUidFlow.flatMapLatest { observeRtdbStatsNode(it) }
        val ludoRankFlow = authUidFlow.flatMapLatest { observeLudoRank(it) }
        val presenceOnlineFlow = authUidFlow.flatMapLatest { observePresenceOnlineFlag(it) }

        val localFlow = combine(
            appPrefs.profileDisplayName,
            appPrefs.profilePhotoUri,
            appPrefs.isSignedIn,
            appPrefs.authProvider,
            appPrefs.streakCount,
            refreshNonce
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            LocalIdentitySnapshot(
                prefName = arr[0] as String,
                prefPhoto = arr[1] as String,
                prefSignedIn = arr[2] as Boolean,
                prefProvider = arr[3] as String,
                streakDays = arr[4] as Int
            )
        }

        val streamA = combine(authUidFlow, rtdbRecordFlow, rtdbStatsFlow) { uid, rec, stats ->
            Triple(uid, rec, stats)
        }
        val streamB = combine(ludoRankFlow, presenceOnlineFlow, localFlow) { rank, online, local ->
            Triple(rank, online, local)
        }

        return combine(streamA, streamB) { (authUid, rtdbRecord, statsNode), (ludoRank, presenceOnline, local) ->
            val firebaseUser = rtdbProvider.currentAuthenticatedUser()
            val resolvedUid = authUid ?: firebaseUser?.uid
            val isAuthenticated = !resolvedUid.isNullOrBlank()

            val customLocalName = local.prefName.trim()
                .takeIf { it.isNotBlank() && it != "Koshvanta Explorer" }
            val resolvedName = customLocalName
                ?: rtdbRecord?.displayName?.takeIf { it.isNotBlank() }
                ?: firebaseUser?.displayName?.takeIf { it.isNotBlank() }
                ?: "Koshvanta Player"
            val resolvedPhoto = if (isAuthenticated) {
                AvatarResolver.resolveLocalPhotoUrl(
                    localPrefPhoto = local.prefPhoto,
                    rtdbPhotoUrl = rtdbRecord?.photoUrl,
                    firebasePhotoUrl = firebaseUser?.photoUrl?.toString(),
                    uid = resolvedUid
                )
            } else {
                local.prefPhoto.trim().takeIf { it.isNotBlank() }
            }

            val ludoXp = (rtdbRecord?.arenaXp ?: 0L).coerceAtLeast(0L)
            val levelInfo = RoyalLudoProgressionEngine.calculateLevelInfo(ludoXp)

            val resolvedStats = statsNode.copy(
                matchesPlayed = maxOf(statsNode.matchesPlayed, rtdbRecord?.totalMatches ?: 0),
                matchesWon = maxOf(statsNode.matchesWon, rtdbRecord?.wins ?: 0),
                matchesLost = maxOf(statsNode.matchesLost, rtdbRecord?.losses ?: 0),
                matchesDrawn = maxOf(statsNode.matchesDrawn, rtdbRecord?.draws ?: 0),
                highestLevel = maxOf(statsNode.highestLevel, levelInfo.level)
            )

            val providerLabel = when {
                local.prefProvider.equals("google", ignoreCase = true) -> "Google Sign-In"
                local.prefProvider.equals("email", ignoreCase = true) -> "Email Account"
                firebaseUser != null -> "Firebase Account"
                local.prefSignedIn -> "Account Syncing"
                else -> "Sign In Required"
            }

            val rawPlayerId = rtdbRecord?.playerId?.takeIf { LudoPlayerId.isValidFormat(it) }
            val idStatus = when {
                !isAuthenticated -> LudoRegistrationStatus.UNAUTHENTICATED
                rawPlayerId != null -> LudoRegistrationStatus.REGISTERED
                else -> LudoRegistrationStatus.PENDING_PART2_REGISTRATION
            }

            val crownUnlocked = (rtdbRecord?.crownEligible == true) ||
                (rtdbRecord?.crownClaimed == true) ||
                local.streakDays >= RoyalLudoCrownEngine.REQUIRED_STREAK_DAYS

            val profile = LudoProfile(
                uid = resolvedUid,
                displayName = resolvedName,
                photoUrl = resolvedPhoto,
                authProviderLabel = providerLabel,
                playerId = LudoPlayerId(rawCode = rawPlayerId, status = idStatus),
                arenaRank = ludoRank,
                arenaLevel = levelInfo.level,
                arenaTitle = levelInfo.title,
                xp = levelInfo.totalXp,
                levelFloorXp = levelInfo.levelFloorXp,
                nextLevelXp = levelInfo.nextLevelXp,
                xpProgressRatio = levelInfo.progressRatio,
                statistics = resolvedStats,
                isOnline = presenceOnline ?: isAuthenticated,
                isAuthenticated = isAuthenticated,
                equippedFrameId = rtdbRecord?.equippedFrameId,
                equippedTitle = rtdbRecord?.equippedTitle,
                equippedBadgeId = rtdbRecord?.equippedBadgeId,
                equippedProfileEffectId = rtdbRecord?.equippedEffectId,
                royalCrownUnlocked = crownUnlocked,
                royalCrownClaimed = rtdbRecord?.crownClaimed ?: false,
                streakDays = local.streakDays
            )
            LudoDataState.Ready(profile)
        }
    }

    override fun refresh() {
        refreshNonce.value += 1
    }

    override suspend fun ensurePlayerRegistered(): LudoOperationResult<LudoProfile> {
        return registrationMutex.withLock {
            val firebaseUser = rtdbProvider.currentAuthenticatedUser()
                ?: return@withLock LudoOperationResult.Error("Sign in with Google or Email to claim your Royal Ludo Player ID.")
            val db = rtdbProvider.databaseOrNull()
                ?: return@withLock LudoOperationResult.Error("Firebase database is not initialized.")

            val uid = firebaseUser.uid
            val profileRef = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid)
            val registryRootRef = db.getReference(RoyalLudoRtdbPaths.PLAYER_ID_REGISTRY)

            val customLocalName = appPrefs.profileDisplayName.value.trim()
                .takeIf { it.isNotBlank() && it != "Koshvanta Explorer" }
            val resolvedName = customLocalName
                ?: firebaseUser.displayName?.takeIf { it.isNotBlank() }
                ?: "Koshvanta Player"
            val localPrefPhoto = appPrefs.profilePhotoUri.value.trim()
            val firebasePhoto = firebaseUser.photoUrl?.toString()?.trim()
            val provider = appPrefs.authProvider.value.ifBlank { "firebase" }
            val currentStreak = appPrefs.streakCount.value

            try {
                val existingSnapshot = profileRef.get().awaitResult()
                val existingId = existingSnapshot.child("playerId").getValue(String::class.java)
                val existingRtdbPhoto = existingSnapshot.child("photoUrl").getValue(String::class.java)
                val rtdbPhoto = AvatarResolver.resolveShareableRtdbPhotoUrl(
                    localPrefPhoto = localPrefPhoto,
                    firebasePhotoUrl = firebasePhoto,
                    existingRtdbPhoto = existingRtdbPhoto,
                    uid = uid
                )
                val resolvedPhoto = AvatarResolver.resolveLocalPhotoUrl(
                    localPrefPhoto = localPrefPhoto,
                    rtdbPhotoUrl = rtdbPhoto,
                    firebasePhotoUrl = firebasePhoto,
                    uid = uid
                )
                if (LudoPlayerId.isValidFormat(existingId)) {
                    val permanentId = existingId!!.trim().uppercase()
                    claimOrVerifyRegistry(registryRootRef, permanentId, uid)

                    val existingXp = (existingSnapshot.child("arenaXp").getValue(Long::class.java)
                        ?: existingSnapshot.child("xp").getValue(Long::class.java)
                        ?: 0L).coerceAtLeast(0L)
                    val levelInfo = RoyalLudoProgressionEngine.calculateLevelInfo(existingXp)
                    val totalMatches = existingSnapshot.child("totalMatches").getValue(Int::class.java) ?: 0
                    val wins = existingSnapshot.child("wins").getValue(Int::class.java) ?: 0
                    val losses = existingSnapshot.child("losses").getValue(Int::class.java) ?: 0
                    val draws = existingSnapshot.child("draws").getValue(Int::class.java) ?: 0
                    val existingCrownEligible = existingSnapshot.child("crownEligible").getValue(Boolean::class.java) ?: false
                    val shouldUnlockCrown = !existingCrownEligible && currentStreak >= RoyalLudoCrownEngine.REQUIRED_STREAK_DAYS

                    val identityPatch = buildMap<String, Any> {
                        put("uid", uid)
                        put("displayName", resolvedName)
                        put("photoUrl", rtdbPhoto)
                        put("authProvider", provider)
                        put("updatedAt", ServerValue.TIMESTAMP)
                        if (!existingSnapshot.hasChild("arenaXp")) put("arenaXp", existingXp)
                        if (!existingSnapshot.hasChild("arenaLevel")) put("arenaLevel", levelInfo.level)
                        if (!existingSnapshot.hasChild("totalMatches")) put("totalMatches", totalMatches)
                        if (!existingSnapshot.hasChild("wins")) put("wins", wins)
                        if (!existingSnapshot.hasChild("losses")) put("losses", losses)
                        if (!existingSnapshot.hasChild("draws")) put("draws", draws)
                        if (shouldUnlockCrown) {
                            put("crownEligible", true)
                            put("crownUnlockedAt", rtdbProvider.serverAdjustedNowMillis())
                        }
                    }
                    profileRef.updateChildren(identityPatch).awaitResult()
                    syncCrownEligibilityNodeIfNeeded(db, uid, currentStreak)
                    clearPendingId(uid)
                    refresh()
                    return@withLock LudoOperationResult.Success(
                        buildReadyProfile(
                            uid = uid,
                            playerId = permanentId,
                            displayName = resolvedName,
                            photoUrl = resolvedPhoto,
                            provider = provider,
                            arenaXp = existingXp,
                            stats = LudoPlayerStatistics(totalMatches, wins, losses, draws),
                            streakDays = currentStreak,
                            crownUnlocked = existingCrownEligible || currentStreak >= RoyalLudoCrownEngine.REQUIRED_STREAK_DAYS,
                            crownClaimed = existingSnapshot.child("crownClaimed").getValue(Boolean::class.java) ?: false
                        )
                    )
                }

                var reservedId: String? = null
                val pendingCandidate = getPendingId(uid)
                if (LudoPlayerId.isValidFormat(pendingCandidate)) {
                    if (claimOrVerifyRegistry(registryRootRef, pendingCandidate!!, uid)) {
                        reservedId = pendingCandidate
                    } else {
                        clearPendingId(uid)
                    }
                }

                var attempts = 0
                while (reservedId == null && attempts < MAX_ID_ATTEMPTS) {
                    attempts++
                    val candidate = RoyalLudoEngine.generateCandidatePlayerId()
                    savePendingId(uid, candidate)
                    if (claimOrVerifyRegistry(registryRootRef, candidate, uid)) {
                        reservedId = candidate
                    }
                }

                val finalPlayerId = reservedId
                    ?: return@withLock LudoOperationResult.Error("Unable to reserve a unique Player ID right now. Please retry.")

                val crownEligibleNow = currentStreak >= RoyalLudoCrownEngine.REQUIRED_STREAK_DAYS
                val payload = buildMap<String, Any> {
                    put("uid", uid)
                    put("playerId", finalPlayerId)
                    put("displayName", resolvedName)
                    put("photoUrl", rtdbPhoto)
                    put("authProvider", provider)
                    put("arenaXp", 0L)
                    put("arenaLevel", 1)
                    put("totalMatches", 0)
                    put("wins", 0)
                    put("losses", 0)
                    put("draws", 0)
                    put("crownEligible", crownEligibleNow)
                    put("crownClaimed", false)
                    if (crownEligibleNow) {
                        put("crownUnlockedAt", rtdbProvider.serverAdjustedNowMillis())
                    }
                    put("createdAt", ServerValue.TIMESTAMP)
                    put("updatedAt", ServerValue.TIMESTAMP)
                }
                profileRef.updateChildren(payload).awaitResult()
                syncCrownEligibilityNodeIfNeeded(db, uid, currentStreak)
                clearPendingId(uid)
                refresh()
                LudoOperationResult.Success(
                    buildReadyProfile(
                        uid = uid,
                        playerId = finalPlayerId,
                        displayName = resolvedName,
                        photoUrl = resolvedPhoto,
                        provider = provider,
                        arenaXp = 0L,
                        stats = LudoPlayerStatistics(),
                        streakDays = currentStreak,
                        crownUnlocked = crownEligibleNow,
                        crownClaimed = false
                    )
                )
            } catch (e: Exception) {
                LudoOperationResult.Error(e.message ?: "Failed to sync Royal Ludo profile.")
            }
        }
    }

    private suspend fun claimOrVerifyRegistry(
        registryRootRef: com.google.firebase.database.DatabaseReference,
        playerId: String,
        uid: String
    ): Boolean {
        val targetRef = registryRootRef.child(playerId)
        val outcome = targetRef.runTransactionSuspend { mutableData ->
            val currentUid = mutableData.child("uid").getValue(String::class.java)
            when {
                mutableData.value == null -> {
                    mutableData.value = mapOf(
                        "uid" to uid,
                        "playerId" to playerId,
                        "createdAt" to ServerValue.TIMESTAMP
                    )
                    Transaction.success(mutableData)
                }
                currentUid == uid -> Transaction.success(mutableData)
                else -> Transaction.abort()
            }
        }
        return outcome.committed && outcome.error == null &&
            outcome.snapshot?.child("uid")?.getValue(String::class.java) == uid
    }

    private suspend fun syncCrownEligibilityNodeIfNeeded(
        db: com.google.firebase.database.FirebaseDatabase,
        uid: String,
        currentStreak: Int
    ) {
        runCatching {
            val crownRef = db.getReference(RoyalLudoRtdbPaths.LUDO_CROWN).child(uid)
            val snap = crownRef.get().awaitResult()
            val now = rtdbProvider.serverAdjustedNowMillis()
            val alreadyEligible = snap.child("crownEligible").getValue(Boolean::class.java) ?: false
            val eligibleNow = alreadyEligible || currentStreak >= RoyalLudoCrownEngine.REQUIRED_STREAK_DAYS
            val updates = buildMap<String, Any> {
                put("uid", uid)
                put("streakDaysAtSync", currentStreak)
                put("crownEligible", eligibleNow)
                if (eligibleNow && !snap.hasChild("crownUnlockedAt")) {
                    put("crownUnlockedAt", now)
                }
                if (!snap.hasChild("crownClaimed")) {
                    put("crownClaimed", false)
                }
                put("updatedAt", ServerValue.TIMESTAMP)
            }
            crownRef.updateChildren(updates).awaitResult()
        }
    }

    private fun buildReadyProfile(
        uid: String,
        playerId: String,
        displayName: String,
        photoUrl: String,
        provider: String,
        arenaXp: Long,
        stats: LudoPlayerStatistics,
        streakDays: Int = 0,
        crownUnlocked: Boolean = false,
        crownClaimed: Boolean = false
    ): LudoProfile {
        val levelInfo = RoyalLudoProgressionEngine.calculateLevelInfo(arenaXp)
        return LudoProfile(
            uid = uid,
            displayName = displayName,
            photoUrl = photoUrl.ifBlank { null },
            authProviderLabel = when {
                provider.equals("google", ignoreCase = true) -> "Google Sign-In"
                provider.equals("email", ignoreCase = true) -> "Email Account"
                else -> "Firebase Account"
            },
            playerId = LudoPlayerId(playerId, LudoRegistrationStatus.REGISTERED),
            arenaRank = null,
            arenaLevel = levelInfo.level,
            arenaTitle = levelInfo.title,
            xp = levelInfo.totalXp,
            levelFloorXp = levelInfo.levelFloorXp,
            nextLevelXp = levelInfo.nextLevelXp,
            xpProgressRatio = levelInfo.progressRatio,
            statistics = stats,
            isOnline = true,
            isAuthenticated = true,
            royalCrownUnlocked = crownUnlocked,
            royalCrownClaimed = crownClaimed,
            streakDays = streakDays
        )
    }

    private fun savePendingId(uid: String, candidate: String) {
        pendingIdPrefs.edit().putString("$KEY_PENDING_PREFIX$uid", candidate).apply()
    }

    private fun getPendingId(uid: String): String? {
        return pendingIdPrefs.getString("$KEY_PENDING_PREFIX$uid", null)
    }

    private fun clearPendingId(uid: String) {
        pendingIdPrefs.edit().remove("$KEY_PENDING_PREFIX$uid").apply()
    }

    private data class RtdbLudoProfileRecord(
        val playerId: String?,
        val displayName: String?,
        val photoUrl: String?,
        val arenaXp: Long,
        val totalMatches: Int,
        val wins: Int,
        val losses: Int,
        val draws: Int,
        val equippedFrameId: String? = null,
        val equippedTitle: String? = null,
        val equippedBadgeId: String? = null,
        val equippedEffectId: String? = null,
        val crownEligible: Boolean = false,
        val crownClaimed: Boolean = false
    )

    private data class RankSortRow(
        val uid: String,
        val wins: Int,
        val totalMatches: Int,
        val arenaXp: Long,
        val displayName: String
    )

    private data class LocalIdentitySnapshot(
        val prefName: String,
        val prefPhoto: String,
        val prefSignedIn: Boolean,
        val prefProvider: String,
        val streakDays: Int
    )

    private companion object {
        const val PREFS_NAME = "royal_ludo_registration_prefs"
        const val KEY_PENDING_PREFIX = "pending_ksh_id_"
        const val MAX_ID_ATTEMPTS = 8
    }
}
