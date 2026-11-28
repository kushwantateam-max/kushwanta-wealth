package com.example.mindarena.ludo.data.firebase

import android.content.Context
import com.example.domain.leaderboard.RealtimeLeaderboardSyncManager
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

object RoyalLudoRtdbPaths {
    const val LUDO_PROFILES = "ludoProfiles"
    const val PLAYER_ID_REGISTRY = "playerIdRegistry"
    const val LUDO_PRESENCE = "ludoPresence"
    const val LUDO_ROOMS = "ludoRooms"
    const val LUDO_ROOM_MEMBERS = "ludoRoomMembers"
    const val LUDO_ROOM_CODE_INDEX = "ludoRoomCodeIndex"
    const val LUDO_MATCHMAKING = "ludoMatchmaking"
    const val LUDO_FRIEND_REQUESTS = "ludoFriendRequests"
    const val LUDO_FRIEND_REQUESTS_SENT = "ludoFriendRequestsSent"
    const val LUDO_FRIENDS = "ludoFriends"
    const val LUDO_ROOM_INVITATIONS = "ludoRoomInvitations"
    const val LUDO_STATISTICS = "ludoStatistics"
    const val LUDO_LEADERBOARD = "ludoLeaderboard"
    const val LUDO_PROCESSED_MATCHES = "ludoProcessedMatches"
    const val LUDO_MATCH_HISTORY = "ludoMatchHistory"
    const val LUDO_CHAT_REPORTS = "ludoChatReports"
    const val LUDO_WALLETS = "ludoWallets"
    const val LUDO_COIN_TRANSACTIONS = "ludoCoinTransactions"
    const val LUDO_OWNED_COSMETICS = "ludoOwnedCosmetics"
    const val LUDO_MATCHES = "ludoMatches"
    const val LUDO_XP_LEDGER = "ludoXpLedger"
    const val LUDO_CROWN = "ludoCrown"
    const val LUDO_ADMINS = "ludoAdmins"
    const val LUDO_ADMIN_MONITORING = "ludoAdminMonitoring"

    // Snakes & Ladders (isolated 1-100 board game paths)
    const val SL_ROOMS = "snakesLaddersRooms"
    const val SL_ROOM_MEMBERS = "snakesLaddersRoomMembers"
    const val SL_ROOM_CODE_INDEX = "snakesLaddersRoomCodeIndex"
    const val SL_MATCHMAKING = "snakesLaddersMatchmaking"
    const val SL_MATCH_HISTORY = "snakesLaddersHistory"
    const val SL_STATISTICS = "snakesLaddersStatistics"
    const val SL_PROCESSED_MATCHES = "snakesLaddersProcessedMatches"

    // Card Games (Go Fish, Crazy Eights, Memory Match isolated paths)
    const val CARD_ROOMS = "cardGamesRooms"
    const val CARD_ROOM_MEMBERS = "cardGamesRoomMembers"
    const val CARD_ROOM_CODE_INDEX = "cardGamesRoomCodeIndex"
    const val CARD_MATCHMAKING = "cardGamesMatchmaking"
    const val CARD_TABLES = "cardGamesTables"
    const val CARD_PRIVATE_HANDS = "cardGamesPrivateHands"
    const val CARD_DECKS = "cardGamesDecks"
    const val CARD_MATCH_HISTORY = "cardGamesHistory"
    const val CARD_STATISTICS = "cardGamesStatistics"
    const val CARD_PROCESSED_MATCHES = "cardGamesProcessedMatches"

    // Friends, Direct Messaging, Notifications, Privacy & Live Spectator System
    const val SOCIAL_ROOT = "social"
    const val SOCIAL_CONVERSATIONS = "social/conversations"
    const val SOCIAL_USER_CONVERSATIONS = "social/userConversations"
    const val SOCIAL_MESSAGES = "social/messages"
    const val SOCIAL_TYPING = "social/typing"
    const val SOCIAL_UNREAD = "social/unread"
    const val SOCIAL_NOTIFICATIONS = "social/notifications"
    const val SOCIAL_PRIVACY = "social/privacy"
    const val SOCIAL_BLOCKS = "social/blocks"
    const val SOCIAL_BLOCKED_BY = "social/blockedBy"
    const val SOCIAL_MUTES = "social/mutes"
    const val SOCIAL_REPORTS = "social/reports"
    const val SOCIAL_SPECTATOR_SETTINGS = "social/spectatorSettings"
    const val SOCIAL_SPECTATOR_SESSIONS = "social/spectatorSessions"
}

/**
 * Shared Firebase RTDB & Auth accessor bound to the existing KUSHWANTA FirebaseApp
 * and exact RTDB region URL without modifying ProfileSyncManager or creating duplicate FirebaseApps.
 */
class RoyalLudoRtdbProvider(context: Context) {

    private val appContext = context.applicationContext

    @Volatile
    private var serverTimeOffsetMillis: Long = 0L

    fun isFirebaseAvailable(): Boolean {
        return runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)
    }

    fun currentAuthenticatedUser(): FirebaseUser? {
        if (!isFirebaseAvailable()) return null
        return runCatching {
            FirebaseAuth.getInstance().currentUser?.takeIf { !it.isAnonymous }
        }.getOrNull()
    }

    fun databaseOrNull(): FirebaseDatabase? {
        if (!isFirebaseAvailable()) return null
        return runCatching {
            FirebaseDatabase.getInstance(RealtimeLeaderboardSyncManager.RTDB_URL)
        }.getOrNull()
    }

    fun rootRefOrNull(): DatabaseReference? = databaseOrNull()?.reference

    fun infoConnectedRef(): DatabaseReference? = databaseOrNull()?.getReference(".info/connected")

    fun infoServerTimeOffsetRef(): DatabaseReference? = databaseOrNull()?.getReference(".info/serverTimeOffset")

    fun updateServerTimeOffset(offsetMillis: Long) {
        serverTimeOffsetMillis = offsetMillis
    }

    fun serverAdjustedNowMillis(): Long = System.currentTimeMillis() + serverTimeOffsetMillis
}

suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { res ->
        if (cont.isActive) cont.resume(res)
    }
    addOnFailureListener { err ->
        if (cont.isActive) cont.resumeWithException(err)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}

data class RtdbTransactionOutcome(
    val committed: Boolean,
    val snapshot: DataSnapshot?,
    val error: DatabaseError? = null
)

suspend fun DatabaseReference.runTransactionSuspend(
    fireLocalEvents: Boolean = false,
    handler: (MutableData) -> Transaction.Result
): RtdbTransactionOutcome = suspendCancellableCoroutine { cont ->
    runTransaction(
        object : Transaction.Handler {
            override fun doTransaction(currentData: MutableData): Transaction.Result {
                return handler(currentData)
            }

            override fun onComplete(
                error: DatabaseError?,
                committed: Boolean,
                currentData: DataSnapshot?
            ) {
                if (cont.isActive) {
                    cont.resume(
                        RtdbTransactionOutcome(
                            committed = committed,
                            snapshot = currentData,
                            error = error
                        )
                    )
                }
            }
        },
        fireLocalEvents
    )
}
