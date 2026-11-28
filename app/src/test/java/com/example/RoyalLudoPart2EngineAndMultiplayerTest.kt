package com.example

import com.example.mindarena.ludo.domain.engine.LudoEngineResult
import com.example.mindarena.ludo.domain.engine.LudoEngineStatus
import com.example.mindarena.ludo.domain.engine.RoyalLudoEngine
import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoInvitationStatus
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.ludo.domain.model.LudoPlayerId
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomMember
import com.example.mindarena.ludo.domain.model.LudoRoomStatus
import com.example.mindarena.ludo.domain.model.LudoRoomType
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoyalLudoPart2EngineAndMultiplayerTest {

    private fun member(
        uid: String,
        color: LudoTokenColor,
        seatIndex: Int,
        isHost: Boolean = false,
        isReady: Boolean = true
    ) = LudoRoomMember(
        uid = uid,
        displayName = "Player_$uid",
        photoUrl = null,
        playerId = "KSH-10000$seatIndex",
        tokenColor = color,
        seatIndex = seatIndex,
        isHost = isHost,
        isReady = isReady,
        isOnline = true
    )

    private fun sampleRoom(
        members: List<LudoRoomMember>,
        status: LudoRoomStatus = LudoRoomStatus.WAITING,
        capacity: LudoMatchCapacity = LudoMatchCapacity.TWO_PLAYER,
        mode: LudoGameMode = LudoGameMode.CLASSIC
    ) = LudoRoom(
        roomId = "room_1",
        roomCode = "ABCDEF",
        roomType = LudoRoomType.PRIVATE,
        status = status,
        gameMode = mode,
        maxPlayers = capacity,
        hostUid = "u1",
        createdAt = 1000L,
        updatedAt = 1000L,
        members = members
    )

    // ---- A. Player Registration & Unique KSH-XXXXXX IDs ----

    @Test
    fun playerIdGenerator_producesStrictSixDigitKshFormat() {
        val rng = Random(42L)
        repeat(50) {
            val generated = RoyalLudoEngine.generateCandidatePlayerId(rng)
            assertTrue("Expected valid KSH-XXXXXX, got $generated", LudoPlayerId.isValidFormat(generated))
        }
        assertFalse(LudoPlayerId.isValidFormat("KSH-12345"))
        assertFalse(LudoPlayerId.isValidFormat("KSH-12345A"))
        assertFalse(LudoPlayerId.isValidFormat("USR-123456"))
    }

    // ---- B. Room, Matchmaking, Host Start & Capacity Rules ----

    @Test
    fun privateRoomCode_excludesAmbiguousChars_andNormalizesCleanly() {
        val rng = Random(99L)
        repeat(100) {
            val code = RoyalLudoEngine.generatePrivateRoomCode(rng)
            assertEquals(6, code.length)
            assertFalse(code.contains('0'))
            assertFalse(code.contains('O'))
            assertFalse(code.contains('1'))
            assertFalse(code.contains('I'))
            assertTrue(RoyalLudoEngine.isValidRoomCodeFormat(code))
        }
        assertEquals("ABCDEF", RoyalLudoEngine.normalizeRoomCode(" abc-def "))
        assertFalse(RoyalLudoEngine.isValidRoomCodeFormat("ABC0EF"))
        assertFalse(RoyalLudoEngine.isValidRoomCodeFormat("ABCOEF"))
        assertFalse(RoyalLudoEngine.isValidRoomCodeFormat("ABC1EF"))
        assertFalse(RoyalLudoEngine.isValidRoomCodeFormat("ABCIEF"))
    }

    @Test
    fun roomStatusTransitions_enforceTerminalLockout() {
        assertTrue(RoyalLudoEngine.canTransitionRoomStatus(LudoRoomStatus.WAITING, LudoRoomStatus.READY))
        assertTrue(RoyalLudoEngine.canTransitionRoomStatus(LudoRoomStatus.READY, LudoRoomStatus.IN_PROGRESS))
        assertTrue(RoyalLudoEngine.canTransitionRoomStatus(LudoRoomStatus.IN_PROGRESS, LudoRoomStatus.COMPLETED))

        assertFalse(RoyalLudoEngine.canTransitionRoomStatus(LudoRoomStatus.COMPLETED, LudoRoomStatus.WAITING))
        assertFalse(RoyalLudoEngine.canTransitionRoomStatus(LudoRoomStatus.CANCELLED, LudoRoomStatus.IN_PROGRESS))
        assertFalse(RoyalLudoEngine.canTransitionRoomStatus(LudoRoomStatus.EXPIRED, LudoRoomStatus.READY))
    }

    @Test
    fun hostStartValidation_enforcesHostCapacityReadyAndUniqueColors() {
        val u1 = member("u1", LudoTokenColor.RED, 0, isHost = true, isReady = true)
        val u2 = member("u2", LudoTokenColor.YELLOW, 1, isHost = false, isReady = true)

        // Non-host blocked
        assertNotNull(RoyalLudoEngine.validateHostStartMatch(sampleRoom(listOf(u1, u2)), "u2"))

        // Partial room blocked
        assertNotNull(RoyalLudoEngine.validateHostStartMatch(sampleRoom(listOf(u1)), "u1"))

        // Unready guest blocked
        val unreadyGuest = u2.copy(isReady = false)
        assertNotNull(RoyalLudoEngine.validateHostStartMatch(sampleRoom(listOf(u1, unreadyGuest)), "u1"))

        // Duplicate color blocked
        val dupColorGuest = u2.copy(tokenColor = LudoTokenColor.RED)
        assertNotNull(RoyalLudoEngine.validateHostStartMatch(sampleRoom(listOf(u1, dupColorGuest)), "u1"))

        // Completed room blocked
        assertNotNull(
            RoyalLudoEngine.validateHostStartMatch(
                sampleRoom(listOf(u1, u2), status = LudoRoomStatus.COMPLETED),
                "u1"
            )
        )

        // Valid 2P room allowed
        assertNull(RoyalLudoEngine.validateHostStartMatch(sampleRoom(listOf(u1, u2)), "u1"))
    }

    @Test
    fun capacityColorSelection_assignsOppositeColorFor2P_andRemainingFor4P() {
        assertEquals(
            listOf(LudoTokenColor.YELLOW),
            RoyalLudoEngine.availableColorsForCapacity(LudoMatchCapacity.TWO_PLAYER, listOf(LudoTokenColor.RED))
        )
        assertEquals(
            listOf(LudoTokenColor.GREEN),
            RoyalLudoEngine.availableColorsForCapacity(LudoMatchCapacity.TWO_PLAYER, listOf(LudoTokenColor.BLUE))
        )
        assertEquals(
            listOf(LudoTokenColor.GREEN, LudoTokenColor.YELLOW),
            RoyalLudoEngine.availableColorsForCapacity(
                LudoMatchCapacity.FOUR_PLAYER,
                listOf(LudoTokenColor.RED, LudoTokenColor.BLUE)
            )
        )
    }

    // ---- C. Friends & Room Invitations ----

    @Test
    fun invitationActionable_validatesPendingStatusExpiryAndRoomId() {
        val base = LudoInvitation(
            invitationId = "inv_1",
            senderUid = "u1",
            senderName = "Host",
            senderPhotoUrl = null,
            senderPlayerId = "KSH-111111",
            mode = LudoGameMode.CLASSIC,
            capacity = LudoMatchCapacity.FOUR_PLAYER,
            playTier = LudoPlayTier.FREE_PLAY,
            roomCode = "ABCDEF",
            isUiPreviewOnly = false,
            roomId = "room_1",
            createdAt = 1_000L,
            expiresAt = 10_000L,
            statusName = LudoInvitationStatus.PENDING.name
        )

        assertTrue(RoyalLudoEngine.isInvitationActionable(base, nowMillis = 5_000L))
        assertFalse(RoyalLudoEngine.isInvitationActionable(base, nowMillis = 10_001L))
        assertFalse(
            RoyalLudoEngine.isInvitationActionable(
                base.copy(statusName = LudoInvitationStatus.DECLINED.name),
                nowMillis = 5_000L
            )
        )
        assertFalse(
            RoyalLudoEngine.isInvitationActionable(
                base.copy(statusName = LudoInvitationStatus.ACCEPTED.name),
                nowMillis = 5_000L
            )
        )
        assertFalse(RoyalLudoEngine.isInvitationActionable(base.copy(roomId = ""), nowMillis = 5_000L))
    }

    // ---- D. Complete Ludo Game Rules, Capture, Safe Squares & Turn Sync ----

    @Test
    fun entryFromBase_requiresSix_andAutoPassesTurnWhenAllTokensInBase() {
        val members = listOf(
            member("u1", LudoTokenColor.RED, 0, isHost = true),
            member("u2", LudoTokenColor.YELLOW, 1)
        )
        val initial = RoyalLudoEngine.createInitialState("r1", LudoGameMode.CLASSIC, members)
        assertEquals("u1", initial.currentTurnUid)

        // Rolling 4 with all tokens in base auto-passes turn to u2
        val passResult = RoyalLudoEngine.rollDice(initial, "u1", 4, "act_1") as LudoEngineResult.Accepted
        assertTrue(passResult.autoPassed)
        assertEquals("u2", passResult.state.currentTurnUid)
        assertFalse(passResult.state.diceRolled)

        // u2 rolls 6 -> can move token #0 out to progress 0 (start square) and gets bonus turn
        val roll6 = RoyalLudoEngine.rollDice(passResult.state, "u2", 6, "act_2") as LudoEngineResult.Accepted
        assertFalse(roll6.autoPassed)
        assertTrue(roll6.state.diceRolled)
        assertEquals(listOf(0, 1, 2, 3), roll6.state.legalMovableTokenIndices("u2"))

        val deploy = RoyalLudoEngine.applyMove(roll6.state, "u2", 0, "act_3") as LudoEngineResult.Accepted
        assertEquals(0, deploy.state.tokens["u2"]!![0])
        assertEquals("u2", deploy.state.currentTurnUid) // bonus turn from rolling 6
    }

    @Test
    fun outerTrackWrapAround_safeSquares_andOpponentCaptureRules() {
        val members = listOf(
            member("u_red", LudoTokenColor.RED, 0, isHost = true),
            member("u_green", LudoTokenColor.GREEN, 1),
            member("u_yellow", LudoTokenColor.YELLOW, 2),
            member("u_blue", LudoTokenColor.BLUE, 3)
        )
        var state = RoyalLudoEngine.createInitialState("r2", LudoGameMode.CLASSIC, members)

        // Verify global wrap-around for BLUE (starts at 39, +20 steps = 59 % 52 = 7)
        assertEquals(7, RoyalLudoEngine.toGlobalSquare(LudoTokenColor.BLUE, 20))
        // Verify all 8 canonical safe squares
        assertEquals(setOf(0, 8, 13, 21, 26, 34, 39, 47), RoyalLudoEngine.SAFE_GLOBAL_INDICES)

        // 1) Safe square protection: RED lands on GREEN start square (global 13) where GREEN also stands -> NO capture
        state = state.copy(
            currentTurnUid = "u_red",
            diceValue = 5,
            diceRolled = true,
            tokens = mapOf(
                "u_red" to listOf(8, -1, -1, -1),    // global 8 + 5 = 13 (GREEN START = SAFE)
                "u_green" to listOf(0, -1, -1, -1),  // global 13
                "u_yellow" to listOf(-1, -1, -1, -1),
                "u_blue" to listOf(-1, -1, -1, -1)
            )
        )
        val safeMove = RoyalLudoEngine.applyMove(state, "u_red", 0, "act_safe") as LudoEngineResult.Accepted
        assertTrue(safeMove.captured.isEmpty())
        assertEquals(13, safeMove.state.tokens["u_red"]!![0])
        assertEquals(0, safeMove.state.tokens["u_green"]!![0]) // untouched
        assertEquals("u_green", safeMove.state.currentTurnUid) // clockwise next turn

        // 2) Open square capture: YELLOW moves onto global 28 where RED sits (global 28 is NOT safe) -> RED sent to -1 + bonus roll
        val preCaptureState = safeMove.state.copy(
            currentTurnUid = "u_yellow",
            diceValue = 2,
            diceRolled = true,
            tokens = mapOf(
                "u_red" to listOf(28, -1, -1, -1),    // global 28
                "u_green" to listOf(-1, -1, -1, -1),
                "u_yellow" to listOf(0, -1, -1, -1),  // start 26 + 2 = global 28
                "u_blue" to listOf(-1, -1, -1, -1)
            )
        )
        val captureMove = RoyalLudoEngine.applyMove(preCaptureState, "u_yellow", 0, "act_cap") as LudoEngineResult.Accepted
        assertEquals(1, captureMove.captured.size)
        assertEquals("u_red", captureMove.captured.first().victimUid)
        assertEquals(-1, captureMove.state.tokens["u_red"]!![0]) // returned to base
        assertEquals("u_yellow", captureMove.state.currentTurnUid) // bonus turn from capture
    }

    @Test
    fun threeConsecutiveSixes_forfeitsTurn() {
        val members = listOf(
            member("u1", LudoTokenColor.RED, 0, isHost = true),
            member("u2", LudoTokenColor.YELLOW, 1)
        )
        val stateAfterTwoSixes = RoyalLudoEngine.createInitialState("r3", LudoGameMode.CLASSIC, members).copy(
            currentTurnUid = "u1",
            diceRolled = false,
            consecutiveSixes = 2,
            tokens = mapOf(
                "u1" to listOf(10, -1, -1, -1),
                "u2" to listOf(-1, -1, -1, -1)
            )
        )

        val thirdSix = RoyalLudoEngine.rollDice(stateAfterTwoSixes, "u1", 6, "act_3rd6") as LudoEngineResult.Accepted
        assertTrue(thirdSix.forfeitedThreeSixes)
        assertEquals("u2", thirdSix.state.currentTurnUid)
        assertEquals(0, thirdSix.state.consecutiveSixes)
        assertFalse(thirdSix.state.diceRolled)
    }

    @Test
    fun homeStretch_exactFinishRequirement_andCompleteMatchVictory() {
        val members = listOf(
            member("u1", LudoTokenColor.RED, 0, isHost = true),
            member("u2", LudoTokenColor.YELLOW, 1)
        )
        // Quick mode: 1 token per player
        val nearWinState = RoyalLudoEngine.createInitialState("r4", LudoGameMode.QUICK, members).copy(
            currentTurnUid = "u1",
            diceValue = 4,
            diceRolled = true,
            tokens = mapOf(
                "u1" to listOf(54), // needs exact 2 to reach 56; 4 overshoots!
                "u2" to listOf(12)
            )
        )
        assertTrue(nearWinState.legalMovableTokenIndices("u1").isEmpty())
        val overshoot = RoyalLudoEngine.applyMove(nearWinState, "u1", 0, "act_over")
        assertTrue(overshoot is LudoEngineResult.Rejected)

        // Exact 2 wins Quick mode
        val exactWinState = nearWinState.copy(diceValue = 2)
        val winRes = RoyalLudoEngine.applyMove(exactWinState, "u1", 0, "act_win") as LudoEngineResult.Accepted
        assertTrue(winRes.finishedToken)
        assertTrue(winRes.matchCompleted)
        assertEquals(LudoEngineStatus.COMPLETED, winRes.state.status)
        assertEquals("u1", winRes.state.winnerUid)
        assertEquals(listOf("u1", "u2"), winRes.state.placements)

        // Classic mode requires all 4 tokens at 56 to win; finishing 1 of 4 grants bonus turn without ending match
        val classicPartial = RoyalLudoEngine.createInitialState("r5", LudoGameMode.CLASSIC, members).copy(
            currentTurnUid = "u1",
            diceValue = 2,
            diceRolled = true,
            tokens = mapOf(
                "u1" to listOf(54, 56, 56, 20),
                "u2" to listOf(5, 5, -1, -1)
            )
        )
        val classicMove = RoyalLudoEngine.applyMove(classicPartial, "u1", 0, "act_cls") as LudoEngineResult.Accepted
        assertTrue(classicMove.finishedToken)
        assertFalse(classicMove.matchCompleted)
        assertEquals(LudoEngineStatus.IN_PROGRESS, classicMove.state.status)
        assertEquals("u1", classicMove.state.currentTurnUid) // bonus turn for reaching home
    }

    @Test
    fun duplicateAction_wrongTurn_andInvalidStateTransitions_areRejected() {
        val members = listOf(
            member("u1", LudoTokenColor.RED, 0, isHost = true),
            member("u2", LudoTokenColor.YELLOW, 1)
        )
        var state = RoyalLudoEngine.createInitialState("r6", LudoGameMode.CLASSIC, members)
            .copy(tokens = mapOf("u1" to listOf(0, -1, -1, -1), "u2" to listOf(0, -1, -1, -1)))

        // Wrong player cannot roll
        assertTrue(RoyalLudoEngine.rollDice(state, "u2", 5, "a1") is LudoEngineResult.Rejected)

        // Valid roll by u1
        val rolled = RoyalLudoEngine.rollDice(state, "u1", 5, "a1") as LudoEngineResult.Accepted
        state = rolled.state

        // Duplicate actionId rejected
        assertTrue(RoyalLudoEngine.applyMove(state, "u1", 0, "a1") is LudoEngineResult.Rejected)
        // Rolling twice without moving rejected
        assertTrue(RoyalLudoEngine.rollDice(state, "u1", 3, "a2") is LudoEngineResult.Rejected)
        // Invalid dice rejected
        assertTrue(RoyalLudoEngine.rollDice(state.copy(diceRolled = false), "u1", 7, "a3") is LudoEngineResult.Rejected)
        // Moving without rolling rejected
        assertTrue(RoyalLudoEngine.applyMove(state.copy(diceRolled = false), "u1", 0, "a4") is LudoEngineResult.Rejected)
    }

    @Test
    fun boardCoordinates_stayWithin15x15Grid_forAllColorsAndProgresses() {
        LudoTokenColor.entries.forEach { color ->
            for (tokenIdx in 0..3) {
                val base = RoyalLudoEngine.computeBoardPosition(color, RoyalLudoEngine.TOKEN_BASE_PROGRESS, tokenIdx)
                assertTrue(base.xCells in 0f..15f && base.yCells in 0f..15f)
            }
            for (progress in 0..RoyalLudoEngine.HOME_FINISHED_PROGRESS) {
                val pt = RoyalLudoEngine.computeBoardPosition(color, progress, 0)
                assertTrue("Out of bounds for $color@$progress: $pt", pt.xCells in 0f..15f && pt.yCells in 0f..15f)
            }
        }
    }

    // ---- E. Lobby & In-Game Chat Validation & Deduplication ----

    @Test
    fun chatValidation_truncatesAndRejectsBlank_andMergesChronologicallyWithoutDuplicates() {
        assertNull(RoyalLudoEngine.validateChatMessageText("   \n\t  "))
        val oversized = "A".repeat(220)
        assertEquals(RoyalLudoEngine.MAX_CHAT_MESSAGE_LENGTH, RoyalLudoEngine.validateChatMessageText(oversized)!!.length)

        val m1 = LudoChatMessage("id_1", "u1", "A", null, "First", "10:00", true, createdAt = 100L)
        val m2 = LudoChatMessage("id_2", "u2", "B", null, "Second", "10:01", false, createdAt = 200L)
        val m2Dup = LudoChatMessage("id_2", "u2", "B", null, "Second", "10:01", false, createdAt = 200L)
        val m3 = LudoChatMessage("id_3", "u1", "A", null, "Third", "10:02", true, createdAt = 300L)

        val merged = RoyalLudoEngine.mergeAndDeduplicateMessages(
            existing = listOf(m3, m1),
            incoming = listOf(m2, m2Dup)
        )
        assertEquals(listOf("id_1", "id_2", "id_3"), merged.map { it.id })
    }
}
