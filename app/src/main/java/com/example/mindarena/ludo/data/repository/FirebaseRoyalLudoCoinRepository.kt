package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.data.firebase.runTransactionSuspend
import com.example.mindarena.ludo.domain.engine.CoinSyncMutationResult
import com.example.mindarena.ludo.domain.engine.CosmeticPurchaseMutationResult
import com.example.mindarena.ludo.domain.engine.MatchRewardCreditMutationResult
import com.example.mindarena.ludo.domain.engine.PersistedCoinTransactionRecord
import com.example.mindarena.ludo.domain.engine.PersistedCoinWalletRecord
import com.example.mindarena.ludo.domain.engine.RoyalLudoClock
import com.example.mindarena.ludo.domain.engine.RoyalLudoCoinEngine
import com.example.mindarena.ludo.domain.engine.RoyalLudoCosmeticCatalog
import com.example.mindarena.ludo.domain.engine.SystemRoyalLudoClock
import com.example.mindarena.ludo.domain.model.LudoCoinTransaction
import com.example.mindarena.ludo.domain.model.LudoCoinTransactionType
import com.example.mindarena.ludo.domain.model.LudoCoinWallet
import com.example.mindarena.ludo.domain.model.LudoCosmeticCategory
import com.example.mindarena.ludo.domain.model.LudoCosmeticItem
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoPlayerCosmeticsState
import com.example.mindarena.ludo.domain.model.LudoProfileCosmeticSlot
import com.example.mindarena.ludo.domain.repository.LudoWalletSyncOutcome
import com.example.mindarena.ludo.domain.repository.RoyalLudoCoinRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Firebase RTDB repository for Royal Gold Coins wallet (/ludoWallets/{uid}),
 * transaction ledger (/ludoCoinTransactions/{uid}/{transactionId}),
 * and owned/equipped cosmetics (/ludoOwnedCosmetics/{uid} & /ludoProfiles/{uid}).
 *
 * Syncs RTDB /.info/serverTimeOffset when available to reduce device clock drift on
 * 72-hour zero-balance recovery checks (note: client-mediated enforcement without Cloud Functions).
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FirebaseRoyalLudoCoinRepository(
    context: Context,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context),
    private val clock: RoyalLudoClock = SystemRoyalLudoClock
) : RoyalLudoCoinRepository {

    private val walletMutex = Mutex()
    private var offsetListenerRegistered = false

    private fun ensureServerTimeOffsetListener() {
        if (offsetListenerRegistered) return
        val offsetRef = rtdbProvider.infoServerTimeOffsetRef() ?: return
        offsetListenerRegistered = true
        offsetRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val offset = snapshot.getValue(Long::class.java) ?: 0L
                rtdbProvider.updateServerTimeOffset(offset)
            }

            override fun onCancelled(error: DatabaseError) = Unit
        })
    }

    private suspend fun effectiveNowMillis(): Long {
        if (clock !== SystemRoyalLudoClock) return clock.nowMillis()
        ensureServerTimeOffsetListener()
        runCatching {
            val offset = rtdbProvider.infoServerTimeOffsetRef()?.get()?.awaitResult()
                ?.getValue(Long::class.java)
            if (offset != null) rtdbProvider.updateServerTimeOffset(offset)
        }
        return rtdbProvider.serverAdjustedNowMillis()
    }

    private fun currentNowMillis(): Long {
        return if (clock !== SystemRoyalLudoClock) {
            clock.nowMillis()
        } else {
            ensureServerTimeOffsetListener()
            rtdbProvider.serverAdjustedNowMillis()
        }
    }

    private fun observeAuthUid(): Flow<String?> = callbackFlow {
        if (!rtdbProvider.isFirebaseAvailable()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        ensureServerTimeOffsetListener()
        val auth = FirebaseAuth.getInstance()
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.takeIf { !it.isAnonymous }?.uid)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.takeIf { !it.isAnonymous }?.uid)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    private fun observeWalletRecord(uid: String?): Flow<PersistedCoinWalletRecord?> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(null)
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_WALLETS).child(uid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists()) {
                        trySend(null)
                    } else {
                        trySend(parseWalletSnapshot(uid, snapshot))
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    private fun observeTransactions(uid: String?): Flow<List<LudoCoinTransaction>> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(emptyList())
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_COIN_TRANSACTIONS)
                .child(uid)
                .orderByChild("createdAt")
                .limitToLast(50)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val items = snapshot.children.mapNotNull { parseTransactionSnapshot(uid, it) }
                        .sortedByDescending { it.createdAt }
                        .map { it.toDomain() }
                    trySend(items)
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(emptyList())
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    private fun observeOwnedCosmeticIds(uid: String?): Flow<Set<String>> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(emptySet())
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_OWNED_COSMETICS).child(uid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val ids = snapshot.children.mapNotNull { child ->
                        child.child("cosmeticId").getValue(String::class.java) ?: child.key
                    }.toSet()
                    trySend(ids)
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(emptySet())
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    private fun observeEquippedFromProfile(uid: String?): Flow<EquippedCosmeticsRaw> {
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) return flowOf(EquippedCosmeticsRaw())
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    trySend(
                        EquippedCosmeticsRaw(
                            boardSkinId = snapshot.child("equippedBoardSkinId").getValue(String::class.java)
                                ?: RoyalLudoCosmeticCatalog.DEFAULT_BOARD_ID,
                            diceSkinId = snapshot.child("equippedDiceSkinId").getValue(String::class.java)
                                ?: RoyalLudoCosmeticCatalog.DEFAULT_DICE_ID,
                            tokenSkinId = snapshot.child("equippedTokenSkinId").getValue(String::class.java)
                                ?: RoyalLudoCosmeticCatalog.DEFAULT_TOKEN_ID,
                            frameId = snapshot.child("equippedFrameId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            titleId = snapshot.child("equippedTitleId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            badgeId = snapshot.child("equippedBadgeId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            effectId = snapshot.child("equippedProfileEffectId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            roomThemeId = snapshot.child("equippedRoomThemeId").getValue(String::class.java)
                                ?: RoyalLudoCosmeticCatalog.DEFAULT_ROOM_ID,
                            celebrationId = snapshot.child("equippedCelebrationEffectId").getValue(String::class.java)
                                ?: RoyalLudoCosmeticCatalog.DEFAULT_CELEBRATION_ID
                        )
                    )
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(EquippedCosmeticsRaw())
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    private fun countdownTickerFlow(): Flow<Long> = flow {
        emit(currentNowMillis())
        while (true) {
            delay(30_000L)
            emit(currentNowMillis())
        }
    }

    override fun observeWallet(): Flow<LudoDataState<LudoCoinWallet>> {
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(
                    LudoDataState.Ready(
                        RoyalLudoCoinEngine.toDomainWallet(
                            record = null,
                            transactions = emptyList(),
                            nowMillis = currentNowMillis(),
                            isAuthenticated = false
                        )
                    )
                )
            } else {
                combine(
                    observeWalletRecord(uid),
                    observeTransactions(uid),
                    countdownTickerFlow()
                ) { record, txs, now ->
                    LudoDataState.Ready(
                        RoyalLudoCoinEngine.toDomainWallet(
                            record = record,
                            transactions = txs,
                            nowMillis = now,
                            isAuthenticated = true
                        )
                    )
                }
            }
        }
    }

    override fun observeCosmeticsState(): Flow<LudoDataState<LudoPlayerCosmeticsState>> {
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(LudoDataState.Ready(LudoPlayerCosmeticsState()))
            } else {
                combine(
                    observeOwnedCosmeticIds(uid),
                    observeEquippedFromProfile(uid)
                ) { ownedIds, equipped ->
                    LudoDataState.Ready(
                        LudoPlayerCosmeticsState(
                            ownedIds = ownedIds,
                            equippedBoardSkinId = equipped.boardSkinId,
                            equippedDiceSkinId = equipped.diceSkinId,
                            equippedTokenSkinId = equipped.tokenSkinId,
                            equippedProfileFrameId = equipped.frameId,
                            equippedProfileTitleId = equipped.titleId,
                            equippedProfileBadgeId = equipped.badgeId,
                            equippedProfileEffectId = equipped.effectId,
                            equippedRoomThemeId = equipped.roomThemeId,
                            equippedCelebrationEffectId = equipped.celebrationId
                        )
                    )
                }
            }
        }
    }

    override suspend fun syncWalletOnEntry(): LudoOperationResult<LudoWalletSyncOutcome> {
        return walletMutex.withLock {
            val user = rtdbProvider.currentAuthenticatedUser()
                ?: return@withLock LudoOperationResult.Error("Sign in required to sync Royal Gold Coins.")
            val db = rtdbProvider.databaseOrNull()
                ?: return@withLock LudoOperationResult.Error("Firebase database is unavailable.")

            val uid = user.uid
            val walletRef = db.getReference(RoyalLudoRtdbPaths.LUDO_WALLETS).child(uid)
            val txRootRef = db.getReference(RoyalLudoRtdbPaths.LUDO_COIN_TRANSACTIONS).child(uid)

            try {
                val existingTxSnap = txRootRef.orderByChild("createdAt").limitToLast(60).get().awaitResult()
                val existingKeys = existingTxSnap.children.mapNotNull {
                    it.child("idempotencyKey").getValue(String::class.java) ?: it.key
                }.toSet()

                val now = effectiveNowMillis()
                var mutationResult: CoinSyncMutationResult? = null
                val txOutcome = walletRef.runTransactionSuspend { mutable ->
                    val existingRecord = if (mutable.value == null) null else parseWalletMutable(uid, mutable)
                    val eval = RoyalLudoCoinEngine.syncOnEntry(
                        existing = existingRecord,
                        uid = uid,
                        nowMillis = now,
                        existingIdempotencyKeys = existingKeys
                    )
                    mutationResult = eval
                    mutable.value = encodeWalletRecord(eval.wallet)
                    Transaction.success(mutable)
                }

                val committedEval = mutationResult
                if (!txOutcome.committed || txOutcome.error != null || committedEval == null) {
                    return@withLock LudoOperationResult.Error(
                        txOutcome.error?.message ?: "Unable to sync Royal Gold Coin wallet."
                    )
                }

                val newTx = committedEval.newTransaction
                if (newTx != null) {
                    writeTransactionIdempotently(txRootRef, newTx)
                    if (committedEval.grantedReplenishment) {
                        db.getReference(RoyalLudoRtdbPaths.LUDO_STATISTICS).child(uid)
                            .child("recoveryBonusesReceived")
                            .setValue(committedEval.wallet.recoveryBonusCount)
                            .awaitResult()
                        db.getReference(RoyalLudoRtdbPaths.LUDO_STATISTICS).child(uid)
                            .child("totalCoinsEarned")
                            .setValue(committedEval.wallet.totalCoinsEarned)
                            .awaitResult()
                    } else if (committedEval.grantedWelcomeBonus) {
                        db.getReference(RoyalLudoRtdbPaths.LUDO_STATISTICS).child(uid)
                            .child("totalCoinsEarned")
                            .setValue(committedEval.wallet.totalCoinsEarned)
                            .awaitResult()
                    }
                }

                val recentTxs = txRootRef.orderByChild("createdAt").limitToLast(50).get().awaitResult()
                    .children.mapNotNull { parseTransactionSnapshot(uid, it) }
                    .sortedByDescending { it.createdAt }
                    .map { it.toDomain() }

                val domainWallet = RoyalLudoCoinEngine.toDomainWallet(
                    record = committedEval.wallet,
                    transactions = recentTxs,
                    nowMillis = now,
                    isAuthenticated = true
                )
                LudoOperationResult.Success(
                    LudoWalletSyncOutcome(
                        wallet = domainWallet,
                        grantedWelcomeBonus = committedEval.grantedWelcomeBonus,
                        grantedReplenishment = committedEval.grantedReplenishment
                    )
                )
            } catch (e: Exception) {
                LudoOperationResult.Error(e.message ?: "Failed to sync Royal Gold Coin wallet.")
            }
        }
    }

    override suspend fun purchaseCosmetic(
        item: LudoCosmeticItem,
        arenaLevel: Int
    ): LudoOperationResult<LudoPlayerCosmeticsState> {
        return walletMutex.withLock {
            val user = rtdbProvider.currentAuthenticatedUser()
                ?: return@withLock LudoOperationResult.Error("Sign in required to purchase cosmetics.")
            val db = rtdbProvider.databaseOrNull()
                ?: return@withLock LudoOperationResult.Error("Firebase database is unavailable.")

            val uid = user.uid
            val walletRef = db.getReference(RoyalLudoRtdbPaths.LUDO_WALLETS).child(uid)
            val txRootRef = db.getReference(RoyalLudoRtdbPaths.LUDO_COIN_TRANSACTIONS).child(uid)
            val ownedRootRef = db.getReference(RoyalLudoRtdbPaths.LUDO_OWNED_COSMETICS).child(uid)
            val purchaseKey = RoyalLudoCoinEngine.cosmeticPurchaseIdempotencyKey(item.cosmeticId, uid)

            try {
                val ownedSnap = ownedRootRef.get().awaitResult()
                val ownedIds = ownedSnap.children.mapNotNull {
                    it.child("cosmeticId").getValue(String::class.java) ?: it.key
                }.toSet()
                val existingTxSnap = txRootRef.child(purchaseKey).get().awaitResult()
                val existingKeys = if (existingTxSnap.exists()) setOf(purchaseKey) else emptySet()

                val now = effectiveNowMillis()
                var rejectionReason: String? = null
                var appliedResult: CosmeticPurchaseMutationResult.Applied? = null

                val outcome = walletRef.runTransactionSuspend { mutable ->
                    val existingRecord = if (mutable.value == null) null else parseWalletMutable(uid, mutable)
                    when (
                        val eval = RoyalLudoCoinEngine.purchaseCosmetic(
                            existing = existingRecord,
                            uid = uid,
                            item = item,
                            ownedCosmeticIds = ownedIds,
                            arenaLevel = arenaLevel,
                            nowMillis = now,
                            existingIdempotencyKeys = existingKeys
                        )
                    ) {
                        is CosmeticPurchaseMutationResult.Rejected -> {
                            rejectionReason = eval.reason
                            Transaction.abort()
                        }
                        is CosmeticPurchaseMutationResult.Applied -> {
                            appliedResult = eval
                            mutable.value = encodeWalletRecord(eval.wallet)
                            Transaction.success(mutable)
                        }
                    }
                }

                val applied = appliedResult
                if (!outcome.committed || outcome.error != null || applied == null) {
                    return@withLock LudoOperationResult.Error(
                        rejectionReason ?: outcome.error?.message ?: "Unable to complete cosmetic purchase."
                    )
                }

                if (!applied.alreadyOwned) {
                    applied.transaction?.let { tx ->
                        writeTransactionIdempotently(txRootRef, tx)
                    }
                    ownedRootRef.child(item.cosmeticId).setValue(
                        mapOf(
                            "cosmeticId" to item.cosmeticId,
                            "uid" to uid,
                            "category" to item.category.name,
                            "pricePaid" to item.priceCoins,
                            "purchasedAt" to now,
                            "transactionId" to purchaseKey,
                            "source" to "STORE"
                        )
                    ).awaitResult()

                    val statsRef = db.getReference(RoyalLudoRtdbPaths.LUDO_STATISTICS).child(uid)
                    statsRef.updateChildren(
                        mapOf(
                            "totalCoinsSpent" to applied.wallet.totalCoinsSpent,
                            "cosmeticPurchasesCount" to (ownedIds + item.cosmeticId).size
                        )
                    ).awaitResult()
                }

                // Auto-equip newly unlocked/purchased cosmetic for instant delight
                equipCosmeticInternal(db, uid, item)
                val updated = readCurrentCosmeticsState(db, uid)
                LudoOperationResult.Success(updated)
            } catch (e: Exception) {
                LudoOperationResult.Error(e.message ?: "Cosmetic purchase failed.")
            }
        }
    }

    override suspend fun equipCosmetic(item: LudoCosmeticItem): LudoOperationResult<LudoPlayerCosmeticsState> {
        val user = rtdbProvider.currentAuthenticatedUser()
            ?: return LudoOperationResult.Error("Sign in required.")
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database is unavailable.")
        val uid = user.uid
        return try {
            if (!item.isDefaultFree) {
                val ownedSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_OWNED_COSMETICS)
                    .child(uid)
                    .child(item.cosmeticId)
                    .get()
                    .awaitResult()
                if (!ownedSnap.exists()) {
                    return LudoOperationResult.Error("Purchase ${item.name} first to equip it.")
                }
            }
            equipCosmeticInternal(db, uid, item)
            LudoOperationResult.Success(readCurrentCosmeticsState(db, uid))
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to equip cosmetic.")
        }
    }

    override suspend fun unequipProfileCosmetic(slot: LudoProfileCosmeticSlot): LudoOperationResult<LudoPlayerCosmeticsState> {
        val user = rtdbProvider.currentAuthenticatedUser()
            ?: return LudoOperationResult.Error("Sign in required.")
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database is unavailable.")
        val uid = user.uid
        return try {
            val field = when (slot) {
                LudoProfileCosmeticSlot.FRAME -> "equippedFrameId"
                LudoProfileCosmeticSlot.TITLE -> "equippedTitleId"
                LudoProfileCosmeticSlot.BADGE -> "equippedBadgeId"
                LudoProfileCosmeticSlot.EFFECT -> "equippedProfileEffectId"
                LudoProfileCosmeticSlot.NONE -> return LudoOperationResult.Error("Invalid profile cosmetic slot.")
            }
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child(field).removeValue().awaitResult()
            if (slot == LudoProfileCosmeticSlot.TITLE) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("equippedTitle").removeValue().awaitResult()
                db.getReference(RoyalLudoRtdbPaths.LUDO_LEADERBOARD).child(uid).child("equippedTitle").removeValue().awaitResult()
            }
            if (slot == LudoProfileCosmeticSlot.FRAME) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_LEADERBOARD).child(uid).child("equippedFrameId").removeValue().awaitResult()
            }
            if (slot == LudoProfileCosmeticSlot.BADGE) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_LEADERBOARD).child(uid).child("equippedBadgeId").removeValue().awaitResult()
            }
            LudoOperationResult.Success(readCurrentCosmeticsState(db, uid))
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to unequip cosmetic.")
        }
    }

    suspend fun creditMatchRewardsIdempotently(
        uid: String,
        matchId: String,
        baseRewardCoins: Long,
        skillBonusCoins: Long,
        matchFormatLabel: String
    ): MatchRewardCreditMutationResult? {
        val db = rtdbProvider.databaseOrNull() ?: return null
        if (uid.isBlank() || matchId.isBlank()) return null

        return walletMutex.withLock {
            val walletRef = db.getReference(RoyalLudoRtdbPaths.LUDO_WALLETS).child(uid)
            val txRootRef = db.getReference(RoyalLudoRtdbPaths.LUDO_COIN_TRANSACTIONS).child(uid)
            val baseKey = RoyalLudoCoinEngine.matchBaseRewardIdempotencyKey(matchId, uid)
            val skillKey = RoyalLudoCoinEngine.skillBonusIdempotencyKey(matchId, uid)

            val existingKeys = mutableSetOf<String>()
            if (txRootRef.child(baseKey).get().awaitResult().exists()) existingKeys.add(baseKey)
            if (txRootRef.child(skillKey).get().awaitResult().exists()) existingKeys.add(skillKey)

            val now = effectiveNowMillis()
            var evalResult: MatchRewardCreditMutationResult? = null
            val outcome = walletRef.runTransactionSuspend { mutable ->
                val existingRecord = if (mutable.value == null) null else parseWalletMutable(uid, mutable)
                val eval = RoyalLudoCoinEngine.creditMatchRewards(
                    existing = existingRecord,
                    uid = uid,
                    matchId = matchId,
                    baseRewardCoins = baseRewardCoins,
                    skillBonusCoins = skillBonusCoins,
                    matchFormatLabel = matchFormatLabel,
                    nowMillis = now,
                    existingIdempotencyKeys = existingKeys
                )
                evalResult = eval
                mutable.value = encodeWalletRecord(eval.wallet)
                Transaction.success(mutable)
            }

            val committed = evalResult
            if (!outcome.committed || outcome.error != null || committed == null) {
                return@withLock null
            }

            committed.transactions.forEach { tx ->
                writeTransactionIdempotently(txRootRef, tx)
            }
            committed
        }
    }

    @Deprecated("All Royal Ludo matches are 0-coin free entry per Section 5.")
    override suspend fun debitMatchEntryCost(
        roomId: String,
        mode: LudoGameMode
    ): LudoOperationResult<LudoCoinWallet> {
        return when (val sync = syncWalletOnEntry()) {
            is LudoOperationResult.Success -> LudoOperationResult.Success(sync.data.wallet)
            is LudoOperationResult.Error -> sync
        }
    }

    private suspend fun equipCosmeticInternal(
        db: com.google.firebase.database.FirebaseDatabase,
        uid: String,
        item: LudoCosmeticItem
    ) {
        val profilePatch = mutableMapOf<String, Any>(
            "updatedAt" to ServerValue.TIMESTAMP
        )
        val leaderboardPatch = mutableMapOf<String, Any>()
        when (item.category) {
            LudoCosmeticCategory.BOARD_SKIN -> profilePatch["equippedBoardSkinId"] = item.cosmeticId
            LudoCosmeticCategory.DICE_SKIN -> profilePatch["equippedDiceSkinId"] = item.cosmeticId
            LudoCosmeticCategory.TOKEN_SKIN -> profilePatch["equippedTokenSkinId"] = item.cosmeticId
            LudoCosmeticCategory.ROOM_CUSTOMIZATION -> profilePatch["equippedRoomThemeId"] = item.cosmeticId
            LudoCosmeticCategory.CELEBRATION_EFFECT -> profilePatch["equippedCelebrationEffectId"] = item.cosmeticId
            LudoCosmeticCategory.PROFILE_CUSTOMIZATION -> when (item.profileSlot) {
                LudoProfileCosmeticSlot.FRAME -> {
                    profilePatch["equippedFrameId"] = item.cosmeticId
                    leaderboardPatch["equippedFrameId"] = item.cosmeticId
                }
                LudoProfileCosmeticSlot.TITLE -> {
                    val titleDisplay = RoyalLudoCosmeticCatalog.titleTextForId(item.cosmeticId) ?: item.name
                    profilePatch["equippedTitleId"] = item.cosmeticId
                    profilePatch["equippedTitle"] = titleDisplay
                    leaderboardPatch["equippedTitle"] = titleDisplay
                }
                LudoProfileCosmeticSlot.BADGE -> {
                    profilePatch["equippedBadgeId"] = item.cosmeticId
                    leaderboardPatch["equippedBadgeId"] = item.cosmeticId
                }
                LudoProfileCosmeticSlot.EFFECT -> profilePatch["equippedProfileEffectId"] = item.cosmeticId
                LudoProfileCosmeticSlot.NONE -> Unit
            }
        }
        db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).updateChildren(profilePatch).awaitResult()
        if (leaderboardPatch.isNotEmpty()) {
            val lbRef = db.getReference(RoyalLudoRtdbPaths.LUDO_LEADERBOARD).child(uid)
            val lbSnap = lbRef.get().awaitResult()
            if (lbSnap.exists()) {
                lbRef.updateChildren(leaderboardPatch).awaitResult()
            }
        }
    }

    private suspend fun readCurrentCosmeticsState(
        db: com.google.firebase.database.FirebaseDatabase,
        uid: String
    ): LudoPlayerCosmeticsState {
        val ownedSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_OWNED_COSMETICS).child(uid).get().awaitResult()
        val ownedIds = ownedSnap.children.mapNotNull {
            it.child("cosmeticId").getValue(String::class.java) ?: it.key
        }.toSet()
        val pSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).get().awaitResult()
        return LudoPlayerCosmeticsState(
            ownedIds = ownedIds,
            equippedBoardSkinId = pSnap.child("equippedBoardSkinId").getValue(String::class.java)
                ?: RoyalLudoCosmeticCatalog.DEFAULT_BOARD_ID,
            equippedDiceSkinId = pSnap.child("equippedDiceSkinId").getValue(String::class.java)
                ?: RoyalLudoCosmeticCatalog.DEFAULT_DICE_ID,
            equippedTokenSkinId = pSnap.child("equippedTokenSkinId").getValue(String::class.java)
                ?: RoyalLudoCosmeticCatalog.DEFAULT_TOKEN_ID,
            equippedProfileFrameId = pSnap.child("equippedFrameId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            equippedProfileTitleId = pSnap.child("equippedTitleId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            equippedProfileBadgeId = pSnap.child("equippedBadgeId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            equippedProfileEffectId = pSnap.child("equippedProfileEffectId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            equippedRoomThemeId = pSnap.child("equippedRoomThemeId").getValue(String::class.java)
                ?: RoyalLudoCosmeticCatalog.DEFAULT_ROOM_ID,
            equippedCelebrationEffectId = pSnap.child("equippedCelebrationEffectId").getValue(String::class.java)
                ?: RoyalLudoCosmeticCatalog.DEFAULT_CELEBRATION_ID
        )
    }

    private suspend fun writeTransactionIdempotently(
        txRootRef: DatabaseReference,
        tx: PersistedCoinTransactionRecord
    ) {
        txRootRef.child(tx.transactionId).runTransactionSuspend { mutable ->
            if (mutable.value != null) {
                Transaction.success(mutable)
            } else {
                mutable.value = buildMap<String, Any?> {
                    put("transactionId", tx.transactionId)
                    put("uid", tx.uid)
                    put("type", tx.type.name)
                    put("amount", tx.amount)
                    put("balanceBefore", tx.balanceBefore)
                    put("balanceAfter", tx.balanceAfter)
                    put("reason", tx.reason)
                    if (!tx.roomId.isNullOrBlank()) put("roomId", tx.roomId)
                    if (!tx.cosmeticId.isNullOrBlank()) put("cosmeticId", tx.cosmeticId)
                    put("createdAt", tx.createdAt)
                    put("idempotencyKey", tx.idempotencyKey)
                }
                Transaction.success(mutable)
            }
        }
    }

    private fun encodeWalletRecord(record: PersistedCoinWalletRecord): Map<String, Any?> {
        return buildMap {
            put("uid", record.uid)
            put("balance", record.balance.coerceAtLeast(0L))
            put("firstBonusClaimed", record.firstBonusClaimed)
            put("firstBonusGrantedAt", record.firstBonusGrantedAt)
            put("zeroBalanceSince", record.zeroBalanceSince)
            put("replenishmentEligibleAt", record.replenishmentEligibleAt)
            put("lastReplenishmentAt", record.lastReplenishmentAt)
            put("lastTransactionId", record.lastTransactionId)
            put("walletCreatedAt", record.walletCreatedAt)
            put("updatedAt", record.updatedAt)
            put("totalCoinsEarned", record.totalCoinsEarned.coerceAtLeast(0L))
            put("totalCoinsSpent", record.totalCoinsSpent.coerceAtLeast(0L))
            put("recoveryBonusCount", record.recoveryBonusCount.coerceAtLeast(0))
            put("lastRecoveryCycleId", record.lastRecoveryCycleId)
            put("recoveryBonusEligible", record.recoveryBonusEligible)
        }
    }

    private fun parseWalletSnapshot(uid: String, snap: DataSnapshot): PersistedCoinWalletRecord {
        val firstClaimed = snap.child("firstBonusClaimed").getValue(Boolean::class.java) ?: false
        return PersistedCoinWalletRecord(
            uid = snap.child("uid").getValue(String::class.java) ?: uid,
            balance = (snap.child("balance").getValue(Long::class.java) ?: 0L).coerceAtLeast(0L),
            firstBonusClaimed = firstClaimed,
            firstBonusGrantedAt = snap.child("firstBonusGrantedAt").getValue(Long::class.java),
            zeroBalanceSince = snap.child("zeroBalanceSince").getValue(Long::class.java),
            replenishmentEligibleAt = snap.child("replenishmentEligibleAt").getValue(Long::class.java),
            lastReplenishmentAt = snap.child("lastReplenishmentAt").getValue(Long::class.java),
            lastTransactionId = snap.child("lastTransactionId").getValue(String::class.java),
            walletCreatedAt = snap.child("walletCreatedAt").getValue(Long::class.java) ?: 0L,
            updatedAt = snap.child("updatedAt").getValue(Long::class.java) ?: 0L,
            totalCoinsEarned = snap.child("totalCoinsEarned").getValue(Long::class.java)
                ?: if (firstClaimed) 1_000L else 0L,
            totalCoinsSpent = snap.child("totalCoinsSpent").getValue(Long::class.java) ?: 0L,
            recoveryBonusCount = snap.child("recoveryBonusCount").getValue(Int::class.java) ?: 0,
            lastRecoveryCycleId = snap.child("lastRecoveryCycleId").getValue(String::class.java),
            recoveryBonusEligible = snap.child("recoveryBonusEligible").getValue(Boolean::class.java) ?: false
        )
    }

    private fun parseWalletMutable(uid: String, mutable: MutableData): PersistedCoinWalletRecord {
        val firstClaimed = mutable.child("firstBonusClaimed").getValue(Boolean::class.java) ?: false
        return PersistedCoinWalletRecord(
            uid = mutable.child("uid").getValue(String::class.java) ?: uid,
            balance = (mutable.child("balance").getValue(Long::class.java) ?: 0L).coerceAtLeast(0L),
            firstBonusClaimed = firstClaimed,
            firstBonusGrantedAt = mutable.child("firstBonusGrantedAt").getValue(Long::class.java),
            zeroBalanceSince = mutable.child("zeroBalanceSince").getValue(Long::class.java),
            replenishmentEligibleAt = mutable.child("replenishmentEligibleAt").getValue(Long::class.java),
            lastReplenishmentAt = mutable.child("lastReplenishmentAt").getValue(Long::class.java),
            lastTransactionId = mutable.child("lastTransactionId").getValue(String::class.java),
            walletCreatedAt = mutable.child("walletCreatedAt").getValue(Long::class.java) ?: 0L,
            updatedAt = mutable.child("updatedAt").getValue(Long::class.java) ?: 0L,
            totalCoinsEarned = mutable.child("totalCoinsEarned").getValue(Long::class.java)
                ?: if (firstClaimed) 1_000L else 0L,
            totalCoinsSpent = mutable.child("totalCoinsSpent").getValue(Long::class.java) ?: 0L,
            recoveryBonusCount = mutable.child("recoveryBonusCount").getValue(Int::class.java) ?: 0,
            lastRecoveryCycleId = mutable.child("lastRecoveryCycleId").getValue(String::class.java),
            recoveryBonusEligible = mutable.child("recoveryBonusEligible").getValue(Boolean::class.java) ?: false
        )
    }

    private fun parseTransactionSnapshot(uid: String, snap: DataSnapshot): PersistedCoinTransactionRecord? {
        val txId = snap.child("transactionId").getValue(String::class.java) ?: snap.key ?: return null
        val typeName = snap.child("type").getValue(String::class.java)
        val type = LudoCoinTransactionType.entries.firstOrNull { it.name == typeName }
            ?: LudoCoinTransactionType.FIRST_TIME_BONUS
        return PersistedCoinTransactionRecord(
            transactionId = txId,
            uid = snap.child("uid").getValue(String::class.java) ?: uid,
            type = type,
            amount = snap.child("amount").getValue(Long::class.java) ?: 0L,
            balanceBefore = snap.child("balanceBefore").getValue(Long::class.java) ?: 0L,
            balanceAfter = snap.child("balanceAfter").getValue(Long::class.java) ?: 0L,
            reason = snap.child("reason").getValue(String::class.java) ?: type.label,
            roomId = snap.child("roomId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L,
            idempotencyKey = snap.child("idempotencyKey").getValue(String::class.java) ?: txId,
            cosmeticId = snap.child("cosmeticId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
        )
    }

    private data class EquippedCosmeticsRaw(
        val boardSkinId: String = RoyalLudoCosmeticCatalog.DEFAULT_BOARD_ID,
        val diceSkinId: String = RoyalLudoCosmeticCatalog.DEFAULT_DICE_ID,
        val tokenSkinId: String = RoyalLudoCosmeticCatalog.DEFAULT_TOKEN_ID,
        val frameId: String? = null,
        val titleId: String? = null,
        val badgeId: String? = null,
        val effectId: String? = null,
        val roomThemeId: String = RoyalLudoCosmeticCatalog.DEFAULT_ROOM_ID,
        val celebrationId: String = RoyalLudoCosmeticCatalog.DEFAULT_CELEBRATION_ID
    )

    companion object {
        fun formatEligibilityDateTime(millis: Long?): String {
            if (millis == null || millis <= 0L) return "Pending calculation"
            return SimpleDateFormat("MMM d, yyyy 'at' hh:mm a", Locale.getDefault()).format(Date(millis))
        }
    }
}
