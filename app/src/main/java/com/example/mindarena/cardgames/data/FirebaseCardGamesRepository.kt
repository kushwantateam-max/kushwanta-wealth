package com.example.mindarena.cardgames.data

import android.content.Context
import com.example.mindarena.cardgames.domain.CardGameStats
import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardGamesEngines
import com.example.mindarena.cardgames.domain.CardMatchHistoryItem
import com.example.mindarena.cardgames.domain.CardRank
import com.example.mindarena.cardgames.domain.CardRoom
import com.example.mindarena.cardgames.domain.CardRoomMember
import com.example.mindarena.cardgames.domain.CardRoomStatus
import com.example.mindarena.cardgames.domain.CardRoomType
import com.example.mindarena.cardgames.domain.CardSuit
import com.example.mindarena.cardgames.domain.CardTableState
import com.example.mindarena.cardgames.domain.GoFishCardTransfer
import com.example.mindarena.cardgames.domain.GoFishPendingAsk
import com.example.mindarena.cardgames.domain.MemoryMatchSlot
import com.example.mindarena.cardgames.domain.PlayingCard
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
class FirebaseCardGamesRepository(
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

    fun observeRoom(roomId: String): Flow<LudoDataState<CardRoom?>> {
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(LudoDataState.Unavailable("Firebase unavailable."))
        val roomFlow = callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId)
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
            val ref = db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS).child(roomId)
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
            if (room == null) LudoDataState.Ready(null)
            else {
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
            db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS)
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

    fun observeTableState(roomId: String): Flow<LudoDataState<CardTableState?>> {
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(LudoDataState.Unavailable("Firebase unavailable."))
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    if (!snapshot.exists()) {
                        trySend(LudoDataState.Ready(null))
                        return
                    }
                    trySend(LudoDataState.Ready(parseTableState(roomId, snapshot)))
                }
                override fun onCancelled(error: DatabaseError) {
                    trySend(LudoDataState.Unavailable(error.message))
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
    }

    fun observePrivateHand(roomId: String, uid: String): Flow<List<PlayingCard>> {
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(emptyList())
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS).child(roomId).child(uid).child("cards")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val cards = snapshot.children.mapNotNull { c ->
                        c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
                    }
                    trySend(cards)
                }
                override fun onCancelled(error: DatabaseError) {
                    trySend(emptyList())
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
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(LudoDataState.Unavailable("Firebase unavailable."))
        val node = if (context == LudoChatContext.LOBBY) "lobbyChat" else "gameChat"
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS)
                .child(roomId)
                .child(node)
                .orderByChild("createdAt")
                .limitToLast(40)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
                    val list = snapshot.children.mapNotNull { c ->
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

    fun observeHistory(): Flow<LudoDataState<List<CardMatchHistoryItem>>> {
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(LudoDataState.Ready(emptyList()))
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(LudoDataState.Ready(emptyList()))
            } else {
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.CARD_MATCH_HISTORY)
                        .child(uid)
                        .orderByChild("completedAt")
                        .limitToLast(30)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val list = snapshot.children.mapNotNull { c ->
                                val matchId = c.child("matchId").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                                CardMatchHistoryItem(
                                    matchId = matchId,
                                    roomId = c.child("roomId").getValue(String::class.java).orEmpty(),
                                    roomCode = c.child("roomCode").getValue(String::class.java).orEmpty(),
                                    gameType = CardGameType.fromId(c.child("gameType").getValue(String::class.java)),
                                    playerCount = c.child("playerCount").getValue(Int::class.java) ?: 2,
                                    placement = c.child("placement").getValue(Int::class.java) ?: 1,
                                    resultLabel = c.child("resultLabel").getValue(String::class.java) ?: "COMPLETED",
                                    winnerName = c.child("winnerName").getValue(String::class.java) ?: "Winner",
                                    scoreSummary = c.child("scoreSummary").getValue(String::class.java).orEmpty(),
                                    durationLabel = c.child("durationLabel").getValue(String::class.java) ?: "Completed",
                                    dateLabel = c.child("dateLabel").getValue(String::class.java).orEmpty(),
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

    fun observeAllGameStats(): Flow<LudoDataState<Map<CardGameType, CardGameStats>>> {
        val db = rtdbProvider.databaseOrNull() ?: return flowOf(LudoDataState.Ready(emptyMap()))
        return observeAuthUid().flatMapLatest { uid ->
            if (uid.isNullOrBlank()) {
                flowOf(LudoDataState.Ready(emptyMap()))
            } else {
                callbackFlow {
                    val ref = db.getReference(RoyalLudoRtdbPaths.CARD_STATISTICS).child(uid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            val map = mutableMapOf<CardGameType, CardGameStats>()
                            CardGameType.entries.forEach { gt ->
                                val c = snapshot.child(gt.id)
                                map[gt] = CardGameStats(
                                    gameType = gt,
                                    matchesPlayed = c.child("matchesPlayed").getValue(Int::class.java) ?: 0,
                                    matchesWon = c.child("matchesWon").getValue(Int::class.java) ?: 0,
                                    totalBooksOrPairs = c.child("totalBooksOrPairs").getValue(Int::class.java) ?: 0
                                )
                            }
                            trySend(LudoDataState.Ready(map))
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

    suspend fun findRecoverableRoom(uid: String): CardRoom? {
        val db = rtdbProvider.databaseOrNull() ?: return null
        return runCatching {
            val profileSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).get().awaitResult()
            val roomId = profileSnap.child("activeCardRoomId").getValue(String::class.java)
            if (roomId.isNullOrBlank()) return null
            val header = parseRoomHeader(
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId).get().awaitResult()
            ) ?: return null
            if (header.status == CardRoomStatus.CANCELLED || header.status == CardRoomStatus.COMPLETED) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeCardRoomId").removeValue()
                return null
            }
            val members = parseMembers(
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS).child(roomId).get().awaitResult()
            )
            if (members.none { it.uid == uid }) {
                db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeCardRoomId").removeValue()
                return null
            }
            header.copy(members = members.sortedBy { it.seatIndex })
        }.getOrNull()
    }

    suspend fun createRoom(
        host: LudoProfile,
        roomType: CardRoomType,
        gameType: CardGameType,
        maxPlayers: Int,
        queenSkipsTurn: Boolean
    ): LudoOperationResult<CardRoom> {
        val hostUid = host.uid
        val hostPlayerId = host.playerId.rawCode
        if (hostUid.isNullOrBlank() || hostPlayerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Register your KSH Player ID before creating a room.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        val clampedCapacity = maxPlayers.coerceIn(gameType.minPlayers, gameType.maxPlayers)

        return try {
            val now = rtdbProvider.serverAdjustedNowMillis()
            val roomId = "card_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            var roomCode = ""
            for (attempt in 0 until 8) {
                val candidate = RoyalLudoEngine.generatePrivateRoomCode()
                val outcome = db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_CODE_INDEX)
                    .child(candidate)
                    .runTransactionSuspend { mutable ->
                        if (mutable.value != null) Transaction.abort()
                        else {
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
            if (roomCode.isBlank()) return LudoOperationResult.Error("Unable to reserve a unique room code.")

            val hostMember = CardRoomMember(
                uid = hostUid,
                displayName = host.displayName,
                photoUrl = host.photoUrl,
                playerId = hostPlayerId,
                seatIndex = 0,
                isHost = true,
                isReady = false,
                isOnline = true
            )
            val payload = mapOf(
                "roomId" to roomId,
                "roomCode" to roomCode,
                "roomType" to roomType.name,
                "gameType" to gameType.id,
                "status" to CardRoomStatus.WAITING.name,
                "maxPlayers" to clampedCapacity,
                "queenSkipsTurn" to queenSkipsTurn,
                "hostUid" to hostUid,
                "createdAt" to now
            )
            db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId).setValue(payload).awaitResult()
            db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS).child(roomId).child(hostUid)
                .setValue(memberToMap(hostMember)).awaitResult()
            attachMemberDisconnectHook(db, roomId, hostUid)
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(hostUid).child("activeCardRoomId")
                .setValue(roomId).awaitResult()

            LudoOperationResult.Success(
                CardRoom(
                    roomId = roomId,
                    roomCode = roomCode,
                    roomType = roomType,
                    gameType = gameType,
                    status = CardRoomStatus.WAITING,
                    maxPlayers = clampedCapacity,
                    queenSkipsTurn = queenSkipsTurn,
                    hostUid = hostUid,
                    createdAt = now,
                    members = listOf(hostMember)
                )
            )
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to create card room.")
        }
    }

    suspend fun findOrCreatePublicMatch(
        profile: LudoProfile,
        gameType: CardGameType,
        maxPlayers: Int,
        queenSkipsTurn: Boolean
    ): LudoOperationResult<CardRoom> {
        val uid = profile.uid
        if (uid.isNullOrBlank() || profile.playerId.rawCode.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in to play online card games.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val clamped = maxPlayers.coerceIn(gameType.minPlayers, gameType.maxPlayers)
        val queueKey = "${gameType.id}_${clamped}P"

        return try {
            val queueRef = db.getReference(RoyalLudoRtdbPaths.CARD_MATCHMAKING).child(queueKey)
            val snap = queueRef.get().awaitResult()
            val now = rtdbProvider.serverAdjustedNowMillis()
            val candidates = snap.children.mapNotNull { c ->
                val createdAt = c.child("createdAt").getValue(Long::class.java) ?: 0L
                val rId = c.child("roomId").getValue(String::class.java)
                val ownerUid = c.key
                if (!rId.isNullOrBlank() && ownerUid != uid && (now - createdAt) <= 15 * 60_000L) {
                    rId to ownerUid
                } else null
            }

            for ((roomId, ownerUid) in candidates) {
                val joined = joinRoomById(profile, roomId)
                if (joined is LudoOperationResult.Success) {
                    if (joined.data.isFull && !ownerUid.isNullOrBlank()) {
                        queueRef.child(ownerUid).removeValue()
                    }
                    return joined
                }
            }

            val created = createRoom(profile, CardRoomType.PUBLIC, gameType, clamped, queenSkipsTurn)
            if (created is LudoOperationResult.Success) {
                queueRef.child(uid).setValue(
                    mapOf("roomId" to created.data.roomId, "createdAt" to now)
                ).awaitResult()
            }
            created
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Matchmaking failed.")
        }
    }

    suspend fun joinRoomByCode(profile: LudoProfile, rawCode: String): LudoOperationResult<CardRoom> {
        val clean = RoyalLudoEngine.normalizeRoomCode(rawCode)
        if (!RoyalLudoEngine.isValidRoomCodeFormat(clean)) {
            return LudoOperationResult.Error("Enter a valid 6-character room code.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val snap = db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_CODE_INDEX).child(clean).get().awaitResult()
            val roomId = snap.child("roomId").getValue(String::class.java)
                ?: return LudoOperationResult.Error("No card room found for code $clean.")
            joinRoomById(profile, roomId)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to find room.")
        }
    }

    suspend fun joinRoomById(profile: LudoProfile, roomId: String): LudoOperationResult<CardRoom> {
        val uid = profile.uid
        val playerId = profile.playerId.rawCode
        if (uid.isNullOrBlank() || playerId.isNullOrBlank()) {
            return LudoOperationResult.Error("Sign in to join room.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")

        return try {
            val header = parseRoomHeader(db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId).get().awaitResult())
                ?: return LudoOperationResult.Error("Card room no longer exists.")
            if (header.status == CardRoomStatus.CANCELLED || header.status == CardRoomStatus.COMPLETED) {
                return LudoOperationResult.Error("This card match has ended.")
            }
            val membersRef = db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS).child(roomId)
            var rejectReason: String? = null
            val tx = membersRef.runTransactionSuspend { mutable ->
                val list = mutable.children.mapNotNull { c ->
                    val u = c.key ?: return@mapNotNull null
                    u to (c.child("seatIndex").getValue(Int::class.java) ?: 0)
                }
                if (list.any { it.first == uid }) {
                    mutable.child(uid).child("isOnline").value = true
                    mutable.child(uid).child("connectionState").value = LudoConnectionState.ONLINE.name
                    return@runTransactionSuspend Transaction.success(mutable)
                }
                if (!header.status.isJoinable) {
                    rejectReason = "Match is already in progress."
                    return@runTransactionSuspend Transaction.abort()
                }
                if (list.size >= header.maxPlayers) {
                    rejectReason = "Room ${header.roomCode} is full."
                    return@runTransactionSuspend Transaction.abort()
                }
                val usedSeats = list.map { it.second }.toSet()
                val nextSeat = (0 until header.maxPlayers).first { it !in usedSeats }
                mutable.child(uid).value = memberToMap(
                    CardRoomMember(
                        uid = uid,
                        displayName = profile.displayName,
                        photoUrl = profile.photoUrl,
                        playerId = playerId,
                        seatIndex = nextSeat,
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
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeCardRoomId")
                .setValue(roomId).awaitResult()
            val updatedMembers = parseMembers(membersRef.get().awaitResult())
            LudoOperationResult.Success(header.copy(members = updatedMembers.sortedBy { it.seatIndex }))
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to join room.")
        }
    }

    suspend fun toggleReady(room: CardRoom, uid: String): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val current = room.members.firstOrNull { it.uid == uid } ?: return LudoOperationResult.Error("Not seated in room.")
        return try {
            val next = !current.isReady
            val membersRef = db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS).child(room.roomId)
            membersRef.child(uid).child("isReady").setValue(next).awaitResult()

            val liveStatusName = db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(room.roomId).child("status")
                .get().awaitResult().getValue(String::class.java)
            val liveStatus = CardRoomStatus.entries.firstOrNull { it.name == liveStatusName } ?: room.status
            if (liveStatus.isActivePreMatch) {
                val liveMembers = parseMembers(membersRef.get().awaitResult())
                val allReady = liveMembers.size >= room.gameType.minPlayers && liveMembers.all { it.isReady }
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(room.roomId).child("status")
                    .setValue(if (allReady) CardRoomStatus.READY.name else CardRoomStatus.WAITING.name)
                    .awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to toggle ready.")
        }
    }

    suspend fun startMatch(room: CardRoom, hostUid: String): LudoOperationResult<CardTableState> {
        if (room.hostUid != hostUid) return LudoOperationResult.Error("Only host can start.")
        if (room.members.size < room.gameType.minPlayers) {
            return LudoOperationResult.Error("Need at least ${room.gameType.minPlayers} players.")
        }
        if (room.members.any { !it.isReady }) return LudoOperationResult.Error("All seated players must tap Ready.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")

        return try {
            val now = rtdbProvider.serverAdjustedNowMillis()
            db.getReference(RoyalLudoRtdbPaths.CARD_MATCHMAKING)
                .child("${room.gameType.id}_${room.maxPlayers}P")
                .child(hostUid)
                .removeValue()

            val initialTable: CardTableState = when (room.gameType) {
                CardGameType.GO_FISH -> {
                    val deal = CardGamesEngines.dealGoFish(room, now)
                    deal.handsByUid.forEach { (uid, cards) ->
                        db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS)
                            .child(room.roomId)
                            .child(uid)
                            .setValue(mapOf("uid" to uid, "cards" to cards.map { it.cardId }))
                            .awaitResult()
                    }
                    db.getReference(RoyalLudoRtdbPaths.CARD_DECKS)
                        .child(room.roomId)
                        .setValue(mapOf("cards" to deal.stockDeck.map { it.cardId }))
                        .awaitResult()
                    deal.tableState
                }
                CardGameType.CRAZY_EIGHT -> {
                    val deal = CardGamesEngines.dealCrazyEights(room, now)
                    deal.handsByUid.forEach { (uid, cards) ->
                        db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS)
                            .child(room.roomId)
                            .child(uid)
                            .setValue(mapOf("uid" to uid, "cards" to cards.map { it.cardId }))
                            .awaitResult()
                    }
                    db.getReference(RoyalLudoRtdbPaths.CARD_DECKS)
                        .child(room.roomId)
                        .setValue(mapOf("cards" to deal.stockDeck.map { it.cardId }))
                        .awaitResult()
                    deal.tableState
                }
                CardGameType.MEMORY_MATCH -> {
                    CardGamesEngines.createMemoryMatchState(room, now)
                }
            }

            db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(room.roomId)
                .setValue(tableStateToMap(initialTable)).awaitResult()
            db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(room.roomId)
                .updateChildren(mapOf("status" to CardRoomStatus.ACTIVE.name, "startedAt" to now)).awaitResult()

            LudoOperationResult.Success(initialTable)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to start card game.")
        }
    }

    // --- GO FISH ACTIONS ---

    suspend fun submitGoFishAsk(
        roomId: String,
        askerUid: String,
        askerHand: List<PlayingCard>,
        targetUid: String,
        rank: CardRank
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val now = rtdbProvider.serverAdjustedNowMillis()
        val requestId = UUID.randomUUID().toString()
        val ref = db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId)

        return try {
            val handSnap = db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS)
                .child(roomId).child(askerUid).child("cards").get().awaitResult()
            val authoritativeHand = if (handSnap.exists()) {
                handSnap.children.mapNotNull { c ->
                    c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
                }
            } else {
                askerHand
            }
            var reject: String? = null
            val tx = ref.runTransactionSuspend { m ->
                if (m.value == null) {
                    reject = "Table missing."
                    return@runTransactionSuspend Transaction.abort()
                }
                val table = parseTableStateFromMutable(roomId, m)
                val err = CardGamesEngines.validateGoFishAsk(table, askerUid, authoritativeHand, targetUid, rank)
                if (err != null) {
                    reject = err
                    return@runTransactionSuspend Transaction.abort()
                }
                val updated = table.copy(
                    pendingGoFishAsk = GoFishPendingAsk(
                        requestId = requestId,
                        askerUid = askerUid,
                        targetUid = targetUid,
                        requestedRank = rank,
                        createdAt = now
                    ),
                    actionSequence = table.actionSequence + 1L,
                    lastActionSummary = "Checking ${rank.shortLabel}s from opponent..."
                )
                m.value = tableStateToMap(updated)
                Transaction.success(m)
            }
            if (!tx.committed) LudoOperationResult.Error(reject ?: "Ask failed.")
            else LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Ask failed.")
        }
    }

    suspend fun fulfillGoFishAskAsTarget(
        roomId: String,
        targetUid: String,
        targetName: String,
        ask: GoFishPendingAsk
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val handRef = db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS).child(roomId).child(targetUid).child("cards")
            val handSnap = handRef.get().awaitResult()
            val myCards = handSnap.children.mapNotNull { c ->
                c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
            }
            val matching = myCards.filter { it.rank == ask.requestedRank }
            val remaining = myCards.filter { it.rank != ask.requestedRank }

            if (matching.isNotEmpty()) {
                handRef.setValue(remaining.map { it.cardId }).awaitResult()
            }

            val tableRef = db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId)
            val transferId = UUID.randomUUID().toString()
            tableRef.runTransactionSuspend { m ->
                if (m.value == null) return@runTransactionSuspend Transaction.abort()
                val table = parseTableStateFromMutable(roomId, m)
                if (table.pendingGoFishAsk?.requestId != ask.requestId) return@runTransactionSuspend Transaction.abort()
                val counts = table.handCounts.toMutableMap().apply {
                    this[targetUid] = remaining.size
                }
                val summary = if (matching.isNotEmpty()) {
                    "$targetName handed over ${matching.size}× ${ask.requestedRank.shortLabel}!"
                } else {
                    "$targetName says: Go Fish!"
                }
                val updated = table.copy(
                    handCounts = counts,
                    pendingGoFishAsk = null,
                    pendingTransfer = GoFishCardTransfer(
                        transferId = transferId,
                        recipientUid = ask.askerUid,
                        cardIds = matching.map { it.cardId }
                    ),
                    actionSequence = table.actionSequence + 1L,
                    lastActionSummary = summary
                )
                m.value = tableStateToMap(updated)
                Transaction.success(m)
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to respond.")
        }
    }

    suspend fun completeGoFishTransferAsAsker(
        roomId: String,
        askerUid: String,
        askerName: String,
        requestedRank: CardRank?,
        transfer: GoFishCardTransfer
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val now = rtdbProvider.serverAdjustedNowMillis()
        return try {
            val handRef = db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS).child(roomId).child(askerUid).child("cards")
            val deckRef = db.getReference(RoyalLudoRtdbPaths.CARD_DECKS).child(roomId).child("cards")

            val currentHand = handRef.get().awaitResult().children.mapNotNull { c ->
                c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
            }.toMutableList()
            val deck = deckRef.get().awaitResult().children.mapNotNull { c ->
                c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
            }.toMutableList()

            val received = transfer.cardIds.mapNotNull { PlayingCard.fromId(it) }
            var keepTurn = received.isNotEmpty()
            var drewCard: PlayingCard? = null
            if (received.isNotEmpty()) {
                currentHand.addAll(received)
            } else if (deck.isNotEmpty()) {
                drewCard = deck.removeAt(0)
                currentHand.add(drewCard)
                if (requestedRank != null && drewCard.rank == requestedRank) {
                    keepTurn = true
                }
            }

            if (currentHand.isEmpty() && deck.isNotEmpty()) {
                currentHand.add(deck.removeAt(0))
            }

            val (cleanHand, newBooks) = CardGamesEngines.extractFourOfAKindBooks(currentHand)
            handRef.setValue(cleanHand.map { it.cardId }).awaitResult()
            deckRef.setValue(deck.map { it.cardId }).awaitResult()

            var completedGame = false
            db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId).runTransactionSuspend { m ->
                if (m.value == null) return@runTransactionSuspend Transaction.abort()
                val table = parseTableStateFromMutable(roomId, m)
                if (table.pendingTransfer?.transferId != transfer.transferId) {
                    return@runTransactionSuspend Transaction.abort()
                }
                val updatedCounts = table.handCounts.toMutableMap().apply { this[askerUid] = cleanHand.size }
                val updatedBooks = table.completedBooksByUid.toMutableMap()
                if (newBooks.isNotEmpty()) {
                    val existing = updatedBooks[askerUid].orEmpty()
                    updatedBooks[askerUid] = (existing + newBooks.map { it.name }).distinct()
                }
                val totalBooks = updatedBooks.values.sumOf { it.size }
                val anyLeft = updatedCounts.values.sum() > 0 || deck.isNotEmpty()
                val won = totalBooks >= 13 || !anyLeft
                completedGame = won

                val nextTurn = when {
                    won -> askerUid
                    keepTurn && cleanHand.isNotEmpty() -> askerUid
                    else -> {
                        val order = table.turnOrderUids
                        val start = order.indexOf(askerUid).coerceAtLeast(0)
                        var candidate = CardGamesEngines.nextUidAfter(order, askerUid)
                        for (offset in 1..order.size) {
                            val u = order[(start + offset) % order.size]
                            if ((updatedCounts[u] ?: 0) > 0) {
                                candidate = u
                                break
                            }
                        }
                        candidate
                    }
                }
                val ranked = if (won) table.turnOrderUids.sortedByDescending { updatedBooks[it]?.size ?: 0 } else emptyList()
                val topB = ranked.firstOrNull()?.let { updatedBooks[it]?.size ?: 0 } ?: 0
                val ties = ranked.count { (updatedBooks[it]?.size ?: 0) == topB }

                val summary = when {
                    received.isNotEmpty() -> "$askerName collected ${received.size} card(s)!${if (newBooks.isNotEmpty()) " Book scored!" else ""}"
                    drewCard != null && keepTurn -> "$askerName fished the matching ${drewCard.shortText} & goes again!"
                    drewCard != null -> "$askerName drew a card from stock."
                    else -> "Stock empty — turn moves on."
                }
                val updated = table.copy(
                    currentTurnUid = nextTurn,
                    handCounts = updatedCounts,
                    stockCount = deck.size,
                    completedBooksByUid = updatedBooks,
                    pendingTransfer = null,
                    actionSequence = table.actionSequence + 1L,
                    status = if (won) CardRoomStatus.COMPLETED else CardRoomStatus.ACTIVE,
                    winnerUid = if (won && ties == 1) ranked.firstOrNull() else null,
                    isTie = won && ties > 1,
                    placements = ranked,
                    lastActionSummary = summary,
                    turnUpdatedAt = now
                )
                m.value = tableStateToMap(updated)
                Transaction.success(m)
            }

            if (completedGame) {
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId)
                    .updateChildren(mapOf("status" to CardRoomStatus.COMPLETED.name, "completedAt" to now))
                    .awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to complete Go Fish draw.")
        }
    }

    suspend fun drawEmergencyGoFishHandIfEmpty(
        roomId: String,
        uid: String
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val now = rtdbProvider.serverAdjustedNowMillis()
        return try {
            val handRef = db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS).child(roomId).child(uid).child("cards")
            val existingCards = handRef.get().awaitResult().children.mapNotNull { it.getValue(String::class.java) }
            if (existingCards.isNotEmpty()) return LudoOperationResult.Success(Unit)

            val deckRef = db.getReference(RoyalLudoRtdbPaths.CARD_DECKS).child(roomId).child("cards")
            val deck = deckRef.get().awaitResult().children.mapNotNull { c ->
                c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
            }.toMutableList()
            if (deck.isEmpty()) return LudoOperationResult.Success(Unit)

            val drawn = deck.removeAt(0)
            handRef.setValue(listOf(drawn.cardId)).awaitResult()
            deckRef.setValue(deck.map { it.cardId }).awaitResult()
            db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId).runTransactionSuspend { m ->
                if (m.value == null) return@runTransactionSuspend Transaction.abort()
                val table = parseTableStateFromMutable(roomId, m)
                val updatedCounts = table.handCounts.toMutableMap().apply { this[uid] = 1 }
                val updated = table.copy(
                    handCounts = updatedCounts,
                    stockCount = deck.size,
                    actionSequence = table.actionSequence + 1L,
                    turnUpdatedAt = now
                )
                m.value = tableStateToMap(updated)
                Transaction.success(m)
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Refill failed.")
        }
    }

    // --- CRAZY EIGHTS ACTIONS ---

    suspend fun playCrazyEightCard(
        roomId: String,
        actorUid: String,
        actorName: String,
        actorHand: List<PlayingCard>,
        card: PlayingCard,
        declaredSuit: CardSuit?
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val now = rtdbProvider.serverAdjustedNowMillis()
        return try {
            val handRef = db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS).child(roomId).child(actorUid).child("cards")
            val handSnap = handRef.get().awaitResult()
            val authoritativeHand = if (handSnap.exists()) {
                handSnap.children.mapNotNull { c ->
                    c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
                }
            } else {
                actorHand
            }
            var errorMsg: String? = null
            var newHand: List<PlayingCard>? = null
            var finished = false
            val tx = db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId).runTransactionSuspend { m ->
                if (m.value == null) {
                    errorMsg = "Table not initialized."
                    return@runTransactionSuspend Transaction.abort()
                }
                val current = parseTableStateFromMutable(roomId, m)
                val res = CardGamesEngines.playCrazyEightCard(current, actorUid, actorName, authoritativeHand, card, declaredSuit, now)
                res.fold(
                    onSuccess = { out ->
                        newHand = out.updatedHand
                        finished = out.updatedTable.status == CardRoomStatus.COMPLETED
                        m.value = tableStateToMap(out.updatedTable)
                        Transaction.success(m)
                    },
                    onFailure = { e ->
                        errorMsg = e.message
                        Transaction.abort()
                    }
                )
            }
            if (!tx.committed || newHand == null) {
                return LudoOperationResult.Error(errorMsg ?: "Move rejected.")
            }
            handRef.setValue(newHand!!.map { it.cardId }).awaitResult()
            if (finished) {
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId)
                    .updateChildren(mapOf("status" to CardRoomStatus.COMPLETED.name, "completedAt" to now)).awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Play failed.")
        }
    }

    suspend fun drawCrazyEightCard(
        roomId: String,
        actorUid: String,
        actorName: String,
        actorHand: List<PlayingCard>
    ): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val now = rtdbProvider.serverAdjustedNowMillis()
        return try {
            val handRef = db.getReference(RoyalLudoRtdbPaths.CARD_PRIVATE_HANDS).child(roomId).child(actorUid).child("cards")
            val handSnap = handRef.get().awaitResult()
            val authoritativeHand = if (handSnap.exists()) {
                handSnap.children.mapNotNull { c ->
                    c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
                }
            } else {
                actorHand
            }
            val deckRef = db.getReference(RoyalLudoRtdbPaths.CARD_DECKS).child(roomId).child("cards")
            val deck = deckRef.get().awaitResult().children.mapNotNull { c ->
                c.getValue(String::class.java)?.let { PlayingCard.fromId(it) }
            }
            var errorMsg: String? = null
            var updatedHand: List<PlayingCard>? = null
            var updatedDeck: List<PlayingCard>? = null
            val tx = db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId).runTransactionSuspend { m ->
                if (m.value == null) {
                    errorMsg = "Table missing."
                    return@runTransactionSuspend Transaction.abort()
                }
                val table = parseTableStateFromMutable(roomId, m)
                CardGamesEngines.drawCardInCrazyEights(table, actorUid, actorName, authoritativeHand, deck, now).fold(
                    onSuccess = { out ->
                        updatedHand = out.updatedHand
                        updatedDeck = out.updatedDeck
                        m.value = tableStateToMap(out.updatedTable)
                        Transaction.success(m)
                    },
                    onFailure = { e ->
                        errorMsg = e.message
                        Transaction.abort()
                    }
                )
            }
            if (!tx.committed) return LudoOperationResult.Error(errorMsg ?: "Draw failed.")
            updatedHand?.let { h ->
                handRef.setValue(h.map { it.cardId }).awaitResult()
            }
            updatedDeck?.let { d ->
                deckRef.setValue(d.map { it.cardId }).awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Draw failed.")
        }
    }

    // --- MEMORY MATCH ACTIONS ---

    suspend fun flipMemoryCard(
        roomId: String,
        actorUid: String,
        actorName: String,
        slotIndex: Int
    ): LudoOperationResult<CardTableState> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val now = rtdbProvider.serverAdjustedNowMillis()
        return try {
            var errorMsg: String? = null
            var resultTable: CardTableState? = null
            val tx = db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId).runTransactionSuspend { m ->
                if (m.value == null) {
                    errorMsg = "Table missing."
                    return@runTransactionSuspend Transaction.abort()
                }
                val table = parseTableStateFromMutable(roomId, m)
                CardGamesEngines.flipMemoryCard(table, actorUid, actorName, slotIndex, now).fold(
                    onSuccess = { next ->
                        resultTable = next
                        m.value = tableStateToMap(next)
                        Transaction.success(m)
                    },
                    onFailure = { e ->
                        errorMsg = e.message
                        Transaction.abort()
                    }
                )
            }
            if (!tx.committed || resultTable == null) {
                return LudoOperationResult.Error(errorMsg ?: "Flip failed.")
            }
            if (resultTable!!.status == CardRoomStatus.COMPLETED) {
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId)
                    .updateChildren(mapOf("status" to CardRoomStatus.COMPLETED.name, "completedAt" to now)).awaitResult()
            }
            LudoOperationResult.Success(resultTable!!)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Flip failed.")
        }
    }

    suspend fun resolveMemoryMismatch(roomId: String): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        val now = rtdbProvider.serverAdjustedNowMillis()
        return try {
            db.getReference(RoyalLudoRtdbPaths.CARD_TABLES).child(roomId).runTransactionSuspend { m ->
                if (m.value == null) return@runTransactionSuspend Transaction.abort()
                val table = parseTableStateFromMutable(roomId, m)
                if (!table.awaitingMismatchReset) return@runTransactionSuspend Transaction.abort()
                m.value = tableStateToMap(CardGamesEngines.resolveMemoryMismatch(table, now))
                Transaction.success(m)
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Reset failed.")
        }
    }

    suspend fun recordCompletedMatch(
        room: CardRoom,
        table: CardTableState,
        localProfile: LudoProfile
    ): LudoOperationResult<Boolean> {
        val uid = localProfile.uid ?: return LudoOperationResult.Error("Not signed in.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val processedRef = db.getReference(RoyalLudoRtdbPaths.CARD_PROCESSED_MATCHES).child(uid).child(room.roomId)
            val tx = processedRef.runTransactionSuspend { m ->
                if (m.value != null) Transaction.abort()
                else {
                    m.value = mapOf("roomId" to room.roomId, "processedAt" to rtdbProvider.serverAdjustedNowMillis())
                    Transaction.success(m)
                }
            }
            if (!tx.committed) return LudoOperationResult.Success(false)

            val completedAt = room.completedAt ?: rtdbProvider.serverAdjustedNowMillis()
            val startedAt = room.startedAt ?: room.createdAt.takeIf { it > 0L } ?: completedAt
            val durSec = ((completedAt - startedAt).coerceAtLeast(1000L) / 1000L)
            val durationLabel = if (durSec >= 60L) "${durSec / 60}m ${durSec % 60}s" else "${durSec}s"
            val dateLabel = SimpleDateFormat("MMM dd • HH:mm", Locale.getDefault()).format(Date(completedAt))
            val placement = (table.placements.indexOf(uid).takeIf { it >= 0 } ?: 0) + 1
            val didWin = table.winnerUid == uid
            val winnerName = when {
                table.isTie -> "Tie Match"
                else -> room.members.firstOrNull { it.uid == table.winnerUid }?.displayName ?: "Winner"
            }
            val scoreDelta = when (room.gameType) {
                CardGameType.GO_FISH -> table.completedBooksByUid[uid]?.size ?: 0
                CardGameType.MEMORY_MATCH -> table.memoryScores[uid] ?: 0
                CardGameType.CRAZY_EIGHT -> if (didWin) 1 else 0
            }
            val scoreSummary = when (room.gameType) {
                CardGameType.GO_FISH -> "${table.completedBooksByUid[uid]?.size ?: 0} Books"
                CardGameType.MEMORY_MATCH -> "${table.memoryScores[uid] ?: 0} Pairs"
                CardGameType.CRAZY_EIGHT -> "${table.handCounts[uid] ?: 0} Cards Left"
            }

            val matchId = "card_${room.roomId}"
            db.getReference(RoyalLudoRtdbPaths.CARD_MATCH_HISTORY).child(uid).child(matchId).setValue(
                mapOf(
                    "matchId" to matchId,
                    "roomId" to room.roomId,
                    "roomCode" to room.roomCode,
                    "gameType" to room.gameType.id,
                    "playerCount" to room.members.size,
                    "placement" to placement,
                    "resultLabel" to when {
                        table.isTie -> "TIE"
                        didWin -> "WIN"
                        else -> "LOSS"
                    },
                    "winnerName" to winnerName,
                    "scoreSummary" to scoreSummary,
                    "durationLabel" to durationLabel,
                    "dateLabel" to dateLabel,
                    "completedAt" to completedAt
                )
            ).awaitResult()

            db.getReference(RoyalLudoRtdbPaths.CARD_STATISTICS).child(uid).child(room.gameType.id).runTransactionSuspend { m ->
                val played = m.child("matchesPlayed").getValue(Int::class.java) ?: 0
                val won = m.child("matchesWon").getValue(Int::class.java) ?: 0
                val extra = m.child("totalBooksOrPairs").getValue(Int::class.java) ?: 0
                m.child("gameType").value = room.gameType.id
                m.child("matchesPlayed").value = played + 1
                m.child("matchesWon").value = won + if (didWin) 1 else 0
                m.child("totalBooksOrPairs").value = extra + scoreDelta
                Transaction.success(m)
            }
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeCardRoomId").removeValue()
            LudoOperationResult.Success(true)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to record card match.")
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
            db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId).child(node).child(messageId).setValue(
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
            LudoOperationResult.Error(e.message ?: "Chat send failed.")
        }
    }

    suspend fun leaveOrCancelRoom(room: CardRoom, uid: String, cancelWholeRoom: Boolean = false): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val membersRef = db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS).child(room.roomId)
            runCatching { membersRef.child(uid).onDisconnect().cancel() }
            db.getReference(RoyalLudoRtdbPaths.CARD_MATCHMAKING).child("${room.gameType.id}_${room.maxPlayers}P").child(uid).removeValue()
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeCardRoomId").removeValue()
            if (cancelWholeRoom && room.hostUid == uid && room.status.isActivePreMatch) {
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(room.roomId).child("status")
                    .setValue(CardRoomStatus.CANCELLED.name).awaitResult()
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_CODE_INDEX).child(room.roomCode).removeValue()
            } else if (room.status.isActivePreMatch) {
                membersRef.child(uid).removeValue().awaitResult()
                val liveStatusName = db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(room.roomId).child("status")
                    .get().awaitResult().getValue(String::class.java)
                val liveStatus = CardRoomStatus.entries.firstOrNull { it.name == liveStatusName } ?: room.status
                if (liveStatus.isActivePreMatch) {
                    val liveMembers = parseMembers(membersRef.get().awaitResult())
                    val allReady = liveMembers.size >= room.gameType.minPlayers && liveMembers.all { it.isReady }
                    db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(room.roomId).child("status")
                        .setValue(if (allReady) CardRoomStatus.READY.name else CardRoomStatus.WAITING.name)
                        .awaitResult()
                }
            } else {
                membersRef.child(uid).updateChildren(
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

    suspend fun markRoomAbandoned(room: CardRoom, uid: String): LudoOperationResult<Unit> {
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            db.getReference(RoyalLudoRtdbPaths.LUDO_PROFILES).child(uid).child("activeCardRoomId").removeValue()
            db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS).child(room.roomId).child(uid).child("isOnline").setValue(false).awaitResult()
            if (room.members.count { it.isOnline && it.uid != uid } == 0) {
                db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(room.roomId).child("status")
                    .setValue(CardRoomStatus.CANCELLED.name).awaitResult()
            }
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to abandon match.")
        }
    }

    // --- Serialization helpers ---

    private fun memberToMap(m: CardRoomMember): Map<String, Any?> = mapOf(
        "uid" to m.uid,
        "displayName" to m.displayName,
        "photoUrl" to (m.photoUrl ?: ""),
        "playerId" to m.playerId,
        "seatIndex" to m.seatIndex,
        "isHost" to m.isHost,
        "isReady" to m.isReady,
        "isOnline" to m.isOnline,
        "connectionState" to m.connectionState.name
    )

    private fun parseRoomHeader(snap: DataSnapshot): CardRoom? {
        if (!snap.exists()) return null
        val roomId = snap.child("roomId").getValue(String::class.java) ?: snap.key ?: return null
        val gameType = CardGameType.fromId(snap.child("gameType").getValue(String::class.java))
        val statusName = snap.child("status").getValue(String::class.java) ?: CardRoomStatus.WAITING.name
        val status = CardRoomStatus.entries.firstOrNull { it.name == statusName } ?: CardRoomStatus.WAITING
        val typeName = snap.child("roomType").getValue(String::class.java) ?: CardRoomType.PRIVATE.name
        val roomType = CardRoomType.entries.firstOrNull { it.name == typeName } ?: CardRoomType.PRIVATE
        return CardRoom(
            roomId = roomId,
            roomCode = snap.child("roomCode").getValue(String::class.java).orEmpty(),
            roomType = roomType,
            gameType = gameType,
            status = status,
            maxPlayers = (snap.child("maxPlayers").getValue(Int::class.java) ?: 2).coerceIn(2, 4),
            queenSkipsTurn = snap.child("queenSkipsTurn").getValue(Boolean::class.java) ?: false,
            hostUid = snap.child("hostUid").getValue(String::class.java).orEmpty(),
            createdAt = snap.child("createdAt").getValue(Long::class.java) ?: 0L,
            startedAt = snap.child("startedAt").getValue(Long::class.java),
            completedAt = snap.child("completedAt").getValue(Long::class.java)
        )
    }

    private fun parseMembers(snap: DataSnapshot): List<CardRoomMember> {
        return snap.children.mapNotNull { c ->
            val uid = c.child("uid").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
            val connName = c.child("connectionState").getValue(String::class.java)
            val conn = LudoConnectionState.entries.firstOrNull { it.name == connName } ?: LudoConnectionState.ONLINE
            CardRoomMember(
                uid = uid,
                displayName = c.child("displayName").getValue(String::class.java) ?: "Player",
                photoUrl = c.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                playerId = c.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                seatIndex = c.child("seatIndex").getValue(Int::class.java) ?: 0,
                isHost = c.child("isHost").getValue(Boolean::class.java) ?: false,
                isReady = c.child("isReady").getValue(Boolean::class.java) ?: false,
                isOnline = c.child("isOnline").getValue(Boolean::class.java) ?: false,
                connectionState = conn
            )
        }
    }

    private fun tableStateToMap(t: CardTableState): Map<String, Any?> = mapOf(
        "roomId" to t.roomId,
        "gameType" to t.gameType.id,
        "turnOrderUids" to t.turnOrderUids,
        "currentTurnUid" to t.currentTurnUid,
        "handCounts" to t.handCounts,
        "stockCount" to t.stockCount,
        "discardPileIds" to t.discardPileIds,
        "activeSuit" to t.activeSuit.name,
        "queenSkipsTurn" to t.queenSkipsTurn,
        "completedBooksByUid" to t.completedBooksByUid,
        "pendingGoFishAsk" to t.pendingGoFishAsk?.let {
            mapOf(
                "requestId" to it.requestId,
                "askerUid" to it.askerUid,
                "targetUid" to it.targetUid,
                "requestedRank" to it.requestedRank.name,
                "createdAt" to it.createdAt
            )
        },
        "pendingTransfer" to t.pendingTransfer?.let {
            mapOf(
                "transferId" to it.transferId,
                "recipientUid" to it.recipientUid,
                "cardIds" to it.cardIds
            )
        },
        "memorySlots" to t.memorySlots.map { slot ->
            mapOf(
                "index" to slot.index,
                "cardId" to slot.card.cardId,
                "isFaceUp" to slot.isFaceUp,
                "isMatched" to slot.isMatched,
                "matchedByUid" to slot.matchedByUid
            )
        },
        "memoryScores" to t.memoryScores,
        "firstPickIndex" to t.firstPickIndex,
        "secondPickIndex" to t.secondPickIndex,
        "awaitingMismatchReset" to t.awaitingMismatchReset,
        "actionSequence" to t.actionSequence,
        "status" to t.status.name,
        "winnerUid" to t.winnerUid,
        "isTie" to t.isTie,
        "placements" to t.placements,
        "lastActionSummary" to t.lastActionSummary,
        "turnUpdatedAt" to t.turnUpdatedAt
    )

    private fun parseTableState(roomId: String, snap: DataSnapshot): CardTableState {
        val gameType = CardGameType.fromId(snap.child("gameType").getValue(String::class.java))
        val turnOrder = snap.child("turnOrderUids").children.mapNotNull { it.getValue(String::class.java) }
        val handCounts = snap.child("handCounts").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            k to (c.getValue(Int::class.java) ?: 0)
        }.toMap()
        val books = snap.child("completedBooksByUid").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            k to c.children.mapNotNull { it.getValue(String::class.java) }
        }.toMap()
        val askSnap = snap.child("pendingGoFishAsk")
        val pendingAsk = if (askSnap.exists()) {
            val rank = CardRank.fromName(askSnap.child("requestedRank").getValue(String::class.java))
            if (rank != null) {
                GoFishPendingAsk(
                    requestId = askSnap.child("requestId").getValue(String::class.java).orEmpty(),
                    askerUid = askSnap.child("askerUid").getValue(String::class.java).orEmpty(),
                    targetUid = askSnap.child("targetUid").getValue(String::class.java).orEmpty(),
                    requestedRank = rank,
                    createdAt = askSnap.child("createdAt").getValue(Long::class.java) ?: 0L
                )
            } else null
        } else null

        val trSnap = snap.child("pendingTransfer")
        val pendingTransfer = if (trSnap.exists()) {
            GoFishCardTransfer(
                transferId = trSnap.child("transferId").getValue(String::class.java).orEmpty(),
                recipientUid = trSnap.child("recipientUid").getValue(String::class.java).orEmpty(),
                cardIds = trSnap.child("cardIds").children.mapNotNull { it.getValue(String::class.java) }
            )
        } else null

        val memorySlots = snap.child("memorySlots").children.mapNotNull { c ->
            val card = PlayingCard.fromId(c.child("cardId").getValue(String::class.java).orEmpty())
                ?: return@mapNotNull null
            MemoryMatchSlot(
                index = c.child("index").getValue(Int::class.java) ?: 0,
                card = card,
                isFaceUp = c.child("isFaceUp").getValue(Boolean::class.java) ?: false,
                isMatched = c.child("isMatched").getValue(Boolean::class.java) ?: false,
                matchedByUid = c.child("matchedByUid").getValue(String::class.java)
            )
        }.sortedBy { it.index }

        val memoryScores = snap.child("memoryScores").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            k to (c.getValue(Int::class.java) ?: 0)
        }.toMap()

        val statusName = snap.child("status").getValue(String::class.java) ?: CardRoomStatus.ACTIVE.name
        return CardTableState(
            roomId = roomId,
            gameType = gameType,
            turnOrderUids = turnOrder,
            currentTurnUid = snap.child("currentTurnUid").getValue(String::class.java).orEmpty(),
            handCounts = handCounts,
            stockCount = snap.child("stockCount").getValue(Int::class.java) ?: 0,
            discardPileIds = snap.child("discardPileIds").children.mapNotNull { it.getValue(String::class.java) },
            activeSuit = CardSuit.fromName(snap.child("activeSuit").getValue(String::class.java)),
            queenSkipsTurn = snap.child("queenSkipsTurn").getValue(Boolean::class.java) ?: false,
            completedBooksByUid = books,
            pendingGoFishAsk = pendingAsk,
            pendingTransfer = pendingTransfer,
            memorySlots = memorySlots,
            memoryScores = memoryScores,
            firstPickIndex = snap.child("firstPickIndex").getValue(Int::class.java),
            secondPickIndex = snap.child("secondPickIndex").getValue(Int::class.java),
            awaitingMismatchReset = snap.child("awaitingMismatchReset").getValue(Boolean::class.java) ?: false,
            actionSequence = snap.child("actionSequence").getValue(Long::class.java) ?: 0L,
            status = CardRoomStatus.entries.firstOrNull { it.name == statusName } ?: CardRoomStatus.ACTIVE,
            winnerUid = snap.child("winnerUid").getValue(String::class.java),
            isTie = snap.child("isTie").getValue(Boolean::class.java) ?: false,
            placements = snap.child("placements").children.mapNotNull { it.getValue(String::class.java) },
            lastActionSummary = snap.child("lastActionSummary").getValue(String::class.java).orEmpty(),
            turnUpdatedAt = snap.child("turnUpdatedAt").getValue(Long::class.java) ?: 0L
        )
    }

    private fun parseTableStateFromMutable(roomId: String, m: MutableData): CardTableState {
        val gameType = CardGameType.fromId(m.child("gameType").getValue(String::class.java))
        val turnOrder = m.child("turnOrderUids").children.mapNotNull { it.getValue(String::class.java) }
        val handCounts = m.child("handCounts").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            k to (c.getValue(Int::class.java) ?: 0)
        }.toMap()
        val books = m.child("completedBooksByUid").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            k to c.children.mapNotNull { it.getValue(String::class.java) }
        }.toMap()
        val askSnap = m.child("pendingGoFishAsk")
        val pendingAsk = if (askSnap.value != null) {
            val rank = CardRank.fromName(askSnap.child("requestedRank").getValue(String::class.java))
            if (rank != null) {
                GoFishPendingAsk(
                    requestId = askSnap.child("requestId").getValue(String::class.java).orEmpty(),
                    askerUid = askSnap.child("askerUid").getValue(String::class.java).orEmpty(),
                    targetUid = askSnap.child("targetUid").getValue(String::class.java).orEmpty(),
                    requestedRank = rank,
                    createdAt = askSnap.child("createdAt").getValue(Long::class.java) ?: 0L
                )
            } else null
        } else null

        val trSnap = m.child("pendingTransfer")
        val pendingTransfer = if (trSnap.value != null) {
            GoFishCardTransfer(
                transferId = trSnap.child("transferId").getValue(String::class.java).orEmpty(),
                recipientUid = trSnap.child("recipientUid").getValue(String::class.java).orEmpty(),
                cardIds = trSnap.child("cardIds").children.mapNotNull { it.getValue(String::class.java) }
            )
        } else null

        val memorySlots = m.child("memorySlots").children.mapNotNull { c ->
            val card = PlayingCard.fromId(c.child("cardId").getValue(String::class.java).orEmpty())
                ?: return@mapNotNull null
            MemoryMatchSlot(
                index = c.child("index").getValue(Int::class.java) ?: 0,
                card = card,
                isFaceUp = c.child("isFaceUp").getValue(Boolean::class.java) ?: false,
                isMatched = c.child("isMatched").getValue(Boolean::class.java) ?: false,
                matchedByUid = c.child("matchedByUid").getValue(String::class.java)
            )
        }.sortedBy { it.index }

        val memoryScores = m.child("memoryScores").children.mapNotNull { c ->
            val k = c.key ?: return@mapNotNull null
            k to (c.getValue(Int::class.java) ?: 0)
        }.toMap()

        val statusName = m.child("status").getValue(String::class.java) ?: CardRoomStatus.ACTIVE.name
        return CardTableState(
            roomId = roomId,
            gameType = gameType,
            turnOrderUids = turnOrder,
            currentTurnUid = m.child("currentTurnUid").getValue(String::class.java).orEmpty(),
            handCounts = handCounts,
            stockCount = m.child("stockCount").getValue(Int::class.java) ?: 0,
            discardPileIds = m.child("discardPileIds").children.mapNotNull { it.getValue(String::class.java) },
            activeSuit = CardSuit.fromName(m.child("activeSuit").getValue(String::class.java)),
            queenSkipsTurn = m.child("queenSkipsTurn").getValue(Boolean::class.java) ?: false,
            completedBooksByUid = books,
            pendingGoFishAsk = pendingAsk,
            pendingTransfer = pendingTransfer,
            memorySlots = memorySlots,
            memoryScores = memoryScores,
            firstPickIndex = m.child("firstPickIndex").getValue(Int::class.java),
            secondPickIndex = m.child("secondPickIndex").getValue(Int::class.java),
            awaitingMismatchReset = m.child("awaitingMismatchReset").getValue(Boolean::class.java) ?: false,
            actionSequence = m.child("actionSequence").getValue(Long::class.java) ?: 0L,
            status = CardRoomStatus.entries.firstOrNull { it.name == statusName } ?: CardRoomStatus.ACTIVE,
            winnerUid = m.child("winnerUid").getValue(String::class.java),
            isTie = m.child("isTie").getValue(Boolean::class.java) ?: false,
            placements = m.child("placements").children.mapNotNull { it.getValue(String::class.java) },
            lastActionSummary = m.child("lastActionSummary").getValue(String::class.java).orEmpty(),
            turnUpdatedAt = m.child("turnUpdatedAt").getValue(Long::class.java) ?: 0L
        )
    }
}
