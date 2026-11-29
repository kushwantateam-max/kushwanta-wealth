package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.domain.util.AvatarResolver
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.data.firebase.runTransactionSuspend
import com.example.mindarena.ludo.domain.engine.LudoActionType
import com.example.mindarena.ludo.domain.engine.LudoEngineResult
import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.engine.LudoEngineStatus
import com.example.mindarena.ludo.domain.engine.RoyalLudoCoinConfig
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.model.LudoConnectionState
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoPlayer
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomMember
import com.example.mindarena.ludo.domain.model.LudoRoomStatus
import com.example.mindarena.ludo.domain.model.LudoRoomType
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import com.example.mindarena.ludo.domain.repository.RoyalLudoPresenceRepository
import com.example.mindarena.ludo.domain.repository.RoyalLudoRoomRepository
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine

/**
 * Real-time Firebase RTDB multiplayer room, matchmaking, and game-state transaction repository.
 */
class FirebaseRoyalLudoRoomRepository(
    context: Context,
    private val presenceRepository: RoyalLudoPresenceRepository,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context)
) : RoyalLudoRoomRepository {

    override fun observeOnlinePlayerCount(): Flow<LudoDataState<Int>> =
        presenceRepository.observeOnlinePlayerCount()

    override fun buildTableSlots(
        hostProfile: LudoProfile?,
        hostColor: LudoTokenColor,
        capacity: LudoMatchCapacity,
        hostReady: Boolean
    ): List<LudoPlayer> {
        return RoyalLudoEngine.buildTableSlots(
            hostProfile = hostProfile,
            hostColor = hostColor,
            capacity = capacity,
            hostReady = hostReady
        )
    }

    override fun observeRoom(roomId: String): Flow<LudoDataState<LudoRoom?>> {
        val db = rtdbProvider.databaseOrNull()
        if (roomId.isBlank() || db == null) {
            return kotlinx.coroutines.flow.flowOf(LudoDataState.Unavailable("Database unavailable."))
        }

        val roomMetaFlow = callbackFlow<DataSnapshot?> {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    trySend(if (snapshot.exists()) snapshot else null)
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }

        val membersFlow = callbackFlow<List<LudoRoomMember>> {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    trySend(parseMembersSnapshot(snapshot))
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(emptyList())
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }

        val presenceFlow = callbackFlow<Map<String, Pair<Boolean, LudoConnectionState>>> {
            val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val map = mutableMapOf<String, Pair<Boolean, LudoConnectionState>>()
                    snapshot.children.forEach { child ->
                        val uid = child.key ?: return@forEach
                        val isOnline = child.child("isOnline").getValue(Boolean::class.java) ?: false
                        val connName = child.child("connectionState").getValue(String::class.java)
                        val conn = LudoConnectionState.entries.firstOrNull { it.name == connName }
                            ?: if (isOnline) LudoConnectionState.ONLINE else LudoConnectionState.OFFLINE
                        map[uid] = isOnline to conn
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

        return combine(roomMetaFlow, membersFlow, presenceFlow) { roomSnap, members, presenceMap ->
            if (roomSnap == null) {
                LudoDataState.Ready(null)
            } else {
                val enrichedMembers = members.map { member ->
                    val live = presenceMap[member.uid]
                    if (live != null) {
                        member.copy(isOnline = live.first, connectionState = live.second)
                    } else {
                        member
                    }
                }
                LudoDataState.Ready(parseRoomSnapshot(roomSnap, enrichedMembers))
            }
        }
    }

    override fun observeGameState(roomId: String): Flow<LudoDataState<LudoEngineState?>> = callbackFlow {
        val db = rtdbProvider.databaseOrNull()
        if (roomId.isBlank() || db == null) {
            trySend(LudoDataState.Unavailable("Database unavailable."))
            awaitClose { }
            return@callbackFlow
        }
        val ref = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).child("gameState")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    trySend(LudoDataState.Ready(null))
                } else {
                    trySend(LudoDataState.Ready(parseEngineStateFromSnapshot(roomId, snapshot)))
                }
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(LudoDataState.Unavailable(error.message))
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    override suspend fun createPrivateRoom(
        profile: LudoProfile,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        preferredColor: LudoTokenColor,
        playTier: LudoPlayTier,
        matchFormat: LudoMatchFormat
    ): LudoOperationResult<LudoRoom> {
        return createRoomInternal(
            profile = profile,
            roomType = LudoRoomType.PRIVATE,
            mode = mode,
            capacity = matchFormat.capacity,
            preferredColor = preferredColor,
            playTier = playTier,
            matchFormat = matchFormat
        )
    }

    override suspend fun joinRoomByCode(
        profile: LudoProfile,
        roomCode: String
    ): LudoOperationResult<LudoRoom> {
        val normalized = RoyalLudoEngine.normalizeRoomCode(roomCode)
        if (!RoyalLudoEngine.isValidRoomCodeFormat(normalized)) {
            return LudoOperationResult.Error("Enter a valid 6-character Room Code (no 0, O, 1, or I).")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database is unavailable.")
        return try {
            val codeSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_CODE_INDEX)
                .child(normalized)
                .get()
                .awaitResult()
            val roomId = codeSnap.child("roomId").getValue(String::class.java)
            if (roomId.isNullOrBlank()) {
                return LudoOperationResult.Error("Room code $normalized was not found or has expired.")
            }
            joinRoomById(profile = profile, roomId = roomId)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to verify room code.")
        }
    }

    override suspend fun joinRoomById(
        profile: LudoProfile,
        roomId: String
    ): LudoOperationResult<LudoRoom> {
        val uid = profile.uid
        val playerId = profile.playerId.rawCode
        if (uid.isNullOrBlank() || !profile.isAuthenticated) {
            return LudoOperationResult.Error("Sign in to join a Royal Ludo room.")
        }
        if (playerId.isNullOrBlank() || !profile.playerId.isRegistered) {
            return LudoOperationResult.Error("Complete Player ID registration before joining a room.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database is unavailable.")

        return try {
            val roomRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId)
            val roomSnap = roomRef.get().awaitResult()
            if (!roomSnap.exists()) {
                return LudoOperationResult.Error("This room no longer exists.")
            }
            val parsedRoom = parseRoomSnapshot(roomSnap, emptyList())
            if (parsedRoom.status == LudoRoomStatus.CANCELLED || parsedRoom.status == LudoRoomStatus.EXPIRED) {
                return LudoOperationResult.Error("This room has already been closed or expired.")
            }

            val membersRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId)

            // Reconnect recovery if player is already seated in this room (even IN_PROGRESS)
            val existingSelfSnap = membersRef.child(uid).get().awaitResult()
            val firebasePhoto = rtdbProvider.currentAuthenticatedUser()?.photoUrl?.toString()
            if (existingSelfSnap.exists()) {
                val rtdbPhoto = AvatarResolver.resolveShareableRtdbPhotoUrl(
                    localPrefPhoto = profile.photoUrl,
                    firebasePhotoUrl = firebasePhoto,
                    existingRtdbPhoto = existingSelfSnap.child("photoUrl").getValue(String::class.java),
                    uid = uid
                )
                membersRef.child(uid).updateChildren(
                    buildMap<String, Any> {
                        put("isOnline", true)
                        put("connectionStatus", "online")
                        put("connectionState", LudoConnectionState.ONLINE.name)
                        put("lastSeen", ServerValue.TIMESTAMP)
                        put("lastSeenAt", ServerValue.TIMESTAMP)
                        if (profile.displayName.isNotBlank()) {
                            put("displayName", profile.displayName)
                        }
                        put("photoUrl", rtdbPhoto)
                    }
                ).awaitResult()
                attachMemberDisconnectHook(db, roomId, uid)
                presenceRepository.updateCurrentRoomId(roomId)
                val fullRoom = fetchRoomSnapshot(roomId) ?: parsedRoom
                return LudoOperationResult.Success(fullRoom)
            }

            if (!parsedRoom.status.isJoinable) {
                return LudoOperationResult.Error("This match has already started or completed.")
            }

            val shareableJoinPhoto = AvatarResolver.resolveShareableRtdbPhotoUrl(
                localPrefPhoto = profile.photoUrl,
                firebasePhotoUrl = firebasePhoto,
                existingRtdbPhoto = null,
                uid = uid
            )

            // Atomic seat allocation transaction preventing concurrent overfill
            var rejectionReason: String? = null
            val txOutcome = membersRef.runTransactionSuspend { mutableMembers ->
                val currentMembers = parseMembersMutableData(mutableMembers)
                if (currentMembers.any { it.uid == uid }) {
                    return@runTransactionSuspend Transaction.success(mutableMembers)
                }
                if (currentMembers.size >= parsedRoom.maxPlayers.playerCount) {
                    rejectionReason = "This ${parsedRoom.maxPlayers.shortLabel} room is already full."
                    return@runTransactionSuspend Transaction.abort()
                }
                val takenColors = currentMembers.map { it.tokenColor }
                val availableColors = RoyalLudoEngine.availableColorsForCapacity(
                    capacity = parsedRoom.maxPlayers,
                    existingColors = takenColors
                )
                val assignedColor = availableColors.firstOrNull()
                if (assignedColor == null) {
                    rejectionReason = "No available token color slots left in this room."
                    return@runTransactionSuspend Transaction.abort()
                }
                val nextSeatIndex = ((currentMembers.maxOfOrNull { it.seatIndex } ?: -1) + 1)
                val assignedTeam = LudoMatchFormat.defaultTeamIdForSeatColor(
                    parsedRoom.matchFormat,
                    assignedColor,
                    nextSeatIndex
                )
                val now = System.currentTimeMillis()
                mutableMembers.child(uid).value = buildMap<String, Any?> {
                    put("uid", uid)
                    put("displayName", profile.displayName)
                    put("photoUrl", shareableJoinPhoto)
                    put("playerId", playerId)
                    put("tokenColor", assignedColor.name)
                    put("seatIndex", nextSeatIndex)
                    put("isHost", false)
                    put("isReady", false)
                    put("isOnline", true)
                    put("connectionStatus", "online")
                    put("lastSeen", now)
                    put("lastSeenAt", now)
                    put("joinedAt", now)
                    put("connectionState", LudoConnectionState.ONLINE.name)
                    if (assignedTeam != null) put("teamId", assignedTeam)
                }
                Transaction.success(mutableMembers)
            }

            if (!txOutcome.committed || txOutcome.error != null) {
                return LudoOperationResult.Error(
                    rejectionReason ?: txOutcome.error?.message ?: "Unable to join room."
                )
            }
            attachMemberDisconnectHook(db, roomId, uid)

            roomRef.updateChildren(
                mapOf(
                    "status" to LudoRoomStatus.WAITING.name,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            ).awaitResult()
            presenceRepository.updateCurrentRoomId(roomId)

            val refreshed = fetchRoomSnapshot(roomId)
                ?: return LudoOperationResult.Error("Joined room, but failed to load room state.")
            LudoOperationResult.Success(refreshed)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to join room.")
        }
    }

    override suspend fun joinOrCreatePublicMatch(
        profile: LudoProfile,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        preferredColor: LudoTokenColor,
        playTier: LudoPlayTier,
        matchFormat: LudoMatchFormat
    ): LudoOperationResult<LudoRoom> {
        val uid = profile.uid
        val playerId = profile.playerId.rawCode
        if (uid.isNullOrBlank() || !profile.isAuthenticated) {
            return LudoOperationResult.Error("Sign in to enter online matchmaking.")
        }
        if (playerId.isNullOrBlank() || !profile.playerId.isRegistered) {
            return LudoOperationResult.Error("Claiming your Player ID before matchmaking...")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database is unavailable.")

        val targetCapacity = matchFormat.capacity
        return try {
            clearAllMatchmakingEntriesForUid(uid)

            val queueKey = queueKeyFor(mode, targetCapacity, playTier, matchFormat)
            db.getReference(RoyalLudoRtdbPaths.LUDO_MATCHMAKING)
                .child(queueKey)
                .child(uid)
                .setValue(
                    mapOf(
                        "uid" to uid,
                        "playerId" to playerId,
                        "displayName" to profile.displayName,
                        "matchFormat" to matchFormat.id,
                        "playTier" to playTier.name,
                        "joinedAt" to ServerValue.TIMESTAMP
                    )
                ).awaitResult()

            // Search real waiting PUBLIC rooms matching exact mode, capacity, and format
            val roomsSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS)
                .orderByChild("roomType")
                .equalTo(LudoRoomType.PUBLIC.name)
                .get()
                .awaitResult()

            val candidateRoomIds = roomsSnap.children.mapNotNull { snap ->
                val statusName = snap.child("status").getValue(String::class.java)
                val snapMode = snap.child("gameMode").getValue(String::class.java)
                val snapCap = snap.child("maxPlayers").getValue(Int::class.java) ?: 4
                val snapCapEnum = LudoMatchCapacity.entries.firstOrNull { it.playerCount == snapCap }
                    ?: LudoMatchCapacity.FOUR_PLAYER
                val snapFormat = LudoMatchFormat.fromRawOrCapacity(
                    snap.child("matchFormat").getValue(String::class.java),
                    snapCapEnum
                )
                val rid = snap.key
                if (
                    rid != null &&
                    (statusName == LudoRoomStatus.WAITING.name || statusName == LudoRoomStatus.READY.name) &&
                    snapMode == mode.name &&
                    snapCap == targetCapacity.playerCount &&
                    snapFormat == matchFormat
                ) {
                    rid
                } else {
                    null
                }
            }

            for (candidateId in candidateRoomIds) {
                val joinAttempt = joinRoomById(profile = profile, roomId = candidateId)
                if (joinAttempt is LudoOperationResult.Success) {
                    return joinAttempt
                }
            }

            createRoomInternal(
                profile = profile,
                roomType = LudoRoomType.PUBLIC,
                mode = mode,
                capacity = targetCapacity,
                preferredColor = preferredColor,
                playTier = playTier,
                matchFormat = matchFormat
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Public matchmaking failed.")
        }
    }

    override suspend fun cancelPublicMatchmaking(
        uid: String,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        playTier: LudoPlayTier,
        matchFormat: LudoMatchFormat
    ): LudoOperationResult<Unit> {
        if (uid.isBlank()) return LudoOperationResult.Success(Unit)
        return try {
            clearAllMatchmakingEntriesForUid(uid)
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to cancel matchmaking.")
        }
    }

    override suspend fun updateRoomSettings(
        roomId: String,
        requesterUid: String,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        playTier: LudoPlayTier,
        matchFormat: LudoMatchFormat
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val room = fetchRoomSnapshot(roomId)
                ?: return LudoOperationResult.Error("Room not found.")
            if (room.hostUid != requesterUid) {
                return LudoOperationResult.Error("Only the room host can update match settings.")
            }
            if (!room.status.isActivePreMatch) {
                return LudoOperationResult.Error("Cannot change rules after the match starts.")
            }
            val effectiveCap = matchFormat.capacity
            if (room.members.size > effectiveCap.playerCount) {
                return LudoOperationResult.Error("Too many seated players (${room.members.size}) for ${effectiveCap.shortLabel}.")
            }

            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).updateChildren(
                mapOf(
                    "gameMode" to mode.name,
                    "maxPlayers" to effectiveCap.playerCount,
                    "matchFormat" to matchFormat.id,
                    "playTier" to playTier.name,
                    "coinEntryCost" to 0L,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            ).awaitResult()

            // Synchronize default team tags for seated players when switching format
            val membersRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId)
            room.members.forEachIndexed { idx, member ->
                val targetTeam = LudoMatchFormat.defaultTeamIdForSeatColor(
                    matchFormat,
                    member.tokenColor,
                    idx
                )
                if (targetTeam == null) {
                    membersRef.child(member.uid).child("teamId").removeValue().awaitResult()
                } else {
                    membersRef.child(member.uid).child("teamId").setValue(targetTeam).awaitResult()
                }
            }

            if (effectiveCap == LudoMatchCapacity.TWO_PLAYER && room.members.size == 2) {
                val hostMember = room.members.firstOrNull { it.uid == requesterUid }
                val guestMember = room.members.firstOrNull { it.uid != requesterUid }
                if (hostMember != null && guestMember != null) {
                    val expectedOpposite = RoyalLudoEngine.oppositeColorFor(hostMember.tokenColor)
                    if (guestMember.tokenColor != expectedOpposite) {
                        membersRef.child(guestMember.uid)
                            .child("tokenColor")
                            .setValue(expectedOpposite.name)
                            .awaitResult()
                    }
                }
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to update room settings.")
        }
    }

    override suspend fun assignMemberTeam(
        roomId: String,
        requesterUid: String,
        targetUid: String,
        teamId: String
    ): LudoOperationResult<Unit> {
        if (teamId != LudoMatchFormat.TEAM_ALPHA && teamId != LudoMatchFormat.TEAM_BETA) {
            return LudoOperationResult.Error("Invalid team selection.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val room = fetchRoomSnapshot(roomId)
                ?: return LudoOperationResult.Error("Room not found.")
            if (room.hostUid != requesterUid && requesterUid != targetUid) {
                return LudoOperationResult.Error("Only the host or the player can switch teams.")
            }
            if (!room.status.isActivePreMatch) {
                return LudoOperationResult.Error("Teams are locked once the match begins.")
            }
            if (!room.matchFormat.isTeamFormat) {
                return LudoOperationResult.Error("Switch match format to 1v1 Team or 2v2 Team first.")
            }
            val membersRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId)
            membersRef.child(targetUid).child("teamId").setValue(teamId).awaitResult()
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId)
                .child("teamAssignments").child(targetUid).setValue(teamId).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to assign team.")
        }
    }

    override suspend fun selectTokenColor(
        roomId: String,
        uid: String,
        desiredColor: LudoTokenColor
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val room = fetchRoomSnapshot(roomId)
                ?: return LudoOperationResult.Error("Room not found.")
            if (!room.status.isActivePreMatch) {
                return LudoOperationResult.Error("Colors are locked once the match begins.")
            }
            val membersRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId)
            var conflictMessage: String? = null
            val outcome = membersRef.runTransactionSuspend { mutableMembers ->
                val members = parseMembersMutableData(mutableMembers)
                val self = members.firstOrNull { it.uid == uid }
                if (self == null) {
                    conflictMessage = "You are not seated in this room."
                    return@runTransactionSuspend Transaction.abort()
                }
                val takenByOther = members.any { it.uid != uid && it.tokenColor == desiredColor }
                if (takenByOther) {
                    conflictMessage = "${desiredColor.displayName} is already taken by another player."
                    return@runTransactionSuspend Transaction.abort()
                }
                mutableMembers.child(uid).child("tokenColor").value = desiredColor.name
                Transaction.success(mutableMembers)
            }
            if (!outcome.committed || outcome.error != null) {
                LudoOperationResult.Error(conflictMessage ?: outcome.error?.message ?: "Color update failed.")
            } else {
                LudoOperationResult.Success(Unit)
            }
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Color update failed.")
        }
    }

    override suspend fun setReadyState(
        roomId: String,
        uid: String,
        isReady: Boolean
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val roomRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId)
            val membersRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId)
            membersRef.child(uid).child("isReady").setValue(isReady).awaitResult()

            val updatedRoom = fetchRoomSnapshot(roomId)
            if (updatedRoom != null && updatedRoom.status.isActivePreMatch) {
                val allReadyAndFull = updatedRoom.members.size == updatedRoom.maxPlayers.playerCount &&
                    updatedRoom.members.all { it.isReady }
                val targetStatus = if (allReadyAndFull) LudoRoomStatus.READY else LudoRoomStatus.WAITING
                if (updatedRoom.status != targetStatus &&
                    RoyalLudoEngine.canTransitionRoomStatus(updatedRoom.status, targetStatus)
                ) {
                    roomRef.updateChildren(
                        mapOf(
                            "status" to targetStatus.name,
                            "updatedAt" to ServerValue.TIMESTAMP
                        )
                    ).awaitResult()
                }
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to update ready state.")
        }
    }

    override suspend fun kickMember(
        roomId: String,
        hostUid: String,
        targetUid: String
    ): LudoOperationResult<Unit> {
        if (hostUid == targetUid) {
            return LudoOperationResult.Error("Host cannot kick themselves.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val room = fetchRoomSnapshot(roomId)
                ?: return LudoOperationResult.Error("Room not found.")
            if (room.hostUid != hostUid) {
                return LudoOperationResult.Error("Only the host can remove players.")
            }
            if (!room.status.isActivePreMatch) {
                return LudoOperationResult.Error("Cannot kick players during an active match.")
            }
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS)
                .child(roomId)
                .child(targetUid)
                .removeValue()
                .awaitResult()
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS)
                .child(roomId)
                .updateChildren(
                    mapOf(
                        "status" to LudoRoomStatus.WAITING.name,
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                ).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to remove player.")
        }
    }

    override suspend fun cancelRoom(
        roomId: String,
        hostUid: String
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val room = fetchRoomSnapshot(roomId)
                ?: return LudoOperationResult.Error("Room not found.")
            if (room.hostUid != hostUid) {
                return LudoOperationResult.Error("Only the host can cancel this room.")
            }
            if (!room.status.isActivePreMatch) {
                return LudoOperationResult.Error("Cannot cancel a match that has already started.")
            }
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).updateChildren(
                mapOf(
                    "status" to LudoRoomStatus.CANCELLED.name,
                    "endedAt" to ServerValue.TIMESTAMP,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            ).awaitResult()
            if (room.roomCode.isNotBlank()) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_CODE_INDEX)
                    .child(room.roomCode)
                    .removeValue()
                    .awaitResult()
            }
            cancelMemberDisconnectHook(db, roomId, hostUid)
            presenceRepository.updateCurrentRoomId(null)
            clearAllMatchmakingEntriesForUid(hostUid)
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to cancel room.")
        }
    }

    override suspend fun leaveRoom(
        roomId: String,
        uid: String
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val room = fetchRoomSnapshot(roomId)
            clearAllMatchmakingEntriesForUid(uid)

            if (room == null) {
                presenceRepository.updateCurrentRoomId(null)
                return LudoOperationResult.Success(Unit)
            }

            if (room.status == LudoRoomStatus.IN_PROGRESS) {
                // Keep confirmed gameState intact; do not award false instant forfeit wins.
                db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS)
                    .child(roomId)
                    .child(uid)
                    .updateChildren(
                        mapOf(
                            "isOnline" to false,
                            "connectionStatus" to "offline",
                            "connectionState" to LudoConnectionState.OFFLINE.name,
                            "lastSeen" to ServerValue.TIMESTAMP,
                            "lastSeenAt" to ServerValue.TIMESTAMP
                        )
                    ).awaitResult()
                return LudoOperationResult.Success(Unit)
            }

            // Pre-match lobby leave: cancel onDisconnect first, remove member, and transfer host or cancel empty room
            val membersRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId)
            cancelMemberDisconnectHook(db, roomId, uid)
            membersRef.child(uid).removeValue().awaitResult()
            presenceRepository.updateCurrentRoomId(null)

            val remaining = parseMembersSnapshot(membersRef.get().awaitResult())
            if (remaining.isEmpty()) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).updateChildren(
                    mapOf(
                        "status" to LudoRoomStatus.CANCELLED.name,
                        "endedAt" to ServerValue.TIMESTAMP,
                        "updatedAt" to ServerValue.TIMESTAMP
                    )
                ).awaitResult()
                if (room.roomCode.isNotBlank()) {
                    db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_CODE_INDEX)
                        .child(room.roomCode)
                        .removeValue()
                        .awaitResult()
                }
            } else {
                val nextHost = if (room.hostUid == uid) {
                    remaining.minByOrNull { it.joinedAt } ?: remaining.first()
                } else {
                    null
                }
                if (nextHost != null) {
                    membersRef.child(nextHost.uid).child("isHost").setValue(true).awaitResult()
                }
                db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).updateChildren(
                    buildMap {
                        if (nextHost != null) put("hostUid", nextHost.uid)
                        put("status", LudoRoomStatus.WAITING.name)
                        put("updatedAt", ServerValue.TIMESTAMP)
                    }
                ).awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to leave room.")
        }
    }

    override suspend fun updateMemberConnectionStatus(
        roomId: String,
        uid: String,
        isOnline: Boolean
    ): LudoOperationResult<Unit> {
        if (roomId.isBlank() || uid.isBlank()) return LudoOperationResult.Success(Unit)
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Success(Unit)
        return try {
            val memberRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS)
                .child(roomId)
                .child(uid)
            val snap = memberRef.child("uid").get().awaitResult()
            if (!snap.exists()) {
                cancelMemberDisconnectHook(db, roomId, uid)
                return LudoOperationResult.Success(Unit)
            }
            if (isOnline) {
                attachMemberDisconnectHook(db, roomId, uid)
                memberRef.updateChildren(
                    mapOf(
                        "isOnline" to true,
                        "connectionStatus" to "online",
                        "connectionState" to LudoConnectionState.ONLINE.name,
                        "lastSeen" to ServerValue.TIMESTAMP,
                        "lastSeenAt" to ServerValue.TIMESTAMP
                    )
                ).awaitResult()
            } else {
                memberRef.updateChildren(
                    mapOf(
                        "isOnline" to false,
                        "connectionStatus" to "offline",
                        "connectionState" to LudoConnectionState.OFFLINE.name,
                        "lastSeen" to ServerValue.TIMESTAMP,
                        "lastSeenAt" to ServerValue.TIMESTAMP
                    )
                ).awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to update connection status.")
        }
    }

    override suspend fun abandonLiveMatch(
        roomId: String,
        uid: String
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val room = fetchRoomSnapshot(roomId) ?: return LudoOperationResult.Success(Unit)
            if (room.status == LudoRoomStatus.IN_PROGRESS) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS)
                    .child(roomId)
                    .child(uid)
                    .updateChildren(
                        mapOf(
                            "isOnline" to false,
                            "connectionStatus" to "offline",
                            "connectionState" to LudoConnectionState.OFFLINE.name,
                            "abandonedAt" to ServerValue.TIMESTAMP,
                            "lastSeen" to ServerValue.TIMESTAMP,
                            "lastSeenAt" to ServerValue.TIMESTAMP
                        )
                    ).awaitResult()
            } else {
                cancelMemberDisconnectHook(db, roomId, uid)
            }
            presenceRepository.updateCurrentRoomId(null)
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to record match leave.")
        }
    }

    override suspend fun startMatch(
        roomId: String,
        hostUid: String
    ): LudoOperationResult<LudoEngineState> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val room = fetchRoomSnapshot(roomId)
                ?: return LudoOperationResult.Error("Room not found.")
            val validationError = RoyalLudoEngine.validateHostStartMatch(room, hostUid)
            if (validationError != null) {
                return LudoOperationResult.Error(validationError)
            }

            val initialState = RoyalLudoEngine.createInitialState(
                roomId = room.roomId,
                gameMode = room.gameMode,
                members = room.members,
                nowMillis = rtdbProvider.serverAdjustedNowMillis(),
                matchFormat = room.matchFormat,
                teamAssignments = room.teamAssignments
            )

            val roomRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId)
            var txRejectReason: String? = null
            val outcome = roomRef.runTransactionSuspend { mutableRoom ->
                val currentStatusName = mutableRoom.child("status").getValue(String::class.java)
                val currentStatus = LudoRoomStatus.entries.firstOrNull { it.name == currentStatusName }
                    ?: LudoRoomStatus.WAITING
                if (currentStatus != LudoRoomStatus.WAITING && currentStatus != LudoRoomStatus.READY) {
                    txRejectReason = "Match is already starting or in progress."
                    return@runTransactionSuspend Transaction.abort()
                }
                val nowServer = rtdbProvider.serverAdjustedNowMillis()
                mutableRoom.child("status").value = LudoRoomStatus.IN_PROGRESS.name
                mutableRoom.child("startedAt").value = nowServer
                mutableRoom.child("updatedAt").value = nowServer
                mutableRoom.child("teamAssignments").value = initialState.teamAssignments
                mutableRoom.child("gameState").value = encodeEngineState(initialState)
                Transaction.success(mutableRoom)
            }

            if (!outcome.committed || outcome.error != null) {
                return LudoOperationResult.Error(
                    txRejectReason ?: outcome.error?.message ?: "Unable to start match."
                )
            }

            // Clear matchmaking queue entries for all seated players
            room.members.forEach { member ->
                clearAllMatchmakingEntriesForUid(member.uid)
            }
            LudoOperationResult.Success(initialState)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to start match.")
        }
    }

    override suspend fun rollDice(
        roomId: String,
        actorUid: String,
        diceRoll: Int
    ): LudoOperationResult<LudoEngineState> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val actionId = UUID.randomUUID().toString()
        val gameStateRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS)
            .child(roomId)
            .child("gameState")

        return try {
            var rejection: String? = null
            var acceptedResult: LudoEngineResult.Accepted? = null
            val outcome = gameStateRef.runTransactionSuspend { mutableState ->
                if (mutableState.value == null) {
                    rejection = "Match state not initialized."
                    return@runTransactionSuspend Transaction.abort()
                }
                val current = parseEngineStateFromMutable(roomId, mutableState)
                when (val eval = RoyalLudoEngine.rollDice(current, actorUid, diceRoll, actionId)) {
                    is LudoEngineResult.Rejected -> {
                        rejection = eval.reason
                        Transaction.abort()
                    }
                    is LudoEngineResult.Accepted -> {
                        acceptedResult = eval
                        mutableState.value = encodeEngineState(eval.state)
                        Transaction.success(mutableState)
                    }
                }
            }

            val accepted = acceptedResult
            if (!outcome.committed || outcome.error != null || accepted == null) {
                return LudoOperationResult.Error(
                    rejection ?: outcome.error?.message ?: "Dice roll rejected."
                )
            }

            recordActionAudit(
                roomId = roomId,
                actionId = actionId,
                actionType = LudoActionType.ROLL_DICE,
                actorUid = actorUid,
                diceValue = diceRoll,
                tokenIndex = null,
                resultState = accepted.state
            )
            LudoOperationResult.Success(accepted.state)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to roll dice.")
        }
    }

    override suspend fun moveToken(
        roomId: String,
        actorUid: String,
        tokenIndex: Int
    ): LudoOperationResult<LudoEngineState> {
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val actionId = UUID.randomUUID().toString()
        val roomRef = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId)
        val gameStateRef = roomRef.child("gameState")

        return try {
            var rejection: String? = null
            var acceptedResult: LudoEngineResult.Accepted? = null
            val outcome = gameStateRef.runTransactionSuspend { mutableState ->
                if (mutableState.value == null) {
                    rejection = "Match state not initialized."
                    return@runTransactionSuspend Transaction.abort()
                }
                val current = parseEngineStateFromMutable(roomId, mutableState)
                when (val eval = RoyalLudoEngine.applyMove(current, actorUid, tokenIndex, actionId)) {
                    is LudoEngineResult.Rejected -> {
                        rejection = eval.reason
                        Transaction.abort()
                    }
                    is LudoEngineResult.Accepted -> {
                        acceptedResult = eval
                        mutableState.value = encodeEngineState(eval.state)
                        Transaction.success(mutableState)
                    }
                }
            }

            val accepted = acceptedResult
            if (!outcome.committed || outcome.error != null || accepted == null) {
                return LudoOperationResult.Error(
                    rejection ?: outcome.error?.message ?: "Move rejected."
                )
            }

            recordActionAudit(
                roomId = roomId,
                actionId = actionId,
                actionType = LudoActionType.MOVE_TOKEN,
                actorUid = actorUid,
                diceValue = accepted.state.diceValue,
                tokenIndex = tokenIndex,
                resultState = accepted.state
            )

            if (accepted.matchCompleted) {
                roomRef.updateChildren(
                    buildMap<String, Any?> {
                        put("status", LudoRoomStatus.COMPLETED.name)
                        put("winnerUid", accepted.state.winnerUid ?: "")
                        if (!accepted.state.winningTeamId.isNullOrBlank()) {
                            put("winningTeamId", accepted.state.winningTeamId)
                        }
                        put("endedAt", ServerValue.TIMESTAMP)
                        put("updatedAt", ServerValue.TIMESTAMP)
                    }
                ).awaitResult()
            }

            LudoOperationResult.Success(accepted.state)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to execute move.")
        }
    }

    override suspend fun fetchRoomSnapshot(roomId: String): LudoRoom? {
        val db = rtdbProvider.databaseOrNull() ?: return null
        return runCatching {
            val roomSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).get().awaitResult()
            if (!roomSnap.exists()) return null
            val membersSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId).get().awaitResult()
            parseRoomSnapshot(roomSnap, parseMembersSnapshot(membersSnap))
        }.getOrNull()
    }

    private suspend fun createRoomInternal(
        profile: LudoProfile,
        roomType: LudoRoomType,
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        preferredColor: LudoTokenColor,
        playTier: LudoPlayTier,
        matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, capacity)
    ): LudoOperationResult<LudoRoom> {
        val uid = profile.uid
        val playerId = profile.playerId.rawCode
        if (uid.isNullOrBlank() || !profile.isAuthenticated) {
            return LudoOperationResult.Error("Sign in to create a Royal Ludo room.")
        }
        if (playerId.isNullOrBlank() || !profile.playerId.isRegistered) {
            return LudoOperationResult.Error("Player ID registration is still syncing. Please retry in a second.")
        }
        val db = rtdbProvider.databaseOrNull()
            ?: return LudoOperationResult.Error("Firebase database is unavailable.")

        val effectiveCapacity = matchFormat.capacity
        return try {
            val roomId = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).push().key
                ?: return LudoOperationResult.Error("Unable to generate room ID.")
            val codeIndexRoot = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_CODE_INDEX)

            var reservedCode: String? = null
            var attempts = 0
            while (reservedCode == null && attempts < 8) {
                attempts++
                val candidate = RoyalLudoEngine.generatePrivateRoomCode()
                val outcome = codeIndexRoot.child(candidate).runTransactionSuspend { mutable ->
                    if (mutable.value == null) {
                        mutable.value = mapOf(
                            "roomId" to roomId,
                            "roomCode" to candidate,
                            "createdAt" to ServerValue.TIMESTAMP
                        )
                        Transaction.success(mutable)
                    } else {
                        Transaction.abort()
                    }
                }
                if (outcome.committed && outcome.error == null) {
                    reservedCode = candidate
                }
            }

            val finalCode = reservedCode
                ?: return LudoOperationResult.Error("Unable to allocate unique room code.")
            val now = rtdbProvider.serverAdjustedNowMillis()
            val defaultHostTeam = LudoMatchFormat.defaultTeamIdForSeatColor(matchFormat, preferredColor, 0)

            val roomPayload = buildMap<String, Any?> {
                put("roomId", roomId)
                put("roomCode", finalCode)
                put("roomType", roomType.name)
                put("status", LudoRoomStatus.WAITING.name)
                put("gameMode", mode.name)
                put("maxPlayers", effectiveCapacity.playerCount)
                put("matchFormat", matchFormat.id)
                put("playTier", playTier.name)
                put("coinEntryCost", 0L)
                put("hostUid", uid)
                put("createdAt", now)
                put("updatedAt", now)
                if (defaultHostTeam != null) {
                    put("teamAssignments", mapOf(uid to defaultHostTeam))
                }
            }

            val shareableHostPhoto = AvatarResolver.resolveShareableRtdbPhotoUrl(
                localPrefPhoto = profile.photoUrl,
                firebasePhotoUrl = rtdbProvider.currentAuthenticatedUser()?.photoUrl?.toString(),
                existingRtdbPhoto = null,
                uid = uid
            )
            val hostMember = LudoRoomMember(
                uid = uid,
                displayName = profile.displayName,
                photoUrl = profile.photoUrl?.takeIf { it.isNotBlank() } ?: shareableHostPhoto,
                playerId = playerId,
                tokenColor = preferredColor,
                seatIndex = 0,
                isHost = true,
                isReady = false,
                isOnline = true,
                lastSeenAt = now,
                joinedAt = now,
                connectionState = LudoConnectionState.ONLINE,
                teamId = defaultHostTeam
            )

            val memberPayload = buildMap<String, Any?> {
                put("uid", uid)
                put("displayName", hostMember.displayName)
                put("photoUrl", shareableHostPhoto)
                put("playerId", playerId)
                put("tokenColor", preferredColor.name)
                put("seatIndex", 0)
                put("isHost", true)
                put("isReady", false)
                put("isOnline", true)
                put("connectionStatus", "online")
                put("lastSeen", now)
                put("lastSeenAt", now)
                put("joinedAt", now)
                put("connectionState", LudoConnectionState.ONLINE.name)
                if (defaultHostTeam != null) put("teamId", defaultHostTeam)
            }

            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).setValue(roomPayload).awaitResult()
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId).child(uid).setValue(memberPayload).awaitResult()
            attachMemberDisconnectHook(db, roomId, uid)
            presenceRepository.updateCurrentRoomId(roomId)

            LudoOperationResult.Success(
                LudoRoom(
                    roomId = roomId,
                    roomCode = finalCode,
                    roomType = roomType,
                    status = LudoRoomStatus.WAITING,
                    gameMode = mode,
                    maxPlayers = effectiveCapacity,
                    hostUid = uid,
                    createdAt = now,
                    updatedAt = now,
                    playTier = playTier,
                    coinEntryCost = 0L,
                    members = listOf(hostMember),
                    matchFormat = matchFormat,
                    teamAssignments = if (defaultHostTeam != null) mapOf(uid to defaultHostTeam) else emptyMap()
                )
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to create room.")
        }
    }

    private fun attachMemberDisconnectHook(
        db: FirebaseDatabase,
        roomId: String,
        uid: String
    ) {
        if (roomId.isBlank() || uid.isBlank()) return
        runCatching {
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS)
                .child(roomId)
                .child(uid)
                .onDisconnect()
                .updateChildren(
                    mapOf(
                        "isOnline" to false,
                        "connectionStatus" to "offline",
                        "connectionState" to LudoConnectionState.OFFLINE.name,
                        "lastSeen" to ServerValue.TIMESTAMP,
                        "lastSeenAt" to ServerValue.TIMESTAMP
                    )
                )
        }
    }

    private fun cancelMemberDisconnectHook(
        db: FirebaseDatabase,
        roomId: String,
        uid: String
    ) {
        if (roomId.isBlank() || uid.isBlank()) return
        runCatching {
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS)
                .child(roomId)
                .child(uid)
                .onDisconnect()
                .cancel()
        }
    }

    private suspend fun clearAllMatchmakingEntriesForUid(uid: String) {
        val db = rtdbProvider.databaseOrNull() ?: return
        val mmRoot = db.getReference(RoyalLudoRtdbPaths.LUDO_MATCHMAKING)
        LudoGameMode.entries.forEach { m ->
            LudoMatchCapacity.entries.forEach { c ->
                LudoPlayTier.entries.forEach { tier ->
                    runCatching {
                        mmRoot.child(queueKeyFor(m, c, tier)).child(uid).removeValue().awaitResult()
                    }
                    LudoMatchFormat.entries.forEach { format ->
                        runCatching {
                            mmRoot.child(queueKeyFor(m, c, tier, format)).child(uid).removeValue().awaitResult()
                        }
                    }
                }
                runCatching {
                    mmRoot.child("${m.name}_${c.playerCount}").child(uid).removeValue().awaitResult()
                }
            }
        }
    }

    private suspend fun recordActionAudit(
        roomId: String,
        actionId: String,
        actionType: LudoActionType,
        actorUid: String,
        diceValue: Int?,
        tokenIndex: Int?,
        resultState: LudoEngineState
    ) {
        val db = rtdbProvider.databaseOrNull() ?: return
        val payload = buildMap<String, Any> {
            put("actionId", actionId)
            put("actionType", actionType.name)
            put("actorUid", actorUid)
            if (diceValue != null) put("diceValue", diceValue)
            if (tokenIndex != null) put("tokenIndex", tokenIndex)
            put("actionSequence", resultState.actionSequence)
            put("summary", resultState.lastActionSummary)
            put("timestamp", ServerValue.TIMESTAMP)
        }
        runCatching {
            db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS)
                .child(roomId)
                .child("actions")
                .child(actionId)
                .setValue(payload)
                .awaitResult()
        }
    }

    private fun queueKeyFor(
        mode: LudoGameMode,
        capacity: LudoMatchCapacity,
        playTier: LudoPlayTier,
        matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(null, capacity)
    ): String = "${mode.name}_${matchFormat.id}_${playTier.name}"

    private fun parseRoomSnapshot(snap: DataSnapshot, members: List<LudoRoomMember>): LudoRoom {
        val roomId = snap.child("roomId").getValue(String::class.java) ?: snap.key.orEmpty()
        val roomCode = snap.child("roomCode").getValue(String::class.java).orEmpty()
        val typeName = snap.child("roomType").getValue(String::class.java)
        val roomType = LudoRoomType.entries.firstOrNull { it.name == typeName } ?: LudoRoomType.PRIVATE
        val statusName = snap.child("status").getValue(String::class.java)
        val status = LudoRoomStatus.entries.firstOrNull { it.name == statusName } ?: LudoRoomStatus.WAITING
        val modeName = snap.child("gameMode").getValue(String::class.java)
        val gameMode = LudoGameMode.entries.firstOrNull { it.name == modeName } ?: LudoGameMode.CLASSIC
        val maxPlayersInt = snap.child("maxPlayers").getValue(Int::class.java) ?: 4
        val capacity = LudoMatchCapacity.entries.firstOrNull { it.playerCount == maxPlayersInt }
            ?: LudoMatchCapacity.FOUR_PLAYER
        val hostUid = snap.child("hostUid").getValue(String::class.java).orEmpty()
        val createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L
        val updatedAt = snap.child("updatedAt").getValue(Long::class.java) ?: 0L
        val startedAt = snap.child("startedAt").getValue(Long::class.java)
        val endedAt = snap.child("endedAt").getValue(Long::class.java)
        val winnerUid = snap.child("winnerUid").getValue(String::class.java)?.takeIf { it.isNotBlank() }
        val winningTeamId = snap.child("winningTeamId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
        val playTierName = snap.child("playTier").getValue(String::class.java)
        val playTier = LudoPlayTier.entries.firstOrNull { it.name == playTierName } ?: LudoPlayTier.FREE_PLAY
        val matchFormat = LudoMatchFormat.fromRawOrCapacity(
            snap.child("matchFormat").getValue(String::class.java),
            capacity
        )
        val teamAssignments = mutableMapOf<String, String>()
        snap.child("teamAssignments").children.forEach { child ->
            val u = child.key ?: return@forEach
            val t = child.getValue(String::class.java) ?: return@forEach
            teamAssignments[u] = t
        }
        if (matchFormat.isTeamFormat) {
            members.forEachIndexed { idx, m ->
                val resolved = m.teamId
                    ?: teamAssignments[m.uid]
                    ?: LudoMatchFormat.defaultTeamIdForSeatColor(matchFormat, m.tokenColor, idx)
                if (resolved != null) {
                    teamAssignments[m.uid] = resolved
                }
            }
        }

        return LudoRoom(
            roomId = roomId,
            roomCode = roomCode,
            roomType = roomType,
            status = status,
            gameMode = gameMode,
            maxPlayers = capacity,
            hostUid = hostUid,
            createdAt = createdAt,
            updatedAt = updatedAt,
            startedAt = startedAt,
            endedAt = endedAt,
            winnerUid = winnerUid,
            playTier = playTier,
            coinEntryCost = RoyalLudoCoinConfig.entryCostForRoom(gameMode, playTier),
            members = members.sortedBy { it.seatIndex },
            matchFormat = matchFormat,
            teamAssignments = teamAssignments,
            winningTeamId = winningTeamId
        )
    }

    private fun parseMembersSnapshot(snap: DataSnapshot): List<LudoRoomMember> {
        return snap.children.mapNotNull { child ->
            val uid = child.child("uid").getValue(String::class.java) ?: child.key ?: return@mapNotNull null
            val displayName = child.child("displayName").getValue(String::class.java) ?: "Player"
            val photoUrl = child.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() }
            val playerId = child.child("playerId").getValue(String::class.java) ?: "KSH-000000"
            val colorName = child.child("tokenColor").getValue(String::class.java)
            val color = LudoTokenColor.entries.firstOrNull { it.name == colorName } ?: LudoTokenColor.BLUE
            val seatIndex = child.child("seatIndex").getValue(Int::class.java) ?: 0
            val isHost = child.child("isHost").getValue(Boolean::class.java) ?: false
            val isReady = child.child("isReady").getValue(Boolean::class.java) ?: false
            val isOnline = child.child("isOnline").getValue(Boolean::class.java) ?: true
            val lastSeenAt = child.child("lastSeenAt").getValue(Long::class.java) ?: 0L
            val joinedAt = child.child("joinedAt").getValue(Long::class.java) ?: 0L
            val connName = child.child("connectionState").getValue(String::class.java)
            val connState = LudoConnectionState.entries.firstOrNull { it.name == connName }
                ?: if (isOnline) LudoConnectionState.ONLINE else LudoConnectionState.OFFLINE
            val teamId = child.child("teamId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
            LudoRoomMember(
                uid = uid,
                displayName = displayName,
                photoUrl = photoUrl,
                playerId = playerId,
                tokenColor = color,
                seatIndex = seatIndex,
                isHost = isHost,
                isReady = isReady,
                isOnline = isOnline,
                lastSeenAt = lastSeenAt,
                joinedAt = joinedAt,
                connectionState = connState,
                teamId = teamId
            )
        }.sortedBy { it.seatIndex }
    }

    private fun parseMembersMutableData(mutable: MutableData): List<LudoRoomMember> {
        return mutable.children.mapNotNull { child ->
            val uid = child.child("uid").getValue(String::class.java) ?: child.key ?: return@mapNotNull null
            val colorName = child.child("tokenColor").getValue(String::class.java)
            val color = LudoTokenColor.entries.firstOrNull { it.name == colorName } ?: LudoTokenColor.BLUE
            LudoRoomMember(
                uid = uid,
                displayName = child.child("displayName").getValue(String::class.java) ?: "Player",
                photoUrl = child.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                playerId = child.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                tokenColor = color,
                seatIndex = child.child("seatIndex").getValue(Int::class.java) ?: 0,
                isHost = child.child("isHost").getValue(Boolean::class.java) ?: false,
                isReady = child.child("isReady").getValue(Boolean::class.java) ?: false,
                isOnline = child.child("isOnline").getValue(Boolean::class.java) ?: true,
                lastSeenAt = child.child("lastSeenAt").getValue(Long::class.java) ?: 0L,
                joinedAt = child.child("joinedAt").getValue(Long::class.java) ?: 0L,
                teamId = child.child("teamId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
            )
        }.sortedBy { it.seatIndex }
    }

    private fun encodeEngineState(state: LudoEngineState): Map<String, Any?> {
        return buildMap {
            put("roomId", state.roomId)
            put("gameMode", state.gameMode.name)
            put("matchFormat", state.matchFormat.id)
            put("teamAssignments", state.teamAssignments)
            put("winningTeamId", state.winningTeamId)
            put("turnOrderUids", state.turnOrderUids)
            put("seatColors", state.seatColors.mapValues { it.value.name })
            put("currentTurnUid", state.currentTurnUid)
            put("diceValue", state.diceValue)
            put("diceRolled", state.diceRolled)
            put("consecutiveSixes", state.consecutiveSixes)
            put("turnNumber", state.turnNumber)
            put("actionSequence", state.actionSequence)
            put("processedActionIds", state.processedActionIds.toList())
            put("tokens", state.tokens)
            put("status", state.status.name)
            put("winnerUid", state.winnerUid)
            put("placements", state.placements)
            put("finishedPlayerOrder", state.finishedPlayerOrder)
            put("capturesByUid", state.capturesByUid)
            put("finishedTokensByUid", state.finishedTokensByUid)
            put("safeMovesByUid", state.safeMovesByUid)
            put("validMovesByUid", state.validMovesByUid)
            put("lastActionSummary", state.lastActionSummary)
            put("lastActionId", state.lastActionId)
            put("turnUpdatedAt", state.turnUpdatedAt)
        }
    }

    private fun parseEngineStateFromSnapshot(roomId: String, snap: DataSnapshot): LudoEngineState {
        val modeName = snap.child("gameMode").getValue(String::class.java)
        val gameMode = LudoGameMode.entries.firstOrNull { it.name == modeName } ?: LudoGameMode.CLASSIC
        val turnOrder = parseStringListFromSnapshot(snap.child("turnOrderUids"))
        val capacity = if (turnOrder.size <= 2) LudoMatchCapacity.TWO_PLAYER else LudoMatchCapacity.FOUR_PLAYER
        val matchFormat = LudoMatchFormat.fromRawOrCapacity(
            snap.child("matchFormat").getValue(String::class.java),
            capacity
        )
        val teamAssignments = parseStringMapFromSnapshot(snap.child("teamAssignments"))
        val seatColors = mutableMapOf<String, LudoTokenColor>()
        snap.child("seatColors").children.forEach { child ->
            val uid = child.key ?: return@forEach
            val colorName = child.getValue(String::class.java)
            val color = LudoTokenColor.entries.firstOrNull { it.name == colorName } ?: LudoTokenColor.BLUE
            seatColors[uid] = color
        }
        val tokens = mutableMapOf<String, List<Int>>()
        snap.child("tokens").children.forEach { playerNode ->
            val uid = playerNode.key ?: return@forEach
            val list = playerNode.children.mapNotNull { it.getValue(Int::class.java) }
            tokens[uid] = list
        }
        val statusName = snap.child("status").getValue(String::class.java)
        val status = LudoEngineStatus.entries.firstOrNull { it.name == statusName }
            ?: LudoEngineStatus.IN_PROGRESS

        return LudoEngineState(
            roomId = snap.child("roomId").getValue(String::class.java) ?: roomId,
            gameMode = gameMode,
            turnOrderUids = turnOrder,
            seatColors = seatColors,
            currentTurnUid = snap.child("currentTurnUid").getValue(String::class.java)
                ?: turnOrder.firstOrNull().orEmpty(),
            diceValue = snap.child("diceValue").getValue(Int::class.java),
            diceRolled = snap.child("diceRolled").getValue(Boolean::class.java) ?: false,
            consecutiveSixes = snap.child("consecutiveSixes").getValue(Int::class.java) ?: 0,
            turnNumber = snap.child("turnNumber").getValue(Int::class.java) ?: 1,
            actionSequence = snap.child("actionSequence").getValue(Long::class.java) ?: 0L,
            processedActionIds = parseStringListFromSnapshot(snap.child("processedActionIds")).toSet(),
            tokens = tokens,
            status = status,
            winnerUid = snap.child("winnerUid").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            placements = parseStringListFromSnapshot(snap.child("placements")),
            lastActionSummary = snap.child("lastActionSummary").getValue(String::class.java).orEmpty(),
            lastActionId = snap.child("lastActionId").getValue(String::class.java),
            turnUpdatedAt = snap.child("turnUpdatedAt").getValue(Long::class.java) ?: 0L,
            matchFormat = matchFormat,
            teamAssignments = teamAssignments,
            winningTeamId = snap.child("winningTeamId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            finishedPlayerOrder = parseStringListFromSnapshot(snap.child("finishedPlayerOrder")),
            capturesByUid = parseIntMapFromSnapshot(snap.child("capturesByUid")),
            finishedTokensByUid = parseIntMapFromSnapshot(snap.child("finishedTokensByUid")),
            safeMovesByUid = parseIntMapFromSnapshot(snap.child("safeMovesByUid")),
            validMovesByUid = parseIntMapFromSnapshot(snap.child("validMovesByUid"))
        )
    }

    private fun parseEngineStateFromMutable(roomId: String, mutable: MutableData): LudoEngineState {
        val modeName = mutable.child("gameMode").getValue(String::class.java)
        val gameMode = LudoGameMode.entries.firstOrNull { it.name == modeName } ?: LudoGameMode.CLASSIC
        val turnOrder = parseStringListFromMutable(mutable.child("turnOrderUids"))
        val capacity = if (turnOrder.size <= 2) LudoMatchCapacity.TWO_PLAYER else LudoMatchCapacity.FOUR_PLAYER
        val matchFormat = LudoMatchFormat.fromRawOrCapacity(
            mutable.child("matchFormat").getValue(String::class.java),
            capacity
        )
        val teamAssignments = parseStringMapFromMutable(mutable.child("teamAssignments"))
        val seatColors = mutableMapOf<String, LudoTokenColor>()
        mutable.child("seatColors").children.forEach { child ->
            val uid = child.key ?: return@forEach
            val colorName = child.getValue(String::class.java)
            val color = LudoTokenColor.entries.firstOrNull { it.name == colorName } ?: LudoTokenColor.BLUE
            seatColors[uid] = color
        }
        val tokens = mutableMapOf<String, List<Int>>()
        mutable.child("tokens").children.forEach { playerNode ->
            val uid = playerNode.key ?: return@forEach
            val indexed = playerNode.children.mapNotNull { tokenNode ->
                val idx = tokenNode.key?.toIntOrNull() ?: 0
                val prog = tokenNode.getValue(Int::class.java) ?: return@mapNotNull null
                idx to prog
            }.sortedBy { it.first }.map { it.second }
            tokens[uid] = indexed
        }
        val statusName = mutable.child("status").getValue(String::class.java)
        val status = LudoEngineStatus.entries.firstOrNull { it.name == statusName }
            ?: LudoEngineStatus.IN_PROGRESS

        return LudoEngineState(
            roomId = mutable.child("roomId").getValue(String::class.java) ?: roomId,
            gameMode = gameMode,
            turnOrderUids = turnOrder,
            seatColors = seatColors,
            currentTurnUid = mutable.child("currentTurnUid").getValue(String::class.java)
                ?: turnOrder.firstOrNull().orEmpty(),
            diceValue = mutable.child("diceValue").getValue(Int::class.java),
            diceRolled = mutable.child("diceRolled").getValue(Boolean::class.java) ?: false,
            consecutiveSixes = mutable.child("consecutiveSixes").getValue(Int::class.java) ?: 0,
            turnNumber = mutable.child("turnNumber").getValue(Int::class.java) ?: 1,
            actionSequence = mutable.child("actionSequence").getValue(Long::class.java) ?: 0L,
            processedActionIds = parseStringListFromMutable(mutable.child("processedActionIds")).toSet(),
            tokens = tokens,
            status = status,
            winnerUid = mutable.child("winnerUid").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            placements = parseStringListFromMutable(mutable.child("placements")),
            lastActionSummary = mutable.child("lastActionSummary").getValue(String::class.java).orEmpty(),
            lastActionId = mutable.child("lastActionId").getValue(String::class.java),
            turnUpdatedAt = mutable.child("turnUpdatedAt").getValue(Long::class.java) ?: 0L,
            matchFormat = matchFormat,
            teamAssignments = teamAssignments,
            winningTeamId = mutable.child("winningTeamId").getValue(String::class.java)?.takeIf { it.isNotBlank() },
            finishedPlayerOrder = parseStringListFromMutable(mutable.child("finishedPlayerOrder")),
            capturesByUid = parseIntMapFromMutable(mutable.child("capturesByUid")),
            finishedTokensByUid = parseIntMapFromMutable(mutable.child("finishedTokensByUid")),
            safeMovesByUid = parseIntMapFromMutable(mutable.child("safeMovesByUid")),
            validMovesByUid = parseIntMapFromMutable(mutable.child("validMovesByUid"))
        )
    }

    private fun parseStringMapFromSnapshot(node: DataSnapshot): Map<String, String> {
        val map = mutableMapOf<String, String>()
        node.children.forEach { child ->
            val k = child.key ?: return@forEach
            val v = child.getValue(String::class.java) ?: return@forEach
            map[k] = v
        }
        return map
    }

    private fun parseStringMapFromMutable(node: MutableData): Map<String, String> {
        val map = mutableMapOf<String, String>()
        node.children.forEach { child ->
            val k = child.key ?: return@forEach
            val v = child.getValue(String::class.java) ?: return@forEach
            map[k] = v
        }
        return map
    }

    private fun parseIntMapFromSnapshot(node: DataSnapshot): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        node.children.forEach { child ->
            val k = child.key ?: return@forEach
            val v = child.getValue(Int::class.java) ?: return@forEach
            map[k] = v.coerceAtLeast(0)
        }
        return map
    }

    private fun parseIntMapFromMutable(node: MutableData): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        node.children.forEach { child ->
            val k = child.key ?: return@forEach
            val v = child.getValue(Int::class.java) ?: return@forEach
            map[k] = v.coerceAtLeast(0)
        }
        return map
    }

    private fun parseStringListFromSnapshot(node: DataSnapshot): List<String> {
        return node.children.mapNotNull { child ->
            val keyIdx = child.key?.toIntOrNull() ?: 0
            val value = child.getValue(String::class.java) ?: return@mapNotNull null
            keyIdx to value
        }.sortedBy { it.first }.map { it.second }
    }

    private fun parseStringListFromMutable(node: MutableData): List<String> {
        return node.children.mapNotNull { child ->
            val keyIdx = child.key?.toIntOrNull() ?: 0
            val value = child.getValue(String::class.java) ?: return@mapNotNull null
            keyIdx to value
        }.sortedBy { it.first }.map { it.second }
    }
}
