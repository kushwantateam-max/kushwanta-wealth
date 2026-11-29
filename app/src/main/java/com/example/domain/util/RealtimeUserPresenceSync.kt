package com.example.domain.util

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener

/**
 * Guarantees automatic online/offline presence on `/users/{uid}` using Firebase RTDB
 * `.info/connected` and `.onDisconnect().updateChildren(...)`, plus immediate offline updates
 * on app background (`ON_STOP`), ViewModel teardown, and user sign-out.
 */
class RealtimeUserPresenceSync(context: Context) {

    private val appContext = context.applicationContext

    private var auth: FirebaseAuth? = null
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var infoConnectedRef: DatabaseReference? = null
    private var infoConnectedListener: ValueEventListener? = null
    private var activeRoomIdRef: DatabaseReference? = null
    private var activeRoomIdListener: ValueEventListener? = null

    @Volatile
    private var trackedUid: String? = null

    @Volatile
    private var isForeground: Boolean = false

    @Volatile
    private var lastPublishedState: Pair<String, Boolean>? = null

    @Volatile
    private var lastKnownLudoRoomId: String? = null

    fun setForeground(foreground: Boolean) {
        isForeground = foreground
        if (foreground) {
            ensureObserving()
        }
        val uid = currentSignedInUid()
        if (!uid.isNullOrBlank()) {
            trackedUid = uid
            if (foreground) {
                attachDisconnectHook(uid)
            }
            publishState(uid = uid, online = foreground, force = false)
        }
    }

    /**
     * Synchronously queues offline status updates across `/users/{uid}`, `/ludoPresence/{uid}`,
     * and any currently seated `/ludoRoomMembers/{roomId}/{uid}` BEFORE `FirebaseAuth.signOut()`.
     */
    fun markOfflineImmediately() {
        val uid = currentSignedInUid() ?: trackedUid
        isForeground = false
        lastPublishedState = null
        if (!uid.isNullOrBlank()) {
            val db = FirebaseBootstrap.getDatabase(appContext)
            if (db != null) {
                writeOfflineUserNode(db, uid)
                writeOfflineLudoPresenceAndRoom(db, uid, lastKnownLudoRoomId)
            }
        }
        detachDatabaseListeners()
        trackedUid = null
        lastKnownLudoRoomId = null
    }

    fun release(markOffline: Boolean = true) {
        if (markOffline) {
            val uid = currentSignedInUid() ?: trackedUid
            isForeground = false
            lastPublishedState = null
            if (!uid.isNullOrBlank()) {
                FirebaseBootstrap.getDatabase(appContext)?.let { db ->
                    writeOfflineUserNode(db, uid)
                }
            }
        }
        detachDatabaseListeners()
        val existingAuth = auth
        val existingAuthListener = authListener
        if (existingAuth != null && existingAuthListener != null) {
            runCatching { existingAuth.removeAuthStateListener(existingAuthListener) }
        }
        authListener = null
        auth = null
        trackedUid = null
        lastKnownLudoRoomId = null
    }

    private fun ensureObserving() {
        if (authListener != null) return
        val firebaseAuth = FirebaseBootstrap.getAuth(appContext) ?: return
        auth = firebaseAuth
        val listener = FirebaseAuth.AuthStateListener { fa ->
            val nextUid = fa.currentUser?.takeIf { !it.isAnonymous }?.uid
            if (nextUid != trackedUid) {
                detachDatabaseListeners()
                lastPublishedState = null
                lastKnownLudoRoomId = null
                trackedUid = nextUid
                if (!nextUid.isNullOrBlank()) {
                    attachDatabaseListenersForUid(nextUid)
                }
            }
        }
        authListener = listener
        firebaseAuth.addAuthStateListener(listener)

        val initialUid = firebaseAuth.currentUser?.takeIf { !it.isAnonymous }?.uid
        if (!initialUid.isNullOrBlank() && initialUid != trackedUid) {
            trackedUid = initialUid
            attachDatabaseListenersForUid(initialUid)
        }
    }

    private fun attachDatabaseListenersForUid(uid: String) {
        val db = FirebaseBootstrap.getDatabase(appContext) ?: return
        val connectedRef = db.getReference(".info/connected")
        val connListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) == true
                if (!connected) return
                attachDisconnectHook(uid)
                publishState(uid = uid, online = isForeground, force = true)
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        infoConnectedRef = connectedRef
        infoConnectedListener = connListener
        connectedRef.addValueEventListener(connListener)

        val roomIdRef = db.getReference("ludoPresence").child(uid).child("currentRoomId")
        val roomListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                lastKnownLudoRoomId = snapshot.getValue(String::class.java)?.takeIf { it.isNotBlank() }
            }

            override fun onCancelled(error: DatabaseError) = Unit
        }
        activeRoomIdRef = roomIdRef
        activeRoomIdListener = roomListener
        roomIdRef.addValueEventListener(roomListener)
    }

    private fun detachDatabaseListeners() {
        val connRef = infoConnectedRef
        val connListener = infoConnectedListener
        if (connRef != null && connListener != null) {
            runCatching { connRef.removeEventListener(connListener) }
        }
        infoConnectedRef = null
        infoConnectedListener = null

        val roomRef = activeRoomIdRef
        val roomListener = activeRoomIdListener
        if (roomRef != null && roomListener != null) {
            runCatching { roomRef.removeEventListener(roomListener) }
        }
        activeRoomIdRef = null
        activeRoomIdListener = null
    }

    private fun attachDisconnectHook(uid: String) {
        val db = FirebaseBootstrap.getDatabase(appContext) ?: return
        runCatching {
            db.getReference("users")
                .child(uid)
                .onDisconnect()
                .updateChildren(offlineUserPayload())
        }.onFailure { err ->
            Log.w(TAG, "Failed to register /users/$uid onDisconnect hook: ${err.message}")
        }
    }

    private fun publishState(uid: String, online: Boolean, force: Boolean) {
        val key = uid to online
        if (!force && lastPublishedState == key) return
        val db = FirebaseBootstrap.getDatabase(appContext) ?: return
        lastPublishedState = key
        if (online) {
            val payload = mapOf(
                "isOnline" to true,
                "connectionStatus" to "online",
                "lastSeen" to ServerValue.TIMESTAMP,
                "lastActive" to ServerValue.TIMESTAMP
            )
            runCatching {
                db.getReference("users").child(uid).updateChildren(payload)
            }.onFailure { err ->
                Log.w(TAG, "Failed to update /users/$uid online presence: ${err.message}")
            }
        } else {
            writeOfflineUserNode(db, uid)
        }
    }

    private fun writeOfflineUserNode(db: FirebaseDatabase, uid: String) {
        runCatching {
            db.getReference("users").child(uid).updateChildren(offlineUserPayload())
        }.onFailure { err ->
            Log.w(TAG, "Failed to update /users/$uid offline presence: ${err.message}")
        }
    }

    private fun writeOfflineLudoPresenceAndRoom(
        db: FirebaseDatabase,
        uid: String,
        roomId: String?
    ) {
        val ludoPresenceOffline = mapOf(
            "uid" to uid,
            "isOnline" to false,
            "connectionStatus" to "offline",
            "connectionState" to "OFFLINE",
            "activityStatus" to "OFFLINE",
            "lastSeen" to ServerValue.TIMESTAMP,
            "lastSeenAt" to ServerValue.TIMESTAMP,
            "currentGameSuite" to "",
            "currentGameLabel" to "",
            "currentSpectatingMatchId" to ""
        )
        runCatching {
            db.getReference("ludoPresence").child(uid).updateChildren(ludoPresenceOffline)
        }
        val activeRoom = roomId?.takeIf { it.isNotBlank() } ?: return
        val memberRef = db.getReference("ludoRoomMembers").child(activeRoom).child(uid)
        runCatching {
            memberRef.onDisconnect().cancel()
            memberRef.updateChildren(
                mapOf(
                    "isOnline" to false,
                    "connectionStatus" to "offline",
                    "connectionState" to "OFFLINE",
                    "lastSeen" to ServerValue.TIMESTAMP,
                    "lastSeenAt" to ServerValue.TIMESTAMP
                )
            )
        }
    }

    private fun offlineUserPayload(): Map<String, Any> = mapOf(
        "isOnline" to false,
        "connectionStatus" to "offline",
        "lastSeen" to ServerValue.TIMESTAMP,
        "lastActive" to ServerValue.TIMESTAMP
    )

    private fun currentSignedInUid(): String? =
        FirebaseBootstrap.getAuth(appContext)
            ?.currentUser
            ?.takeIf { !it.isAnonymous }
            ?.uid

    private companion object {
        const val TAG = "RealtimeUserPresence"
    }
}
