package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoFriend
import com.example.mindarena.ludo.domain.model.LudoFriendRequest
import com.example.mindarena.ludo.domain.model.LudoFriendRequestStatus
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoInvitationStatus
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoPlayerId
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.repository.RoyalLudoFriendsRepository
import com.example.mindarena.ludo.domain.repository.RoyalLudoRoomRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * Firebase RTDB repository for Friends directory lookup by KSH-XXXXXX,
 * Friend Requests, Bidirectional Friendships, and Real-Time Room Invitations.
 */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FirebaseRoyalLudoFriendsRepository(
    context: Context,
    private val roomRepository: RoyalLudoRoomRepository,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context)
) : RoyalLudoFriendsRepository {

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

    private fun observePresenceMap(): Flow<Map<String, Boolean>> = callbackFlow {
        val db = rtdbProvider.databaseOrNull()
        if (db == null) {
            trySend(emptyMap())
            awaitClose { }
            return@callbackFlow
        }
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

    override fun observeFriends(): Flow<LudoDataState<List<LudoFriend>>> {
        val db = rtdbProvider.databaseOrNull()
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank() || db == null) {
                flowOf(LudoDataState.Ready(emptyList()))
            } else {
                val friendsNodeFlow = callbackFlow<List<LudoFriend>> {
                    val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(uid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val list = snapshot.children.mapNotNull { child ->
                                val fUid = child.child("uid").getValue(String::class.java)
                                    ?: child.key ?: return@mapNotNull null
                                LudoFriend(
                                    uid = fUid,
                                    displayName = child.child("displayName").getValue(String::class.java) ?: "Player",
                                    photoUrl = child.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                    playerId = child.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                                    arenaLevel = child.child("arenaLevel").getValue(Int::class.java) ?: 1,
                                    isOnline = false,
                                    isPendingIncomingRequest = false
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

                combine(friendsNodeFlow, observePresenceMap()) { friends, presence ->
                    LudoDataState.Ready(
                        friends.map { f ->
                            f.copy(isOnline = presence[f.uid] == true)
                        }.sortedWith(
                            compareByDescending<LudoFriend> { it.isOnline }.thenBy { it.displayName }
                        )
                    )
                }
            }
        }
    }

    override fun observeIncomingRequests(): Flow<LudoDataState<List<LudoFriend>>> {
        return observeIncomingFriendRequests().combine(observePresenceMap()) { reqState, presence ->
            when (reqState) {
                is LudoDataState.Loading -> LudoDataState.Loading
                is LudoDataState.Unavailable -> reqState
                is LudoDataState.Ready -> LudoDataState.Ready(
                    reqState.data.map { req ->
                        LudoFriend(
                            uid = req.senderUid,
                            displayName = req.senderName,
                            photoUrl = req.senderPhotoUrl,
                            playerId = req.senderPlayerId,
                            arenaLevel = req.senderArenaLevel,
                            isOnline = presence[req.senderUid] == true,
                            isPendingIncomingRequest = true
                        )
                    }
                )
            }
        }
    }

    override fun observeIncomingFriendRequests(): Flow<LudoDataState<List<LudoFriendRequest>>> {
        val db = rtdbProvider.databaseOrNull()
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank() || db == null) {
                flowOf(LudoDataState.Ready(emptyList()))
            } else {
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS).child(uid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val reqs = snapshot.children.mapNotNull { child ->
                                val reqId = child.child("requestId").getValue(String::class.java)
                                    ?: child.key ?: return@mapNotNull null
                                val statusName = child.child("status").getValue(String::class.java)
                                val status = LudoFriendRequestStatus.entries.firstOrNull { it.name == statusName }
                                    ?: LudoFriendRequestStatus.PENDING
                                if (status != LudoFriendRequestStatus.PENDING) return@mapNotNull null
                                LudoFriendRequest(
                                    requestId = reqId,
                                    senderUid = child.child("senderUid").getValue(String::class.java).orEmpty(),
                                    senderName = child.child("senderName").getValue(String::class.java) ?: "Player",
                                    senderPhotoUrl = child.child("senderPhotoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                    senderPlayerId = child.child("senderPlayerId").getValue(String::class.java) ?: "KSH-000000",
                                    senderArenaLevel = child.child("senderArenaLevel").getValue(Int::class.java) ?: 1,
                                    receiverUid = uid,
                                    status = status,
                                    createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                                )
                            }.sortedByDescending { it.createdAt }
                            trySend(LudoDataState.Ready(reqs))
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

    override fun observeIncomingInvitations(): Flow<LudoDataState<List<LudoInvitation>>> =
        observeIncomingInvitationsForSuite("ROYAL_LUDO")

    fun observeIncomingInvitationsForSuite(gameSuiteFilter: String): Flow<LudoDataState<List<LudoInvitation>>> {
        val db = rtdbProvider.databaseOrNull()
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank() || db == null) {
                flowOf(LudoDataState.Ready(emptyList()))
            } else {
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS).child(uid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val now = System.currentTimeMillis()
                            val invites = snapshot.children.mapNotNull { child ->
                                val invId = child.child("invitationId").getValue(String::class.java)
                                    ?: child.key ?: return@mapNotNull null
                                val suite = child.child("gameSuite").getValue(String::class.java)
                                    ?.takeIf { it.isNotBlank() } ?: "ROYAL_LUDO"
                                if (suite != gameSuiteFilter) return@mapNotNull null
                                val statusName = child.child("status").getValue(String::class.java)
                                    ?: LudoInvitationStatus.PENDING.name
                                val expiresAt = child.child("expiresAt").getValue(Long::class.java) ?: 0L
                                val roomId = child.child("roomId").getValue(String::class.java).orEmpty()
                                val modeName = child.child("gameMode").getValue(String::class.java)
                                val mode = LudoGameMode.entries.firstOrNull { it.name == modeName } ?: LudoGameMode.CLASSIC
                                val capInt = child.child("maxPlayers").getValue(Int::class.java) ?: 4
                                val capacity = LudoMatchCapacity.entries.firstOrNull { it.playerCount == capInt }
                                    ?: LudoMatchCapacity.FOUR_PLAYER
                                val matchFormat = LudoMatchFormat.fromRawOrCapacity(
                                    child.child("matchFormat").getValue(String::class.java),
                                    capacity
                                )
                                val invite = LudoInvitation(
                                    invitationId = invId,
                                    senderUid = child.child("senderUid").getValue(String::class.java).orEmpty(),
                                    senderName = child.child("senderName").getValue(String::class.java) ?: "Player",
                                    senderPhotoUrl = child.child("senderPhotoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                    senderPlayerId = child.child("senderPlayerId").getValue(String::class.java) ?: "KSH-000000",
                                    mode = mode,
                                    capacity = capacity,
                                    playTier = LudoPlayTier.FREE_PLAY,
                                    roomCode = child.child("roomCode").getValue(String::class.java).orEmpty(),
                                    isUiPreviewOnly = false,
                                    roomId = roomId,
                                    createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L,
                                    expiresAt = expiresAt,
                                    statusName = statusName,
                                    matchFormat = matchFormat,
                                    gameSuite = suite,
                                    gameVariantLabel = child.child("gameVariantLabel").getValue(String::class.java).orEmpty()
                                )
                                if (RoyalLudoEngine.isInvitationActionable(invite, now)) invite else null
                            }.sortedByDescending { it.createdAt }
                            trySend(LudoDataState.Ready(invites))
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

    suspend fun sendCrossGameRoomInvitation(
        sender: LudoProfile,
        friend: LudoFriend,
        roomId: String,
        roomCode: String,
        maxPlayersCount: Int,
        gameSuite: String,
        gameVariantLabel: String
    ): LudoOperationResult<Unit> {
        val senderUid = sender.uid
        val senderPlayerId = sender.playerId.rawCode
        if (senderUid.isNullOrBlank() || senderPlayerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in before inviting friends.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val invitationId = java.util.UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "invitationId" to invitationId,
                "roomId" to roomId,
                "roomCode" to roomCode,
                "senderUid" to senderUid,
                "senderName" to sender.displayName,
                "senderPhotoUrl" to (sender.photoUrl ?: ""),
                "senderPlayerId" to senderPlayerId,
                "receiverUid" to friend.uid,
                "gameMode" to LudoGameMode.CLASSIC.name,
                "maxPlayers" to maxPlayersCount.coerceIn(2, 4),
                "matchFormat" to if (maxPlayersCount == 2) "SOLO_2P" else "SOLO_4P",
                "gameSuite" to gameSuite,
                "gameVariantLabel" to gameVariantLabel,
                "status" to LudoInvitationStatus.PENDING.name,
                "createdAt" to now,
                "expiresAt" to (now + INVITATION_TTL_MILLIS)
            )
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS)
                .child(friend.uid)
                .child(invitationId)
                .setValue(payload)
                .awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to send invitation.")
        }
    }

    suspend fun markInvitationStatus(
        receiverUid: String,
        invitationId: String,
        status: LudoInvitationStatus
    ) {
        val db = rtdbProvider.databaseOrNull() ?: return
        runCatching {
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS)
                .child(receiverUid)
                .child(invitationId)
                .child("status")
                .setValue(status.name)
                .awaitResult()
        }
    }

    override suspend fun findPlayerById(query: String): LudoOperationResult<LudoFriend> {
        val clean = query.trim().uppercase()
        if (!LudoPlayerId.isValidFormat(clean)) {
            return LudoOperationResult.Error("Enter a valid 6-digit Player ID format: KSH-123456")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val selfUid = rtdbProvider.currentAuthenticatedUser()?.uid

        return try {
            val registrySnap = db.getReference(RoyalLudoRtdbPaths.PLAYER_ID_REGISTRY)
                .child(clean)
                .get()
                .awaitResult()
            val targetUid = registrySnap.child("uid").getValue(String::class.java)
            if (targetUid.isNullOrBlank()) {
                return LudoOperationResult.Error("No Royal Ludo player found with ID $clean.")
            }
            if (targetUid == selfUid) {
                return LudoOperationResult.Error("That is your own Player ID ($clean).")
            }

            val profileSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES)
                .child(targetUid)
                .get()
                .awaitResult()
            if (!profileSnap.exists()) {
                return LudoOperationResult.Error("Player profile for $clean is not active yet.")
            }

            val isOnline = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE)
                .child(targetUid)
                .child("isOnline")
                .get()
                .awaitResult()
                .getValue(Boolean::class.java) ?: false

            LudoOperationResult.Success(
                LudoFriend(
                    uid = targetUid,
                    displayName = profileSnap.child("displayName").getValue(String::class.java) ?: "Player",
                    photoUrl = profileSnap.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                    playerId = profileSnap.child("playerId").getValue(String::class.java) ?: clean,
                    arenaLevel = profileSnap.child("arenaLevel").getValue(Int::class.java) ?: 1,
                    isOnline = isOnline
                )
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to search Player ID directory.")
        }
    }

    override suspend fun sendFriendRequest(
        sender: LudoProfile,
        target: LudoFriend
    ): LudoOperationResult<Unit> {
        val senderUid = sender.uid
        val senderPlayerId = sender.playerId.rawCode
        if (senderUid.isNullOrBlank() || !sender.isAuthenticated || senderPlayerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in and finish Player ID registration first.")
        }
        if (senderUid == target.uid) {
            return LudoOperationResult.Error("You cannot send a friend request to yourself.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")

        return try {
            val alreadyFriend = db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS)
                .child(senderUid)
                .child(target.uid)
                .get()
                .awaitResult()
            if (alreadyFriend.exists()) {
                return LudoOperationResult.Error("${target.displayName} is already in your Royal Friends list.")
            }

            val existingPending = db.getReference(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS)
                .child(target.uid)
                .get()
                .awaitResult()
            val duplicate = existingPending.children.any { child ->
                child.child("senderUid").getValue(String::class.java) == senderUid &&
                    child.child("status").getValue(String::class.java) == LudoFriendRequestStatus.PENDING.name
            }
            if (duplicate) {
                return LudoOperationResult.Error("Friend request already sent to ${target.displayName}.")
            }

            val requestId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "requestId" to requestId,
                "senderUid" to senderUid,
                "senderName" to sender.displayName,
                "senderPhotoUrl" to (sender.photoUrl ?: ""),
                "senderPlayerId" to senderPlayerId,
                "senderArenaLevel" to sender.arenaLevel,
                "receiverUid" to target.uid,
                "status" to LudoFriendRequestStatus.PENDING.name,
                "createdAt" to now
            )

            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS)
                .child(target.uid)
                .child(requestId)
                .setValue(payload)
                .awaitResult()
            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT)
                .child(senderUid)
                .child(requestId)
                .setValue(payload)
                .awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to send friend request.")
        }
    }

    override suspend fun acceptFriendRequest(
        receiver: LudoProfile,
        request: LudoFriendRequest
    ): LudoOperationResult<Unit> {
        val receiverUid = receiver.uid
        val receiverPlayerId = receiver.playerId.rawCode
        if (receiverUid.isNullOrBlank() || receiverPlayerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in to accept friend requests.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")

        return try {
            val now = System.currentTimeMillis()
            val friendEntryForReceiver = mapOf(
                "uid" to request.senderUid,
                "displayName" to request.senderName,
                "photoUrl" to (request.senderPhotoUrl ?: ""),
                "playerId" to request.senderPlayerId,
                "arenaLevel" to request.senderArenaLevel,
                "addedAt" to now
            )
            val friendEntryForSender = mapOf(
                "uid" to receiverUid,
                "displayName" to receiver.displayName,
                "photoUrl" to (receiver.photoUrl ?: ""),
                "playerId" to receiverPlayerId,
                "arenaLevel" to receiver.arenaLevel,
                "addedAt" to now
            )

            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS)
                .child(receiverUid)
                .child(request.senderUid)
                .setValue(friendEntryForReceiver)
                .awaitResult()
            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS)
                .child(request.senderUid)
                .child(receiverUid)
                .setValue(friendEntryForSender)
                .awaitResult()

            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS)
                .child(receiverUid)
                .child(request.requestId)
                .child("status")
                .setValue(LudoFriendRequestStatus.ACCEPTED.name)
                .awaitResult()

            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT)
                .child(request.senderUid)
                .child(request.requestId)
                .child("status")
                .setValue(LudoFriendRequestStatus.ACCEPTED.name)
                .awaitResult()

            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to accept friend request.")
        }
    }

    override suspend fun declineFriendRequest(
        receiverUid: String,
        requestId: String,
        senderUid: String
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS)
                .child(receiverUid)
                .child(requestId)
                .child("status")
                .setValue(LudoFriendRequestStatus.DECLINED.name)
                .awaitResult()
            if (senderUid.isNotBlank()) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_FRIEND_REQUESTS_SENT)
                    .child(senderUid)
                    .child(requestId)
                    .child("status")
                    .setValue(LudoFriendRequestStatus.DECLINED.name)
                    .awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to decline friend request.")
        }
    }

    override suspend fun removeFriend(
        selfUid: String,
        friendUid: String
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(selfUid).child(friendUid).removeValue().awaitResult()
            db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS).child(friendUid).child(selfUid).removeValue().awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to remove friend.")
        }
    }

    override suspend fun sendRoomInvitation(
        sender: LudoProfile,
        friend: LudoFriend,
        room: LudoRoom
    ): LudoOperationResult<Unit> {
        val senderUid = sender.uid
        val senderPlayerId = sender.playerId.rawCode
        if (senderUid.isNullOrBlank() || senderPlayerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in before inviting friends.")
        }
        if (!room.status.isJoinable) {
            return LudoOperationResult.Error("You can only invite friends to an open waiting room.")
        }
        if (room.isFull) {
            return LudoOperationResult.Error("This room is already full.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")

        return try {
            val invitationId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "invitationId" to invitationId,
                "roomId" to room.roomId,
                "roomCode" to room.roomCode,
                "senderUid" to senderUid,
                "senderName" to sender.displayName,
                "senderPhotoUrl" to (sender.photoUrl ?: ""),
                "senderPlayerId" to senderPlayerId,
                "receiverUid" to friend.uid,
                "gameMode" to room.gameMode.name,
                "maxPlayers" to room.maxPlayers.playerCount,
                "matchFormat" to room.matchFormat.id,
                "status" to LudoInvitationStatus.PENDING.name,
                "createdAt" to now,
                "expiresAt" to (now + INVITATION_TTL_MILLIS)
            )
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS)
                .child(friend.uid)
                .child(invitationId)
                .setValue(payload)
                .awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to send room invitation.")
        }
    }

    override suspend fun acceptRoomInvitation(
        receiver: LudoProfile,
        invitation: LudoInvitation
    ): LudoOperationResult<LudoRoom> {
        val receiverUid = receiver.uid
            ?: return LudoOperationResult.Error("Sign in to accept match invitations.")
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")

        val now = System.currentTimeMillis()
        if (!RoyalLudoEngine.isInvitationActionable(invitation, now)) {
            runCatching {
                db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS)
                    .child(receiverUid)
                    .child(invitation.invitationId)
                    .child("status")
                    .setValue(LudoInvitationStatus.EXPIRED.name)
                    .awaitResult()
            }
            return LudoOperationResult.Error("This match invitation has expired.")
        }

        val joinResult = roomRepository.joinRoomById(profile = receiver, roomId = invitation.roomId)
        return when (joinResult) {
            is LudoOperationResult.Success -> {
                runCatching {
                    db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS)
                        .child(receiverUid)
                        .child(invitation.invitationId)
                        .child("status")
                        .setValue(LudoInvitationStatus.ACCEPTED.name)
                        .awaitResult()
                }
                joinResult
            }
            is LudoOperationResult.Error -> {
                runCatching {
                    db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS)
                        .child(receiverUid)
                        .child(invitation.invitationId)
                        .child("status")
                        .setValue(LudoInvitationStatus.EXPIRED.name)
                        .awaitResult()
                }
                joinResult
            }
        }
    }

    override suspend fun declineRoomInvitation(
        receiverUid: String,
        invitationId: String
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_INVITATIONS)
                .child(receiverUid)
                .child(invitationId)
                .child("status")
                .setValue(LudoInvitationStatus.DECLINED.name)
                .awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to decline invitation.")
        }
    }

    private companion object {
        const val INVITATION_TTL_MILLIS = 5 * 60_000L
    }
}
