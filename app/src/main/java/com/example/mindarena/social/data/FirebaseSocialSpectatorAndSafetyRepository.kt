package com.example.mindarena.social.data

import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardRoom
import com.example.mindarena.cardgames.domain.CardTableState
import com.example.mindarena.ludo.data.firebase.RoyalLudoRtdbPaths
import com.example.mindarena.ludo.data.firebase.awaitResult
import com.example.mindarena.ludo.data.repository.FirebaseRoyalLudoPresenceRepository
import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.model.LudoDataState
import com.example.mindarena.ludo.domain.model.LudoOperationResult
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersState
import com.example.mindarena.social.domain.LiveSpectatorState
import com.example.mindarena.social.domain.SocialBlockedUser
import com.example.mindarena.social.domain.SocialFriend
import com.example.mindarena.social.domain.SocialInvitePrivacy
import com.example.mindarena.social.domain.SocialMessagingPrivacy
import com.example.mindarena.social.domain.SocialMutedConversation
import com.example.mindarena.social.domain.SocialNotificationType
import com.example.mindarena.social.domain.SocialPrivacySettings
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.domain.SocialReportReason
import com.example.mindarena.social.domain.SocialSpectatorPrivacy
import com.example.mindarena.social.domain.SpectatableGameSuite
import com.example.mindarena.social.domain.SpectatorViewer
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
 * Handles Social Privacy, Blocking, Muting, Abuse Reporting, and Read-Only Live Spectator Mode.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseSocialSpectatorAndSafetyRepository(
    private val socialRepo: FirebaseSocialRepository,
    private val presenceRepo: FirebaseRoyalLudoPresenceRepository
) {
    private val rtdbProvider = socialRepo.rtdbProvider

    // ---- Privacy, Blocking, Muting, Reporting ----

    fun observePrivacySettings(): Flow<SocialPrivacySettings> = socialRepo.observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(SocialPrivacySettings())
        } else {
            callbackFlow {
                val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_PRIVACY).child(uid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val msgPrivacy = SocialMessagingPrivacy.entries.firstOrNull {
                            it.name == snapshot.child("messagingPrivacy").getValue(String::class.java)
                        } ?: SocialMessagingPrivacy.FRIENDS_ONLY
                        val invPrivacy = SocialInvitePrivacy.entries.firstOrNull {
                            it.name == snapshot.child("invitePrivacy").getValue(String::class.java)
                        } ?: SocialInvitePrivacy.FRIENDS_ONLY
                        val specPrivacy = SocialSpectatorPrivacy.entries.firstOrNull {
                            it.name == snapshot.child("spectatorPrivacy").getValue(String::class.java)
                        } ?: SocialSpectatorPrivacy.FRIENDS_ONLY
                        val showOnline = snapshot.child("showOnlineActivity").getValue(Boolean::class.java) ?: true
                        trySend(
                            SocialPrivacySettings(
                                messagingPrivacy = msgPrivacy,
                                invitePrivacy = invPrivacy,
                                spectatorPrivacy = specPrivacy,
                                showOnlineActivity = showOnline,
                                updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L
                            )
                        )
                    }

                    override fun onCancelled(error: DatabaseError) {
                        trySend(SocialPrivacySettings())
                    }
                }
                ref.addValueEventListener(listener)
                awaitClose { ref.removeEventListener(listener) }
            }
        }
    }

    suspend fun updatePrivacySettings(settings: SocialPrivacySettings): LudoOperationResult<Unit> {
        val uid = rtdbProvider.currentAuthenticatedUser()?.uid
            ?: return LudoOperationResult.Error("Sign in to save privacy settings.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.SOCIAL_PRIVACY}/$uid" to mapOf(
                    "uid" to uid,
                    "messagingPrivacy" to settings.messagingPrivacy.name,
                    "invitePrivacy" to settings.invitePrivacy.name,
                    "spectatorPrivacy" to settings.spectatorPrivacy.name,
                    "showOnlineActivity" to settings.showOnlineActivity,
                    "updatedAt" to ServerValue.TIMESTAMP
                ),
                "${RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SETTINGS}/$uid" to mapOf(
                    "uid" to uid,
                    "privacy" to settings.spectatorPrivacy.name,
                    "showOnlineActivity" to settings.showOnlineActivity,
                    "updatedAt" to ServerValue.TIMESTAMP
                )
            )
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to save privacy settings.")
        }
    }

    fun observeBlockedUsers(): Flow<List<SocialBlockedUser>> = socialRepo.observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(emptyList())
        } else {
            callbackFlow {
                val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_BLOCKS).child(uid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val list = snapshot.children.mapNotNull { c ->
                            val targetUid = c.child("uid").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                            SocialBlockedUser(
                                uid = targetUid,
                                displayName = c.child("displayName").getValue(String::class.java) ?: "Player",
                                playerId = c.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                                photoUrl = c.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                blockedAt = c.child("blockedAt").getValue(Long::class.java) ?: 0L
                            )
                        }.sortedByDescending { it.blockedAt }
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

    fun observeMutedConversations(): Flow<List<SocialMutedConversation>> = socialRepo.observeAuthUid().flatMapLatest { uid ->
        val db = rtdbProvider.databaseOrNull()
        if (uid.isNullOrBlank() || db == null) {
            flowOf(emptyList())
        } else {
            callbackFlow {
                val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_MUTES).child(uid)
                val listener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val list = snapshot.children.mapNotNull { c ->
                            val otherUid = c.child("otherUid").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                            SocialMutedConversation(
                                otherUid = otherUid,
                                conversationId = c.child("conversationId").getValue(String::class.java)
                                    ?: SocialPureRules.conversationId(uid, otherUid),
                                displayName = c.child("displayName").getValue(String::class.java) ?: "Friend",
                                playerId = c.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                                photoUrl = c.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                                mutedAt = c.child("mutedAt").getValue(Long::class.java) ?: 0L
                            )
                        }.sortedByDescending { it.mutedAt }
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

    suspend fun blockUser(
        targetUid: String,
        targetName: String,
        targetPlayerId: String,
        targetPhotoUrl: String?
    ): LudoOperationResult<Unit> {
        val selfUid = rtdbProvider.currentAuthenticatedUser()?.uid
            ?: return LudoOperationResult.Error("Sign in first.")
        if (SocialPureRules.isSelfAction(selfUid, targetUid)) {
            return LudoOperationResult.Error("You cannot block yourself.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.SOCIAL_BLOCKS}/$selfUid/$targetUid" to mapOf(
                    "uid" to targetUid,
                    "displayName" to targetName,
                    "playerId" to targetPlayerId,
                    "photoUrl" to (targetPhotoUrl ?: ""),
                    "blockedAt" to ServerValue.TIMESTAMP
                ),
                "${RoyalLudoRtdbPaths.SOCIAL_BLOCKED_BY}/$targetUid/$selfUid" to true
            )
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to block user.")
        }
    }

    suspend fun unblockUser(targetUid: String): LudoOperationResult<Unit> {
        val selfUid = rtdbProvider.currentAuthenticatedUser()?.uid
            ?: return LudoOperationResult.Error("Sign in first.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.SOCIAL_BLOCKS}/$selfUid/$targetUid" to null,
                "${RoyalLudoRtdbPaths.SOCIAL_BLOCKED_BY}/$targetUid/$selfUid" to null
            )
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to unblock user.")
        }
    }

    suspend fun muteConversation(friend: SocialFriend): LudoOperationResult<Unit> {
        val selfUid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return LudoOperationResult.Error("Sign in first.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val convId = SocialPureRules.conversationId(selfUid, friend.uid)
            db.getReference(RoyalLudoRtdbPaths.SOCIAL_MUTES)
                .child(selfUid)
                .child(friend.uid)
                .setValue(
                    mapOf(
                        "otherUid" to friend.uid,
                        "conversationId" to convId,
                        "displayName" to friend.displayName,
                        "playerId" to friend.playerId,
                        "photoUrl" to (friend.photoUrl ?: ""),
                        "mutedAt" to ServerValue.TIMESTAMP
                    )
                )
                .awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to mute conversation.")
        }
    }

    suspend fun unmuteConversation(otherUid: String): LudoOperationResult<Unit> {
        val selfUid = rtdbProvider.currentAuthenticatedUser()?.uid ?: return LudoOperationResult.Error("Sign in first.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            db.getReference(RoyalLudoRtdbPaths.SOCIAL_MUTES)
                .child(selfUid)
                .child(otherUid)
                .removeValue()
                .awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to unmute conversation.")
        }
    }

    suspend fun submitReport(
        reporter: LudoProfile,
        reportedUid: String,
        reportedName: String,
        reason: SocialReportReason,
        details: String,
        relatedMessageId: String? = null,
        contextType: String = "DIRECT_CHAT"
    ): LudoOperationResult<Unit> {
        val selfUid = reporter.uid ?: return LudoOperationResult.Error("Sign in to submit a report.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val reportId = UUID.randomUUID().toString()
            val payload = mapOf(
                "reportId" to reportId,
                "reporterUid" to selfUid,
                "reporterName" to reporter.displayName,
                "reportedUid" to reportedUid,
                "reportedName" to reportedName,
                "reason" to reason.name,
                "details" to details.trim().take(SocialPureRules.MAX_REPORT_DETAILS_LENGTH),
                "contextType" to contextType,
                "relatedMessageId" to (relatedMessageId ?: ""),
                "createdAt" to ServerValue.TIMESTAMP
            )
            db.getReference(RoyalLudoRtdbPaths.SOCIAL_REPORTS)
                .child(reportId)
                .setValue(payload)
                .awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to submit report.")
        }
    }

    // ---- Live Spectator Mode (Read-Only + Viewer List + Host Kick & Privacy) ----

    suspend fun joinSpectatorSession(
        viewer: LudoProfile,
        targetFriendUid: String,
        suite: SpectatableGameSuite,
        roomId: String
    ): LudoOperationResult<Unit> {
        val viewerUid = viewer.uid ?: return LudoOperationResult.Error("Sign in to spectate matches.")
        if (!suite.supportsSpectator) {
            return LudoOperationResult.Error("Spectating is disabled for ${suite.title} to keep hidden card positions private.")
        }
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase database unavailable.")
        return try {
            val blocked = socialRepo.isBlockedEitherWay(viewerUid, targetFriendUid)
            if (blocked) return LudoOperationResult.Error("Spectating blocked between these accounts.")

            val kickedSnap = db.getReference(RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS)
                .child(suite.suiteKey).child(roomId).child("kicked").child(viewerUid).get().awaitResult()
            if (kickedSnap.getValue(Boolean::class.java) == true) {
                return LudoOperationResult.Error("You were removed from spectating this match.")
            }

            // Verify match is genuinely active & non-MemoryMatch & privacy permits
            val participantUids: List<String>
            val hostUid: String
            val matchIsLive: Boolean
            when (suite) {
                SpectatableGameSuite.ROYAL_LUDO -> {
                    val roomSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOMS).child(roomId).get().awaitResult()
                    val membersSnap = db.getReference(RoyalLudoRtdbPaths.LUDO_ROOM_MEMBERS).child(roomId).get().awaitResult()
                    val status = roomSnap.child("status").getValue(String::class.java).orEmpty()
                    val gsStatus = roomSnap.child("gameState").child("status").getValue(String::class.java).orEmpty()
                    matchIsLive = status == "IN_PROGRESS" && (gsStatus.isBlank() || gsStatus == "IN_PROGRESS")
                    hostUid = roomSnap.child("hostUid").getValue(String::class.java) ?: targetFriendUid
                    participantUids = membersSnap.children.mapNotNull { it.key }
                }
                SpectatableGameSuite.SNAKES_LADDERS -> {
                    val roomSnap = db.getReference(RoyalLudoRtdbPaths.SL_ROOMS).child(roomId).get().awaitResult()
                    val membersSnap = db.getReference(RoyalLudoRtdbPaths.SL_ROOM_MEMBERS).child(roomId).get().awaitResult()
                    val status = roomSnap.child("status").getValue(String::class.java).orEmpty()
                    val gsStatus = roomSnap.child("gameState").child("status").getValue(String::class.java).orEmpty()
                    matchIsLive = status == "ACTIVE" && (gsStatus.isBlank() || gsStatus == "ACTIVE")
                    hostUid = roomSnap.child("hostUid").getValue(String::class.java) ?: targetFriendUid
                    participantUids = membersSnap.children.mapNotNull { it.key }
                }
                SpectatableGameSuite.GO_FISH,
                SpectatableGameSuite.CRAZY_EIGHT -> {
                    val roomSnap = db.getReference(RoyalLudoRtdbPaths.CARD_ROOMS).child(roomId).get().awaitResult()
                    val membersSnap = db.getReference(RoyalLudoRtdbPaths.CARD_ROOM_MEMBERS).child(roomId).get().awaitResult()
                    val status = roomSnap.child("status").getValue(String::class.java).orEmpty()
                    val gameType = roomSnap.child("gameType").getValue(String::class.java).orEmpty()
                    matchIsLive = status == "ACTIVE" && gameType != CardGameType.MEMORY_MATCH.name
                    hostUid = roomSnap.child("hostUid").getValue(String::class.java) ?: targetFriendUid
                    participantUids = membersSnap.children.mapNotNull { it.key }
                }
                SpectatableGameSuite.MEMORY_MATCH -> {
                    return LudoOperationResult.Error("Memory Match hides hidden card positions; spectating disabled.")
                }
            }

            if (!matchIsLive) {
                return LudoOperationResult.Error("This match is not live right now (waiting or already ended).")
            }
            if (viewerUid in participantUids) {
                return LudoOperationResult.Error("You are already a seated player in this match.")
            }

            val hostSpecPrivacyStr = db.getReference(RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SETTINGS)
                .child(hostUid).child("privacy").get().awaitResult().getValue(String::class.java)
            val sessionPrivacyStr = db.getReference(RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS)
                .child(suite.suiteKey).child(roomId).child("privacy").get().awaitResult().getValue(String::class.java)
            val effectivePrivacy = SocialSpectatorPrivacy.entries.firstOrNull {
                it.name == (sessionPrivacyStr ?: hostSpecPrivacyStr)
            } ?: SocialSpectatorPrivacy.FRIENDS_ONLY

            val areFriendsWithTarget = db.getReference(RoyalLudoRtdbPaths.LUDO_FRIENDS)
                .child(viewerUid).child(targetFriendUid).get().awaitResult().exists()

            if (effectivePrivacy == SocialSpectatorPrivacy.DISABLED) {
                return LudoOperationResult.Error("Spectators are disabled for this match.")
            }
            if (effectivePrivacy == SocialSpectatorPrivacy.FRIENDS_ONLY && !areFriendsWithTarget) {
                return LudoOperationResult.Error("This match is set to Friends Only spectating.")
            }

            val sessionViewerRef = db.getReference(RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS)
                .child(suite.suiteKey).child(roomId).child("viewers").child(viewerUid)
            sessionViewerRef.onDisconnect().removeValue()

            val viewerPayload = mapOf(
                "uid" to viewerUid,
                "displayName" to viewer.displayName,
                "photoUrl" to (viewer.photoUrl ?: ""),
                "playerId" to (viewer.playerId.rawCode ?: "KSH-000000"),
                "joinedAt" to ServerValue.TIMESTAMP
            )
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS}/${suite.suiteKey}/$roomId/viewers/$viewerUid" to viewerPayload,
                "${RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS}/${suite.suiteKey}/$roomId/privacy" to effectivePrivacy.name
            )
            participantUids.forEach { pUid ->
                if (pUid != viewerUid) {
                    val notifId = "spec_join_${roomId}_$viewerUid"
                    updates["${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/$pUid/$notifId"] = socialRepo.buildNotificationPayload(
                        notificationId = notifId,
                        type = SocialNotificationType.SPECTATOR_JOINED,
                        actorUid = viewerUid,
                        actorName = viewer.displayName,
                        actorPlayerId = viewer.playerId.rawCode ?: "KSH-000000",
                        title = "Spectator Joined",
                        body = "${viewer.displayName} is now watching your ${suite.title} match.",
                        relatedId = roomId,
                        extraSuite = suite.suiteKey
                    )
                }
            }
            db.reference.updateChildren(updates).awaitResult()
            presenceRepo.updateSpectatingActivity(roomId, "Spectating ${suite.title}")
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Unable to join spectator view.")
        }
    }

    suspend fun leaveSpectatorSession(
        viewer: LudoProfile?,
        suite: SpectatableGameSuite,
        roomId: String,
        participantUids: List<String> = emptyList()
    ) {
        val viewerUid = viewer?.uid ?: rtdbProvider.currentAuthenticatedUser()?.uid ?: return
        val db = rtdbProvider.databaseOrNull() ?: return
        val updates = hashMapOf<String, Any?>(
            "${RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS}/${suite.suiteKey}/$roomId/viewers/$viewerUid" to null
        )
        if (viewer != null) {
            participantUids.forEach { pUid ->
                if (pUid != viewerUid) {
                    val notifId = "spec_left_${roomId}_$viewerUid"
                    updates["${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/$pUid/$notifId"] = socialRepo.buildNotificationPayload(
                        notificationId = notifId,
                        type = SocialNotificationType.SPECTATOR_LEFT,
                        actorUid = viewerUid,
                        actorName = viewer.displayName,
                        actorPlayerId = viewer.playerId.rawCode ?: "KSH-000000",
                        title = "Spectator Left",
                        body = "${viewer.displayName} stopped watching your ${suite.title} match.",
                        relatedId = roomId,
                        extraSuite = suite.suiteKey
                    )
                }
            }
        }
        runCatching { db.reference.updateChildren(updates).awaitResult() }
        presenceRepo.updateSpectatingActivity(null, null)
    }

    fun observeActiveMatchViewers(suite: SpectatableGameSuite, roomId: String): Flow<List<SpectatorViewer>> {
        val db = rtdbProvider.databaseOrNull()
        if (roomId.isBlank() || db == null) return flowOf(emptyList())
        return callbackFlow {
            val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS)
                .child(suite.suiteKey).child(roomId).child("viewers")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val list = snapshot.children.mapNotNull { c ->
                        val uid = c.child("uid").getValue(String::class.java) ?: c.key ?: return@mapNotNull null
                        SpectatorViewer(
                            uid = uid,
                            displayName = c.child("displayName").getValue(String::class.java) ?: "Spectator",
                            photoUrl = c.child("photoUrl").getValue(String::class.java)?.takeIf { it.isNotBlank() },
                            playerId = c.child("playerId").getValue(String::class.java) ?: "KSH-000000",
                            joinedAt = c.child("joinedAt").getValue(Long::class.java) ?: 0L
                        )
                    }.sortedBy { it.joinedAt }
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

    fun observeSpectatorSessionState(
        suite: SpectatableGameSuite,
        roomId: String,
        targetFriendUid: String,
        selfUid: String
    ): Flow<LiveSpectatorState> {
        val db = rtdbProvider.databaseOrNull()
            ?: return flowOf(
                LiveSpectatorState(
                    suite = suite,
                    roomId = roomId,
                    targetFriendUid = targetFriendUid,
                    isLoading = false,
                    isActive = false,
                    terminationMessage = "Firebase unavailable."
                )
            )

        val viewersFlow = observeActiveMatchViewers(suite, roomId)
        val kickedFlow = callbackFlow<Boolean> {
            val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS)
                .child(suite.suiteKey).child(roomId).child("kicked").child(selfUid)
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    trySend(snapshot.getValue(Boolean::class.java) == true)
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(false)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }
        val sessionPrivacyFlow = callbackFlow<SocialSpectatorPrivacy> {
            val ref = db.getReference(RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS)
                .child(suite.suiteKey).child(roomId).child("privacy")
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val raw = snapshot.getValue(String::class.java)
                    trySend(
                        SocialSpectatorPrivacy.entries.firstOrNull { it.name == raw }
                            ?: SocialSpectatorPrivacy.FRIENDS_ONLY
                    )
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(SocialSpectatorPrivacy.FRIENDS_ONLY)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }

        return when (suite) {
            SpectatableGameSuite.ROYAL_LUDO -> {
                combine(
                    socialRepo.ludoRoomRepo.observeRoom(roomId),
                    socialRepo.ludoRoomRepo.observeGameState(roomId),
                    viewersFlow,
                    kickedFlow,
                    sessionPrivacyFlow
                ) { roomState, engineState, viewers, kicked, privacy ->
                    val room = (roomState as? LudoDataState.Ready)?.data
                    val engine = (engineState as? LudoDataState.Ready)?.data
                    val live = SocialPureRules.isLudoMatchLive(room, engine)
                    val term = resolveTerminationReason(kicked, privacy, live, room == null)
                    LiveSpectatorState(
                        suite = suite,
                        roomId = roomId,
                        roomCode = room?.roomCode.orEmpty(),
                        hostUid = room?.hostUid.orEmpty(),
                        targetFriendUid = targetFriendUid,
                        gameTitle = room?.let { "Royal Ludo • ${it.gameMode.title}" } ?: suite.title,
                        isLoading = roomState is LudoDataState.Loading,
                        isActive = term == null,
                        terminationMessage = term,
                        spectatorPrivacy = privacy,
                        viewers = viewers,
                        ludoRoom = room,
                        ludoEngine = engine
                    )
                }
            }
            SpectatableGameSuite.SNAKES_LADDERS -> {
                combine(
                    socialRepo.slRepo.observeRoom(roomId),
                    socialRepo.slRepo.observeGameState(roomId),
                    viewersFlow,
                    kickedFlow,
                    sessionPrivacyFlow
                ) { roomState, gsState, viewers, kicked, privacy ->
                    val room = (roomState as? LudoDataState.Ready)?.data
                    val gs = (gsState as? LudoDataState.Ready)?.data
                    val live = SocialPureRules.isSnakesLaddersLive(room, gs)
                    val term = resolveTerminationReason(kicked, privacy, live, room == null)
                    LiveSpectatorState(
                        suite = suite,
                        roomId = roomId,
                        roomCode = room?.roomCode.orEmpty(),
                        hostUid = room?.hostUid.orEmpty(),
                        targetFriendUid = targetFriendUid,
                        gameTitle = room?.let { "Snakes & Ladders • ${it.finishRule.title}" } ?: suite.title,
                        isLoading = roomState is LudoDataState.Loading,
                        isActive = term == null,
                        terminationMessage = term,
                        spectatorPrivacy = privacy,
                        viewers = viewers,
                        slRoom = room,
                        slState = gs
                    )
                }
            }
            SpectatableGameSuite.GO_FISH,
            SpectatableGameSuite.CRAZY_EIGHT -> {
                combine(
                    socialRepo.cardRepo.observeRoom(roomId),
                    socialRepo.cardRepo.observeTableState(roomId),
                    viewersFlow,
                    kickedFlow,
                    sessionPrivacyFlow
                ) { roomState, tableState, viewers, kicked, privacy ->
                    val room = (roomState as? LudoDataState.Ready)?.data
                    val table = (tableState as? LudoDataState.Ready)?.data
                    val live = SocialPureRules.isCardGameSpectatableAndLive(room, table)
                    val term = resolveTerminationReason(kicked, privacy, live, room == null)
                    LiveSpectatorState(
                        suite = suite,
                        roomId = roomId,
                        roomCode = room?.roomCode.orEmpty(),
                        hostUid = room?.hostUid.orEmpty(),
                        targetFriendUid = targetFriendUid,
                        gameTitle = room?.gameType?.title ?: suite.title,
                        isLoading = roomState is LudoDataState.Loading,
                        isActive = term == null,
                        terminationMessage = term,
                        spectatorPrivacy = privacy,
                        viewers = viewers,
                        cardRoom = room,
                        cardTable = table
                    )
                }
            }
            SpectatableGameSuite.MEMORY_MATCH -> flowOf(
                LiveSpectatorState(
                    suite = suite,
                    roomId = roomId,
                    targetFriendUid = targetFriendUid,
                    isLoading = false,
                    isActive = false,
                    terminationMessage = "Spectating is disabled for Memory Match to keep hidden cards private."
                )
            )
        }
    }

    private fun resolveTerminationReason(
        kicked: Boolean,
        privacy: SocialSpectatorPrivacy,
        isLive: Boolean,
        roomMissing: Boolean
    ): String? = when {
        kicked -> "You were removed from spectating this match."
        privacy == SocialSpectatorPrivacy.DISABLED -> "The host disabled spectators for this match."
        roomMissing -> "This match room has closed."
        !isLive -> "This match has finished."
        else -> null
    }

    suspend fun removeViewerFromMatch(
        actor: LudoProfile,
        suite: SpectatableGameSuite,
        roomId: String,
        viewerUid: String
    ): LudoOperationResult<Unit> {
        val actorUid = actor.uid ?: return LudoOperationResult.Error("Sign in required.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val notifId = "spec_kick_${roomId}_$viewerUid"
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS}/${suite.suiteKey}/$roomId/kicked/$viewerUid" to true,
                "${RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS}/${suite.suiteKey}/$roomId/viewers/$viewerUid" to null,
                "${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/$viewerUid/$notifId" to socialRepo.buildNotificationPayload(
                    notificationId = notifId,
                    type = SocialNotificationType.SPECTATOR_PERMISSION_CHANGED,
                    actorUid = actorUid,
                    actorName = actor.displayName,
                    actorPlayerId = actor.playerId.rawCode ?: "KSH-000000",
                    title = "Spectator Session Ended",
                    body = "${actor.displayName} removed you from spectating ${suite.title}.",
                    relatedId = roomId
                )
            )
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to remove viewer.")
        }
    }

    suspend fun updateMatchSpectatorPrivacy(
        actor: LudoProfile,
        suite: SpectatableGameSuite,
        roomId: String,
        privacy: SocialSpectatorPrivacy,
        activeViewers: List<SpectatorViewer>
    ): LudoOperationResult<Unit> {
        val actorUid = actor.uid ?: return LudoOperationResult.Error("Sign in required.")
        val db = rtdbProvider.databaseOrNull() ?: return LudoOperationResult.Error("Firebase unavailable.")
        return try {
            val updates = hashMapOf<String, Any?>(
                "${RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SESSIONS}/${suite.suiteKey}/$roomId/privacy" to privacy.name,
                "${RoyalLudoRtdbPaths.SOCIAL_SPECTATOR_SETTINGS}/$actorUid/privacy" to privacy.name,
                "${RoyalLudoRtdbPaths.SOCIAL_PRIVACY}/$actorUid/spectatorPrivacy" to privacy.name
            )
            activeViewers.forEach { v ->
                if (v.uid != actorUid) {
                    val notifId = "spec_perm_${roomId}_${v.uid}"
                    updates["${RoyalLudoRtdbPaths.SOCIAL_NOTIFICATIONS}/${v.uid}/$notifId"] = socialRepo.buildNotificationPayload(
                        notificationId = notifId,
                        type = SocialNotificationType.SPECTATOR_PERMISSION_CHANGED,
                        actorUid = actorUid,
                        actorName = actor.displayName,
                        actorPlayerId = actor.playerId.rawCode ?: "KSH-000000",
                        title = "Spectator Settings Changed",
                        body = "${actor.displayName} set ${suite.title} spectators to ${privacy.label}.",
                        relatedId = roomId
                    )
                }
            }
            db.reference.updateChildren(updates).awaitResult()
            LudoOperationResult.Success(Unit)
        } catch (e: Exception) {
            LudoOperationResult.Error(e.message ?: "Failed to update spectator settings.")
        }
    }
}
