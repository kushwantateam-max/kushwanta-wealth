package com.example.mindarena.ludo.data.repository

import android.content.Context
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbProvider
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.domain.model.LudoConnectionState
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.repository.RoyalLudoPresenceRepository
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Dedicated Royal Ludo real-time presence manager at /ludoPresence/{uid}.
 * Uses RTDB .info/connected + onDisconnect() + ServerValue.TIMESTAMP and handles
 * app foreground/background transitions without redundant writes or overwriting /users/{uid}.
 */
class FirebaseRoyalLudoPresenceRepository(
    context: Context,
    private val rtdbProvider: RoyalLudoRtdbProvider = RoyalLudoRtdbProvider(context)
) : RoyalLudoPresenceRepository {

    private var infoConnectedRef: DatabaseReference? = null
    private var infoConnectedListener: ValueEventListener? = null
    private var trackedUid: String? = null
    private var isForeground: Boolean = true
    private var lastWrittenStateKey: String? = null
    private var activeRoomId: String? = null
    private var activeGameSuite: String? = null
    private var activeGameLabel: String? = null
    private var activeMatchIsLive: Boolean = false
    private var spectatingMatchId: String? = null

    override fun observeOnlinePlayerCount(): Flow<LudoDataState<Int>> = callbackFlow {
        val db = rtdbProvider.databaseOrNull()
        if (db == null) {
            trySend(LudoDataState.Unavailable("Firebase Realtime Database unavailable."))
            awaitClose { }
            return@callbackFlow
        }
        val presenceRef = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                var count = 0
                snapshot.children.forEach { child ->
                    if (child.child("isOnline").getValue(Boolean::class.java) == true) {
                        count++
                    }
                }
                trySend(LudoDataState.Ready(count))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(LudoDataState.Unavailable(error.message))
            }
        }
        presenceRef.addValueEventListener(listener)
        awaitClose {
            presenceRef.removeEventListener(listener)
        }
    }

    override fun startLifecycleTracking() {
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid
        if (uid.isNullOrBlank()) {
            stopLifecycleTracking()
            return
        }
        if (trackedUid == uid && infoConnectedListener != null) {
            return
        }
        stopLifecycleTracking()

        val db = rtdbProvider.databaseOrNull() ?: return
        val connectedRef = rtdbProvider.infoConnectedRef() ?: return
        val userPresenceRef = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).child(uid)

        trackedUid = uid
        infoConnectedRef = connectedRef

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
                if (!connected) return

                userPresenceRef.onDisconnect().updateChildren(
                    mapOf(
                        "isOnline" to false,
                        "connectionStatus" to "offline",
                        "lastSeen" to ServerValue.TIMESTAMP,
                        "lastSeenAt" to ServerValue.TIMESTAMP,
                        "connectionState" to LudoConnectionState.OFFLINE.name,
                        "activityStatus" to "OFFLINE",
                        "currentGameSuite" to "",
                        "currentGameLabel" to "",
                        "currentSpectatingMatchId" to ""
                    )
                )
                publishCurrentState(force = true)
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        infoConnectedListener = listener
        connectedRef.addValueEventListener(listener)
    }

    override fun stopLifecycleTracking() {
        val listener = infoConnectedListener
        val ref = infoConnectedRef
        if (listener != null && ref != null) {
            ref.removeEventListener(listener)
        }
        infoConnectedListener = null
        infoConnectedRef = null
        lastWrittenStateKey = null
        activeRoomId = null
        activeGameSuite = null
        activeGameLabel = null
        activeMatchIsLive = false
        spectatingMatchId = null
        trackedUid = null
    }

    override fun setForeground(isForeground: Boolean) {
        if (this.isForeground == isForeground && trackedUid != null) return
        this.isForeground = isForeground
        if (isForeground) {
            startLifecycleTracking()
        }
        publishCurrentState(force = false)
    }

    override suspend fun updateCurrentRoomId(roomId: String?) {
        activeRoomId = roomId
        if (roomId.isNullOrBlank()) {
            activeGameSuite = null
            activeGameLabel = null
            activeMatchIsLive = false
        }
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return
        val db = rtdbProvider.databaseOrNull() ?: return
        val userPresenceRef = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).child(uid)
        val activity = computeActivityStatus()
        runCatching {
            userPresenceRef.updateChildren(
                mapOf(
                    "isOnline" to isForeground,
                    "connectionStatus" to if (isForeground) "online" else "offline",
                    "currentRoomId" to (roomId ?: ""),
                    "currentGameSuite" to (activeGameSuite ?: ""),
                    "currentGameLabel" to (activeGameLabel ?: ""),
                    "activityStatus" to activity,
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "lastSeenAt" to ServerValue.TIMESTAMP
                )
            ).awaitResult()
        }
        lastWrittenStateKey = buildStateKey(uid)
    }

    override suspend fun updateGameActivity(
        roomId: String?,
        gameSuite: String?,
        gameLabel: String?,
        isLiveMatch: Boolean
    ) {
        activeRoomId = roomId?.takeIf { it.isNotBlank() }
        activeMatchIsLive = activeRoomId != null && isLiveMatch
        activeGameSuite = if (activeMatchIsLive) gameSuite?.takeIf { it.isNotBlank() } else null
        activeGameLabel = if (activeMatchIsLive) gameLabel?.takeIf { it.isNotBlank() } else null
        if (activeMatchIsLive) {
            spectatingMatchId = null
        }
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return
        val db = rtdbProvider.databaseOrNull() ?: return
        val userPresenceRef = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).child(uid)
        runCatching {
            userPresenceRef.updateChildren(
                mapOf(
                    "isOnline" to isForeground,
                    "connectionStatus" to if (isForeground) "online" else "offline",
                    "currentRoomId" to (activeRoomId ?: ""),
                    "currentGameSuite" to (activeGameSuite ?: ""),
                    "currentGameLabel" to (activeGameLabel ?: ""),
                    "currentSpectatingMatchId" to (spectatingMatchId ?: ""),
                    "activityStatus" to computeActivityStatus(),
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "lastSeenAt" to ServerValue.TIMESTAMP
                )
            ).awaitResult()
        }
        lastWrittenStateKey = buildStateKey(uid)
    }

    override suspend fun updateSpectatingActivity(
        matchId: String?,
        gameLabel: String?
    ) {
        spectatingMatchId = matchId?.takeIf { it.isNotBlank() }
        if (spectatingMatchId != null) {
            activeGameLabel = gameLabel?.takeIf { it.isNotBlank() }
        } else if (activeRoomId == null) {
            activeGameLabel = null
        }
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return
        val db = rtdbProvider.databaseOrNull() ?: return
        val userPresenceRef = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE).child(uid)
        runCatching {
            userPresenceRef.updateChildren(
                mapOf(
                    "isOnline" to isForeground,
                    "connectionStatus" to if (isForeground) "online" else "offline",
                    "currentSpectatingMatchId" to (spectatingMatchId ?: ""),
                    "currentGameLabel" to (activeGameLabel ?: ""),
                    "activityStatus" to computeActivityStatus(),
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "lastSeenAt" to ServerValue.TIMESTAMP
                )
            ).awaitResult()
        }
        lastWrittenStateKey = buildStateKey(uid)
    }

    override suspend fun fetchCurrentRoomId(): String? {
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return null
        val db = rtdbProvider.databaseOrNull() ?: return null
        return runCatching {
            val snap = db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE)
                .child(uid)
                .child("currentRoomId")
                .get()
                .awaitResult()
            snap.getValue(String::class.java)?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun computeActivityStatus(): String = when {
        !isForeground -> "OFFLINE"
        activeMatchIsLive && !activeRoomId.isNullOrBlank() -> "IN_GAME"
        !spectatingMatchId.isNullOrBlank() -> "SPECTATING"
        else -> "ONLINE"
    }

    private fun buildStateKey(uid: String): String =
        "${uid}_${isForeground}_${activeRoomId.orEmpty()}_${activeMatchIsLive}_${activeGameSuite.orEmpty()}_${spectatingMatchId.orEmpty()}"

    private fun publishCurrentState(force: Boolean) {
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid ?: trackedUid ?: return
        val db = rtdbProvider.databaseOrNull() ?: return
        val stateKey = buildStateKey(uid)
        if (!force && lastWrittenStateKey == stateKey) return
        lastWrittenStateKey = stateKey

        val connectionState = if (isForeground) {
            LudoConnectionState.ONLINE
        } else {
            LudoConnectionState.BACKGROUNDED
        }
        val connectionStatusLabel = if (isForeground) "online" else "offline"
        val payload = mutableMapOf<String, Any>(
            "uid" to uid,
            "isOnline" to isForeground,
            "connectionStatus" to connectionStatusLabel,
            "lastSeen" to ServerValue.TIMESTAMP,
            "lastSeenAt" to ServerValue.TIMESTAMP,
            "connectionState" to connectionState.name,
            "activityStatus" to computeActivityStatus(),
            "currentGameSuite" to (activeGameSuite ?: ""),
            "currentGameLabel" to (activeGameLabel ?: ""),
            "currentSpectatingMatchId" to (spectatingMatchId ?: "")
        )
        activeRoomId?.let { payload["currentRoomId"] = it }

        db.getReference(RoyalLudoRtdbPaths.LUDO_PRESENCE)
            .child(uid)
            .updateChildren(payload)
    }
}
