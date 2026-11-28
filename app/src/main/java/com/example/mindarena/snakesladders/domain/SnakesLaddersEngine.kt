package com.example.mindarena.snakesladders.domain

import com.example.mindarena.ludo.domain.model.LudoRuleSection
import java.security.SecureRandom

data class BoardCellFraction(
    val colCenter: Float,
    val rowCenter: Float
)

sealed interface SnakesLaddersTurnResult {
    data class Accepted(val state: SnakesLaddersState) : SnakesLaddersTurnResult
    data class Rejected(val reason: String) : SnakesLaddersTurnResult
}

/**
 * Pure Kotlin validated 1–100 Snakes & Ladders game engine.
 * Zero Android/Firebase dependencies so all geometry, transitions, and edge cases are 100% unit-testable.
 */
object SnakesLaddersEngine {

    const val BOARD_VERSION = 1
    const val MAX_CELL = 100
    const val START_CELL = 0
    const val MAX_PROCESSED_ACTIONS = 48

    private val secureRandom = SecureRandom()

    /**
     * Fixed validated board configuration: 7 ladders + 7 snakes, 28 strictly distinct endpoints in 2..99.
     * Positions never randomize mid-match or on reload.
     */
    val BOARD_LINKS: List<SnakeOrLadderLink> = listOf(
        // Ladders (bottom -> top)
        SnakeOrLadderLink("ladder_1", startCell = 4, endCell = 25, isLadder = true),
        SnakeOrLadderLink("ladder_2", startCell = 13, endCell = 46, isLadder = true),
        SnakeOrLadderLink("ladder_3", startCell = 33, endCell = 49, isLadder = true),
        SnakeOrLadderLink("ladder_4", startCell = 42, endCell = 63, isLadder = true),
        SnakeOrLadderLink("ladder_5", startCell = 50, endCell = 69, isLadder = true),
        SnakeOrLadderLink("ladder_6", startCell = 62, endCell = 81, isLadder = true),
        SnakeOrLadderLink("ladder_7", startCell = 74, endCell = 92, isLadder = true),
        // Snakes (head -> tail)
        SnakeOrLadderLink("snake_1", startCell = 27, endCell = 5, isLadder = false),
        SnakeOrLadderLink("snake_2", startCell = 40, endCell = 3, isLadder = false),
        SnakeOrLadderLink("snake_3", startCell = 43, endCell = 18, isLadder = false),
        SnakeOrLadderLink("snake_4", startCell = 54, endCell = 31, isLadder = false),
        SnakeOrLadderLink("snake_5", startCell = 66, endCell = 45, isLadder = false),
        SnakeOrLadderLink("snake_6", startCell = 89, endCell = 53, isLadder = false),
        SnakeOrLadderLink("snake_7", startCell = 99, endCell = 41, isLadder = false)
    )

    private val linkByStartCell: Map<Int, SnakeOrLadderLink> = BOARD_LINKS.associateBy { it.startCell }

    fun validateBoardConfiguration(links: List<SnakeOrLadderLink> = BOARD_LINKS): Boolean {
        val starts = links.map { it.startCell }
        val ends = links.map { it.endCell }
        if (starts.size != starts.toSet().size) return false
        if ((starts + ends).size != (starts + ends).toSet().size) return false
        return links.all { link ->
            link.startCell in 2..99 &&
                link.endCell in 2..99 &&
                if (link.isLadder) link.endCell > link.startCell else link.endCell < link.startCell
        }
    }

    fun rollDice(): Int = secureRandom.nextInt(6) + 1

    /**
     * Alternating-row (boustrophedon) 1–100 grid:
     * Row 9 (bottom): 1..10 Left -> Right
     * Row 8: 11..20 Right -> Left
     * ...
     * Row 0 (top): 91..100 Right -> Left (100 is at top-left col=0.5, row=0.5).
     */
    fun cellToGridCenter(cell: Int): BoardCellFraction {
        if (cell <= 0) return BoardCellFraction(colCenter = 0.5f, rowCenter = 9.5f)
        val clamped = cell.coerceIn(1, MAX_CELL)
        val zeroBased = clamped - 1
        val bottomRow = zeroBased / 10 // 0 = bottom row (1..10), 9 = top row (91..100)
        val posInRow = zeroBased % 10
        val col = if (bottomRow % 2 == 0) posInRow else (9 - posInRow)
        val topRow = 9 - bottomRow
        return BoardCellFraction(
            colCenter = col + 0.5f,
            rowCenter = topRow + 0.5f
        )
    }

    /**
     * Returns cell number (1..100) for visual grid position (topRow 0..9, col 0..9).
     */
    fun gridCellAt(topRow: Int, col: Int): Int {
        val bottomRow = 9 - topRow.coerceIn(0, 9)
        val offset = if (bottomRow % 2 == 0) col.coerceIn(0, 9) else (9 - col.coerceIn(0, 9))
        return bottomRow * 10 + offset + 1
    }

    fun createInitialState(
        room: SnakesLaddersRoom,
        nowMillis: Long = System.currentTimeMillis()
    ): SnakesLaddersState {
        val ordered = room.members.sortedBy { it.seatIndex }
        val orderUids = ordered.map { it.uid }
        val seatColors = ordered.associate { it.uid to it.tokenColor }
        val positions = orderUids.associateWith { START_CELL }
        val firstUid = orderUids.firstOrNull().orEmpty()
        return SnakesLaddersState(
            roomId = room.roomId,
            boardVersion = BOARD_VERSION,
            finishRule = room.finishRule,
            turnOrderUids = orderUids,
            seatColors = seatColors,
            positions = positions,
            currentTurnUid = firstUid,
            status = SnakesLaddersRoomStatus.ACTIVE,
            turnNumber = 1,
            actionSequence = 0L,
            lastActionSummary = "Match started! ${ordered.firstOrNull()?.displayName ?: "Player 1"} rolls first.",
            turnUpdatedAt = nowMillis
        )
    }

    fun validateHostStartMatch(room: SnakesLaddersRoom, requesterUid: String): String? {
        if (room.hostUid != requesterUid) return "Only the room host can start the match."
        if (room.status == SnakesLaddersRoomStatus.ACTIVE) return "Match already in progress."
        if (room.members.size < 2) return "Wait for at least 2 real players to join."
        if (room.members.any { !it.isReady }) return "All seated players must tap Ready first."
        return null
    }

    fun applyDiceRoll(
        state: SnakesLaddersState,
        actorUid: String,
        diceRoll: Int,
        actionId: String,
        playerDisplayName: String = "Player",
        nowMillis: Long = System.currentTimeMillis()
    ): SnakesLaddersTurnResult {
        if (state.status != SnakesLaddersRoomStatus.ACTIVE) {
            return SnakesLaddersTurnResult.Rejected("Match is already finished.")
        }
        if (actorUid != state.currentTurnUid) {
            return SnakesLaddersTurnResult.Rejected("It is not your turn.")
        }
        if (diceRoll !in 1..6) {
            return SnakesLaddersTurnResult.Rejected("Invalid dice roll ($diceRoll).")
        }
        if (actionId in state.processedActionIds) {
            return SnakesLaddersTurnResult.Rejected("Duplicate action already processed.")
        }

        val currentPos = state.positions[actorUid] ?: START_CELL
        val rawTarget = currentPos + diceRoll

        var landedCell = rawTarget
        var finalCell = rawTarget
        var moveKind = SnakesLaddersMoveKind.NORMAL_STEP
        var climbedLadder = false
        var hitSnake = false

        if (rawTarget > MAX_CELL) {
            if (state.finishRule == SnakesLaddersFinishRule.EXACT_ROLL_REQUIRED) {
                landedCell = currentPos
                finalCell = currentPos
                moveKind = SnakesLaddersMoveKind.OVERSHOOT_STAY
            } else {
                val overshoot = rawTarget - MAX_CELL
                landedCell = (MAX_CELL - overshoot).coerceAtLeast(1)
                val link = linkByStartCell[landedCell]
                if (link != null) {
                    finalCell = link.endCell
                    if (link.isLadder) {
                        climbedLadder = true
                        moveKind = SnakesLaddersMoveKind.LADDER_CLIMB
                    } else {
                        hitSnake = true
                        moveKind = SnakesLaddersMoveKind.SNAKE_SLIDE
                    }
                } else {
                    finalCell = landedCell
                    moveKind = SnakesLaddersMoveKind.BOUNCE_MOVE
                }
            }
        } else if (rawTarget == MAX_CELL) {
            landedCell = MAX_CELL
            finalCell = MAX_CELL
            moveKind = SnakesLaddersMoveKind.VICTORY
        } else {
            val link = linkByStartCell[rawTarget]
            if (link != null) {
                finalCell = link.endCell
                if (link.isLadder) {
                    climbedLadder = true
                    moveKind = SnakesLaddersMoveKind.LADDER_CLIMB
                } else {
                    hitSnake = true
                    moveKind = SnakesLaddersMoveKind.SNAKE_SLIDE
                }
            }
        }

        val updatedPositions = state.positions.toMutableMap().apply {
            this[actorUid] = finalCell
        }
        val updatedRolls = state.rollsByUid.toMutableMap().apply {
            this[actorUid] = (this[actorUid] ?: 0) + 1
        }
        val updatedLadders = state.laddersByUid.toMutableMap().apply {
            if (climbedLadder) this[actorUid] = (this[actorUid] ?: 0) + 1
        }
        val updatedSnakes = state.snakesByUid.toMutableMap().apply {
            if (hitSnake) this[actorUid] = (this[actorUid] ?: 0) + 1
        }

        val won = finalCell == MAX_CELL
        val extraTurn = !won && diceRoll == 6
        val nextTurnUid = when {
            won -> actorUid
            extraTurn -> actorUid
            else -> nextUidAfter(state.turnOrderUids, actorUid)
        }

        val placements = if (won) {
            state.turnOrderUids.sortedByDescending { updatedPositions[it] ?: 0 }
        } else {
            emptyList()
        }

        val summary = when (moveKind) {
            SnakesLaddersMoveKind.VICTORY -> "$playerDisplayName rolled $diceRoll and reached Square 100! Victory!"
            SnakesLaddersMoveKind.LADDER_CLIMB -> "$playerDisplayName rolled $diceRoll -> climbed ladder $landedCell -> $finalCell!" +
                if (extraTurn) " Bonus roll!" else ""
            SnakesLaddersMoveKind.SNAKE_SLIDE -> "$playerDisplayName rolled $diceRoll -> snake slide $landedCell -> $finalCell!" +
                if (extraTurn) " Bonus roll!" else ""
            SnakesLaddersMoveKind.OVERSHOOT_STAY -> "$playerDisplayName rolled $diceRoll (needs ${MAX_CELL - currentPos} for 100)." +
                if (extraTurn) " Bonus roll!" else ""
            SnakesLaddersMoveKind.BOUNCE_MOVE -> "$playerDisplayName rolled $diceRoll -> bounced back to $finalCell." +
                if (extraTurn) " Bonus roll!" else ""
            else -> "$playerDisplayName rolled $diceRoll -> moved to Square $finalCell." +
                if (extraTurn) " Bonus roll!" else ""
        }

        val updatedActionIds = (state.processedActionIds + actionId)
            .toList()
            .takeLast(MAX_PROCESSED_ACTIONS)
            .toSet()

        return SnakesLaddersTurnResult.Accepted(
            state.copy(
                positions = updatedPositions,
                currentTurnUid = nextTurnUid,
                lastDiceRoll = diceRoll,
                lastActorUid = actorUid,
                lastFromCell = currentPos,
                lastLandedCell = landedCell,
                lastFinalCell = finalCell,
                lastMoveKind = moveKind,
                turnNumber = state.turnNumber + 1,
                actionSequence = state.actionSequence + 1L,
                processedActionIds = updatedActionIds,
                status = if (won) SnakesLaddersRoomStatus.COMPLETED else SnakesLaddersRoomStatus.ACTIVE,
                winnerUid = if (won) actorUid else null,
                placements = placements,
                rollsByUid = updatedRolls,
                laddersByUid = updatedLadders,
                snakesByUid = updatedSnakes,
                lastActionSummary = summary,
                turnUpdatedAt = nowMillis
            )
        )
    }

    private fun nextUidAfter(order: List<String>, currentUid: String): String {
        if (order.isEmpty()) return currentUid
        val idx = order.indexOf(currentUid)
        if (idx < 0) return order.first()
        return order[(idx + 1) % order.size]
    }

    fun officialRules(): List<LudoRuleSection> = listOf(
        LudoRuleSection(
            id = "sl_board",
            title = "1. Classic 1–100 Alternating Board",
            badge = "BOARD",
            summary = "Climb from Square 1 to Square 100 across alternating left-to-right and right-to-left rows.",
            bulletPoints = listOf(
                "All players start before Square 1 and advance forward by the exact value rolled on a 6-sided die.",
                "Rolling a 6 grants an extra bonus roll."
            )
        ),
        LudoRuleSection(
            id = "sl_warps",
            title = "2. Ladders & Snakes",
            badge = "WARPS",
            summary = "7 fixed ladders propel your token upward, while 7 serpents slide your token down.",
            bulletPoints = listOf(
                "Landing on the bottom of a ladder climbs immediately to its upper square.",
                "Landing on a snake head slides immediately down to its tail square."
            )
        ),
        LudoRuleSection(
            id = "sl_finish",
            title = "3. Reaching Square 100",
            badge = "VICTORY",
            summary = "Configurable finish rule chosen by the host before starting the match.",
            bulletPoints = listOf(
                "Exact 100 Finish: If your roll overshoots 100, your token stays on its current square.",
                "Bounce Back 100: Overshooting 100 reflects backward from 100 (and any snake/ladder at the bounced square triggers)."
            )
        ),
        LudoRuleSection(
            id = "sl_fair_play",
            title = "4. Free Casual Online Play",
            badge = "FAIR PLAY",
            summary = "100% free-to-enter real authenticated multiplayer with no ads or wagering.",
            bulletPoints = listOf(
                "Supports 2, 3, or 4 real online players via Quick Play, Private Rooms, and KSH Friend Invites.",
                "Match results and stats are stored separately in your Snakes & Ladders archive."
            )
        )
    )
}
