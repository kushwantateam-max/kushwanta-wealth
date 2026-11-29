package com.example

import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardRoom
import com.example.mindarena.cardgames.domain.CardRoomStatus
import com.example.mindarena.cardgames.domain.CardRoomType
import com.example.mindarena.cardgames.domain.CardTableState
import com.example.mindarena.ludo.domain.engine.LudoEngineState
import com.example.mindarena.ludo.domain.engine.LudoEngineStatus
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomStatus
import com.example.mindarena.ludo.domain.model.LudoRoomType
import com.example.mindarena.snakesladders.domain.SnakesLaddersCapacity
import com.example.mindarena.snakesladders.domain.SnakesLaddersFinishRule
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomStatus
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomType
import com.example.mindarena.snakesladders.domain.SnakesLaddersState
import com.example.mindarena.social.domain.SocialDeliveryStatus
import com.example.mindarena.social.domain.SocialDirectMessage
import com.example.mindarena.social.domain.SocialInvitePrivacy
import com.example.mindarena.social.domain.SocialMessagingPrivacy
import com.example.mindarena.social.domain.SocialPresenceActivity
import com.example.mindarena.social.domain.SocialPresenceInfo
import com.example.mindarena.social.domain.SocialPureRules
import com.example.mindarena.social.domain.SocialSpectatorPrivacy
import com.example.mindarena.social.domain.SpectatableGameSuite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SocialSystemUnitTest {

    @Test
    fun `conversationId is deterministic regardless of participant order`() {
        assertEquals("uidA__uidB", SocialPureRules.conversationId("uidA", "uidB"))
        assertEquals("uidA__uidB", SocialPureRules.conversationId("uidB", "uidA"))
        assertEquals("alpha__zeta", SocialPureRules.conversationId(" zeta ", " alpha "))
    }

    @Test
    fun `isValidKshQuery validates permanent KSH-XXXXXX format`() {
        assertTrue(SocialPureRules.isValidKshQuery("KSH-123456"))
        assertTrue(SocialPureRules.isValidKshQuery("ksh-009876"))
        assertFalse(SocialPureRules.isValidKshQuery("KSH-12345"))
        assertFalse(SocialPureRules.isValidKshQuery("ABC-123456"))
        assertFalse(SocialPureRules.isValidKshQuery(""))
    }

    @Test
    fun `friend request validation blocks self duplicate blocked and already-friends requests`() {
        assertNotNull(
            SocialPureRules.validateFriendRequestEligibility(
                senderUid = "u1",
                targetUid = "u1",
                alreadyFriends = false,
                isBlockedEitherWay = false,
                hasOutgoingPending = false,
                hasIncomingPendingFromTarget = false
            )
        )
        assertNotNull(
            SocialPureRules.validateFriendRequestEligibility(
                senderUid = "u1",
                targetUid = "u2",
                alreadyFriends = false,
                isBlockedEitherWay = true,
                hasOutgoingPending = false,
                hasIncomingPendingFromTarget = false
            )
        )
        assertNotNull(
            SocialPureRules.validateFriendRequestEligibility(
                senderUid = "u1",
                targetUid = "u2",
                alreadyFriends = true,
                isBlockedEitherWay = false,
                hasOutgoingPending = false,
                hasIncomingPendingFromTarget = false
            )
        )
        assertNotNull(
            SocialPureRules.validateFriendRequestEligibility(
                senderUid = "u1",
                targetUid = "u2",
                alreadyFriends = false,
                isBlockedEitherWay = false,
                hasOutgoingPending = true,
                hasIncomingPendingFromTarget = false
            )
        )
        assertNotNull(
            SocialPureRules.validateFriendRequestEligibility(
                senderUid = "u1",
                targetUid = "u2",
                alreadyFriends = false,
                isBlockedEitherWay = false,
                hasOutgoingPending = false,
                hasIncomingPendingFromTarget = true
            )
        )
        assertNull(
            SocialPureRules.validateFriendRequestEligibility(
                senderUid = "u1",
                targetUid = "u2",
                alreadyFriends = false,
                isBlockedEitherWay = false,
                hasOutgoingPending = false,
                hasIncomingPendingFromTarget = false
            )
        )
    }

    @Test
    fun `direct message send requires mutual friendship, unblocked state, enabled privacy, and valid text`() {
        assertNotNull(
            SocialPureRules.validateDirectMessageSend(
                senderUid = "u1",
                receiverUid = "u2",
                rawText = "Hello",
                areFriends = false,
                isBlockedEitherWay = false,
                receiverMessagingPrivacy = SocialMessagingPrivacy.FRIENDS_ONLY
            )
        )
        assertNotNull(
            SocialPureRules.validateDirectMessageSend(
                senderUid = "u1",
                receiverUid = "u2",
                rawText = "Hello",
                areFriends = true,
                isBlockedEitherWay = true,
                receiverMessagingPrivacy = SocialMessagingPrivacy.FRIENDS_ONLY
            )
        )
        assertNotNull(
            SocialPureRules.validateDirectMessageSend(
                senderUid = "u1",
                receiverUid = "u2",
                rawText = "Hello",
                areFriends = true,
                isBlockedEitherWay = false,
                receiverMessagingPrivacy = SocialMessagingPrivacy.DISABLED
            )
        )
        assertNotNull(
            SocialPureRules.validateDirectMessageSend(
                senderUid = "u1",
                receiverUid = "u2",
                rawText = "   ",
                areFriends = true,
                isBlockedEitherWay = false,
                receiverMessagingPrivacy = SocialMessagingPrivacy.FRIENDS_ONLY
            )
        )
        assertNotNull(
            SocialPureRules.validateDirectMessageSend(
                senderUid = "u1",
                receiverUid = "u2",
                rawText = "a".repeat(SocialPureRules.MAX_DIRECT_MESSAGE_LENGTH + 1),
                areFriends = true,
                isBlockedEitherWay = false,
                receiverMessagingPrivacy = SocialMessagingPrivacy.FRIENDS_ONLY
            )
        )
        assertNull(
            SocialPureRules.validateDirectMessageSend(
                senderUid = "u1",
                receiverUid = "u2",
                rawText = "Ready for Ludo?",
                areFriends = true,
                isBlockedEitherWay = false,
                receiverMessagingPrivacy = SocialMessagingPrivacy.FRIENDS_ONLY
            )
        )
    }

    @Test
    fun `play invite validation checks online friend privacy block and duplicate room invites`() {
        assertNotNull(
            SocialPureRules.validatePlayInviteSend(
                senderUid = "u1",
                receiverUid = "u2",
                areFriends = true,
                isBlockedEitherWay = false,
                receiverInvitePrivacy = SocialInvitePrivacy.DO_NOT_DISTURB,
                receiverIsOnline = true,
                roomId = "room_1",
                duplicatePendingForSameRoom = false
            )
        )
        assertNotNull(
            SocialPureRules.validatePlayInviteSend(
                senderUid = "u1",
                receiverUid = "u2",
                areFriends = true,
                isBlockedEitherWay = false,
                receiverInvitePrivacy = SocialInvitePrivacy.FRIENDS_ONLY,
                receiverIsOnline = false,
                roomId = "room_1",
                duplicatePendingForSameRoom = false
            )
        )
        assertNotNull(
            SocialPureRules.validatePlayInviteSend(
                senderUid = "u1",
                receiverUid = "u2",
                areFriends = true,
                isBlockedEitherWay = false,
                receiverInvitePrivacy = SocialInvitePrivacy.FRIENDS_ONLY,
                receiverIsOnline = true,
                roomId = "room_1",
                duplicatePendingForSameRoom = true
            )
        )
        assertNull(
            SocialPureRules.validatePlayInviteSend(
                senderUid = "u1",
                receiverUid = "u2",
                areFriends = true,
                isBlockedEitherWay = false,
                receiverInvitePrivacy = SocialInvitePrivacy.FRIENDS_ONLY,
                receiverIsOnline = true,
                roomId = "room_1",
                duplicatePendingForSameRoom = false
            )
        )
    }

    @Test
    fun `spectator eligibility allows live non-MemoryMatch games and enforces privacy and kick controls`() {
        val ludoPresence = SocialPresenceInfo(
            isOnline = true,
            activityStatus = SocialPresenceActivity.IN_GAME,
            currentRoomId = "r1",
            currentGameSuite = SpectatableGameSuite.ROYAL_LUDO.suiteKey
        )
        val (allowedFriend, errFriend) = SocialPureRules.evaluateSpectateEligibility(
            viewerUid = "u1",
            targetUid = "u2",
            areFriends = true,
            isBlockedEitherWay = false,
            presence = ludoPresence,
            isMatchActuallyLive = true,
            spectatorPrivacy = SocialSpectatorPrivacy.FRIENDS_ONLY,
            isViewerKicked = false
        )
        assertTrue(allowedFriend)
        assertNull(errFriend)

        val (allowedAllPlayers, _) = SocialPureRules.evaluateSpectateEligibility(
            viewerUid = "u1",
            targetUid = "u2",
            areFriends = false,
            isBlockedEitherWay = false,
            presence = ludoPresence,
            isMatchActuallyLive = true,
            spectatorPrivacy = SocialSpectatorPrivacy.ALL_PLAYERS,
            isViewerKicked = false
        )
        assertTrue(allowedAllPlayers)

        val (deniedNonFriend, _) = SocialPureRules.evaluateSpectateEligibility(
            viewerUid = "u1",
            targetUid = "u2",
            areFriends = false,
            isBlockedEitherWay = false,
            presence = ludoPresence,
            isMatchActuallyLive = true,
            spectatorPrivacy = SocialSpectatorPrivacy.FRIENDS_ONLY,
            isViewerKicked = false
        )
        assertFalse(deniedNonFriend)

        val (deniedDisabled, _) = SocialPureRules.evaluateSpectateEligibility(
            viewerUid = "u1",
            targetUid = "u2",
            areFriends = true,
            isBlockedEitherWay = false,
            presence = ludoPresence,
            isMatchActuallyLive = true,
            spectatorPrivacy = SocialSpectatorPrivacy.DISABLED,
            isViewerKicked = false
        )
        assertFalse(deniedDisabled)

        val (deniedKicked, _) = SocialPureRules.evaluateSpectateEligibility(
            viewerUid = "u1",
            targetUid = "u2",
            areFriends = true,
            isBlockedEitherWay = false,
            presence = ludoPresence,
            isMatchActuallyLive = true,
            spectatorPrivacy = SocialSpectatorPrivacy.FRIENDS_ONLY,
            isViewerKicked = true
        )
        assertFalse(deniedKicked)

        // Memory Match strictly blocks spectator mode to protect hidden card positions
        val memoryPresence = ludoPresence.copy(currentGameSuite = SpectatableGameSuite.MEMORY_MATCH.suiteKey)
        val (deniedMemoryMatch, reasonMemory) = SocialPureRules.evaluateSpectateEligibility(
            viewerUid = "u1",
            targetUid = "u2",
            areFriends = true,
            isBlockedEitherWay = false,
            presence = memoryPresence,
            isMatchActuallyLive = true,
            spectatorPrivacy = SocialSpectatorPrivacy.ALL_PLAYERS,
            isViewerKicked = false
        )
        assertFalse(deniedMemoryMatch)
        assertTrue(reasonMemory?.contains("Memory Match", ignoreCase = true) == true)
    }

    @Test
    fun `live match predicates validate active states across all supported game suites`() {
        val activeLudoRoom = LudoRoom(
            roomId = "r1",
            roomCode = "AB2345",
            roomType = LudoRoomType.PRIVATE,
            status = LudoRoomStatus.IN_PROGRESS,
            gameMode = LudoGameMode.CLASSIC,
            maxPlayers = LudoMatchCapacity.TWO_PLAYER,
            hostUid = "u1",
            createdAt = 1_700_000_000_000L,
            updatedAt = 1_700_000_000_000L
        )
        val activeLudoEngine = LudoEngineState(
            roomId = "r1",
            gameMode = LudoGameMode.CLASSIC,
            turnOrderUids = listOf("u1", "u2"),
            seatColors = emptyMap(),
            currentTurnUid = "u1",
            tokens = emptyMap(),
            status = LudoEngineStatus.IN_PROGRESS
        )
        assertTrue(SocialPureRules.isLudoMatchLive(activeLudoRoom, activeLudoEngine))
        assertFalse(
            SocialPureRules.isLudoMatchLive(
                activeLudoRoom.copy(status = LudoRoomStatus.COMPLETED),
                activeLudoEngine
            )
        )

        val activeSlRoom = SnakesLaddersRoom(
            roomId = "sl1",
            roomCode = "CD2345",
            roomType = SnakesLaddersRoomType.PRIVATE,
            status = SnakesLaddersRoomStatus.ACTIVE,
            maxPlayers = SnakesLaddersCapacity.TWO_PLAYER,
            finishRule = SnakesLaddersFinishRule.EXACT_ROLL_REQUIRED,
            hostUid = "u1"
        )
        val activeSlState = SnakesLaddersState(
            roomId = "sl1",
            turnOrderUids = listOf("u1", "u2"),
            seatColors = emptyMap(),
            positions = mapOf("u1" to 1, "u2" to 1),
            currentTurnUid = "u1",
            status = SnakesLaddersRoomStatus.ACTIVE
        )
        assertTrue(SocialPureRules.isSnakesLaddersLive(activeSlRoom, activeSlState))
        assertFalse(
            SocialPureRules.isSnakesLaddersLive(
                activeSlRoom,
                activeSlState.copy(status = SnakesLaddersRoomStatus.COMPLETED)
            )
        )

        val goFishRoom = CardRoom(
            roomId = "cg1",
            roomCode = "EF2345",
            roomType = CardRoomType.PRIVATE,
            gameType = CardGameType.GO_FISH,
            status = CardRoomStatus.ACTIVE,
            maxPlayers = 2,
            hostUid = "u1"
        )
        val goFishTable = CardTableState(
            roomId = "cg1",
            gameType = CardGameType.GO_FISH,
            turnOrderUids = listOf("u1", "u2"),
            currentTurnUid = "u1",
            status = CardRoomStatus.ACTIVE
        )
        assertTrue(SocialPureRules.isCardGameSpectatableAndLive(goFishRoom, goFishTable))
        assertFalse(
            SocialPureRules.isCardGameSpectatableAndLive(
                goFishRoom.copy(gameType = CardGameType.MEMORY_MATCH),
                goFishTable.copy(gameType = CardGameType.MEMORY_MATCH)
            )
        )
    }

    @Test
    fun `delivery status transitions and local timestamp formatting behave accurately`() {
        val sent = SocialDirectMessage("m1", "m1", "u1__u2", "u1", "u2", "hi", 1_700_000_000_000L)
        assertEquals(SocialDeliveryStatus.SENT, SocialPureRules.deriveDeliveryStatus("u1", "u1", sent))

        val delivered = sent.copy(deliveredAt = 1_700_000_001_000L)
        assertEquals(SocialDeliveryStatus.DELIVERED, SocialPureRules.deriveDeliveryStatus("u1", "u1", delivered))

        val read = delivered.copy(readAt = 1_700_000_002_000L)
        assertEquals(SocialDeliveryStatus.READ, SocialPureRules.deriveDeliveryStatus("u1", "u1", read))

        val failed = sent.copy(status = SocialDeliveryStatus.FAILED)
        assertEquals(SocialDeliveryStatus.FAILED, SocialPureRules.deriveDeliveryStatus("u1", "u1", failed))

        assertTrue(SocialPureRules.formatLocalTime(1_700_000_000_000L).isNotBlank())
        assertEquals("", SocialPureRules.formatLocalTime(0L))
    }

    @Test
    fun `play invite rejects non-friends, self invites, and blocked relationships`() {
        assertNotNull(
            SocialPureRules.validatePlayInviteSend(
                senderUid = "u1",
                receiverUid = "u1",
                areFriends = true,
                isBlockedEitherWay = false,
                receiverInvitePrivacy = SocialInvitePrivacy.FRIENDS_ONLY,
                receiverIsOnline = true,
                roomId = "room_1",
                duplicatePendingForSameRoom = false
            )
        )
        assertNotNull(
            SocialPureRules.validatePlayInviteSend(
                senderUid = "u1",
                receiverUid = "u2",
                areFriends = false,
                isBlockedEitherWay = false,
                receiverInvitePrivacy = SocialInvitePrivacy.FRIENDS_ONLY,
                receiverIsOnline = true,
                roomId = "room_1",
                duplicatePendingForSameRoom = false
            )
        )
        assertNotNull(
            SocialPureRules.validatePlayInviteSend(
                senderUid = "u1",
                receiverUid = "u2",
                areFriends = true,
                isBlockedEitherWay = true,
                receiverInvitePrivacy = SocialInvitePrivacy.FRIENDS_ONLY,
                receiverIsOnline = true,
                roomId = "room_1",
                duplicatePendingForSameRoom = false
            )
        )
    }
}
