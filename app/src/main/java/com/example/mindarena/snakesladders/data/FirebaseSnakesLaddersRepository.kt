package com.example.mindarena.snakesladders.data

import android.content.Context
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.data.firebase.runTransactionSuspend
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.model.LudoChatContext
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoChatMessageType
import com.example.mindarena.ludo.domain.model.LudoConnectionState
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.snakesladders.domain.SnakesLaddersCapacity
import com.example.mindarena.snakesladders.domain.SnakesLaddersColor
import com.example.mindarena.snakesladders.domain.SnakesLaddersEngine
import com.example.mindarena.snakesladders.domain.SnakesLaddersFinishRule
import com.example.mindarena.snakesladders.domain.SnakesLaddersHistoryItem
import com.example.mindarena.snakesladders.domain.SnakesLaddersMember
import com.example.mindarena.snakesladders.domain.SnakesLaddersMoveKind
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomStatus
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomType
import com.example.mindarena.snakesladders.domain.SnakesLaddersState
import com.example.mindarena.snakesladders.domain.SnakesLaddersStats
import com.example.mindarena.snakesladders.domain.SnakesLaddersTurnResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FirebaseSnakesLaddersRepository(
    context: Context,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context)
) {

    private fun observeAuthUid(): Flow<String?> = callbackFlow {
        if (!rtdbProvider.isFirebaseAvailable()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val auth = FirebaseAuth.getInstance()
        val listener = FirebaseAuth.AuthStateListener { fa ->
            trySend(fa.currentUser?.takeIf { !it.isAnonymous }?.uid)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.takeIf { !it.isAnonymous }?.uid)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun observeRoom(roomId: String): Flow<LudoDataState<SnakesLaddersRoom?>> {
        val db = rtdbProvider.databaseOrNull()
            ?: return flowOf(LudoDataState.Unavailable("Firebase unavailable."))
        val roomFlow = callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(roomId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    trySend(parseRoomHeader(snapshot))
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
        val membersFlow = callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS).child(roomId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    trySend(parseMembers(snapshot))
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
        return combine(roomFlow, membersFlow, presenceFlow) { room, members, presenceMap ->
            if (room == null) {
                LudoDataState.Ready(null)
            } else {
                val enriched = members.map { member ->
                    val live = presenceMap[member.uid]
                    if (live != null) {
                        member.copy(isOnline = live.first, connectionState = live.second)
                    } else {
                        member
                    }
                }.sortedBy { it.seatIndex }
                LudoDataState.Ready(room.copy(members = enriched))
            }
        }
    }

    private fun attachMemberDisconnectHook(db: FirebaseDatabase, roomId: String, uid: String) {
        runCatching {
            db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS)
                .child(roomId)
                .child(uid)
                .onDisconnect()
                .updateChildren(
                    mapOf(
                        "isOnline" to false,
                        "connectionState" to LudoConnectionState.OFFLINE.name
                    )
                )
        }
    }

    fun observeGameState(roomId: String): Flow<LudoDataState<SnakesLaddersState?>> {
        val db = rtdbProvider.databaseOrNull()
            ?: return flowOf(LudoDataState.Unavailable("Firebase unavailable."))
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(roomId).child("gameState")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists()) {
                        trySend(LudoDataState.Ready(null))
                        return
                    }
                    trySend(LudoDataState.Ready(parseGameState(roomId, snapshot)))
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(LudoDataState.Unavailable(error.message))
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    fun observeChat(
        roomId: String,
        context: LudoChatContext,
        selfUid: String?
    ): Flow<LudoDataState<List<LudoChatMessage>>> {
        val db = rtdbProvider.databaseOrNull()
            ?: return flowOf(LudoDataState.Unavailable("Firebase unavailable."))
        val node = if (context == LudoChatContext.LOBBY) "lobbyChat" else "gameChat"
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS)
                .child(roomId)
                .child(node)
                .orderByChild("createdAt")
                .limitToLast(40)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                    val msgs = snapshot.children.mapNotNull { c ->
                        val msgId = c.child("messageId").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                        val senderUid = c.child("senderUid").getValue(String::class.java).orEmpty()
                        val text = c.child("text").getValue(String::class.java).orEmpty()
                        if (text.isBlank()) return@mapNotNull null
                        val createdAt = c.child("createdAt").getValue(Long::class.java) ?: 0L
                        LudoChatMessage(
                            id = msgId,
                            senderUid = senderUid,
                            senderName = c.child("senderName").getValue(String::class.java) ?: "Player",
                            senderPhotoUrl = c.child("senderPhotoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            messageText = text,
                            timestampLabel = if (createdAt > 0L) fmt.format(Date(createdAt)) else "Now",
                            isSelf = senderUid == selfUid,
                            senderPlayerId = c.child("senderPlayerId").getValue(String::class.java).orEmpty(),
                            messageTypeName = c.child("messageType").getValue(String::class.java) ?: "TEXT",
                            createdAt = createdAt
                        )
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

    fun observeHistory(): Flow<LudoDataState<List<SnakesLaddersHistoryItem>>> {
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(LudoDataState.Ready(emptyList()))
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(LudoDataState.Ready(emptyList()))
            } else {
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.SL_MATCH_HISTORY)
                        .child(uid)
                        .orderByChild("completedAt")
                        .limitToLast(30)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val list = snapshot.children.mapNotNull { c ->
                                val matchId = c.child("matchId").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                                SnakesLaddersHistoryItem(
                                    matchId = matchId,
                                    roomId = c.child("roomId").getValue(String::class.java).orEmpty(),
                                    roomCode = c.child("roomCode").getValue(String::class.java).orEmpty(),
                                    playerCount = c.child("playerCount").getValue(Int::class.java) ?: 2,
                                    finishRule = SnakesLaddersFinishRule.fromId(c.child("finishRule").getValue(String::class.java)),
                                    placement = c.child("placement").getValue(Int::class.java) ?: 1,
                                    resultLabel = c.child("resultLabel").getValue(String::class.java) ?: "COMPLETED",
                                    winnerName = c.child("winnerName").getValue(String::class.java) ?: "Winner",
                                    participantNames = c.child("participantNames").children.mapNotNull { it.getValue(String::class.java) },
                                    rollsCount = c.child("rollsCount").getValue(Int::class.java) ?: 0,
                                    laddersClimbed = c.child("laddersClimbed").getValue(Int::class.java) ?: 0,
                                    snakesSlid = c.child("snakesSlid").getValue(Int::class.java) ?: 0,
                                    finalCell = c.child("finalCell").getValue(Int::class.java) ?: 0,
                                    durationLabel = c.child("durationLabel").getValue(String::class.java) ?: "Completed",
                                    dateLabel = c.child("dateLabel").getValue(String::class.java) ?: "",
                                    completedAt = c.child("completedAt").getValue(Long::class.java) ?: 0L
                                )
                            }.sortedByDescending { it.completedAt }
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
    }

    fun observeStats(): Flow<LudoDataState<SnakesLaddersStats>> {
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(LudoDataState.Ready(SnakesLaddersStats()))
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(LudoDataState.Ready(SnakesLaddersStats()))
            } else {
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.SL_STATISTICS).child(uid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            if (!snapshot.exists()) {
                                trySend(LudoDataState.Ready(SnakesLaddersStats()))
                                return
                            }
                            trySend(
                                LudoDataState.Ready(
                                    SnakesLaddersStats(
                                        matchesPlayed = snapshot.child("matchesPlayed").getValue(Int::class.java) ?: 0,
                                        matchesWon = snapshot.child("matchesWon").getValue(Int::class.java) ?: 0,
                                        totalLaddersClimbed = snapshot.child("totalLaddersClimbed").getValue(Int::class.java) ?: 0,
                                        totalSnakesHit = snapshot.child("totalSnakesHit").getValue(Int::class.java) ?: 0,
                                        totalRolls = snapshot.child("totalRolls").getValue(Int::class.java) ?: 0
                                    )
                                )
                            )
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

    suspend fun findRecoverableRoom(uid: String): SnakesLaddersRoom? {
        val db = rtdbProvider.databaseOrNull() ?: return null
        return runCatching {
            val profileSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).get().awaitResult()
            val activeSlRoomId = profileSnap.child("activeSlRoomId").getValue(String::class.java)
            if (activeSlRoomId.isNullOrBlank()) return null
            val roomSnap = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(activeSlRoomId).get().awaitResult()
            val header = parseRoomHeader(roomSnap) ?: return null
            if (header.status == SnakesLaddersRoomStatus.CANCELLED ||
                header.status == SnakesLaddersRoomStatus.COMPLETED ||
                header.status == SnakesLaddersRoomStatus.EXPIRED
            ) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeSlRoomId").removeValue()
                return null
            }
            val members = parseMembers(
                db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS).child(activeSlRoomId).get().awaitResult()
            )
            if (members.none { it.uid == uid }) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeSlRoomId").removeValue()
                return null
            }
            header.copy(members = members.sortedBy { it.seatIndex })
        }.getOrNull()
    }

    suspend fun createRoom(
        host: LudoProfile,
        roomType: SnakesLaddersRoomType,
        capacity: SnakesLaddersCapacity,
        finishRule: SnakesLaddersFinishRule
    ): LudoOperationResult<SnakesLaddersRoom> {
        val hostUid = host.uid
        val hostPlayerId = host.playerId.rawCode
        if (hostUid.isNullOrBlank() || hostPlayerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Register your KSH Player ID before creating a room.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")

        return try {
            val now = rtdbProvider.serverAdjustedNowMillis()
            val roomId = "sl_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            var roomCode = ""
            for (attempt in 0 until 8) {
                val candidate = RoyalLudoEngine.generatePrivateRoomCode()
                val outcome = db.getReference(RoyalLudoRtdbPaths.SL_ROOM_CODE_INDEX)
                    .child(candidate)
                    .runTransactionSuspend { mutable ->
                        if (mutable.value != null) {
                            Transaction.abort()
                        } else {
                            mutable.value = mapOf(
                                "roomId" to roomId,
                                "roomCode" to candidate,
                                "hostUid" to hostUid,
                                "createdAt" to now
                            )
                            Transaction.success(mutable)
                        }
                    }
                if (outcome.committed) {
                    roomCode = candidate
                    break
                }
            }
            if (roomCode.isBlank()) {
                return LudoOperationResult.Error("Unable to reserve a unique room code. Please try again.")
            }

            val hostMember = SnakesLaddersMember(
                uid = hostUid,
                displayName = host.displayName,
                photoUrl = host.photoUrl,
                playerId = hostPlayerId,
                seatIndex = 0,
                tokenColor = SnakesLaddersColor.CYAN,
                isHost = true,
                isReady = false,
                isOnline = true
            )

            val roomPayload = mapOf(
                "roomId" to roomId,
                "roomCode" to roomCode,
                "roomType" to roomType.name,
                "status" to SnakesLaddersRoomStatus.WAITING.name,
                "maxPlayers" to capacity.playerCount,
                "finishRule" to finishRule.id,
                "hostUid" to hostUid,
                "boardVersion" to SnakesLaddersEngine.BOARD_VERSION,
                "createdAt" to now,
                "updatedAt" to now
            )

            db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(roomId).setValue(roomPayload).awaitResult()
            db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS).child(roomId).child(hostUid)
                .setValue(memberToMap(hostMember)).awaitResult()
            attachMemberDisconnectHook(db, roomId, hostUid)
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(hostUid).child("activeSlRoomId")
                .setValue(roomId).awaitResult()

            LudoOperationResult.Success(
                SnakesLaddersRoom(
                    roomId = roomId,
                    roomCode = roomCode,
                    roomType = roomType,
                    status = SnakesLaddersRoomStatus.WAITING,
                    maxPlayers = capacity,
                    finishRule = finishRule,
                    hostUid = hostUid,
                    createdAt = now,
                    updatedAt = now,
                    boardVersion = SnakesLaddersEngine.BOARD_VERSION,
                    members = listOf(hostMember)
                )
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to create Snakes & Ladders room.")
        }
    }

    suspend fun findOrCreatePublicMatch(
        profile: LudoProfile,
        capacity: SnakesLaddersCapacity,
        finishRule: SnakesLaddersFinishRule
    ): LudoOperationResult<SnakesLaddersRoom> {
        val uid = profile.uid
        if (uid.isNullOrBlank() || profile.playerId.rawCode.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in & complete your KSH ID before matchmaking.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val queueKey = "${capacity.playerCount}P_${finishRule.id}"

        return try {
            val queueRef = db.getReference(RoyalLudoRtdbPaths.SL_MATCHMAKING).child(queueKey)
            val snap = queueRef.get().awaitResult()
            val now = rtdbProvider.serverAdjustedNowMillis()
            val candidateRoomIds = snap.children.mapNotNull { child ->
                val createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L
                val rId = child.child("roomId").getValue(String::class.java)
                val ownerUid = child.key
                if (!rId.isNullOrBlank() && ownerUid != uid && (now - createdAt) <= 15 * 60_000L) {
                    rId to ownerUid
                } else {
                    null
                }
            }

            for ((roomId, ownerUid) in candidateRoomIds) {
                val joined = joinRoomById(profile, roomId)
                if (joined is LudoOperationResult.Success) {
                    if (joined.data.isFull && !ownerUid.isNullOrBlank()) {
                        queueRef.child(ownerUid).removeValue()
                    }
                    return joined
                }
            }

            val created = createRoom(profile, SnakesLaddersRoomType.PUBLIC, capacity, finishRule)
            if (created is LudoOperationResult.Success) {
                queueRef.child(uid).setValue(
                    mapOf("roomId" to created.data.roomId, "createdAt" to now)
                ).awaitResult()
            }
            created
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Public matchmaking failed.")
        }
    }

    suspend fun joinRoomByCode(
        profile: LudoProfile,
        rawCode: String
    ): LudoOperationResult<SnakesLaddersRoom> {
        val clean = RoyalLudoEngine.normalizeRoomCode(rawCode)
        if (!RoyalLudoEngine.isValidRoomCodeFormat(clean)) {
            return LudoOperationResult.Error("Enter a valid 6-character room code.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val snap = db.getReference(RoyalLudoRtdbPaths.SL_ROOM_CODE_INDEX).child(clean).get().awaitResult()
            val roomId = snap.child("roomId").getValue(String::class.java)
                ?: return LudoOperationResult.Error("No Snakes & Ladders room found for code $clean.")
            joinRoomById(profile, roomId)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to look up room code.")
        }
    }

    suspend fun joinRoomById(
        profile: LudoProfile,
        roomId: String
    ): LudoOperationResult<SnakesLaddersRoom> {
        val uid = profile.uid
        val playerId = profile.playerId.rawCode
        if (uid.isNullOrBlank() || playerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in to join this room.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")

        return try {
            val headerSnap = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(roomId).get().awaitResult()
            val header = parseRoomHeader(headerSnap)
                ?: return LudoOperationResult.Error("This Snakes & Ladders room no longer exists.")
            if (header.status == SnakesLaddersRoomStatus.CANCELLED ||
                header.status == SnakesLaddersRoomStatus.COMPLETED ||
                header.status == SnakesLaddersRoomStatus.EXPIRED
            ) {
                return LudoOperationResult.Error("This match room has already ended.")
            }

            val membersRef = db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS).child(roomId)
            var rejectReason: String? = null

            val tx = membersRef.runTransactionSuspend { mutable ->
                val currentMembers = mutable.children.mapNotNull { c ->
                    val mUid = c.key ?: return@mapNotNull null
                    val seat = c.child("seatIndex").getValue(Int::class.java) ?: 0
                    val colorName = c.child("tokenColor").getValue(String::class.java)
                    val color = SnakesLaddersColor.entries.firstOrNull { it.name == colorName }
                        ?: SnakesLaddersColor.entries[seat % 4]
                    Triple(mUid, seat, color)
                }

                val existing = currentMembers.firstOrNull { it.first == uid }
                if (existing != null) {
                    mutable.child(uid).child("isOnline").value = true
                    mutable.child(uid).child("connectionState").value = LudoConnectionState.ONLINE.name
                    return@runTransactionSuspend Transaction.success(mutable)
                }

                if (!header.status.isJoinable) {
                    rejectReason = "Match is already active."
                    return@runTransactionSuspend Transaction.abort()
                }
                if (currentMembers.size >= header.maxPlayers.playerCount) {
                    rejectReason = "Room ${header.roomCode} is full."
                    return@runTransactionSuspend Transaction.abort()
                }

                val usedSeats = currentMembers.map { it.second }.toSet()
                val nextSeat = (0 until header.maxPlayers.playerCount).first { it !in usedSeats }
                val usedColors = currentMembers.map { it.third }.toSet()
                val nextColor = SnakesLaddersColor.entries.firstOrNull { it !in usedColors }
                    ?: SnakesLaddersColor.entries[nextSeat % 4]

                mutable.child(uid).value = memberToMap(
                    SnakesLaddersMember(
                        uid = uid,
                        displayName = profile.displayName,
                        photoUrl = profile.photoUrl,
                        playerId = playerId,
                        seatIndex = nextSeat,
                        tokenColor = nextColor,
                        isHost = false,
                        isReady = false,
                        isOnline = true
                    )
                )
                Transaction.success(mutable)
            }

            if (!tx.committed) {
                return LudoOperationResult.Error(rejectReason ?: tx.error?.message ?: "Unable to join room.")
            }

            attachMemberDisconnectHook(db, roomId, uid)
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeSlRoomId")
                .setValue(roomId).awaitResult()

            val updatedMembers = parseMembers(membersRef.get().awaitResult())
            LudoOperationResult.Success(header.copy(members = updatedMembers.sortedBy { it.seatIndex }))
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to join room.")
        }
    }

    suspend fun toggleReady(room: SnakesLaddersRoom, uid: String): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val current = room.members.firstOrNull { it.uid == uid } ?: return LudoOperationResult.Error("Not seated in room.")
        return try {
            val nextReady = !current.isReady
            val membersRef = db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS).child(room.roomId)
            membersRef.child(uid).child("isReady").setValue(nextReady).awaitResult()

            val liveStatusName = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(room.roomId).child("status")
                .get().awaitResult().getValue(String::class.java)
            val liveStatus = SnakesLaddersRoomStatus.entries.firstOrNull { it.name == liveStatusName } ?: room.status
            if (liveStatus.isActivePreMatch) {
                val liveMembers = parseMembers(membersRef.get().awaitResult())
                val allReady = liveMembers.size >= 2 && liveMembers.all { it.isReady }
                db.getReference(RoyalLudoRtdbPaths.SL_ROOMS)
                    .child(room.roomId)
                    .child("status")
                    .setValue(if (allReady) SnakesLaddersRoomStatus.READY.name else SnakesLaddersRoomStatus.WAITING.name)
                    .awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to toggle ready status.")
        }
    }

    suspend fun updateRoomSettings(
        room: SnakesLaddersRoom,
        hostUid: String,
        capacity: SnakesLaddersCapacity,
        finishRule: SnakesLaddersFinishRule
    ): LudoOperationResult<Unit> {
        if (room.hostUid != hostUid) return LudoOperationResult.Error("Only the host can update room settings.")
        if (!room.status.isActivePreMatch) return LudoOperationResult.Error("Settings locked once match starts.")
        if (capacity.playerCount < room.members.size) {
            return LudoOperationResult.Error("${room.members.size} players are already seated.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            db.getReference(RoyalLudoRtdbPaths.SL_ROOMS)
                .child(room.roomId)
                .updateChildren(
                    mapOf(
                        "maxPlayers" to capacity.playerCount,
                        "finishRule" to finishRule.id,
                        "updatedAt" to rtdbProvider.serverAdjustedNowMillis()
                    )
                ).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to update settings.")
        }
    }

    suspend fun startMatch(room: SnakesLaddersRoom, hostUid: String): LudoOperationResult<SnakesLaddersState> {
        val validationError = SnakesLaddersEngine.validateHostStartMatch(room, hostUid)
        if (validationError != null) return LudoOperationResult.Error(validationError)
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")

        return try {
            val now = rtdbProvider.serverAdjustedNowMillis()
            val initialState = SnakesLaddersEngine.createInitialState(room, now)
            db.getReference(RoyalLudoRtdbPaths.SL_MATCHMAKING)
                .child("${room.maxPlayers.playerCount}P_${room.finishRule.id}")
                .child(hostUid)
                .removeValue()
            db.getReference(RoyalLudoRtdbPaths.SL_ROOMS)
                .child(room.roomId)
                .updateChildren(
                    mapOf(
                        "status" to SnakesLaddersRoomStatus.ACTIVE.name,
                        "startedAt" to now,
                        "updatedAt" to now,
                        "gameState" to stateToMap(initialState)
                    )
                ).awaitResult()
            LudoOperationResult.Success(initialState)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to start match.")
        }
    }

    suspend fun rollDiceAndAdvance(
        roomId: String,
        actorUid: String,
        actorName: String,
        diceRoll: Int
    ): LudoOperationResult<SnakesLaddersState> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val actionId = UUID.randomUUID().toString()
        val now = rtdbProvider.serverAdjustedNowMillis()
        val gsRef = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(roomId).child("gameState")

        return try {
            var rejectReason: String? = null
            var resultingState: SnakesLaddersState? = null
            val tx = gsRef.runTransactionSuspend { mutable ->
                if (mutable.value == null) {
                    rejectReason = "Match state missing."
                    return@runTransactionSuspend Transaction.abort()
                }
                val current = parseGameStateFromMutable(roomId, mutable)
                when (val result = SnakesLaddersEngine.applyDiceRoll(
                    state = current,
                    actorUid = actorUid,
                    diceRoll = diceRoll,
                    actionId = actionId,
                    playerDisplayName = actorName,
                    nowMillis = now
                )) {
                    is SnakesLaddersTurnResult.Rejected -> {
                        rejectReason = result.reason
                        Transaction.abort()
                    }
                    is SnakesLaddersTurnResult.Accepted -> {
                        resultingState = result.state
                        writeStateToMutable(mutable, result.state)
                        Transaction.success(mutable)
                    }
                }
            }

            if (!tx.committed || resultingState == null) {
                return LudoOperationResult.Error(rejectReason ?: tx.error?.message ?: "Dice roll rejected.")
            }

            val finalState = resultingState!!
            if (finalState.status == SnakesLaddersRoomStatus.COMPLETED) {
                db.getReference(RoyalLudoRtdbPaths.SL_ROOMS)
                    .child(roomId)
                    .updateChildren(
                        mapOf(
                            "status" to SnakesLaddersRoomStatus.COMPLETED.name,
                            "completedAt" to now,
                            "updatedAt" to now
                        )
                    ).awaitResult()
            }
            LudoOperationResult.Success(finalState)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to apply dice move.")
        }
    }

    suspend fun recordCompletedMatch(
        room: SnakesLaddersRoom,
        state: SnakesLaddersState,
        localProfile: LudoProfile
    ): LudoOperationResult<Boolean> {
        val uid = localProfile.uid ?: return LudoOperationResult.Error("Not signed in.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")

        return try {
            val processedRef = db.getReference(RoyalLudoRtdbPaths.SL_PROCESSED_MATCHES)
                .child(uid)
                .child(room.roomId)
            val tx = processedRef.runTransactionSuspend { mutable ->
                if (mutable.value != null) {
                    Transaction.abort()
                } else {
                    mutable.value = mapOf(
                        "roomId" to room.roomId,
                        "processedAt" to rtdbProvider.serverAdjustedNowMillis()
                    )
                    Transaction.success(mutable)
                }
            }
            if (!tx.committed) {
                return LudoOperationResult.Success(false)
            }

            val completedAt = room.completedAt ?: rtdbProvider.serverAdjustedNowMillis()
            val startedAt = room.startedAt ?: room.createdAt.takeIf { it > 0L } ?: completedAt
            val durationSec = ((completedAt - startedAt).coerceAtLeast(1000L) / 1000L)
            val durationLabel = if (durationSec >= 60L) "${durationSec / 60}m ${durationSec % 60}s" else "${durationSec}s"
            val dateLabel = SimpleDateFormat("MMM dd • HH:mm", Locale.getDefault()).format(Date(completedAt))
            val placement = (state.placements.indexOf(uid).takeIf { it >= 0 } ?: 0) + 1
            val didWin = state.winnerUid == uid
            val winnerName = room.members.firstOrNull { it.uid == state.winnerUid }?.displayName ?: "Winner"
            val matchId = "sl_${room.roomId}"

            val historyPayload = mapOf(
                "matchId" to matchId,
                "roomId" to room.roomId,
                "roomCode" to room.roomCode,
                "playerCount" to room.members.size,
                "finishRule" to room.finishRule.id,
                "placement" to placement,
                "resultLabel" to if (didWin) "WIN" else "LOSS",
                "winnerName" to winnerName,
                "participantNames" to room.members.map { it.displayName },
                "rollsCount" to (state.rollsByUid[uid] ?: 0),
                "laddersClimbed" to (state.laddersByUid[uid] ?: 0),
                "snakesSlid" to (state.snakesByUid[uid] ?: 0),
                "finalCell" to (state.positions[uid] ?: 0),
                "durationLabel" to durationLabel,
                "dateLabel" to dateLabel,
                "completedAt" to completedAt
            )
            db.getReference(RoyalLudoRtdbPaths.SL_MATCH_HISTORY).child(uid).child(matchId)
                .setValue(historyPayload).awaitResult()

            db.getReference(RoyalLudoRtdbPaths.SL_STATISTICS).child(uid).runTransactionSuspend { mutable ->
                val played = mutable.child("matchesPlayed").getValue(Int::class.java) ?: 0
                val won = mutable.child("matchesWon").getValue(Int::class.java) ?: 0
                val ladders = mutable.child("totalLaddersClimbed").getValue(Int::class.java) ?: 0
                val snakes = mutable.child("totalSnakesHit").getValue(Int::class.java) ?: 0
                val rolls = mutable.child("totalRolls").getValue(Int::class.java) ?: 0
                mutable.child("uid").value = uid
                mutable.child("matchesPlayed").value = played + 1
                mutable.child("matchesWon").value = won + if (didWin) 1 else 0
                mutable.child("totalLaddersClimbed").value = ladders + (state.laddersByUid[uid] ?: 0)
                mutable.child("totalSnakesHit").value = snakes + (state.snakesByUid[uid] ?: 0)
                mutable.child("totalRolls").value = rolls + (state.rollsByUid[uid] ?: 0)
                Transaction.success(mutable)
            }
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeSlRoomId").removeValue()
            LudoOperationResult.Success(true)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to save Snakes & Ladders history.")
        }
    }

    suspend fun sendChatMessage(
        roomId: String,
        context: LudoChatContext,
        sender: LudoProfile,
        text: String,
        type: LudoChatMessageType
    ): LudoOperationResult<Unit> {
        val uid = sender.uid ?: return LudoOperationResult.Error("Sign in to chat.")
        val clean = RoyalLudoEngine.validateChatMessageText(text)
            ?: return LudoOperationResult.Error("Enter a valid message.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val node = if (context == LudoChatContext.LOBBY) "lobbyChat" else "gameChat"
        return try {
            val messageId = UUID.randomUUID().toString()
            db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(roomId).child(node).child(messageId)
                .setValue(
                    mapOf(
                        "messageId" to messageId,
                        "senderUid" to uid,
                        "senderName" to sender.displayName,
                        "senderPhotoUrl" to (sender.photoUrl ?: ""),
                        "senderPlayerId" to sender.playerId.displayCode,
                        "text" to clean,
                        "messageType" to type.name,
                        "createdAt" to rtdbProvider.serverAdjustedNowMillis()
                    )
                ).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to send chat message.")
        }
    }

    suspend fun leaveOrCancelRoom(room: SnakesLaddersRoom, uid: String, cancelWholeRoom: Boolean = false): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val membersRef = db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS).child(room.roomId)
            runCatching { membersRef.child(uid).onDisconnect().cancel() }
            db.getReference(RoyalLudoRtdbPaths.SL_MATCHMAKING)
                .child("${room.maxPlayers.playerCount}P_${room.finishRule.id}")
                .child(uid)
                .removeValue()
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeSlRoomId").removeValue()
            if (cancelWholeRoom && room.hostUid == uid && room.status.isActivePreMatch) {
                db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(room.roomId)
                    .child("status").setValue(SnakesLaddersRoomStatus.CANCELLED.name).awaitResult()
                db.getReference(RoyalLudoRtdbPaths.SL_ROOM_CODE_INDEX).child(room.roomCode).removeValue()
            } else if (room.status.isActivePreMatch) {
                membersRef.child(uid).removeValue().awaitResult()
                val liveStatusName = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(room.roomId).child("status")
                    .get().awaitResult().getValue(String::class.java)
                val liveStatus = SnakesLaddersRoomStatus.entries.firstOrNull { it.name == liveStatusName } ?: room.status
                if (liveStatus.isActivePreMatch) {
                    val liveMembers = parseMembers(membersRef.get().awaitResult())
                    val allReady = liveMembers.size >= 2 && liveMembers.all { it.isReady }
                    db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(room.roomId).child("status")
                        .setValue(if (allReady) SnakesLaddersRoomStatus.READY.name else SnakesLaddersRoomStatus.WAITING.name)
                        .awaitResult()
                }
            } else {
                membersRef.child(uid)
                    .updateChildren(
                        mapOf(
                            "isOnline" to false,
                            "connectionState" to LudoConnectionState.OFFLINE.name
                        )
                    ).awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to leave room.")
        }
    }

    suspend fun markRoomAbandoned(room: SnakesLaddersRoom, uid: String): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeSlRoomId").removeValue()
            db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS).child(room.roomId).child(uid)
                .child("isOnline").setValue(false).awaitResult()
            if (room.members.count { it.isOnline && it.uid != uid } == 0) {
                db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(room.roomId)
                    .child("status").setValue(SnakesLaddersRoomStatus.CANCELLED.name).awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to abandon match.")
        }
    }

    private fun memberToMap(member: SnakesLaddersMember): Map<String, Any?> = mapOf(
        "uid" to member.uid,
        "displayName" to member.displayName,
        "photoUrl" to (member.photoUrl ?: ""),
        "playerId" to member.playerId,
        "seatIndex" to member.seatIndex,
        "tokenColor" to member.tokenColor.name,
        "isHost" to member.isHost,
        "isReady" to member.isReady,
        "isOnline" to member.isOnline,
        "connectionState" to member.connectionState.name
    )

    private fun parseRoomHeader(snap: DataSnapshot): SnakesLaddersRoom? {
        if (!snap.exists()) return null
        val roomId = snap.child("roomId").getValue(String::class.java) ?: snap.key ?: return null
        val maxInt = snap.child("maxPlayers").getValue(Int::class.java) ?: 2
        val cap = SnakesLaddersCapacity.entries.firstOrNull { it.playerCount == maxInt }
            ?: SnakesLaddersCapacity.TWO_PLAYER
        val statusName = snap.child("status").getValue(String::class.java) ?: SnakesLaddersRoomStatus.WAITING.name
        val status = SnakesLaddersRoomStatus.entries.firstOrNull { it.name == statusName }
            ?: SnakesLaddersRoomStatus.WAITING
        val typeName = snap.child("roomType").getValue(String::class.java) ?: SnakesLaddersRoomType.PRIVATE.name
        val roomType = SnakesLaddersRoomType.entries.firstOrNull { it.name == typeName }
            ?: SnakesLaddersRoomType.PRIVATE
        return SnakesLaddersRoom(
            roomId = roomId,
            roomCode = snap.child("roomCode").getValue(String::class.java).orEmpty(),
            roomType = roomType,
            status = status,
            maxPlayers = cap,
            finishRule = SnakesLaddersFinishRule.fromId(snap.child("finishRule").getValue(String::class.java)),
            hostUid = snap.child("hostUid").getValue(String::class.java).orEmpty(),
            createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L,
            updatedAt = snap.child("updatedAt").getValue(Long::class.java) ?: 0L,
            startedAt = snap.child("startedAt").getValue(Long::class.java),
            completedAt = snap.child("completedAt").getValue(Long::class.java),
            boardVersion = snap.child("boardVersion").getValue(Int::class.java) ?: 1
        )
    }

    private fun parseMembers(snap: DataSnapshot): List<SnakesLaddersMember> {
        return snap.children.mapNotNull { c ->
            val uid = c.child("uid").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
            val seat = c.child("seatIndex").getValue(Int::class.java) ?: 0
            val colorName = c.child("tokenColor").getValue(String::class.java)
            val color = SnakesLaddersColor.entries.firstOrNull { it.name == colorName }
                ?: SnakesLaddersColor.entries[seat % 4]
            val connName = c.child("connectionState").getValue(String::class.java)
            val conn = LudoConnectionState.entries.firstOrNull { it.name == connName }
                ?: LudoConnectionState.ONLINE
            SnakesLaddersMember(
                uid = uid,
                displayName = c.child("displayName").getValue(String::class.java) ?: "Player",
                photoUrl = c.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                playerId = c.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                seatIndex = seat,
                tokenColor = color,
                isHost = c.child("isHost").getValue(Boolean::class.java) ?: false,
                isReady = c.child("isReady").getValue(Boolean::class.java) ?: false,
                isOnline = c.child("isOnline").getValue(Boolean::class.java) ?: false,
                connectionState = conn
            )
        }
    }

    private fun stateToMap(s: SnakesLaddersState): Map<String, Any?> = mapOf(
        "roomId" to s.roomId,
        "boardVersion" to s.boardVersion,
        "finishRule" to s.finishRule.id,
        "turnOrderUids" to s.turnOrderUids,
        "seatColors" to s.seatColors.mapValues { it.value.name },
        "positions" to s.positions,
        "currentTurnUid" to s.currentTurnUid,
        "lastDiceRoll" to s.lastDiceRoll,
        "lastActorUid" to s.lastActorUid,
        "lastFromCell" to s.lastFromCell,
        "lastLandedCell" to s.lastLandedCell,
        "lastFinalCell" to s.lastFinalCell,
        "lastMoveKind" to s.lastMoveKind.name,
        "turnNumber" to s.turnNumber,
        "actionSequence" to s.actionSequence,
        "processedActionIds" to s.processedActionIds.toList(),
        "status" to s.status.name,
        "winnerUid" to s.winnerUid,
        "placements" to s.placements,
        "rollsByUid" to s.rollsByUid,
        "laddersByUid" to s.laddersByUid,
        "snakesByUid" to s.snakesByUid,
        "lastActionSummary" to s.lastActionSummary,
        "turnUpdatedAt" to s.turnUpdatedAt
    )

    private fun parseGameState(roomId: String, snap: DataSnapshot): SnakesLaddersState {
        val turnOrder = snap.child("turnOrderUids").children.mapNotNull { it.getValue(String::class.java) }
        val colors = mutableMapOf<String, SnakesLaddersColor>()
        snap.child("seatColors").children.forEach { c ->
            val u = c.key ?: return@forEach
            val col = SnakesLaddersColor.entries.firstOrNull { it.name == c.getValue(String::class.java) }
                ?: SnakesLaddersColor.CYAN
            colors[u] = col
        }
        val positions = mutableMapOf<String, Int>()
        snap.child("positions").children.forEach { c ->
            val u = c.key ?: return@forEach
            positions[u] = c.getValue(Int::class.java) ?: 0
        }
        val moveKindName = snap.child("lastMoveKind").getValue(String::class.java) ?: SnakesLaddersMoveKind.NONE.name
        val statusName = snap.child("status").getValue(String::class.java) ?: SnakesLaddersRoomStatus.ACTIVE.name
        return SnakesLaddersState(
            roomId = roomId,
            boardVersion = snap.child("boardVersion").getValue(Int::class.java) ?: 1,
            finishRule = SnakesLaddersFinishRule.fromId(snap.child("finishRule").getValue(String::class.java)),
            turnOrderUids = turnOrder,
            seatColors = colors,
            positions = positions,
            currentTurnUid = snap.child("currentTurnUid").getValue(String::class.java).orEmpty(),
            lastDiceRoll = snap.child("lastDiceRoll").getValue(Int::class.java),
            lastActorUid = snap.child("lastActorUid").getValue(String::class.java),
            lastFromCell = snap.child("lastFromCell").getValue(Int::class.java) ?: 0,
            lastLandedCell = snap.child("lastLandedCell").getValue(Int::class.java) ?: 0,
            lastFinalCell = snap.child("lastFinalCell").getValue(Int::class.java) ?: 0,
            lastMoveKind = SnakesLaddersMoveKind.entries.firstOrNull { it.name == moveKindName } ?: SnakesLaddersMoveKind.NONE,
            turnNumber = snap.child("turnNumber").getValue(Int::class.java) ?: 1,
            actionSequence = snap.child("actionSequence").getValue(Long::class.java) ?: 0L,
            processedActionIds = snap.child("processedActionIds").children.mapNotNull { it.getValue(String::class.java) }.toSet(),
            status = SnakesLaddersRoomStatus.entries.firstOrNull { it.name == statusName } ?: SnakesLaddersRoomStatus.ACTIVE,
            winnerUid = snap.child("winnerUid").getValue(String::class.java),
            placements = snap.child("placements").children.mapNotNull { it.getValue(String::class.java) },
            rollsByUid = snap.child("rollsByUid").children.mapNotNull { c ->
                val k = c.key ?: return@mapNotNull null
                k to (c.getValue(Int::class.java) ?: 0)
            }.toMap(),
            laddersByUid = snap.child("laddersByUid").children.mapNotNull { c ->
                val k = c.key ?: return@mapNotNull null
                k to (c.getValue(Int::class.java) ?: 0)
            }.toMap(),
            snakesByUid = snap.child("snakesByUid").children.mapNotNull { c ->
                val k = c.key ?: return@mapNotNull null
                k to (c.getValue(Int::class.java) ?: 0)
            }.toMap(),
            lastActionSummary = snap.child("lastActionSummary").getValue(String::class.java).orEmpty(),
            turnUpdatedAt = snap.child("turnUpdatedAt").getValue(Long::class.java) ?: 0L
        )
    }

    private fun parseGameStateFromMutable(roomId: String, m: MutableData): SnakesLaddersState {
        val turnOrder = m.child("turnOrderUids").children.mapNotNull { it.getValue(String::class.java) }
        val colors = m.child("seatColors").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            val col = SnakesLaddersColor.entries.firstOrNull { it.name == c.getValue(String::class.java) }
                ?: SnakesLaddersColor.CYAN
            k to col
        }.toMap()
        val positions = m.child("positions").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            k to (c.getValue(Int::class.java) ?: 0)
        }.toMap()
        val moveKindName = m.child("lastMoveKind").getValue(String::class.java) ?: SnakesLaddersMoveKind.NONE.name
        val statusName = m.child("status").getValue(String::class.java) ?: SnakesLaddersRoomStatus.ACTIVE.name
        return SnakesLaddersState(
            roomId = roomId,
            boardVersion = m.child("boardVersion").getValue(Int::class.java) ?: 1,
            finishRule = SnakesLaddersFinishRule.fromId(m.child("finishRule").getValue(String::class.java)),
            turnOrderUids = turnOrder,
            seatColors = colors,
            positions = positions,
            currentTurnUid = m.child("currentTurnUid").getValue(String::class.java).orEmpty(),
            lastDiceRoll = m.child("lastDiceRoll").getValue(Int::class.java),
            lastActorUid = m.child("lastActorUid").getValue(String::class.java),
            lastFromCell = m.child("lastFromCell").getValue(Int::class.java) ?: 0,
            lastLandedCell = m.child("lastLandedCell").getValue(Int::class.java) ?: 0,
            lastFinalCell = m.child("lastFinalCell").getValue(Int::class.java) ?: 0,
            lastMoveKind = SnakesLaddersMoveKind.entries.firstOrNull { it.name == moveKindName } ?: SnakesLaddersMoveKind.NONE,
            turnNumber = m.child("turnNumber").getValue(Int::class.java) ?: 1,
            actionSequence = m.child("actionSequence").getValue(Long::class.java) ?: 0L,
            processedActionIds = m.child("processedActionIds").children.mapNotNull { it.getValue(String::class.java) }.toSet(),
            status = SnakesLaddersRoomStatus.entries.firstOrNull { it.name == statusName } ?: SnakesLaddersRoomStatus.ACTIVE,
            winnerUid = m.child("winnerUid").getValue(String::class.java),
            placements = m.child("placements").children.mapNotNull { it.getValue(String::class.java) },
            rollsByUid = m.child("rollsByUid").children.mapNotNull { c ->
                val k = c.key ?: return@mapNotNull null
                k to (c.getValue(Int::class.java) ?: 0)
            }.toMap(),
            laddersByUid = m.child("laddersByUid").children.mapNotNull { c ->
                val k = c.key ?: return@mapNotNull null
                k to (c.getValue(Int::class.java) ?: 0)
            }.toMap(),
            snakesByUid = m.child("snakesByUid").children.mapNotNull { c ->
                val k = c.key ?: return@mapNotNull null
                k to (c.getValue(Int::class.java) ?: 0)
            }.toMap(),
            lastActionSummary = m.child("lastActionSummary").getValue(String::class.java).orEmpty(),
            turnUpdatedAt = m.child("turnUpdatedAt").getValue(Long::class.java) ?: 0L
        )
    }

    private fun writeStateToMutable(m: MutableData, s: SnakesLaddersState) {
        m.value = stateToMap(s)
    }
}
