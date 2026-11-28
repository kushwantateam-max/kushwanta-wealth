package com.example.domain.leaderboard

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Live Firebase Realtime Database Leaderboard & Presence Sync Engine.
 * Connected strictly to:
 *   https://kushwanta-wealth-default-rtdb.asia-southeast1.firebasedatabase.app
 *
 * Security & Privacy guarantees:
 * - NEVER writes demo/dummy users or bots to Firebase.
 * - NEVER writes user email to `/leaderboard/{uid}` or exposes email on Leaderboard UI.
 * - Stores email securely under `/users/{uid}` only.
 * - Configures `.info/connected` + `onDisconnect()` for real-time `isOnline` & `lastActive`.
 */
class RealtimeLeaderboardSyncManager(context: Context) {

    private val appCtx = context.applicationContext

    private val _livePlayers = MutableStateFlow<List<LeaderboardEntry>>(emptyList())
    val livePlayers: StateFlow<List<LeaderboardEntry>> = _livePlayers.asStateFlow()

    private val _currentUid = MutableStateFlow<String?>(null)
    val currentUid: StateFlow<String?> = _currentUid.asStateFlow()

    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    private var databaseInstance: FirebaseDatabase? = null
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var leaderboardRef: DatabaseReference? = null
    private var leaderboardListener: ValueEventListener? = null
    private var connectedRef: DatabaseReference? = null
    private var connectedListener: ValueEventListener? = null
    private var activePresenceUid: String? = null

    private var lastSyncedSignature: String? = null
    private var lastSyncedRankForUid: Pair<String, Int>? = null
    private var latestPendingUserStats: PendingUserSyncPayload? = null

    private data class PendingUserSyncPayload(
        val name: String,
        val email: String,
        val photoUrl: String,
        val level: Int,
        val xp: Long,
        val streak: Int
    )

    init {
        startObservingAuthAndLeaderboard()
    }

    private fun ensureFirebaseApp(): FirebaseApp? = runCatching {
        FirebaseApp.getApps(appCtx).firstOrNull()
            ?: FirebaseApp.initializeApp(appCtx)
            ?: FirebaseOptions.fromResource(appCtx)?.let { opts ->
                FirebaseApp.initializeApp(appCtx, opts)
            }
    }.getOrNull()

    private fun getDatabase(): FirebaseDatabase? {
        databaseInstance?.let { return it }
        if (ensureFirebaseApp() == null) return null
        return runCatching {
            FirebaseDatabase.getInstance(RTDB_URL).also { db ->
                databaseInstance = db
            }
        }.onFailure { err ->
            Log.w(TAG, "FirebaseDatabase initialization skipped: ${err.message}")
        }.getOrNull()
    }

    private fun getAuth(): FirebaseAuth? {
        if (ensureFirebaseApp() == null) return null
        return runCatching { FirebaseAuth.getInstance() }.getOrNull()
    }

    fun startObservingAuthAndLeaderboard() {
        val auth = getAuth() ?: return
        if (authListener == null) {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                val user = firebaseAuth.currentUser?.takeIf { !it.isAnonymous }
                val uid = user?.uid
                _currentUid.value = uid
                _isAuthenticated.value = uid != null
                if (uid != null) {
                    attachPresenceForUser(uid)
                    attachLeaderboardListener()
                    latestPendingUserStats?.let { pending ->
                        syncCurrentUserStats(
                            displayName = pending.name,
                            email = pending.email,
                            photoUrl = pending.photoUrl,
                            level = pending.level,
                            xp = pending.xp,
                            streak = pending.streak
                        )
                    }
                } else {
                    detachPresenceListener()
                    lastSyncedSignature = null
                    lastSyncedRankForUid = null
                }
            }
            authListener = listener
            runCatching { auth.addAuthStateListener(listener) }
        }
        val initialUser = auth.currentUser?.takeIf { !it.isAnonymous }
        _currentUid.value = initialUser?.uid
        _isAuthenticated.value = initialUser != null
        attachLeaderboardListener()
        if (initialUser != null) {
            attachPresenceForUser(initialUser.uid)
        }
    }

    private fun attachLeaderboardListener() {
        val db = getDatabase() ?: return
        if (leaderboardListener != null) return

        val ref = db.getReference(NODE_LEADERBOARD)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val parsed = ArrayList<ParsedRtdbPlayer>()
                for (child in snapshot.children) {
                    val uid = child.key?.trim().orEmpty()
                    if (uid.isBlank()) continue
                    val rawName = child.child("name").getValue(String::class.java).orEmpty()
                    val cleanName = ChampionsLeaderboardMath.sanitizePlayerDisplayName(rawName)
                    val photoUrl = child.child("photoUrl").getValue(String::class.java).orEmpty().trim()
                    val xp = readLong(child.child("xp")).coerceAtLeast(0L)
                    val storedLevel = readInt(child.child("level")).coerceAtLeast(1)
                    val level = maxOf(storedLevel, ChampionsLeaderboardMath.computeArenaLevel(xp))
                    val streak = readInt(child.child("streak")).coerceAtLeast(1)
                    val isOnline = child.child("isOnline").getValue(Boolean::class.java) ?: false
                    val lastActive = readLong(child.child("lastActive")).coerceAtLeast(0L)
                    val storedRank = readInt(child.child("rank")).coerceAtLeast(0)

                    parsed.add(
                        ParsedRtdbPlayer(
                            uid = uid,
                            name = cleanName,
                            photoUrl = photoUrl,
                            xp = xp,
                            level = level,
                            streak = streak,
                            isOnline = isOnline,
                            lastActive = lastActive,
                            storedRank = storedRank
                        )
                    )
                }

                val sorted = parsed.sortedWith(
                    compareByDescending<ParsedRtdbPlayer> { it.xp }
                        .thenByDescending { it.streak }
                        .thenByDescending { it.level }
                        .thenBy { it.name.lowercase() }
                        .thenBy { it.uid }
                )

                val activeUid = _currentUid.value
                val entries = sorted.mapIndexed { idx, player ->
                    val liveRank = idx + 1
                    if (activeUid != null && player.uid == activeUid && player.storedRank != liveRank) {
                        updateLiveRankInFirebase(db, activeUid, liveRank)
                    }
                    LeaderboardEntry(
                        rank = liveRank,
                        name = player.name,
                        initials = ChampionsLeaderboardMath.computeInitials(player.name),
                        regionBadge = "GLOBAL",
                        avatarColorIndex = abs(player.uid.hashCode()) % 8,
                        streakDays = player.streak,
                        score = player.xp,
                        leagueTier = LeagueTier.fromRank(liveRank),
                        isCurrentUser = activeUid != null && player.uid == activeUid,
                        photoUri = player.photoUrl,
                        portraitIndex = null,
                        isFemale = false,
                        level = player.level,
                        xp = player.xp,
                        isOnline = player.isOnline,
                        lastActiveMillis = player.lastActive,
                        uid = player.uid
                    )
                }
                _livePlayers.value = entries
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Leaderboard listener cancelled: ${error.message}")
            }
        }
        leaderboardRef = ref
        leaderboardListener = listener
        runCatching { ref.addValueEventListener(listener) }
    }

    private fun attachPresenceForUser(uid: String) {
        if (activePresenceUid == uid && connectedListener != null) return
        detachPresenceListener()
        val db = getDatabase() ?: return
        val infoRef = db.getReference(".info/connected")
        val userRef = db.getReference(NODE_USERS).child(uid)
        val lbRef = db.getReference(NODE_LEADERBOARD).child(uid)

        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val connected = snapshot.getValue(Boolean::class.java) ?: false
                if (!connected) return
                runCatching {
                    userRef.child("isOnline").onDisconnect().setValue(false)
                    userRef.child("lastActive").onDisconnect().setValue(ServerValue.TIMESTAMP)
                    lbRef.child("isOnline").onDisconnect().setValue(false)
                    lbRef.child("lastActive").onDisconnect().setValue(ServerValue.TIMESTAMP)

                    val onlineUpdate = mapOf<String, Any>(
                        "isOnline" to true,
                        "lastActive" to ServerValue.TIMESTAMP
                    )
                    userRef.updateChildren(onlineUpdate)
                    lbRef.updateChildren(onlineUpdate)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Presence listener cancelled: ${error.message}")
            }
        }
        activePresenceUid = uid
        connectedRef = infoRef
        connectedListener = listener
        runCatching { infoRef.addValueEventListener(listener) }
    }

    private fun detachPresenceListener() {
        val listener = connectedListener
        val ref = connectedRef
        if (listener != null && ref != null) {
            runCatching { ref.removeEventListener(listener) }
        }
        connectedListener = null
        connectedRef = null
        activePresenceUid = null
    }

    fun syncCurrentUserStats(
        displayName: String,
        email: String,
        photoUrl: String,
        level: Int,
        xp: Long,
        streak: Int
    ) {
        val authUser = getAuth()?.currentUser?.takeIf { !it.isAnonymous } ?: return
        val db = getDatabase() ?: return
        val uid = authUser.uid

        val resolvedName = resolveDisplayName(authUser, displayName)
        val resolvedEmail = authUser.email?.trim()?.takeIf { it.isNotBlank() } ?: email.trim()
        val resolvedPhoto = resolvePhotoUrl(authUser, photoUrl)
        val safeXp = xp.coerceAtLeast(0L)
        val safeLevel = level.coerceAtLeast(ChampionsLeaderboardMath.computeArenaLevel(safeXp))
        val safeStreak = streak.coerceAtLeast(1)

        latestPendingUserStats = PendingUserSyncPayload(
            name = resolvedName,
            email = resolvedEmail,
            photoUrl = resolvedPhoto,
            level = safeLevel,
            xp = safeXp,
            streak = safeStreak
        )

        val projectedRank = computeProjectedRank(
            uid = uid,
            name = resolvedName,
            xp = safeXp,
            streak = safeStreak,
            level = safeLevel
        )

        val signature = "$uid|$resolvedName|$resolvedEmail|$resolvedPhoto|$projectedRank|$safeLevel|$safeXp|$safeStreak"
        if (lastSyncedSignature == signature) return
        lastSyncedSignature = signature

        val privateUserMap = mapOf<String, Any>(
            "name" to resolvedName,
            "email" to resolvedEmail,
            "photoUrl" to resolvedPhoto,
            "rank" to projectedRank,
            "level" to safeLevel,
            "xp" to safeXp,
            "streak" to safeStreak,
            "isOnline" to true,
            "lastActive" to ServerValue.TIMESTAMP
        )

        // Public leaderboard node NEVER contains email
        val publicLeaderboardMap = mapOf<String, Any>(
            "name" to resolvedName,
            "photoUrl" to resolvedPhoto,
            "rank" to projectedRank,
            "level" to safeLevel,
            "xp" to safeXp,
            "streak" to safeStreak,
            "isOnline" to true,
            "lastActive" to ServerValue.TIMESTAMP
        )

        runCatching {
            db.getReference(NODE_USERS).child(uid).updateChildren(privateUserMap)
            db.getReference(NODE_LEADERBOARD).child(uid).updateChildren(publicLeaderboardMap)
        }.onFailure { err ->
            Log.w(TAG, "Failed syncing live user stats: ${err.message}")
        }
    }

    private fun computeProjectedRank(
        uid: String,
        name: String,
        xp: Long,
        streak: Int,
        level: Int
    ): Int {
        val current = _livePlayers.value
        if (current.isEmpty()) return 1
        var aheadCount = 0
        for (other in current) {
            if (other.uid == uid) continue
            val isAhead = when {
                other.xp != xp -> other.xp > xp
                other.streakDays != streak -> other.streakDays > streak
                other.level != level -> other.level > level
                else -> other.name.lowercase() < name.lowercase()
            }
            if (isAhead) aheadCount += 1
        }
        return aheadCount + 1
    }

    private fun updateLiveRankInFirebase(db: FirebaseDatabase, uid: String, liveRank: Int) {
        if (lastSyncedRankForUid == uid to liveRank) return
        lastSyncedRankForUid = uid to liveRank
        val rankPatch = mapOf<String, Any>(
            "rank" to liveRank
        )
        runCatching {
            db.getReference(NODE_USERS).child(uid).updateChildren(rankPatch)
            db.getReference(NODE_LEADERBOARD).child(uid).updateChildren(rankPatch)
        }
    }

    suspend fun clearPresenceOnSignOut() {
        val uid = _currentUid.value ?: getAuth()?.currentUser?.uid
        val db = getDatabase()
        detachPresenceListener()
        lastSyncedSignature = null
        lastSyncedRankForUid = null
        latestPendingUserStats = null

        if (uid.isNullOrBlank() || db == null) return

        withContext(NonCancellable) {
            withTimeoutOrNull(750L) {
                suspendCancellableCoroutine { cont ->
                    val offlinePatch = mapOf<String, Any>(
                        "isOnline" to false,
                        "lastActive" to ServerValue.TIMESTAMP
                    )
                    runCatching {
                        db.getReference(NODE_USERS).child(uid).updateChildren(offlinePatch)
                        db.getReference(NODE_LEADERBOARD).child(uid)
                            .updateChildren(offlinePatch)
                            .addOnCompleteListener {
                                if (cont.isActive) cont.resume(Unit)
                            }
                    }.onFailure {
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        }
    }

    suspend fun deleteUserNodes(uidOverride: String? = null) {
        val uid = uidOverride ?: _currentUid.value ?: getAuth()?.currentUser?.uid
        val db = getDatabase()
        detachPresenceListener()
        lastSyncedSignature = null
        lastSyncedRankForUid = null
        latestPendingUserStats = null

        if (uid.isNullOrBlank() || db == null) return

        withContext(NonCancellable) {
            withTimeoutOrNull(1200L) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        db.getReference(NODE_USERS).child(uid).removeValue()
                        db.getReference(NODE_LEADERBOARD).child(uid)
                            .removeValue()
                            .addOnCompleteListener {
                                if (cont.isActive) cont.resume(Unit)
                            }
                    }.onFailure {
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        }
    }

    fun release() {
        detachPresenceListener()
        val lbListener = leaderboardListener
        val lbRef = leaderboardRef
        if (lbListener != null && lbRef != null) {
            runCatching { lbRef.removeEventListener(lbListener) }
        }
        leaderboardListener = null
        leaderboardRef = null
        val listener = authListener
        if (listener != null) {
            runCatching { getAuth()?.removeAuthStateListener(listener) }
        }
        authListener = null
    }

    private fun resolveDisplayName(user: FirebaseUser, fallbackName: String): String {
        val candidate = user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: fallbackName.trim().takeIf { it.isNotBlank() && it != "Koshvanta Explorer" }
            ?: user.email?.substringBefore("@")?.trim().orEmpty()
        return ChampionsLeaderboardMath.sanitizePlayerDisplayName(candidate)
    }

    private fun resolvePhotoUrl(user: FirebaseUser, fallbackPhoto: String): String {
        val raw = user.photoUrl?.toString()?.trim()?.takeIf { it.isNotBlank() }
            ?: user.providerData.firstNotNullOfOrNull { info ->
                info.photoUrl?.toString()?.trim()?.takeIf { it.isNotBlank() }
            }
            ?: fallbackPhoto.trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: ""
        return raw.replace("=s96-c", "=s256-c").replace("/s96-c/", "/s256-c/")
    }

    private fun readLong(snapshot: DataSnapshot): Long {
        val raw = snapshot.value ?: return 0L
        return when (raw) {
            is Long -> raw
            is Int -> raw.toLong()
            is Double -> raw.toLong()
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull() ?: 0L
            else -> 0L
        }
    }

    private fun readInt(snapshot: DataSnapshot): Int = readLong(snapshot).toInt()

    private data class ParsedRtdbPlayer(
        val uid: String,
        val name: String,
        val photoUrl: String,
        val xp: Long,
        val level: Int,
        val streak: Int,
        val isOnline: Boolean,
        val lastActive: Long,
        val storedRank: Int
    )

    companion object {
        private const val TAG = "RealtimeLeaderboardSync"
        const val RTDB_URL = "https://kushwanta-wealth-default-rtdb.asia-southeast1.firebasedatabase.app"
        private const val NODE_USERS = "users"
        private const val NODE_LEADERBOARD = "leaderboard"
    }
}
