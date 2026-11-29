package com.example

import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoPlayTier
import com.example.mindarena.snakesladders.domain.SnakesLaddersCapacity
import com.example.mindarena.snakesladders.domain.SnakesLaddersColor
import com.example.mindarena.snakesladders.domain.SnakesLaddersEngine
import com.example.mindarena.snakesladders.domain.SnakesLaddersFinishRule
import com.example.mindarena.snakesladders.domain.SnakesLaddersMember
import com.example.mindarena.snakesladders.domain.SnakesLaddersMoveKind
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoom
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomStatus
import com.example.mindarena.snakesladders.domain.SnakesLaddersRoomType
import com.example.mindarena.snakesladders.domain.SnakesLaddersTurnResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnakesLaddersEngineTest {

    private fun testRoom(finishRule: SnakesLaddersFinishRule = SnakesLaddersFinishRule.EXACT_ROLL_REQUIRED): SnakesLaddersRoom {
        val members = listOf(
            SnakesLaddersMember("u1", "Alice", null, "KSH-100001", 0, SnakesLaddersColor.CYAN, true, true, true),
            SnakesLaddersMember("u2", "Bob", null, "KSH-100002", 1, SnakesLaddersColor.GOLD, false, true, true)
        )
        return SnakesLaddersRoom(
            roomId = "sl_test",
            roomCode = "SL2345",
            roomType = SnakesLaddersRoomType.PRIVATE,
            status = SnakesLaddersRoomStatus.READY,
            maxPlayers = SnakesLaddersCapacity.TWO_PLAYER,
            finishRule = finishRule,
            hostUid = "u1",
            members = members
        )
    }

    @Test
    fun `board links validate 7 ladders and 7 snakes with 28 distinct endpoints`() {
        assertTrue(SnakesLaddersEngine.validateBoardConfiguration())
        assertEquals(7, SnakesLaddersEngine.BOARD_LINKS.count { it.isLadder })
        assertEquals(7, SnakesLaddersEngine.BOARD_LINKS.count { !it.isLadder })
    }

    @Test
    fun `boustrophedon alternating grid coordinates map 1, 10, 11, 20, and 100 accurately`() {
        val c1 = SnakesLaddersEngine.cellToGridCenter(1)
        assertEquals(0.5f, c1.colCenter, 0.001f)
        assertEquals(9.5f, c1.rowCenter, 0.001f)

        val c10 = SnakesLaddersEngine.cellToGridCenter(10)
        assertEquals(9.5f, c10.colCenter, 0.001f)
        assertEquals(9.5f, c10.rowCenter, 0.001f)

        val c11 = SnakesLaddersEngine.cellToGridCenter(11)
        assertEquals(9.5f, c11.colCenter, 0.001f)
        assertEquals(8.5f, c11.rowCenter, 0.001f)

        val c20 = SnakesLaddersEngine.cellToGridCenter(20)
        assertEquals(0.5f, c20.colCenter, 0.001f)
        assertEquals(8.5f, c20.rowCenter, 0.001f)

        val c100 = SnakesLaddersEngine.cellToGridCenter(100)
        assertEquals(0.5f, c100.colCenter, 0.001f)
        assertEquals(0.5f, c100.rowCenter, 0.001f)
    }

    @Test
    fun `ladder climb, snake slide, bonus 6 roll, and turn order transition accurately`() {
        val initial = SnakesLaddersEngine.createInitialState(testRoom(), nowMillis = 1000L)
        assertEquals("u1", initial.currentTurnUid)

        // u1 rolls 4 from Start(0) -> lands on Square 4 ladder -> climbs to Square 25
        val res1 = SnakesLaddersEngine.applyDiceRoll(initial, "u1", 4, "act1", "Alice", 2000L)
        assertTrue(res1 is SnakesLaddersTurnResult.Accepted)
        val s1 = (res1 as SnakesLaddersTurnResult.Accepted).state
        assertEquals(25, s1.positions["u1"])
        assertEquals(SnakesLaddersMoveKind.LADDER_CLIMB, s1.lastMoveKind)
        assertEquals("u2", s1.currentTurnUid)

        // Rolling wrong player or duplicate actionId is rejected
        val wrongPlayer = SnakesLaddersEngine.applyDiceRoll(s1, "u1", 3, "act2")
        assertTrue(wrongPlayer is SnakesLaddersTurnResult.Rejected)
        val dupAction = SnakesLaddersEngine.applyDiceRoll(s1, "u2", 3, "act1")
        assertTrue(dupAction is SnakesLaddersTurnResult.Rejected)

        // u2 rolls 6 -> keeps extra turn!
        val res2 = SnakesLaddersEngine.applyDiceRoll(s1, "u2", 6, "act2", "Bob", 3000L)
        val s2 = (res2 as SnakesLaddersTurnResult.Accepted).state
        assertEquals(6, s2.positions["u2"])
        assertEquals("u2", s2.currentTurnUid)

        // Place u2 on 24 and roll 3 -> lands on snake head 27 -> slides to 5
        val nearSnake = s2.copy(positions = s2.positions.toMutableMap().apply { put("u2", 24) })
        val res3 = SnakesLaddersEngine.applyDiceRoll(nearSnake, "u2", 3, "act3", "Bob", 4000L)
        val s3 = (res3 as SnakesLaddersTurnResult.Accepted).state
        assertEquals(5, s3.positions["u2"])
        assertEquals(SnakesLaddersMoveKind.SNAKE_SLIDE, s3.lastMoveKind)
        assertEquals("u1", s3.currentTurnUid)
    }

    @Test
    fun `exact finish stays on overshoot while bounce back reflects and applies square 99 snake`() {
        val exactInit = SnakesLaddersEngine.createInitialState(testRoom(SnakesLaddersFinishRule.EXACT_ROLL_REQUIRED))
            .copy(positions = mapOf("u1" to 97, "u2" to 50))

        // Overshoot 97 + 5 = 102 stays at 97
        val exactStay = (SnakesLaddersEngine.applyDiceRoll(exactInit, "u1", 5, "e1") as SnakesLaddersTurnResult.Accepted).state
        assertEquals(97, exactStay.positions["u1"])
        assertEquals(SnakesLaddersMoveKind.OVERSHOOT_STAY, exactStay.lastMoveKind)

        // Exact roll 3 from 97 -> 100 wins
        val exactWin = (SnakesLaddersEngine.applyDiceRoll(exactInit, "u1", 3, "e2") as SnakesLaddersTurnResult.Accepted).state
        assertEquals(100, exactWin.positions["u1"])
        assertEquals(SnakesLaddersRoomStatus.COMPLETED, exactWin.status)
        assertEquals("u1", exactWin.winnerUid)

        // Bounce back: 97 + 4 = 101 -> reflects to 99 -> snake 99->41!
        val bounceInit = SnakesLaddersEngine.createInitialState(testRoom(SnakesLaddersFinishRule.BOUNCE_BACK))
            .copy(positions = mapOf("u1" to 97, "u2" to 50))
        val bounced = (SnakesLaddersEngine.applyDiceRoll(bounceInit, "u1", 4, "b1") as SnakesLaddersTurnResult.Accepted).state
        assertEquals(41, bounced.positions["u1"])
        assertEquals(SnakesLaddersMoveKind.SNAKE_SLIDE, bounced.lastMoveKind)
    }

    @Test
    fun `cross game invitation defaults to ROYAL_LUDO and supports SNAKES_LADDERS suite`() {
        val ludoInvite = LudoInvitation(
            invitationId = "i1",
            senderUid = "u1",
            senderName = "Alice",
            senderPhotoUrl = null,
            senderPlayerId = "KSH-111111",
            mode = LudoGameMode.CLASSIC,
            capacity = LudoMatchCapacity.TWO_PLAYER,
            playTier = LudoPlayTier.FREE_PLAY,
            roomCode = "AB12CD"
        )
        assertEquals("ROYAL_LUDO", ludoInvite.gameSuite)
        val slInvite = ludoInvite.copy(gameSuite = "SNAKES_LADDERS", gameVariantLabel = "Snakes & Ladders • Exact 100 Finish")
        assertEquals("SNAKES_LADDERS", slInvite.gameSuite)
    }

    @Test
    fun `4-player turn rotation cycles seats in order and validateHostStartMatch enforces host and readiness`() {
        val members = (0 until 4).map { idx ->
            SnakesLaddersMember(
                uid = "u${idx + 1}",
                displayName = "P${idx + 1}",
                photoUrl = null,
                playerId = "KSH-30000${idx + 1}",
                seatIndex = idx,
                tokenColor = SnakesLaddersColor.entries[idx],
                isHost = idx == 0,
                isReady = true,
                isOnline = true
            )
        }
        val fullReadyRoom = SnakesLaddersRoom(
            roomId = "sl_4p",
            roomCode = "QR7892",
            roomType = SnakesLaddersRoomType.PRIVATE,
            status = SnakesLaddersRoomStatus.READY,
            maxPlayers = SnakesLaddersCapacity.FOUR_PLAYER,
            finishRule = SnakesLaddersFinishRule.EXACT_ROLL_REQUIRED,
            hostUid = "u1",
            members = members
        )

        // Non-host cannot start
        assertTrue(SnakesLaddersEngine.validateHostStartMatch(fullReadyRoom, "u2") != null)
        // Unready member blocks start
        val unreadyRoom = fullReadyRoom.copy(members = members.mapIndexed { i, m -> if (i == 2) m.copy(isReady = false) else m })
        assertTrue(SnakesLaddersEngine.validateHostStartMatch(unreadyRoom, "u1") != null)
        // Host with all ready passes
        assertEquals(null, SnakesLaddersEngine.validateHostStartMatch(fullReadyRoom, "u1"))

        var state = SnakesLaddersEngine.createInitialState(fullReadyRoom, nowMillis = 1000L)
        listOf("u1" to "u2", "u2" to "u3", "u3" to "u4", "u4" to "u1").forEachIndexed { idx, (actor, expectedNext) ->
            assertEquals(actor, state.currentTurnUid)
            state = (SnakesLaddersEngine.applyDiceRoll(state, actor, 2, "turn_$idx", "P${idx + 1}", 2000L + idx) as SnakesLaddersTurnResult.Accepted).state
            assertEquals(expectedNext, state.currentTurnUid)
        }
    }
}
