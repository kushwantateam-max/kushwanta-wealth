package com.example.mindarena.social.domain

import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardRoom
import com.example.mindarena.cardgames.domain.CardRoomStatus
import com.example.mindarena.cardgames.domain.CardTableState
import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.engine.LudoEngineStatus
import com.example.mindarena.ludo.domain.model.LudoFriendRequestStatus
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoPlayerId
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomStatus
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomStatus
import com.example.mindarena.snakesladders.domain.SnakesLaddersState
import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class SocialPresenceActivity(val label: String) {
    ONLINE("Online"),
    OFFLINE("Offline"),
    IN_GAME("In Game"),
    SPECTATING("Spectating")
}

data class SocialPresenceInfo(
    val isOnline: Boolean = false,
    val activityStatus: SocialPresenceActivity = SocialPresenceActivity.OFFLINE,
    val lastSeenAt: Long = 0L,
    val currentRoomId: String = "",
    val currentGameSuite: String = "",
    val currentGameLabel: String = "",
    val currentSpectatingMatchId: String = ""
)

data class SocialUserSummary(
    val uid: String,
    val playerId: String,
    val displayName: String,
    val photoUrl: String? = null,
    val arenaLevel: Int = 1,
    val presence: SocialPresenceInfo = SocialPresenceInfo()
)

data class SocialFriend(
    val uid: String,
    val playerId: String,
    val displayName: String,
    val photoUrl: String? = null,
    val arenaLevel: Int = 1,
    val addedAt: Long = 0L,
    val presence: SocialPresenceInfo = SocialPresenceInfo(),
    val canSpectate: Boolean = false,
    val spectateReason: String? = null,
    val isMuted: Boolean = false,
    val isBlocked: Boolean = false,
    val unreadMessageCount: Int = 0
)

data class SocialFriendRequest(
    val requestId: String,
    val senderUid: String,
    val senderName: String,
    val senderPhotoUrl: String? = null,
    val senderPlayerId: String,
    val senderArenaLevel: Int = 1,
    val receiverUid: String,
    val receiverName: String = "",
    val receiverPhotoUrl: String? = null,
    val receiverPlayerId: String = "",
    val status: LudoFriendRequestStatus = LudoFriendRequestStatus.PENDING,
    val createdAt: Long = 0L
)

enum class SocialDeliveryStatus(val label: String) {
    SENDING("Sending"),
    SENT("Sent"),
    DELIVERED("Delivered"),
    READ("Read"),
    FAILED("Failed")
}

data class SocialDirectMessage(
    val messageId: String,
    val clientTempId: String = messageId,
    val conversationId: String,
    val senderUid: String,
    val receiverUid: String,
    val text: String,
    val createdAt: Long,
    val deliveredAt: Long = 0L,
    val readAt: Long = 0L,
    val status: SocialDeliveryStatus = SocialDeliveryStatus.SENT,
    val errorMessage: String? = null
)

data class SocialConversationSummary(
    val conversationId: String,
    val otherUid: String,
    val otherName: String,
    val otherPlayerId: String,
    val otherPhotoUrl: String? = null,
    val lastMessageText: String = "",
    val lastMessageSenderUid: String = "",
    val lastMessageAt: Long = 0L,
    val unreadCount: Int = 0,
    val isMuted: Boolean = false,
    val isBlocked: Boolean = false,
    val isOtherTyping: Boolean = false,
    val presence: SocialPresenceInfo = SocialPresenceInfo()
)

enum class SocialNotificationType(val title: String) {
    FRIEND_REQUEST_RECEIVED("Friend Request"),
    FRIEND_REQUEST_ACCEPTED("Friend Request Accepted"),
    NEW_DIRECT_MESSAGE("Direct Message"),
    PLAY_INVITATION_RECEIVED("Match Invitation"),
    PLAY_INVITATION_RESPONSE("Invitation Update"),
    SPECTATOR_JOINED("Spectator Joined"),
    SPECTATOR_LEFT("Spectator Left"),
    SPECTATOR_PERMISSION_CHANGED("Spectator Access Updated")
}

data class SocialNotification(
    val notificationId: String,
    val type: SocialNotificationType,
    val actorUid: String = "",
    val actorName: String = "",
    val actorPlayerId: String = "",
    val title: String,
    val body: String,
    val relatedId: String = "",
    val extraSuite: String = "",
    val extraRoomCode: String = "",
    val isRead: Boolean = false,
    val createdAt: Long = 0L,
    val expiresAt: Long = 0L
)

enum class SocialMessagingPrivacy(val label: String, val subtitle: String) {
    FRIENDS_ONLY("Friends Only", "Only accepted friends can message you"),
    DISABLED("Disable Direct Messages", "Block all incoming direct messages")
}

enum class SocialInvitePrivacy(val label: String, val subtitle: String) {
    FRIENDS_ONLY("Friends Only", "Receive play invites from accepted friends"),
    DO_NOT_DISTURB("No Invitations", "Automatically block new play invitations")
}

enum class SocialSpectatorPrivacy(val label: String, val subtitle: String) {
    FRIENDS_ONLY("Friends Only", "Only accepted friends can spectate your live matches"),
    ALL_PLAYERS("Enable Spectators", "Any authenticated Kushwanta player with match access may spectate"),
    DISABLED("Disable Spectators", "No one can spectate your live matches")
}

data class SocialPrivacySettings(
    val messagingPrivacy: SocialMessagingPrivacy = SocialMessagingPrivacy.FRIENDS_ONLY,
    val invitePrivacy: SocialInvitePrivacy = SocialInvitePrivacy.FRIENDS_ONLY,
    val spectatorPrivacy: SocialSpectatorPrivacy = SocialSpectatorPrivacy.FRIENDS_ONLY,
    val showOnlineActivity: Boolean = true,
    val updatedAt: Long = 0L
)

data class SocialBlockedUser(
    val uid: String,
    val displayName: String,
    val playerId: String,
    val photoUrl: String? = null,
    val blockedAt: Long = 0L
)

data class SocialMutedConversation(
    val otherUid: String,
    val conversationId: String,
    val displayName: String,
    val playerId: String,
    val photoUrl: String? = null,
    val mutedAt: Long = 0L
)

enum class SocialReportReason(val label: String) {
    HARASSMENT("Harassment or Abuse"),
    SPAM("Spam or Flooding"),
    INAPPROPRIATE_CHAT("Inappropriate Chat Content"),
    IMPERSONATION("Impersonation"),
    FAIR_PLAY("Suspected Fair Play Issue"),
    OTHER("Other")
}

enum class SpectatableGameSuite(val suiteKey: String, val title: String, val supportsSpectator: Boolean) {
    ROYAL_LUDO("ROYAL_LUDO", "Royal Ludo Online", true),
    SNAKES_LADDERS("SNAKES_LADDERS", "Snakes & Ladders", true),
    GO_FISH("GO_FISH", "Go Fish", true),
    CRAZY_EIGHT("CRAZY_EIGHT", "Crazy Eights", true),
    MEMORY_MATCH("MEMORY_MATCH", "Memory Match", false);

    companion object {
        fun fromRaw(raw: String?): SpectatableGameSuite? {
            val clean = raw?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.suiteKey == clean || it.name == clean }
        }
    }
}

enum class PlayInviteGameOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val suiteKey: String,
    val maxPlayers: Int,
    val ludoMode: LudoGameMode? = null,
    val cardGameType: CardGameType? = null
) {
    LUDO_CLASSIC_2P("ludo_classic_2p", "Royal Ludo • Classic 2P", "Standard 4-token duel", "ROYAL_LUDO", 2, ludoMode = LudoGameMode.CLASSIC),
    LUDO_CLASSIC_4P("ludo_classic_4p", "Royal Ludo • Classic 4P", "Full 4-seat royal board", "ROYAL_LUDO", 4, ludoMode = LudoGameMode.CLASSIC),
    LUDO_QUICK_2P("ludo_quick_2p", "Royal Ludo • Quick 2P", "Fast 2-token sprint", "ROYAL_LUDO", 2, ludoMode = LudoGameMode.QUICK),
    SNAKES_LADDERS_2P("sl_2p", "Snakes & Ladders • 2P", "Classic 1-100 board race", "SNAKES_LADDERS", 2),
    SNAKES_LADDERS_4P("sl_4p", "Snakes & Ladders • 4P", "Up to 4 players board race", "SNAKES_LADDERS", 4),
    GO_FISH("card_go_fish", "Card Games • Go Fish", "2-4 players book collecting", "CARD_GAMES", 2, cardGameType = CardGameType.GO_FISH),
    CRAZY_EIGHT("card_crazy_eight", "Card Games • Crazy Eights", "2-4 players shedding race", "CARD_GAMES", 2, cardGameType = CardGameType.CRAZY_EIGHT),
    MEMORY_MATCH("card_memory_match", "Card Games • Memory Match", "2 players pair recall duel", "CARD_GAMES", 2, cardGameType = CardGameType.MEMORY_MATCH)
}

data class PendingSocialGameJoin(
    val gameSuite: String,
    val roomId: String,
    val roomCode: String = "",
    val gameVariantLabel: String = "",
    val nonce: Long = System.currentTimeMillis()
)

data class SpectatorViewer(
    val uid: String,
    val displayName: String,
    val photoUrl: String? = null,
    val playerId: String = "KSH-000000",
    val joinedAt: Long = 0L
)

data class LiveSpectatorState(
    val suite: SpectatableGameSuite,
    val roomId: String,
    val roomCode: String = "",
    val hostUid: String = "",
    val targetFriendUid: String = "",
    val gameTitle: String = suite.title,
    val isLoading: Boolean = true,
    val isActive: Boolean = true,
    val terminationMessage: String? = null,
    val spectatorPrivacy: SocialSpectatorPrivacy = SocialSpectatorPrivacy.FRIENDS_ONLY,
    val viewers: List<SpectatorViewer> = emptyList(),
    val ludoRoom: LudoRoom? = null,
    val ludoEngine: LudoEngineState? = null,
    val slRoom: SnakesLaddersRoom? = null,
    val slState: SnakesLaddersState? = null,
    val cardRoom: CardRoom? = null,
    val cardTable: CardTableState? = null
)

enum class SocialHubTab(val title: String) {
    FRIENDS("Friends"),
    REQUESTS("Requests"),
    SEARCH("Add Friend"),
    CHATS("Chats")
}

sealed interface SocialDestination {
    data object Hub : SocialDestination
    data class FriendProfile(val uid: String) : SocialDestination
    data class DirectChat(val otherUid: String) : SocialDestination
    data object Notifications : SocialDestination
    data object PrivacySettings : SocialDestination
    data object BlockedUsers : SocialDestination
    data object MutedConversations : SocialDestination
    data class SpectatorView(val targetFriendUid: String, val suite: SpectatableGameSuite, val roomId: String) : SocialDestination
    data object SpectatorViewers : SocialDestination
}

/**
 * Pure domain validation & formatting helpers for Social, Messaging, Invites & Spectator Mode.
 */
object SocialPureRules {
    const val MAX_DIRECT_MESSAGE_LENGTH = 500
    const val MAX_REPORT_DETAILS_LENGTH = 300
    const val INVITATION_TTL_MILLIS = 5 * 60_000L
    const val NOTIFICATION_TTL_MILLIS = 7L * 24L * 3600L * 1000L
    const val TYPING_STALE_MILLIS = 7_500L

    fun conversationId(uidA: String, uidB: String): String {
        val a = uidA.trim()
        val b = uidB.trim()
        return if (a <= b) "${a}__${b}" else "${b}__${a}"
    }

    fun isSelfAction(selfUid: String?, targetUid: String?): Boolean {
        val s = selfUid?.trim().orEmpty()
        val t = targetUid?.trim().orEmpty()
        return s.isNotEmpty() && s == t
    }

    fun validateFriendRequestEligibility(
        senderUid: String?,
        targetUid: String?,
        alreadyFriends: Boolean,
        isBlockedEitherWay: Boolean,
        hasOutgoingPending: Boolean,
        hasIncomingPendingFromTarget: Boolean
    ): String? {
        if (senderUid.isNullOrBlank()) return "Sign in to send friend requests."
        if (targetUid.isNullOrBlank()) return "Target player account is invalid."
        if (isSelfAction(senderUid, targetUid)) return "You cannot send a friend request to yourself."
        if (isBlockedEitherWay) return "Friend request unavailable because one account has blocked the other."
        if (alreadyFriends) return "You are already friends."
        if (hasOutgoingPending) return "Friend request already sent."
        if (hasIncomingPendingFromTarget) return "This player already sent you a friend request. Check Incoming Requests to accept."
        return null
    }

    fun validateDirectMessageSend(
        senderUid: String?,
        receiverUid: String?,
        rawText: String,
        areFriends: Boolean,
        isBlockedEitherWay: Boolean,
        receiverMessagingPrivacy: SocialMessagingPrivacy
    ): String? {
        if (senderUid.isNullOrBlank() || receiverUid.isNullOrBlank()) return "Sign in to send messages."
        if (isSelfAction(senderUid, receiverUid)) return "You cannot message yourself."
        if (isBlockedEitherWay) return "Messaging unavailable while this user is blocked."
        if (!areFriends) return "You can only send direct messages to accepted friends."
        if (receiverMessagingPrivacy == SocialMessagingPrivacy.DISABLED) {
            return "This player has disabled incoming direct messages."
        }
        val clean = rawText.trim()
        if (clean.isEmpty()) return "Message cannot be empty."
        if (clean.length > MAX_DIRECT_MESSAGE_LENGTH) {
            return "Message exceeds $MAX_DIRECT_MESSAGE_LENGTH characters."
        }
        return null
    }

    fun validatePlayInviteSend(
        senderUid: String?,
        receiverUid: String?,
        areFriends: Boolean,
        isBlockedEitherWay: Boolean,
        receiverInvitePrivacy: SocialInvitePrivacy,
        receiverIsOnline: Boolean,
        roomId: String,
        duplicatePendingForSameRoom: Boolean
    ): String? {
        if (senderUid.isNullOrBlank() || receiverUid.isNullOrBlank()) return "Sign in to invite friends."
        if (isSelfAction(senderUid, receiverUid)) return "You cannot invite yourself."
        if (isBlockedEitherWay) return "Invitation blocked between accounts."
        if (!areFriends) return "Only accepted friends can be invited directly."
        if (receiverInvitePrivacy == SocialInvitePrivacy.DO_NOT_DISTURB) {
            return "This friend is currently not accepting play invitations."
        }
        if (!receiverIsOnline) return "Friend is offline right now."
        if (roomId.isBlank()) return "Invalid room reference."
        if (duplicatePendingForSameRoom) return "An active invitation to this room was already sent to this friend."
        return null
    }

    fun evaluateSpectateEligibility(
        viewerUid: String?,
        targetUid: String,
        areFriends: Boolean,
        isBlockedEitherWay: Boolean,
        presence: SocialPresenceInfo,
        isMatchActuallyLive: Boolean,
        spectatorPrivacy: SocialSpectatorPrivacy,
        isViewerKicked: Boolean
    ): Pair<Boolean, String?> {
        if (viewerUid.isNullOrBlank()) return false to "Sign in to spectate matches."
        if (isSelfAction(viewerUid, targetUid)) return false to "Cannot spectate yourself."
        if (isBlockedEitherWay) return false to "Spectating blocked."
        if (presence.activityStatus != SocialPresenceActivity.IN_GAME || presence.currentRoomId.isBlank()) {
            return false to "Friend is not in a live match."
        }
        val suite = SpectatableGameSuite.fromRaw(presence.currentGameSuite)
            ?: return false to "Live match suite unavailable."
        if (!suite.supportsSpectator) {
            return false to "Spectator mode disabled for ${suite.title} to keep hidden cards private."
        }
        if (!isMatchActuallyLive) {
            return false to "Match has ended or is still in lobby."
        }
        if (isViewerKicked) {
            return false to "You were removed from spectating this match."
        }
        return when (spectatorPrivacy) {
            SocialSpectatorPrivacy.DISABLED -> false to "Player disabled spectators."
            SocialSpectatorPrivacy.FRIENDS_ONLY ->
                if (areFriends) true to null else false to "Friends-only spectator mode."
            SocialSpectatorPrivacy.ALL_PLAYERS -> true to null
        }
    }

    fun isLudoMatchLive(room: LudoRoom?, engine: LudoEngineState?): Boolean {
        if (room == null || room.status != LudoRoomStatus.IN_PROGRESS) return false
        return engine == null || engine.status == LudoEngineStatus.IN_PROGRESS
    }

    fun isSnakesLaddersLive(room: SnakesLaddersRoom?, state: SnakesLaddersState?): Boolean {
        if (room == null || room.status != SnakesLaddersRoomStatus.ACTIVE) return false
        return state == null || state.status == SnakesLaddersRoomStatus.ACTIVE
    }

    fun isCardGameSpectatableAndLive(room: CardRoom?, table: CardTableState?): Boolean {
        if (room == null || room.status != CardRoomStatus.ACTIVE) return false
        if (room.gameType == CardGameType.MEMORY_MATCH) return false
        return table == null || table.status == CardRoomStatus.ACTIVE
    }

    fun deriveDeliveryStatus(
        senderUid: String,
        selfUid: String,
        message: SocialDirectMessage
    ): SocialDeliveryStatus {
        if (message.status == SocialDeliveryStatus.FAILED || message.status == SocialDeliveryStatus.SENDING) {
            return message.status
        }
        if (senderUid != selfUid) return SocialDeliveryStatus.READ
        return when {
            message.readAt > 0L -> SocialDeliveryStatus.READ
            message.deliveredAt > 0L -> SocialDeliveryStatus.DELIVERED
            else -> SocialDeliveryStatus.SENT
        }
    }

    fun formatLocalTime(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return ""
        return DateFormat.getTimeInstance(DateFormat.SHORT, Locale.getDefault()).format(Date(timestampMillis))
    }

    fun formatLocalDateTime(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return ""
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
            .format(Date(timestampMillis))
    }

    fun isValidKshQuery(query: String): Boolean = LudoPlayerId.isValidFormat(query.trim().uppercase())
}
