package com.example.mindarena.social.data

import android.content.Context
import com.example.mindarena.cardgames.data.FirebaseCardGamesRepository
import com.example.mindarena.cardgames.domain.CardRoomStatus
import com.example.mindarena.cardgames.domain.CardRoomType
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoPresenceRepository
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoRoomRepository
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoFriendRequestStatus
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoInvitationStatus
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRoomStatus
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.snakesladders.data.FirebaseSnakesLaddersRepository
import com.example.mindarena.snakesladders.domain.SnakesLaddersCapacity
import com.example.mindarena.snakesladders.domain.SnakesLaddersFinishRule
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomStatus
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomType
import com.example.mindarena.social.domain.PendingSocialGameJoin
import com.example.mindarena.social.domain.PlayInviteGameOption
import com.example.mindarena.social.domain.SocialConversationSummary
import com.example.mindarena.social.domain.SocialDeliveryStatus
import com.example.mindarena.social.domain.SocialDirectMessage
import com.example.mindarena.social.domain.SocialFriend
import com.example.mindarena.social.domain.SocialFriendRequest
import com.example.mindarena.social.domain.SocialInvitePrivacy
import com.example.mindarena.social.domain.SocialMessagingPrivacy
import com.example.mindarena.social.domain.SocialNotification
import com.example.mindarena.social.domain.SocialNotificationType
import com.example.mindarena.social.domain.SocialPresenceActivity
import com.example.mindarena.social.domain.SocialPresenceInfo
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.domain.SocialSpectatorPrivacy
import com.example.mindarena.social.domain.SocialUserSummary
import com.example.mindarena.social.domain.SpectatableGameSuite
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * Primary Firebase RTDB repository for KUSHWANTA's Social Ecosystem:
 * - Permanent KSH-XXXXXX directory lookup & atomic mutual friendships
 * - Incoming & Sent friend requests (Accept / Decline / Cancel / Remove)
 * - Real-time presence + live spectator eligibility per friend
 * - 1:1 Direct Messaging with Sent/Delivered/Read receipts, typing indicators & unread counts
 * - Global Cross-Game Play Invitations with exact roomId joining
 * - Persistent In-App Notification Center with deduplication & expiry cleanup
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseSocialRepository(
    context: Context,
    val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context),
    private val presenceRepo: FirebaseRoyalLudoPresenceRepository = FirebaseRoyalLudoPresenceRepository(context, rtdbProvider),
    val ludoRoomRepo: FirebaseRoyalLudoRoomRepository = FirebaseRoyalLudoRoomRepository(context, presenceRepo, rtdbProvider),
    val slRepo: FirebaseSnakesLaddersRepository = FirebaseSnakesLaddersRepository(context, rtdbProvider),
    val cardRepo: FirebaseCardGamesRepository = FirebaseCardGamesRepository(context, rtdbProvider)
) {

    fun observeAuthUid(): Flow<String?> = callbackFlow {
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

    fun observePresenceMap(): Flow<Map<String, SocialPresenceInfo>> = callbackFlow {
        val db = rtdbProvider.databaseOrNull()
        if (db == null) {
            trySend(emptyMap())
            awaitClose { }
            return@callbackFlow
        }
        val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, SocialPresenceInfo>()
                snapshot.children.forEach { child ->
                    val uid = child.key ?: return@forEach
                    val isOnline = child.child("isOnline").getValue(Boolean::class.java) ?: false
                    val roomId = child.child("currentRoomId").getValue(String::class.java).orEmpty()
                    val suite = child.child("currentGameSuite").getValue(String::class.java).orEmpty()
                    val label = child.child("currentGameLabel").getValue(String::class.java).orEmpty()
                    val spectatingMatchId = child.child("currentSpectatingMatchId").getValue(String::class.java).orEmpty()
                    val rawAct = child.child("activityStatus").getValue(String::class.java).orEmpty()
                    val activity = when {
                        !isOnline -> SocialPresenceActivity.OFFLINE
                        rawAct == SocialPresenceActivity.SPECTATING.name || spectatingMatchId.isNotBlank() ->
                            SocialPresenceActivity.SPECTATING
                        rawAct == SocialPresenceActivity.IN_GAME.name || (roomId.isNotBlank() && suite.isNotBlank()) ->
                            SocialPresenceActivity.IN_GAME
                        else -> SocialPresenceActivity.ONLINE
                    }
                    map[uid] = SocialPresenceInfo(
                        isOnline = isOnline,
                        activityStatus = activity,
                        lastSeenAt = child.child("lastSeenAt").getValue(Long::class.java) ?: 0L,
                        currentRoomId = roomId,
                        currentGameSuite = suite,
                        currentGameLabel = label,
                        currentSpectatingMatchId = spectatingMatchId
                    )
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

    private fun observeKeySet(path: String): Flow<Set<String>> = observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(emptySet())
        } else {
            callbackFlow {
                val ref = db.getReference(path).child(uid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        trySend(snapshot.children.mapNotNull { it.key }.toSet())
                    }

                    override fun onCancelled(error: DatabaseError) {
                        trySend(emptySet())
                    }
                }
                ref.addValueEventListener(listener)
                awaitClose { ref.removeEventListener(listener) }
            }
        }
    }

    private fun observeSpectatorSettingsMap(): Flow<Map<String, Pair<SocialSpectatorPrivacy, Boolean>>> = callbackFlow {
        val db = rtdbProvider.databaseOrNull()
        if (db == null) {
            trySend(emptyMap())
            awaitClose { }
            return@callbackFlow
        }
        val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SETTINGS)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, Pair<SocialSpectatorPrivacy, Boolean>>()
                snapshot.children.forEach { child ->
                    val uid = child.key ?: return@forEach
                    val raw = child.child("privacy").getValue(String::class.java)
                    val parsed = SocialSpectatorPrivacy.entries.firstOrNull { it.name == raw }
                        ?: SocialSpectatorPrivacy.FRIENDS_ONLY
                    val showOnline = child.child("showOnlineActivity").getValue(Boolean::class.java) ?: true
                    map[uid] = parsed to showOnline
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

    private fun observeUnreadCountsMap(): Flow<Map<String, Int>> = observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(emptyMap())
        } else {
            callbackFlow {
                val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_UNREAD).child(uid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val map = mutableMapOf<String, Int>()
                        snapshot.children.forEach { c ->
                            val convId = c.key ?: return@forEach
                            map[convId] = (c.getValue(Int::class.java) ?: 0).coerceAtLeast(0)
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
        }
    }

    fun observeFriends(): Flow<LudoDataState<List<SocialFriend>>> = observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(LudoDataState.Ready(emptyList()))
        } else {
            val rawFriendsFlow = callbackFlow<List<SocialFriend>> {
                val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(uid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val list = snapshot.children.mapNotNull { c ->
                            val fUid = c.child("uid").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                            SocialFriend(
                                uid = fUid,
                                playerId = c.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                                displayName = c.child("displayName").getValue(String::class.java) ?: "Player",
                                photoUrl = c.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                arenaLevel = c.child("arenaLevel").getValue(Int::class.java) ?: 1,
                                addedAt = c.child("addedAt").getValue(Long::class.java) ?: 0L
                            )
                        }
                        trySend(list)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        trySend(emptyList())
                    }
                }
                ref.addValueEventListener(listener)
                awaitClose { ref.removeEventListener(listener) }
            }

            val safetyFlow = combine(
                observeKeySet(RoyalLudoRtdbPaths.SOCIAL_BLOCKS),
                observeKeySet(RoyalLudoRtdbPaths.SOCIAL_BLOCKED_BY),
                observeKeySet(RoyalLudoRtdbPaths.SOCIAL_MUTES)
            ) { blocks, blockedBy, mutes ->
                Triple(blocks, blockedBy, mutes)
            }

            combine(
                rawFriendsFlow,
                observePresenceMap(),
                safetyFlow,
                observeSpectatorSettingsMap(),
                observeUnreadCountsMap()
            ) { rawFriends, presenceMap, safety, specSettings, unreadMap ->
                val (blocks, blockedBy, mutes) = safety
                val enriched = rawFriends.map { f ->
                    val (privacy, showOnline) = specSettings[f.uid] ?: (SocialSpectatorPrivacy.FRIENDS_ONLY to true)
                    val pres = if (showOnline) presenceMap[f.uid] ?: SocialPresenceInfo() else SocialPresenceInfo()
                    val isBlocked = f.uid in blocks || f.uid in blockedBy
                    val convId = SocialPureRules.conversationId(uid, f.uid)
                    val (canSpec, reason) = SocialPureRules.evaluateSpectateEligibility(
                        viewerUid = uid,
                        targetUid = f.uid,
                        areFriends = true,
                        isBlockedEitherWay = isBlocked,
                        presence = pres,
                        isMatchActuallyLive = pres.activityStatus == SocialPresenceActivity.IN_GAME && pres.currentRoomId.isNotBlank(),
                        spectatorPrivacy = privacy,
                        isViewerKicked = false
                    )
                    f.copy(
                        presence = if (isBlocked) SocialPresenceInfo() else pres,
                        canSpectate = canSpec,
                        spectateReason = reason,
                        isMuted = f.uid in mutes,
                        isBlocked = isBlocked,
                        unreadMessageCount = unreadMap[convId] ?: 0
                    )
                }.sortedWith(
                    compareByDescending<SocialFriend> { it.canSpectate }
                        .thenByDescending { it.presence.isOnline }
                        .thenByDescending { it.unreadMessageCount }
                        .thenBy { it.displayName.lowercase() }
                )
                LudoDataState.Ready(enriched)
            }
        }
    }

    fun observeIncomingRequests(): Flow<LudoDataState<List<SocialFriendRequest>>> =
        observeRequestsNode(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS, isIncoming = true)

    fun observeSentRequests(): Flow<LudoDataState<List<SocialFriendRequest>>> =
        observeRequestsNode(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT, isIncoming = false)

    private fun observeRequestsNode(
        rootPath: String,
        isIncoming: Boolean
    ): Flow<LudoDataState<List<SocialFriendRequest>>> = observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(LudoDataState.Ready(emptyList()))
        } else {
            callbackFlow {
                val ref = db.getReference(rootPath).child(uid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val list = snapshot.children.mapNotNull { c ->
                            val reqId = c.child("requestId").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                            val statusName = c.child("status").getValue(String::class.java)
                            val status = LudoFriendRequestStatus.entries.firstOrNull { it.name == statusName }
                                ?: LudoFriendRequestStatus.PENDING
                            if (status != LudoFriendRequestStatus.PENDING) return@mapNotNull null
                            SocialFriendRequest(
                                requestId = reqId,
                                senderUid = c.child("senderUid").getValue(String::class.java).orEmpty(),
                                senderName = c.child("senderName").getValue(String::class.java) ?: "Player",
                                senderPhotoUrl = c.child("senderPhotoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                senderPlayerId = c.child("senderPlayerId").getValue(String::class.java) ?: "KSH-000000",
                                senderArenaLevel = c.child("senderArenaLevel").getValue(Int::class.java) ?: 1,
                                receiverUid = c.child("receiverUid").getValue(String::class.java) ?: if (isIncoming) uid else "",
                                receiverName = c.child("receiverName").getValue(String::class.java).orEmpty(),
                                receiverPhotoUrl = c.child("receiverPhotoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                receiverPlayerId = c.child("receiverPlayerId").getValue(String::class.java).orEmpty(),
                                status = status,
                                createdAt = c.child("createdAt").getValue(Long::class.java) ?: 0L
                            )
                        }.sortedByDescending { it.createdAt }
                        trySend(LudoDataState.Ready(list))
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

    suspend fun searchPlayerByKshId(query: String): LudoOperationResult<SocialUserSummary> {
        val clean = query.trim().uppercase()
        if (!SocialPureRules.isValidKshQuery(clean)) {
            return LudoOperationResult.Error("Enter a valid Player ID like KSH-123456")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val selfUid = rtdbProvider.currentAuthenticatedUser()?.uid
        return try {
            val regSnap = db.getReference(RoyalLudoRtdbPaths.PLAYER_ID_REGISTRY).child(clean).get().awaitResult()
            val targetUid = regSnap.child("uid").getValue(String::class.java)
                ?: return LudoOperationResult.Error("No Kushwanta player found with ID $clean.")
            if (targetUid == selfUid) {
                return LudoOperationResult.Error("That is your own Player ID ($clean).")
            }
            if (!selfUid.isNullOrBlank() && isBlockedEitherWay(selfUid, targetUid)) {
                return LudoOperationResult.Error("Cannot view or request this player due to a block setting.")
            }
            val profileSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(targetUid).get().awaitResult()
            if (!profileSnap.exists()) {
                return LudoOperationResult.Error("Player profile $clean is not active yet.")
            }
            val presSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).child(targetUid).get().awaitResult()
            val isOnline = presSnap.child("isOnline").getValue(Boolean::class.java) ?: false
            val activity = if (isOnline) SocialPresenceActivity.ONLINE else SocialPresenceActivity.OFFLINE
            LudoOperationResult.Success(
                SocialUserSummary(
                    uid = targetUid,
                    playerId = profileSnap.child("playerId").getValue(String::class.java) ?: clean,
                    displayName = profileSnap.child("displayName").getValue(String::class.java) ?: "Player",
                    photoUrl = profileSnap.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                    arenaLevel = profileSnap.child("arenaLevel").getValue(Int::class.java) ?: 1,
                    presence = SocialPresenceInfo(isOnline = isOnline, activityStatus = activity)
                )
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to search Player ID directory.")
        }
    }

    suspend fun sendFriendRequest(
        sender: LudoProfile,
        target: SocialUserSummary
    ): LudoOperationResult<Unit> {
        val senderUid = sender.uid
        val senderPlayerId = sender.playerId.rawCode
        if (senderUid.isNullOrBlank() || senderPlayerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in and finish Player ID setup first.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val rootRef = db.reference

        return try {
            val alreadyFriend = rootRef.child(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(senderUid).child(target.uid).get().awaitResult().exists()
            val blocked = isBlockedEitherWay(senderUid, target.uid)
            val sentSnap = rootRef.child(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT).child(senderUid).get().awaitResult()
            val hasOutgoing = sentSnap.children.any {
                it.child("receiverUid").getValue(String::class.java) == target.uid &&
                    it.child("status").getValue(String::class.java) == LudoFriendRequestStatus.PENDING.name
            }
            val inboxSnap = rootRef.child(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS).child(senderUid).get().awaitResult()
            val hasIncoming = inboxSnap.children.any {
                it.child("senderUid").getValue(String::class.java) == target.uid &&
                    it.child("status").getValue(String::class.java) == LudoFriendRequestStatus.PENDING.name
            }

            SocialPureRules.validateFriendRequestEligibility(
                senderUid = senderUid,
                targetUid = target.uid,
                alreadyFriends = alreadyFriend,
                isBlockedEitherWay = blocked,
                hasOutgoingPending = hasOutgoing,
                hasIncomingPendingFromTarget = hasIncoming
            )?.let { return LudoOperationResult.Error(it) }

            val requestId = UUID.randomUUID().toString()
            val reqPayload = mapOf(
                "requestId" to requestId,
                "senderUid" to senderUid,
                "senderName" to sender.displayName,
                "senderPhotoUrl" to (sender.photoUrl ?: ""),
                "senderPlayerId" to senderPlayerId,
                "senderArenaLevel" to sender.arenaLevel,
                "receiverUid" to target.uid,
                "receiverName" to target.displayName,
                "receiverPhotoUrl" to (target.photoUrl ?: ""),
                "receiverPlayerId" to target.playerId,
                "status" to LudoFriendRequestStatus.PENDING.name,
                "createdAt" to ServerValue.TIMESTAMP
            )
            val notifId = "fr_$requestId"
            val notifPayload = buildNotificationPayload(
                notificationId = notifId,
                type = SocialNotificationType.FRIEND_REQUEST_RECEIVED,
                actorUid = senderUid,
                actorName = sender.displayName,
                actorPlayerId = senderPlayerId,
                title = "New Friend Request",
                body = "${sender.displayName} ($senderPlayerId) wants to be friends.",
                relatedId = requestId
            )

            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS}/${target.uid}/$requestId" to reqPayload,
                "${RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT}/$senderUid/$requestId" to reqPayload,
                "${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/${target.uid}/$notifId" to notifPayload
            )
            rootRef.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to send friend request.")
        }
    }

    suspend fun acceptFriendRequest(
        receiver: LudoProfile,
        request: SocialFriendRequest
    ): LudoOperationResult<Unit> {
        val receiverUid = receiver.uid
        val receiverPlayerId = receiver.playerId.rawCode
        if (receiverUid.isNullOrBlank() || receiverPlayerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in to accept friend requests.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val rootRef = db.reference

        return try {
            if (isBlockedEitherWay(receiverUid, request.senderUid)) {
                return LudoOperationResult.Error("Cannot accept request while either account is blocked.")
            }
            val currentReq = rootRef.child(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS)
                .child(receiverUid)
                .child(request.requestId)
                .get()
                .awaitResult()
            val statusStr = currentReq.child("status").getValue(String::class.java)
            if (!currentReq.exists() || statusStr != LudoFriendRequestStatus.PENDING.name) {
                return LudoOperationResult.Error("This friend request is no longer pending.")
            }

            val forReceiver = mapOf(
                "uid" to request.senderUid,
                "displayName" to request.senderName,
                "photoUrl" to (request.senderPhotoUrl ?: ""),
                "playerId" to request.senderPlayerId,
                "arenaLevel" to request.senderArenaLevel,
                "addedAt" to ServerValue.TIMESTAMP
            )
            val forSender = mapOf(
                "uid" to receiverUid,
                "displayName" to receiver.displayName,
                "photoUrl" to (receiver.photoUrl ?: ""),
                "playerId" to receiverPlayerId,
                "arenaLevel" to receiver.arenaLevel,
                "addedAt" to ServerValue.TIMESTAMP
            )
            val notifId = "fra_${request.requestId}"
            val notifPayload = buildNotificationPayload(
                notificationId = notifId,
                type = SocialNotificationType.FRIEND_REQUEST_ACCEPTED,
                actorUid = receiverUid,
                actorName = receiver.displayName,
                actorPlayerId = receiverPlayerId,
                title = "Friend Request Accepted",
                body = "${receiver.displayName} is now in your Friends list.",
                relatedId = receiverUid
            )

            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.LUDO_FRIENDS}/$receiverUid/${request.senderUid}" to forReceiver,
                "${RoyalLudoRtdbPaths.LUDO_FRIENDS}/${request.senderUid}/$receiverUid" to forSender,
                "${RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS}/$receiverUid/${request.requestId}/status" to LudoFriendRequestStatus.ACCEPTED.name,
                "${RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT}/${request.senderUid}/${request.requestId}/status" to LudoFriendRequestStatus.ACCEPTED.name,
                "${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/${request.senderUid}/$notifId" to notifPayload
            )
            rootRef.updateChildren(updates).awaitResult()

            val verifyA = rootRef.child(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(receiverUid).child(request.senderUid).get().awaitResult().exists()
            val verifyB = rootRef.child(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(request.senderUid).child(receiverUid).get().awaitResult().exists()
            if (!verifyA || !verifyB) {
                return LudoOperationResult.Error("Mutual friendship verification failed. Please retry.")
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to accept friend request.")
        }
    }

    suspend fun declineFriendRequest(receiverUid: String, request: SocialFriendRequest): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS}/$receiverUid/${request.requestId}/status" to LudoFriendRequestStatus.DECLINED.name,
                "${RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT}/${request.senderUid}/${request.requestId}/status" to LudoFriendRequestStatus.DECLINED.name
            )
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to decline request.")
        }
    }

    suspend fun cancelSentFriendRequest(senderUid: String, request: SocialFriendRequest): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS}/${request.receiverUid}/${request.requestId}/status" to "CANCELLED",
                "${RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT}/$senderUid/${request.requestId}/status" to "CANCELLED"
            )
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to cancel friend request.")
        }
    }

    suspend fun removeFriend(selfUid: String, friendUid: String): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.LUDO_FRIENDS}/$selfUid/$friendUid" to null,
                "${RoyalLudoRtdbPaths.LUDO_FRIENDS}/$friendUid/$selfUid" to null
            )
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to remove friend.")
        }
    }

    // ---- 1:1 Direct Private Messaging ----

    fun observeConversations(friends: List<SocialFriend>): Flow<List<SocialConversationSummary>> =
        observeAuthUid().flatMapLatest { selfUid ->
            val db = rtdbProvider.databaseOrNull()
            if (selfUid.isNullOrBlank() || db == null) {
                flowOf(emptyList())
            } else {
                val convFlow = callbackFlow<Map<String, DataSnapshot>> {
                    val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_USER_CONVERSATIONS).child(selfUid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val mine = mutableMapOf<String, DataSnapshot>()
                            snapshot.children.forEach { c ->
                                c.key?.let { mine[it] = c }
                            }
                            trySend(mine)
                        }

                        override fun onCancelled(error: DatabaseError) {
                            trySend(emptyMap())
                        }
                    }
                    ref.addValueEventListener(listener)
                    awaitClose { ref.removeEventListener(listener) }
                }

                combine(convFlow, observeUnreadCountsMap()) { convSnaps, unread ->
                    val friendByUid = friends.associateBy { it.uid }
                    convSnaps.entries.mapNotNull { (convId, snap) ->
                        val otherUid = snap.child("otherUid").getValue(String::class.java)
                            ?.takeIf { it.isNotBlank() && it != selfUid }
                            ?: snap.child("participants").children.mapNotNull { it.key }.firstOrNull { it != selfUid }
                            ?: return@mapNotNull null
                        val friend = friendByUid[otherUid]
                        SocialConversationSummary(
                            conversationId = convId,
                            otherUid = otherUid,
                            otherName = friend?.displayName
                                ?: snap.child("otherName").getValue(String::class.java)
                                ?: snap.child("memberNames").child(otherUid).getValue(String::class.java)
                                ?: "Friend",
                            otherPlayerId = friend?.playerId
                                ?: snap.child("otherPlayerId").getValue(String::class.java)
                                ?: snap.child("memberPlayerIds").child(otherUid).getValue(String::class.java)
                                ?: "KSH-000000",
                            otherPhotoUrl = friend?.photoUrl
                                ?: snap.child("otherPhotoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                                ?: snap.child("memberPhotos").child(otherUid).getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            lastMessageText = snap.child("lastMessageText").getValue(String::class.java).orEmpty(),
                            lastMessageSenderUid = snap.child("lastMessageSenderUid").getValue(String::class.java).orEmpty(),
                            lastMessageAt = snap.child("lastMessageAt").getValue(Long::class.java) ?: 0L,
                            unreadCount = unread[convId] ?: 0,
                            isMuted = friend?.isMuted == true,
                            isBlocked = friend?.isBlocked == true,
                            presence = friend?.presence ?: SocialPresenceInfo()
                        )
                    }.sortedByDescending { it.lastMessageAt }
                }
            }
        }

    fun observeDirectMessages(otherUid: String): Flow<LudoDataState<List<SocialDirectMessage>>> =
        observeAuthUid().flatMapLatest { selfUid ->
            val db = rtdbProvider.databaseOrNull()
            if (selfUid.isNullOrBlank() || otherUid.isBlank() || db == null) {
                flowOf(LudoDataState.Ready(emptyList()))
            } else {
                val convId = SocialPureRules.conversationId(selfUid, otherUid)
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_MESSAGES)
                        .child(convId)
                        .orderByChild("createdAt")
                        .limitToLast(120)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val msgs = snapshot.children.mapNotNull { c ->
                                val id = c.child("messageId").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                                val sUid = c.child("senderUid").getValue(String::class.java).orEmpty()
                                val rUid = c.child("receiverUid").getValue(String::class.java).orEmpty()
                                val text = c.child("text").getValue(String::class.java).orEmpty()
                                val created = c.child("createdAt").getValue(Long::class.java) ?: 0L
                                val delivered = c.child("deliveredAt").getValue(Long::class.java) ?: 0L
                                val read = c.child("readAt").getValue(Long::class.java) ?: 0L
                                val msg = SocialDirectMessage(
                                    messageId = id,
                                    conversationId = convId,
                                    senderUid = sUid,
                                    receiverUid = rUid,
                                    text = text,
                                    createdAt = created,
                                    deliveredAt = delivered,
                                    readAt = read
                                )
                                msg.copy(status = SocialPureRules.deriveDeliveryStatus(sUid, selfUid, msg))
                            }.sortedBy { it.createdAt }
                            trySend(LudoDataState.Ready(msgs))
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

    fun observeOtherUserTyping(otherUid: String): Flow<Boolean> = observeAuthUid().flatMapLatest { selfUid ->
        val db = rtdbProvider.databaseOrNull()
        if (selfUid.isNullOrBlank() || otherUid.isBlank() || db == null) {
            flowOf(false)
        } else {
            val convId = SocialPureRules.conversationId(selfUid, otherUid)
            callbackFlow {
                val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_TYPING).child(convId).child(otherUid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val typing = snapshot.child("isTyping").getValue(Boolean::class.java) == true
                        val updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L
                        val fresh = updatedAt == 0L || (rtdbProvider.serverAdjustedNowMillis() - updatedAt) < SocialPureRules.TYPING_STALE_MILLIS
                        trySend(typing && fresh)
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

    suspend fun setTypingStatus(otherUid: String, isTyping: Boolean) {
        val selfUid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return
        val db = rtdbProvider.databaseOrNull() ?: return
        val convId = SocialPureRules.conversationId(selfUid, otherUid)
        val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_TYPING).child(convId).child(selfUid)
        runCatching {
            if (isTyping) {
                ref.onDisconnect().removeValue()
                ref.setValue(mapOf("isTyping" to true, "updatedAt" to ServerValue.TIMESTAMP)).awaitResult()
            } else {
                ref.removeValue().awaitResult()
            }
        }
    }

    suspend fun sendDirectMessage(
        sender: LudoProfile,
        friend: SocialFriend,
        rawText: String,
        messageIdOverride: String? = null
    ): LudoOperationResult<SocialDirectMessage> {
        val selfUid = sender.uid
        val selfPlayerId = sender.playerId.rawCode ?: "KSH-000000"
        if (selfUid.isNullOrBlank()) return LudoOperationResult.Error("Sign in to send messages.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val rootRef = db.reference

        return try {
            val areFriends = rootRef.child(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(selfUid).child(friend.uid).get().awaitResult().exists()
            val blocked = isBlockedEitherWay(selfUid, friend.uid)
            val privacySnap = rootRef.child(RoyalLudoRtdbPaths.SOCIAL_PRIVACY).child(friend.uid).get().awaitResult()
            val recMsgPrivacy = SocialMessagingPrivacy.entries.firstOrNull {
                it.name == privacySnap.child("messagingPrivacy").getValue(String::class.java)
            } ?: SocialMessagingPrivacy.FRIENDS_ONLY

            SocialPureRules.validateDirectMessageSend(
                senderUid = selfUid,
                receiverUid = friend.uid,
                rawText = rawText,
                areFriends = areFriends,
                isBlockedEitherWay = blocked,
                receiverMessagingPrivacy = recMsgPrivacy
            )?.let { return LudoOperationResult.Error(it) }

            val cleanText = rawText.trim()
            val convId = SocialPureRules.conversationId(selfUid, friend.uid)
            val messageId = messageIdOverride ?: (rootRef.child(RoyalLudoRtdbPaths.SOCIAL_MESSAGES).child(convId).push().key ?: UUID.randomUUID().toString())
            val msgPayload = mapOf(
                "messageId" to messageId,
                "conversationId" to convId,
                "senderUid" to selfUid,
                "receiverUid" to friend.uid,
                "text" to cleanText,
                "createdAt" to ServerValue.TIMESTAMP,
                "deliveredAt" to 0L,
                "readAt" to 0L
            )
            val convMetaUpdates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.SOCIAL_MESSAGES}/$convId/$messageId" to msgPayload,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/conversationId" to convId,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/participants/$selfUid" to true,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/participants/${friend.uid}" to true,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/memberNames/$selfUid" to sender.displayName,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/memberNames/${friend.uid}" to friend.displayName,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/memberPlayerIds/$selfUid" to selfPlayerId,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/memberPlayerIds/${friend.uid}" to friend.playerId,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/memberPhotos/$selfUid" to (sender.photoUrl ?: ""),
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/memberPhotos/${friend.uid}" to (friend.photoUrl ?: ""),
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/lastMessageText" to cleanText,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/lastMessageSenderUid" to selfUid,
                "${RoyalLudoRtdbPaths.SOCIAL_CONVERSATIONS}/$convId/lastMessageAt" to ServerValue.TIMESTAMP,
                "${RoyalLudoRtdbPaths.SOCIAL_USER_CONVERSATIONS}/$selfUid/$convId" to mapOf(
                    "conversationId" to convId,
                    "otherUid" to friend.uid,
                    "otherName" to friend.displayName,
                    "otherPlayerId" to friend.playerId,
                    "otherPhotoUrl" to (friend.photoUrl ?: ""),
                    "lastMessageText" to cleanText,
                    "lastMessageSenderUid" to selfUid,
                    "lastMessageAt" to ServerValue.TIMESTAMP
                ),
                "${RoyalLudoRtdbPaths.SOCIAL_USER_CONVERSATIONS}/${friend.uid}/$convId" to mapOf(
                    "conversationId" to convId,
                    "otherUid" to selfUid,
                    "otherName" to sender.displayName,
                    "otherPlayerId" to selfPlayerId,
                    "otherPhotoUrl" to (sender.photoUrl ?: ""),
                    "lastMessageText" to cleanText,
                    "lastMessageSenderUid" to selfUid,
                    "lastMessageAt" to ServerValue.TIMESTAMP
                ),
                "${RoyalLudoRtdbPaths.SOCIAL_TYPING}/$convId/$selfUid" to null
            )

            // Increment recipient unread count and append notification if not muted by recipient
            val curUnread = rootRef.child(RoyalLudoRtdbPaths.SOCIAL_UNREAD)
                .child(friend.uid).child(convId).get().awaitResult().getValue(Int::class.java) ?: 0
            convMetaUpdates["${RoyalLudoRtdbPaths.SOCIAL_UNREAD}/${friend.uid}/$convId"] = curUnread + 1

            val recipientMutedSender = rootRef.child(RoyalLudoRtdbPaths.SOCIAL_MUTES)
                .child(friend.uid).child(selfUid).get().awaitResult().exists()
            if (!recipientMutedSender) {
                val notifId = "dm_$convId"
                convMetaUpdates["${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/${friend.uid}/$notifId"] = buildNotificationPayload(
                    notificationId = notifId,
                    type = SocialNotificationType.NEW_DIRECT_MESSAGE,
                    actorUid = selfUid,
                    actorName = sender.displayName,
                    actorPlayerId = selfPlayerId,
                    title = "Message from ${sender.displayName}",
                    body = cleanText.take(90),
                    relatedId = selfUid
                )
            }

            rootRef.updateChildren(convMetaUpdates).awaitResult()
            LudoOperationResult.Success(
                SocialDirectMessage(
                    messageId = messageId,
                    conversationId = convId,
                    senderUid = selfUid,
                    receiverUid = friend.uid,
                    text = cleanText,
                    createdAt = rtdbProvider.serverAdjustedNowMillis(),
                    status = SocialDeliveryStatus.SENT
                )
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to send message.")
        }
    }

    suspend fun markConversationDelivered(convId: String, selfUid: String, messages: List<SocialDirectMessage>) {
        val db = rtdbProvider.databaseOrNull() ?: return
        val pending = messages.filter { it.receiverUid == selfUid && it.deliveredAt == 0L }
        if (pending.isEmpty()) return
        val updates = hashMapOf<String, Any?>()
        pending.forEach { msg ->
            updates["${RoyalLudoRtdbPaths.SOCIAL_MESSAGES}/$convId/${msg.messageId}/deliveredAt"] = ServerValue.TIMESTAMP
        }
        runCatching { db.reference.updateChildren(updates).awaitResult() }
    }

    suspend fun markConversationDeliveredById(convId: String, selfUid: String) {
        val db = rtdbProvider.databaseOrNull() ?: return
        runCatching {
            val snap = db.getReference(RoyalLudoRtdbPaths.SOCIAL_MESSAGES)
                .child(convId)
                .orderByChild("createdAt")
                .limitToLast(40)
                .get()
                .awaitResult()
            val updates = hashMapOf<String, Any?>()
            snap.children.forEach { c ->
                val rUid = c.child("receiverUid").getValue(String::class.java)
                val delivered = c.child("deliveredAt").getValue(Long::class.java) ?: 0L
                val msgId = c.key
                if (rUid == selfUid && delivered == 0L && !msgId.isNullOrBlank()) {
                    updates["${RoyalLudoRtdbPaths.SOCIAL_MESSAGES}/$convId/$msgId/deliveredAt"] = ServerValue.TIMESTAMP
                }
            }
            if (updates.isNotEmpty()) {
                db.reference.updateChildren(updates).awaitResult()
            }
        }
    }

    suspend fun markConversationRead(convId: String, selfUid: String, messages: List<SocialDirectMessage>) {
        val db = rtdbProvider.databaseOrNull() ?: return
        val updates = hashMapOf<String, Any?>()
        messages.filter { it.receiverUid == selfUid && it.readAt == 0L }.forEach { msg ->
            if (msg.deliveredAt == 0L) {
                updates["${RoyalLudoRtdbPaths.SOCIAL_MESSAGES}/$convId/${msg.messageId}/deliveredAt"] = ServerValue.TIMESTAMP
            }
            updates["${RoyalLudoRtdbPaths.SOCIAL_MESSAGES}/$convId/${msg.messageId}/readAt"] = ServerValue.TIMESTAMP
        }
        updates["${RoyalLudoRtdbPaths.SOCIAL_UNREAD}/$selfUid/$convId"] = 0
        runCatching { db.reference.updateChildren(updates).awaitResult() }
    }

    // ---- Global Cross-Game Play Invitations ----

    fun observeIncomingInvitationsAllSuites(): Flow<List<LudoInvitation>> = observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(emptyList())
        } else {
            callbackFlow {
                val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS).child(uid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val now = System.currentTimeMillis()
                        val invites = snapshot.children.mapNotNull { c ->
                            val invId = c.child("invitationId").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                            val suite = c.child("gameSuite").getValue(String::class.java)?.takeIf { it.isNotBlank() } ?: "ROYAL_LUDO"
                            val modeName = c.child("gameMode").getValue(String::class.java)
                            val mode = LudoGameMode.entries.firstOrNull { it.name == modeName } ?: LudoGameMode.CLASSIC
                            val capInt = c.child("maxPlayers").getValue(Int::class.java) ?: 4
                            val cap = LudoMatchCapacity.entries.firstOrNull { it.playerCount == capInt } ?: LudoMatchCapacity.FOUR_PLAYER
                            val format = LudoMatchFormat.fromRawOrCapacity(c.child("matchFormat").getValue(String::class.java), cap)
                            val invite = LudoInvitation(
                                invitationId = invId,
                                senderUid = c.child("senderUid").getValue(String::class.java).orEmpty(),
                                senderName = c.child("senderName").getValue(String::class.java) ?: "Player",
                                senderPhotoUrl = c.child("senderPhotoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                senderPlayerId = c.child("senderPlayerId").getValue(String::class.java) ?: "KSH-000000",
                                mode = mode,
                                capacity = cap,
                                playTier = LudoPlayTier.FREE_PLAY,
                                roomCode = c.child("roomCode").getValue(String::class.java).orEmpty(),
                                isUiPreviewOnly = false,
                                roomId = c.child("roomId").getValue(String::class.java).orEmpty(),
                                createdAt = c.child("createdAt").getValue(Long::class.java) ?: 0L,
                                expiresAt = c.child("expiresAt").getValue(Long::class.java) ?: 0L,
                                statusName = c.child("status").getValue(String::class.java) ?: LudoInvitationStatus.PENDING.name,
                                matchFormat = format,
                                gameSuite = suite,
                                gameVariantLabel = c.child("gameVariantLabel").getValue(String::class.java).orEmpty()
                            )
                            if (RoyalLudoEngine.isInvitationActionable(invite, now)) invite else null
                        }.sortedByDescending { it.createdAt }
                        trySend(invites)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        trySend(emptyList())
                    }
                }
                ref.addValueEventListener(listener)
                awaitClose { ref.removeEventListener(listener) }
            }
        }
    }

    suspend fun createRoomAndSendPlayInvite(
        sender: LudoProfile,
        friend: SocialFriend,
        option: PlayInviteGameOption
    ): LudoOperationResult<PendingSocialGameJoin> {
        val selfUid = sender.uid ?: return LudoOperationResult.Error("Sign in before inviting friends.")
        val senderPlayerId = sender.playerId.rawCode ?: return LudoOperationResult.Error("Complete Player ID setup first.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")

        val friendPresence = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).child(friend.uid).get().awaitResult()
        val isOnline = friendPresence.child("isOnline").getValue(Boolean::class.java) == true
        val privSnap = db.getReference(RoyalLudoRtdbPaths.SOCIAL_PRIVACY).child(friend.uid).get().awaitResult()
        val invPrivacy = SocialInvitePrivacy.entries.firstOrNull {
            it.name == privSnap.child("invitePrivacy").getValue(String::class.java)
        } ?: SocialInvitePrivacy.FRIENDS_ONLY
        val blocked = isBlockedEitherWay(selfUid, friend.uid)
        val areFriends = db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(selfUid).child(friend.uid).get().awaitResult().exists()

        SocialPureRules.validatePlayInviteSend(
            senderUid = selfUid,
            receiverUid = friend.uid,
            areFriends = areFriends,
            isBlockedEitherWay = blocked,
            receiverInvitePrivacy = invPrivacy,
            receiverIsOnline = isOnline,
            roomId = "pending_create",
            duplicatePendingForSameRoom = false
        )?.let { return LudoOperationResult.Error(it) }

        val createdJoin = when (option.suiteKey) {
            "ROYAL_LUDO" -> {
                val cap = if (option.maxPlayers == 2) LudoMatchCapacity.TWO_PLAYER else LudoMatchCapacity.FOUR_PLAYER
                val res = ludoRoomRepo.createPrivateRoom(
                    profile = sender,
                    mode = option.ludoMode ?: LudoGameMode.CLASSIC,
                    capacity = cap,
                    preferredColor = LudoTokenColor.RED,
                    playTier = LudoPlayTier.FREE_PLAY
                )
                when (res) {
                    is LudoOperationResult.Error -> return res
                    is LudoOperationResult.Success -> PendingSocialGameJoin("ROYAL_LUDO", res.data.roomId, res.data.roomCode, option.title)
                }
            }
            "SNAKES_LADDERS" -> {
                val cap = if (option.maxPlayers == 2) SnakesLaddersCapacity.TWO_PLAYER else SnakesLaddersCapacity.FOUR_PLAYER
                when (val res = slRepo.createRoom(sender, SnakesLaddersRoomType.PRIVATE, cap, SnakesLaddersFinishRule.EXACT_ROLL_REQUIRED)) {
                    is LudoOperationResult.Error -> return res
                    is LudoOperationResult.Success -> PendingSocialGameJoin("SNAKES_LADDERS", res.data.roomId, res.data.roomCode, option.title)
                }
            }
            else -> {
                val gt = option.cardGameType ?: return LudoOperationResult.Error("Unsupported game option.")
                when (val res = cardRepo.createRoom(sender, CardRoomType.PRIVATE, gt, option.maxPlayers, true)) {
                    is LudoOperationResult.Error -> return res
                    is LudoOperationResult.Success -> PendingSocialGameJoin("CARD_GAMES", res.data.roomId, res.data.roomCode, option.title)
                }
            }
        }

        val sendRes = sendInviteToExistingRoom(
            sender = sender,
            senderPlayerId = senderPlayerId,
            friend = friend,
            roomId = createdJoin.roomId,
            roomCode = createdJoin.roomCode,
            maxPlayers = option.maxPlayers,
            gameSuite = createdJoin.gameSuite,
            variantLabel = option.title
        )
        return when (sendRes) {
            is LudoOperationResult.Error -> sendRes
            is LudoOperationResult.Success -> LudoOperationResult.Success(createdJoin)
        }
    }

    suspend fun sendInviteToExistingRoom(
        sender: LudoProfile,
        senderPlayerId: String,
        friend: SocialFriend,
        roomId: String,
        roomCode: String,
        maxPlayers: Int,
        gameSuite: String,
        variantLabel: String
    ): LudoOperationResult<Unit> {
        val selfUid = sender.uid ?: return LudoOperationResult.Error("Sign in first.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val areFriends = db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(selfUid).child(friend.uid).get().awaitResult().exists()
            val blocked = isBlockedEitherWay(selfUid, friend.uid)
            val privSnap = db.getReference(RoyalLudoRtdbPaths.SOCIAL_PRIVACY).child(friend.uid).get().awaitResult()
            val invPrivacy = SocialInvitePrivacy.entries.firstOrNull {
                it.name == privSnap.child("invitePrivacy").getValue(String::class.java)
            } ?: SocialInvitePrivacy.FRIENDS_ONLY
            val isOnline = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).child(friend.uid).child("isOnline").get().awaitResult().getValue(Boolean::class.java) == true

            val existingInvites = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS).child(friend.uid).get().awaitResult()
            val now = System.currentTimeMillis()
            val duplicate = existingInvites.children.any { c ->
                c.child("roomId").getValue(String::class.java) == roomId &&
                    c.child("senderUid").getValue(String::class.java) == selfUid &&
                    c.child("status").getValue(String::class.java) == LudoInvitationStatus.PENDING.name &&
                    (c.child("expiresAt").getValue(Long::class.java) ?: 0L) > now
            }

            SocialPureRules.validatePlayInviteSend(
                senderUid = selfUid,
                receiverUid = friend.uid,
                areFriends = areFriends,
                isBlockedEitherWay = blocked,
                receiverInvitePrivacy = invPrivacy,
                receiverIsOnline = isOnline,
                roomId = roomId,
                duplicatePendingForSameRoom = duplicate
            )?.let { return LudoOperationResult.Error(it) }

            val invitationId = UUID.randomUUID().toString()
            val payload = mapOf(
                "invitationId" to invitationId,
                "roomId" to roomId,
                "roomCode" to roomCode,
                "senderUid" to selfUid,
                "senderName" to sender.displayName,
                "senderPhotoUrl" to (sender.photoUrl ?: ""),
                "senderPlayerId" to senderPlayerId,
                "receiverUid" to friend.uid,
                "gameMode" to LudoGameMode.CLASSIC.name,
                "maxPlayers" to maxPlayers.coerceIn(2, 4),
                "matchFormat" to if (maxPlayers == 2) "SOLO_2P" else "SOLO_4P",
                "gameSuite" to gameSuite,
                "gameVariantLabel" to variantLabel,
                "status" to LudoInvitationStatus.PENDING.name,
                "createdAt" to now,
                "expiresAt" to (now + SocialPureRules.INVITATION_TTL_MILLIS)
            )
            val notifId = "inv_$invitationId"
            val notifPayload = buildNotificationPayload(
                notificationId = notifId,
                type = SocialNotificationType.PLAY_INVITATION_RECEIVED,
                actorUid = selfUid,
                actorName = sender.displayName,
                actorPlayerId = senderPlayerId,
                title = "Play Invitation",
                body = "${sender.displayName} invited you to $variantLabel (Room $roomCode)",
                relatedId = invitationId,
                extraSuite = gameSuite,
                extraRoomCode = roomCode
            )
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS}/${friend.uid}/$invitationId" to payload,
                "${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/${friend.uid}/$notifId" to notifPayload
            )
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to send play invitation.")
        }
    }

    suspend fun acceptPlayInvitation(
        receiver: LudoProfile,
        invitation: LudoInvitation
    ): LudoOperationResult<PendingSocialGameJoin> {
        val receiverUid = receiver.uid ?: return LudoOperationResult.Error("Sign in to accept match invitations.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        if (!RoyalLudoEngine.isInvitationActionable(invitation, System.currentTimeMillis())) {
            markInviteAndNotify(db, receiver, invitation, LudoInvitationStatus.EXPIRED, notifySender = false)
            return LudoOperationResult.Error("This invitation has expired.")
        }

        val joinResult: LudoOperationResult<PendingSocialGameJoin> = when (invitation.gameSuite.uppercase()) {
            "SNAKES_LADDERS" -> when (val res = slRepo.joinRoomById(receiver, invitation.roomId)) {
                is LudoOperationResult.Success -> LudoOperationResult.Success(
                    PendingSocialGameJoin("SNAKES_LADDERS", res.data.roomId, res.data.roomCode, invitation.gameVariantLabel)
                )
                is LudoOperationResult.Error -> res
            }
            "CARD_GAMES" -> when (val res = cardRepo.joinRoomById(receiver, invitation.roomId)) {
                is LudoOperationResult.Success -> LudoOperationResult.Success(
                    PendingSocialGameJoin("CARD_GAMES", res.data.roomId, res.data.roomCode, invitation.gameVariantLabel)
                )
                is LudoOperationResult.Error -> res
            }
            else -> when (val res = ludoRoomRepo.joinRoomById(receiver, invitation.roomId)) {
                is LudoOperationResult.Success -> LudoOperationResult.Success(
                    PendingSocialGameJoin("ROYAL_LUDO", res.data.roomId, res.data.roomCode, invitation.gameVariantLabel)
                )
                is LudoOperationResult.Error -> res
            }
        }

        return when (joinResult) {
            is LudoOperationResult.Success -> {
                markInviteAndNotify(db, receiver, invitation, LudoInvitationStatus.ACCEPTED, notifySender = true)
                joinResult
            }
            is LudoOperationResult.Error -> {
                markInviteAndNotify(db, receiver, invitation, LudoInvitationStatus.EXPIRED, notifySender = false)
                joinResult
            }
        }
    }

    suspend fun declinePlayInvitation(receiver: LudoProfile, invitation: LudoInvitation) {
        val db = rtdbProvider.databaseOrNull() ?: return
        markInviteAndNotify(db, receiver, invitation, LudoInvitationStatus.DECLINED, notifySender = true)
    }

    private suspend fun markInviteAndNotify(
        db: com.google.firebase.database.FirebaseDatabase,
        receiver: LudoProfile,
        invitation: LudoInvitation,
        status: LudoInvitationStatus,
        notifySender: Boolean
    ) {
        val receiverUid = receiver.uid ?: return
        val updates = hashMapOf<String, Any?>(
            "${RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS}/$receiverUid/${invitation.invitationId}/status" to status.name,
            "${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/$receiverUid/inv_${invitation.invitationId}/isRead" to true
        )
        if (notifySender && invitation.senderUid.isNotBlank()) {
            val notifId = "invresp_${invitation.invitationId}"
            val verb = if (status == LudoInvitationStatus.ACCEPTED) "accepted" else "declined"
            updates["${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/${invitation.senderUid}/$notifId"] = buildNotificationPayload(
                notificationId = notifId,
                type = SocialNotificationType.PLAY_INVITATION_RESPONSE,
                actorUid = receiverUid,
                actorName = receiver.displayName,
                actorPlayerId = receiver.playerId.rawCode ?: "KSH-000000",
                title = "Invitation ${status.name.lowercase().replaceFirstChar { it.uppercase() }}",
                body = "${receiver.displayName} $verb your invite to Room ${invitation.roomCode}.",
                relatedId = invitation.roomId,
                extraSuite = invitation.gameSuite,
                extraRoomCode = invitation.roomCode
            )
        }
        runCatching { db.reference.updateChildren(updates).awaitResult() }
    }

    // ---- Notifications ----

    fun observeNotifications(): Flow<List<SocialNotification>> = observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(emptyList())
        } else {
            callbackFlow {
                val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS)
                    .child(uid)
                    .orderByChild("createdAt")
                    .limitToLast(60)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val now = System.currentTimeMillis()
                        val list = snapshot.children.mapNotNull { c ->
                            val id = c.child("notificationId").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                            val expiresAt = c.child("expiresAt").getValue(Long::class.java) ?: 0L
                            if (expiresAt in 1L until now) return@mapNotNull null
                            val typeName = c.child("type").getValue(String::class.java)
                            val type = SocialNotificationType.entries.firstOrNull { it.name == typeName }
                                ?: return@mapNotNull null
                            SocialNotification(
                                notificationId = id,
                                type = type,
                                actorUid = c.child("actorUid").getValue(String::class.java).orEmpty(),
                                actorName = c.child("actorName").getValue(String::class.java).orEmpty(),
                                actorPlayerId = c.child("actorPlayerId").getValue(String::class.java).orEmpty(),
                                title = c.child("title").getValue(String::class.java).orEmpty(),
                                body = c.child("body").getValue(String::class.java).orEmpty(),
                                relatedId = c.child("relatedId").getValue(String::class.java).orEmpty(),
                                extraSuite = c.child("extraSuite").getValue(String::class.java).orEmpty(),
                                extraRoomCode = c.child("extraRoomCode").getValue(String::class.java).orEmpty(),
                                isRead = c.child("isRead").getValue(Boolean::class.java) ?: false,
                                createdAt = c.child("createdAt").getValue(Long::class.java) ?: 0L,
                                expiresAt = expiresAt
                            )
                        }.sortedByDescending { it.createdAt }
                        trySend(list)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        trySend(emptyList())
                    }
                }
                ref.addValueEventListener(listener)
                awaitClose { ref.removeEventListener(listener) }
            }
        }
    }

    suspend fun markNotificationRead(notificationId: String) {
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return
        val db = rtdbProvider.databaseOrNull() ?: return
        runCatching {
            db.getReference(RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS)
                .child(uid)
                .child(notificationId)
                .child("isRead")
                .setValue(true)
                .awaitResult()
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<SocialNotification>) {
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return
        val db = rtdbProvider.databaseOrNull() ?: return
        val unread = notifications.filter { !it.isRead }
        if (unread.isEmpty()) return
        val updates = hashMapOf<String, Any?>()
        unread.forEach { n ->
            updates["${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/$uid/${n.notificationId}/isRead"] = true
        }
        runCatching { db.reference.updateChildren(updates).awaitResult() }
    }

    suspend fun isBlockedEitherWay(uidA: String, uidB: String): Boolean {
        val db = rtdbProvider.databaseOrNull() ?: return false
        return runCatching {
            val aBlockedB = db.getReference(RoyalLudoRtdbPaths.SOCIAL_BLOCKS).child(uidA).child(uidB).get().awaitResult().exists()
            val aBlockedByB = db.getReference(RoyalLudoRtdbPaths.SOCIAL_BLOCKED_BY).child(uidA).child(uidB).get().awaitResult().exists()
            aBlockedB || aBlockedByB
        }.getOrDefault(false)
    }

    fun buildNotificationPayload(
        notificationId: String,
        type: SocialNotificationType,
        actorUid: String,
        actorName: String,
        actorPlayerId: String,
        title: String,
        body: String,
        relatedId: String,
        extraSuite: String = "",
        extraRoomCode: String = ""
    ): Map<String, Any> = mapOf(
        "notificationId" to notificationId,
        "type" to type.name,
        "actorUid" to actorUid,
        "actorName" to actorName,
        "actorPlayerId" to actorPlayerId,
        "title" to title,
        "body" to body,
        "relatedId" to relatedId,
        "extraSuite" to extraSuite,
        "extraRoomCode" to extraRoomCode,
        "isRead" to false,
        "createdAt" to ServerValue.TIMESTAMP,
        "expiresAt" to (System.currentTimeMillis() + SocialPureRules.NOTIFICATION_TTL_MILLIS)
    )
}
