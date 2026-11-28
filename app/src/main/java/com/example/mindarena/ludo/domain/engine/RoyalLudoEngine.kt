package com.example.mindarena.ludo.domain.engine

import com.example.mindarena.ludo.domain.model.LudoChatMessage
import com.example.mindarena.ludo.domain.model.LudoGameMode
import com.example.mindarena.ludo.domain.model.LudoInvitation
import com.example.mindarena.ludo.domain.model.LudoInvitationStatus
import com.example.mindarena.ludo.domain.model.LudoMatchCapacity
import com.example.mindarena.ludo.domain.model.LudoMatchFormat
import com.example.mindarena.ludo.domain.model.LudoPlayer
import com.example.mindarena.ludo.domain.model.LudoProfile
import com.example.mindarena.ludo.domain.model.LudoRoom
import com.example.mindarena.ludo.domain.model.LudoRoomMember
import com.example.mindarena.ludo.domain.model.LudoRoomStatus
import com.example.mindarena.ludo.domain.model.LudoRuleSection
import com.example.mindarena.ludo.domain.model.LudoTokenColor
import java.security.SecureRandom
import java.util.Random

enum class LudoEngineStatus {
    IN_PROGRESS,
    COMPLETED
}

enum class LudoActionType {
    ROLL_DICE,
    MOVE_TOKEN
}

data class LudoCapturedToken(
    val victimUid: String,
    val victimTokenIndex: Int,
    val fromGlobalSquare: Int
)

data class LudoEngineState(
    val roomId: String,
    val gameMode: LudoGameMode,
    val turnOrderUids: List<String>,
    val seatColors: Map<String, LudoTokenColor>,
    val currentTurnUid: String,
    val diceValue: Int? = null,
    val diceRolled: Boolean = false,
    val consecutiveSixes: Int = 0,
    val turnNumber: Int = 1,
    val actionSequence: Long = 0L,
    val processedActionIds: Set<String> = emptySet(),
    val tokens: Map<String, List<Int>>,
    val status: LudoEngineStatus = LudoEngineStatus.IN_PROGRESS,
    val winnerUid: String? = null,
    val placements: List<String> = emptyList(),
    val lastActionSummary: String = "Match started. Roll dice to begin.",
    val lastActionId: String? = null,
    val turnUpdatedAt: Long = 0L,
    val matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(
        null,
        if (turnOrderUids.size <= 2) LudoMatchCapacity.TWO_PLAYER else LudoMatchCapacity.FOUR_PLAYER
    ),
    val teamAssignments: Map<String, String> = emptyMap(),
    val winningTeamId: String? = null,
    val finishedPlayerOrder: List<String> = emptyList(),
    val capturesByUid: Map<String, Int> = emptyMap(),
    val finishedTokensByUid: Map<String, Int> = emptyMap(),
    val safeMovesByUid: Map<String, Int> = emptyMap(),
    val validMovesByUid: Map<String, Int> = emptyMap()
) {
    fun legalMovableTokenIndices(uid: String): List<Int> {
        if (status != LudoEngineStatus.IN_PROGRESS || uid != currentTurnUid || !diceRolled) {
            return emptyList()
        }
        val roll = diceValue ?: return emptyList()
        return RoyalLudoEngine.computeLegalTokenIndices(
            playerTokens = tokens[uid].orEmpty(),
            diceRoll = roll
        )
    }
}

sealed interface LudoEngineResult {
    data class Accepted(
        val state: LudoEngineState,
        val captured: List<LudoCapturedToken> = emptyList(),
        val finishedToken: Boolean = false,
        val autoPassed: Boolean = false,
        val forfeitedThreeSixes: Boolean = false,
        val matchCompleted: Boolean = false
    ) : LudoEngineResult

    data class Rejected(val reason: String) : LudoEngineResult
}

data class BoardGridPoint(
    val xCells: Float,
    val yCells: Float
)

/**
 * Pure Kotlin Royal Ludo rules engine and validator.
 * Zero Android/Firebase dependencies so every rule, coordinate, and edge case is 100% unit-testable.
 *
 * Geometry aligns 1:1 with RoyalLudoBoardCanvas (15x15 cells):
 * - progress = -1 : Inside player's 6x6 Home Base cradle
 * - progress = 0..50 : 51 outer squares visited clockwise from color start square (50 steps from start)
 * - progress = 51..55 : 5 private colored home-stretch squares
 * - progress = 56 : Inside central 3x3 Royal Crown finishing triangle
 */
object RoyalLudoEngine {

    const val TOKEN_BASE_PROGRESS = -1
    const val LAST_OUTER_PROGRESS = 50
    const val HOME_STRETCH_START_PROGRESS = 51
    const val HOME_FINISHED_PROGRESS = 56
    const val OUTER_CIRCUIT_LENGTH = 52
    const val MAX_CHAT_MESSAGE_LENGTH = 180
    const val MAX_PROCESSED_ACTIONS_RETAINED = 40

    private val ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()
    private val ROOM_CODE_REGEX = Regex("^[A-HJ-NP-Z2-9]{6}$")
    private val secureRandom = SecureRandom()

    val CLOCKWISE_TABLE_COLORS = listOf(
        LudoTokenColor.RED,
        LudoTokenColor.GREEN,
        LudoTokenColor.YELLOW,
        LudoTokenColor.BLUE
    )

    /**
     * 8 protected Safe Squares on the 52-cell outer loop:
     * 4 Start squares (0=RED, 13=GREEN, 26=YELLOW, 39=BLUE)
     * 4 Star squares  (8=(6,2), 21=(12,6), 34=(8,12), 47=(2,8))
     */
    val SAFE_GLOBAL_INDICES: Set<Int> = setOf(0, 8, 13, 21, 26, 34, 39, 47)

    /**
     * Exact 52-cell outer clockwise track (col, row) matching RoyalLudoBoardCanvas.
     */
    val OUTER_PATH_CELLS: List<Pair<Int, Int>> = listOf(
        1 to 6,   // 0: RED START
        2 to 6,   // 1
        3 to 6,   // 2
        4 to 6,   // 3
        5 to 6,   // 4
        6 to 5,   // 5
        6 to 4,   // 6
        6 to 3,   // 7
        6 to 2,   // 8: STAR SAFE
        6 to 1,   // 9
        6 to 0,   // 10
        7 to 0,   // 11: GREEN HOME GATE
        8 to 0,   // 12
        8 to 1,   // 13: GREEN START
        8 to 2,   // 14
        8 to 3,   // 15
        8 to 4,   // 16
        8 to 5,   // 17
        9 to 6,   // 18
        10 to 6,  // 19
        11 to 6,  // 20
        12 to 6,  // 21: STAR SAFE
        13 to 6,  // 22
        14 to 6,  // 23
        14 to 7,  // 24: YELLOW HOME GATE
        14 to 8,  // 25
        13 to 8,  // 26: YELLOW START
        12 to 8,  // 27
        11 to 8,  // 28
        10 to 8,  // 29
        9 to 8,   // 30
        8 to 9,   // 31
        8 to 10,  // 32
        8 to 11,  // 33
        8 to 12,  // 34: STAR SAFE
        8 to 13,  // 35
        8 to 14,  // 36
        7 to 14,  // 37: BLUE HOME GATE
        6 to 14,  // 38
        6 to 13,  // 39: BLUE START
        6 to 12,  // 40
        6 to 11,  // 41
        6 to 10,  // 42
        6 to 9,   // 43
        5 to 8,   // 44
        4 to 8,   // 45
        3 to 8,   // 46
        2 to 8,   // 47: STAR SAFE
        1 to 8,   // 48
        0 to 8,   // 49
        0 to 7,   // 50: RED HOME GATE
        0 to 6    // 51
    )

    fun startIndexFor(color: LudoTokenColor): Int = when (color) {
        LudoTokenColor.RED -> 0
        LudoTokenColor.GREEN -> 13
        LudoTokenColor.YELLOW -> 26
        LudoTokenColor.BLUE -> 39
    }

    fun oppositeColorFor(color: LudoTokenColor): LudoTokenColor = when (color) {
        LudoTokenColor.BLUE -> LudoTokenColor.GREEN
        LudoTokenColor.RED -> LudoTokenColor.YELLOW
        LudoTokenColor.GREEN -> LudoTokenColor.BLUE
        LudoTokenColor.YELLOW -> LudoTokenColor.RED
    }

    fun availableColorsForCapacity(
        capacity: LudoMatchCapacity,
        existingColors: Collection<LudoTokenColor>
    ): List<LudoTokenColor> {
        val taken = existingColors.toSet()
        return if (capacity == LudoMatchCapacity.TWO_PLAYER && taken.size == 1) {
            val first = taken.first()
            listOf(oppositeColorFor(first))
        } else {
            CLOCKWISE_TABLE_COLORS.filterNot { it in taken }
        }
    }

    fun generateCandidatePlayerId(random: Random = secureRandom): String {
        val number = random.nextInt(1_000_000)
        return "KSH-%06d".format(number)
    }

    fun generatePrivateRoomCode(random: Random = secureRandom): String {
        return buildString(6) {
            repeat(6) {
                append(ROOM_CODE_ALPHABET[random.nextInt(ROOM_CODE_ALPHABET.size)])
            }
        }
    }

    fun normalizeRoomCode(raw: String): String {
        return raw.trim().uppercase().replace("-", "").replace(" ", "")
    }

    fun isValidRoomCodeFormat(raw: String): Boolean {
        val normalized = normalizeRoomCode(raw)
        return ROOM_CODE_REGEX.matches(normalized)
    }

    fun canTransitionRoomStatus(from: LudoRoomStatus, to: LudoRoomStatus): Boolean {
        if (from == to) return true
        return when (from) {
            LudoRoomStatus.WAITING -> to in setOf(
                LudoRoomStatus.READY,
                LudoRoomStatus.STARTING,
                LudoRoomStatus.IN_PROGRESS,
                LudoRoomStatus.CANCELLED,
                LudoRoomStatus.EXPIRED
            )
            LudoRoomStatus.READY -> to in setOf(
                LudoRoomStatus.WAITING,
                LudoRoomStatus.STARTING,
                LudoRoomStatus.IN_PROGRESS,
                LudoRoomStatus.CANCELLED,
                LudoRoomStatus.EXPIRED
            )
            LudoRoomStatus.STARTING -> to in setOf(
                LudoRoomStatus.IN_PROGRESS,
                LudoRoomStatus.WAITING,
                LudoRoomStatus.CANCELLED
            )
            LudoRoomStatus.IN_PROGRESS -> to in setOf(
                LudoRoomStatus.COMPLETED,
                LudoRoomStatus.CANCELLED
            )
            LudoRoomStatus.COMPLETED,
            LudoRoomStatus.CANCELLED,
            LudoRoomStatus.EXPIRED -> false
        }
    }

    fun validateHostStartMatch(room: LudoRoom, requesterUid: String): String? {
        if (requesterUid.isBlank() || requesterUid != room.hostUid) {
            return "Only the room host can start this match."
        }
        if (room.status != LudoRoomStatus.WAITING && room.status != LudoRoomStatus.READY) {
            return "Room is not ready to start (${room.status.name})."
        }
        if (room.members.size != room.maxPlayers.playerCount) {
            return "Need ${room.maxPlayers.playerCount} seated players before starting (${room.members.size}/${room.maxPlayers.playerCount})."
        }
        if (room.members.any { !it.isReady }) {
            return "All seated players must tap Ready before starting."
        }
        val distinctColors = room.members.map { it.tokenColor }.toSet()
        if (distinctColors.size != room.members.size) {
            return "Each player must hold a unique token color."
        }
        return null
    }

    fun createInitialState(
        roomId: String,
        gameMode: LudoGameMode,
        members: List<LudoRoomMember>,
        nowMillis: Long = System.currentTimeMillis(),
        matchFormat: LudoMatchFormat = LudoMatchFormat.fromRawOrCapacity(
            null,
            if (members.size <= 2) LudoMatchCapacity.TWO_PLAYER else LudoMatchCapacity.FOUR_PLAYER
        ),
        teamAssignments: Map<String, String> = emptyMap()
    ): LudoEngineState {
        require(members.size >= 2) { "At least 2 players are required to start Royal Ludo." }
        val orderedMembers = members.sortedBy { CLOCKWISE_TABLE_COLORS.indexOf(it.tokenColor) }
        val turnOrder = orderedMembers.map { it.uid }
        val seatColors = orderedMembers.associate { it.uid to it.tokenColor }
        val resolvedTeams = if (matchFormat.isTeamFormat) {
            orderedMembers.mapIndexedNotNull { idx, m ->
                val team = teamAssignments[m.uid]
                    ?: m.teamId
                    ?: LudoMatchFormat.defaultTeamIdForSeatColor(matchFormat, m.tokenColor, idx)
                team?.let { m.uid to it }
            }.toMap()
        } else {
            emptyMap()
        }
        val tokensPerPlayer = gameMode.tokensPerPlayer
        val tokenMap = orderedMembers.associate { member ->
            member.uid to List(tokensPerPlayer) { TOKEN_BASE_PROGRESS }
        }
        val zeroCounts = turnOrder.associateWith { 0 }
        return LudoEngineState(
            roomId = roomId,
            gameMode = gameMode,
            turnOrderUids = turnOrder,
            seatColors = seatColors,
            currentTurnUid = turnOrder.first(),
            diceValue = null,
            diceRolled = false,
            consecutiveSixes = 0,
            turnNumber = 1,
            actionSequence = 0L,
            processedActionIds = emptySet(),
            tokens = tokenMap,
            status = LudoEngineStatus.IN_PROGRESS,
            winnerUid = null,
            placements = emptyList(),
            lastActionSummary = "Match live • ${orderedMembers.first().displayName}'s turn to roll.",
            lastActionId = null,
            turnUpdatedAt = nowMillis,
            matchFormat = matchFormat,
            teamAssignments = resolvedTeams,
            winningTeamId = null,
            finishedPlayerOrder = emptyList(),
            capturesByUid = zeroCounts,
            finishedTokensByUid = zeroCounts,
            safeMovesByUid = zeroCounts,
            validMovesByUid = zeroCounts
        )
    }

    fun rollRandomDice(random: Random = secureRandom): Int = random.nextInt(6) + 1

    fun toGlobalSquare(color: LudoTokenColor, progress: Int): Int? {
        if (progress !in 0..LAST_OUTER_PROGRESS) return null
        return (startIndexFor(color) + progress) % OUTER_CIRCUIT_LENGTH
    }

    fun isSafeGlobalSquare(globalSquare: Int?): Boolean {
        return globalSquare != null && globalSquare in SAFE_GLOBAL_INDICES
    }

    fun computeLegalTokenIndices(
        playerTokens: List<Int>,
        diceRoll: Int
    ): List<Int> {
        if (diceRoll !in 1..6) return emptyList()
        return playerTokens.mapIndexedNotNull { index, progress ->
            val canMove = when {
                progress == TOKEN_BASE_PROGRESS -> diceRoll == 6
                progress in 0 until HOME_FINISHED_PROGRESS -> progress + diceRoll <= HOME_FINISHED_PROGRESS
                else -> false
            }
            if (canMove) index else null
        }
    }

    fun rollDice(
        state: LudoEngineState,
        actorUid: String,
        diceRoll: Int,
        actionId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): LudoEngineResult {
        if (state.status != LudoEngineStatus.IN_PROGRESS) {
            return LudoEngineResult.Rejected("Match has already ended.")
        }
        if (actorUid != state.currentTurnUid) {
            return LudoEngineResult.Rejected("Wait for your turn.")
        }
        if (state.diceRolled) {
            return LudoEngineResult.Rejected("Dice already rolled this turn. Select a highlighted token.")
        }
        if (diceRoll !in 1..6) {
            return LudoEngineResult.Rejected("Invalid dice value: $diceRoll.")
        }
        if (actionId.isBlank() || actionId in state.processedActionIds || actionId == state.lastActionId) {
            return LudoEngineResult.Rejected("Duplicate or invalid dice action.")
        }

        val updatedActions = appendActionId(state.processedActionIds, actionId)
        val nextSixCount = if (diceRoll == 6) state.consecutiveSixes + 1 else 0

        // Rule: Three consecutive 6s forfeit the turn cleanly
        if (nextSixCount >= 3) {
            val nextUid = nextActiveTurnUid(state.turnOrderUids, actorUid, state.tokens)
            val nextState = state.copy(
                currentTurnUid = nextUid,
                diceValue = 6,
                diceRolled = false,
                consecutiveSixes = 0,
                turnNumber = state.turnNumber + 1,
                actionSequence = state.actionSequence + 1L,
                processedActionIds = updatedActions,
                lastActionSummary = "Three consecutive 6s! Turn forfeited.",
                lastActionId = actionId,
                turnUpdatedAt = nowMillis
            )
            return LudoEngineResult.Accepted(
                state = nextState,
                forfeitedThreeSixes = true
            )
        }

        val playerTokens = state.tokens[actorUid].orEmpty()
        val legalIndices = computeLegalTokenIndices(playerTokens, diceRoll)

        // Rule: If no legal move exists after rolling, auto-pass turn cleanly
        if (legalIndices.isEmpty()) {
            val nextUid = nextActiveTurnUid(state.turnOrderUids, actorUid, state.tokens)
            val nextState = state.copy(
                currentTurnUid = nextUid,
                diceValue = diceRoll,
                diceRolled = false,
                consecutiveSixes = 0,
                turnNumber = state.turnNumber + 1,
                actionSequence = state.actionSequence + 1L,
                processedActionIds = updatedActions,
                lastActionSummary = "Rolled $diceRoll • No legal moves. Turn passed.",
                lastActionId = actionId,
                turnUpdatedAt = nowMillis
            )
            return LudoEngineResult.Accepted(
                state = nextState,
                autoPassed = true
            )
        }

        val nextState = state.copy(
            diceValue = diceRoll,
            diceRolled = true,
            consecutiveSixes = nextSixCount,
            actionSequence = state.actionSequence + 1L,
            processedActionIds = updatedActions,
            lastActionSummary = "Rolled $diceRoll • Tap a highlighted token.",
            lastActionId = actionId,
            turnUpdatedAt = nowMillis
        )
        return LudoEngineResult.Accepted(state = nextState)
    }

    fun applyMove(
        state: LudoEngineState,
        actorUid: String,
        tokenIndex: Int,
        actionId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): LudoEngineResult {
        if (state.status != LudoEngineStatus.IN_PROGRESS) {
            return LudoEngineResult.Rejected("Match has already ended.")
        }
        if (actorUid != state.currentTurnUid) {
            return LudoEngineResult.Rejected("Wait for your turn.")
        }
        if (!state.diceRolled) {
            return LudoEngineResult.Rejected("Roll the dice before moving a token.")
        }
        val dice = state.diceValue ?: return LudoEngineResult.Rejected("Missing dice roll.")
        if (actionId.isBlank() || actionId in state.processedActionIds || actionId == state.lastActionId) {
            return LudoEngineResult.Rejected("Duplicate or invalid move action.")
        }

        val actorTokens = state.tokens[actorUid]?.toMutableList()
            ?: return LudoEngineResult.Rejected("Player is not seated in this match.")
        if (tokenIndex !in actorTokens.indices) {
            return LudoEngineResult.Rejected("Token index $tokenIndex is out of bounds.")
        }

        val legalIndices = computeLegalTokenIndices(actorTokens, dice)
        if (tokenIndex !in legalIndices) {
            return LudoEngineResult.Rejected("Token #${tokenIndex + 1} cannot move with roll $dice.")
        }

        val currentProgress = actorTokens[tokenIndex]
        val newProgress = if (currentProgress == TOKEN_BASE_PROGRESS) 0 else currentProgress + dice
        actorTokens[tokenIndex] = newProgress

        val updatedTokens = state.tokens.toMutableMap()
        updatedTokens[actorUid] = actorTokens.toList()

        val actorColor = state.seatColors[actorUid]
            ?: return LudoEngineResult.Rejected("Missing token color for player.")
        val actorTeamId = state.teamAssignments[actorUid]

        // Check capture on unprotected outer square (teammates cannot capture each other in Team mode)
        val capturedList = mutableListOf<LudoCapturedToken>()
        val landingGlobal = toGlobalSquare(actorColor, newProgress)
        if (landingGlobal != null && !isSafeGlobalSquare(landingGlobal)) {
            state.turnOrderUids.forEach { otherUid ->
                if (otherUid != actorUid) {
                    val otherTeamId = state.teamAssignments[otherUid]
                    val isTeammate = actorTeamId != null && otherTeamId != null && actorTeamId == otherTeamId
                    if (!isTeammate) {
                        val otherColor = state.seatColors[otherUid] ?: return@forEach
                        val otherTokens = updatedTokens[otherUid]?.toMutableList() ?: return@forEach
                        var modified = false
                        otherTokens.forEachIndexed { oppIdx, oppProgress ->
                            val oppGlobal = toGlobalSquare(otherColor, oppProgress)
                            if (oppGlobal == landingGlobal) {
                                otherTokens[oppIdx] = TOKEN_BASE_PROGRESS
                                modified = true
                                capturedList.add(
                                    LudoCapturedToken(
                                        victimUid = otherUid,
                                        victimTokenIndex = oppIdx,
                                        fromGlobalSquare = landingGlobal
                                    )
                                )
                            }
                        }
                        if (modified) {
                            updatedTokens[otherUid] = otherTokens.toList()
                        }
                    }
                }
            }
        }

        // Update validated gameplay telemetry strictly from legal board state transitions
        val updatedValidMoves = state.validMovesByUid.toMutableMap().apply {
            this[actorUid] = (this[actorUid] ?: 0) + 1
        }
        val landedSafely = isSafeGlobalSquare(landingGlobal) ||
            newProgress in HOME_STRETCH_START_PROGRESS until HOME_FINISHED_PROGRESS
        val updatedSafeMoves = state.safeMovesByUid.toMutableMap().apply {
            if (landedSafely) this[actorUid] = (this[actorUid] ?: 0) + 1
        }
        val updatedCaptures = state.capturesByUid.toMutableMap().apply {
            if (capturedList.isNotEmpty()) this[actorUid] = (this[actorUid] ?: 0) + capturedList.size
        }
        val finishedToken = newProgress == HOME_FINISHED_PROGRESS
        val updatedFinishedTokens = state.finishedTokensByUid.toMutableMap().apply {
            if (finishedToken) this[actorUid] = (this[actorUid] ?: 0) + 1
        }

        val actorFinishedAllTokens = actorTokens.all { it == HOME_FINISHED_PROGRESS }
        val updatedFinishedOrder = if (actorFinishedAllTokens && actorUid !in state.finishedPlayerOrder) {
            state.finishedPlayerOrder + actorUid
        } else {
            state.finishedPlayerOrder
        }
        val updatedActions = appendActionId(state.processedActionIds, actionId)

        val matchCompleted = if (state.matchFormat == LudoMatchFormat.TEAM_2V2 && actorTeamId != null) {
            val teamMembers = state.turnOrderUids.filter { state.teamAssignments[it] == actorTeamId }
            teamMembers.isNotEmpty() && teamMembers.all { uid ->
                updatedTokens[uid].orEmpty().all { it == HOME_FINISHED_PROGRESS }
            }
        } else {
            actorFinishedAllTokens
        }

        if (matchCompleted) {
            val primaryWinnerUid = if (state.matchFormat == LudoMatchFormat.TEAM_2V2 && actorTeamId != null) {
                updatedFinishedOrder.firstOrNull { state.teamAssignments[it] == actorTeamId } ?: actorUid
            } else {
                actorUid
            }
            val rankedStandings = buildRankedPlacements(
                winnerUid = primaryWinnerUid,
                winningTeamId = actorTeamId,
                matchFormat = state.matchFormat,
                teamAssignments = state.teamAssignments,
                finishedOrder = updatedFinishedOrder,
                turnOrderUids = state.turnOrderUids,
                tokens = updatedTokens
            )
            val completedState = state.copy(
                diceValue = dice,
                diceRolled = false,
                consecutiveSixes = 0,
                actionSequence = state.actionSequence + 1L,
                processedActionIds = updatedActions,
                tokens = updatedTokens.toMap(),
                status = LudoEngineStatus.COMPLETED,
                winnerUid = primaryWinnerUid,
                winningTeamId = if (state.matchFormat.isTeamFormat) actorTeamId else null,
                placements = rankedStandings,
                finishedPlayerOrder = updatedFinishedOrder,
                capturesByUid = updatedCaptures,
                finishedTokensByUid = updatedFinishedTokens,
                safeMovesByUid = updatedSafeMoves,
                validMovesByUid = updatedValidMoves,
                lastActionSummary = if (state.matchFormat.isTeamFormat && actorTeamId != null) {
                    "${LudoMatchFormat.teamDisplayName(actorTeamId)} claimed Royal Victory!"
                } else {
                    "Victory! All tokens reached the Royal Crown."
                },
                lastActionId = actionId,
                turnUpdatedAt = nowMillis
            )
            return LudoEngineResult.Accepted(
                state = completedState,
                captured = capturedList,
                finishedToken = finishedToken,
                matchCompleted = true
            )
        }

        val bonusTurn = !actorFinishedAllTokens && (dice == 6 || capturedList.isNotEmpty() || finishedToken)
        val nextTurnUid = if (bonusTurn) {
            actorUid
        } else {
            nextActiveTurnUid(state.turnOrderUids, actorUid, updatedTokens)
        }
        val nextConsecutiveSixes = if (dice == 6 && !actorFinishedAllTokens) state.consecutiveSixes else 0
        val summary = when {
            actorFinishedAllTokens -> "Player finished all tokens! Team ally carries on."
            capturedList.isNotEmpty() -> "Captured opponent token! Bonus roll awarded."
            finishedToken -> "Token reached Royal Home! Bonus roll awarded."
            dice == 6 -> "Deployed / advanced on 6! Bonus roll awarded."
            else -> "Moved token $dice steps."
        }

        val nextState = state.copy(
            currentTurnUid = nextTurnUid,
            diceValue = dice,
            diceRolled = false,
            consecutiveSixes = nextConsecutiveSixes,
            turnNumber = if (bonusTurn) state.turnNumber else state.turnNumber + 1,
            actionSequence = state.actionSequence + 1L,
            processedActionIds = updatedActions,
            tokens = updatedTokens.toMap(),
            finishedPlayerOrder = updatedFinishedOrder,
            capturesByUid = updatedCaptures,
            finishedTokensByUid = updatedFinishedTokens,
            safeMovesByUid = updatedSafeMoves,
            validMovesByUid = updatedValidMoves,
            lastActionSummary = summary,
            lastActionId = actionId,
            turnUpdatedAt = nowMillis
        )
        return LudoEngineResult.Accepted(
            state = nextState,
            captured = capturedList,
            finishedToken = finishedToken
        )
    }

    fun nextTurnUid(turnOrderUids: List<String>, currentUid: String): String {
        if (turnOrderUids.isEmpty()) return currentUid
        val idx = turnOrderUids.indexOf(currentUid)
        return if (idx < 0) turnOrderUids.first() else turnOrderUids[(idx + 1) % turnOrderUids.size]
    }

    fun nextActiveTurnUid(
        turnOrderUids: List<String>,
        currentUid: String,
        tokens: Map<String, List<Int>>
    ): String {
        if (turnOrderUids.isEmpty()) return currentUid
        val startIdx = turnOrderUids.indexOf(currentUid).let { if (it < 0) 0 else it }
        for (offset in 1..turnOrderUids.size) {
            val candidate = turnOrderUids[(startIdx + offset) % turnOrderUids.size]
            val candidateTokens = tokens[candidate].orEmpty()
            if (candidateTokens.any { it < HOME_FINISHED_PROGRESS }) {
                return candidate
            }
        }
        return nextTurnUid(turnOrderUids, currentUid)
    }

    private fun buildRankedPlacements(
        winnerUid: String,
        winningTeamId: String?,
        matchFormat: LudoMatchFormat,
        teamAssignments: Map<String, String>,
        finishedOrder: List<String>,
        turnOrderUids: List<String>,
        tokens: Map<String, List<Int>>
    ): List<String> {
        if (matchFormat.isTeamFormat && winningTeamId != null) {
            val winners = turnOrderUids.filter { teamAssignments[it] == winningTeamId }
                .sortedBy { uid -> finishedOrder.indexOf(uid).let { if (it < 0) Int.MAX_VALUE else it } }
            val losers = turnOrderUids.filter { teamAssignments[it] != winningTeamId }.sortedWith(
                compareByDescending<String> { uid ->
                    tokens[uid].orEmpty().count { it == HOME_FINISHED_PROGRESS }
                }.thenByDescending { uid ->
                    tokens[uid].orEmpty().sumOf { it.coerceAtLeast(0) }
                }
            )
            return winners + losers
        }
        val others = turnOrderUids.filter { it != winnerUid }.sortedWith(
            compareByDescending<String> { uid ->
                tokens[uid].orEmpty().count { it == HOME_FINISHED_PROGRESS }
            }.thenByDescending { uid ->
                tokens[uid].orEmpty().sumOf { it.coerceAtLeast(0) }
            }
        )
        return listOf(winnerUid) + others
    }

    private fun appendActionId(existing: Set<String>, nextId: String): Set<String> {
        if (existing.size < MAX_PROCESSED_ACTIONS_RETAINED) {
            return existing + nextId
        }
        return existing.toList().takeLast(MAX_PROCESSED_ACTIONS_RETAINED - 1).toSet() + nextId
    }

    /**
     * Maps any token's (color, progress, tokenIndex) onto the 15x15 Royal Ludo board coordinates.
     * Returned values are in grid cell units (0f..15f), directly scalable by cellSize.
     */
    fun computeBoardPosition(
        color: LudoTokenColor,
        progress: Int,
        tokenIndex: Int
    ): BoardGridPoint {
        if (progress <= TOKEN_BASE_PROGRESS) {
            val baseCol = when (color) {
                LudoTokenColor.RED, LudoTokenColor.BLUE -> 0f
                LudoTokenColor.GREEN, LudoTokenColor.YELLOW -> 9f
            }
            val baseRow = when (color) {
                LudoTokenColor.RED, LudoTokenColor.GREEN -> 0f
                LudoTokenColor.BLUE, LudoTokenColor.YELLOW -> 9f
            }
            val (dx, dy) = when (tokenIndex.coerceIn(0, 3)) {
                0 -> 1.9f to 1.9f
                1 -> 4.1f to 1.9f
                2 -> 1.9f to 4.1f
                else -> 4.1f to 4.1f
            }
            return BoardGridPoint(baseCol + dx, baseRow + dy)
        }

        if (progress in 0..LAST_OUTER_PROGRESS) {
            val globalIdx = toGlobalSquare(color, progress) ?: 0
            val (col, row) = OUTER_PATH_CELLS[globalIdx]
            return BoardGridPoint(col + 0.5f, row + 0.5f)
        }

        if (progress in HOME_STRETCH_START_PROGRESS until HOME_FINISHED_PROGRESS) {
            val step = progress - HOME_STRETCH_START_PROGRESS // 0..4
            val (col, row) = when (color) {
                LudoTokenColor.RED -> (1 + step) to 7
                LudoTokenColor.GREEN -> 7 to (1 + step)
                LudoTokenColor.YELLOW -> (13 - step) to 7
                LudoTokenColor.BLUE -> 7 to (13 - step)
            }
            return BoardGridPoint(col + 0.5f, row + 0.5f)
        }

        // Finished token resting inside the color's triangle inside center 3x3 (6..9, 6..9)
        val jitter = ((tokenIndex.coerceIn(0, 3) - 1.5f) * 0.24f)
        return when (color) {
            LudoTokenColor.RED -> BoardGridPoint(6.62f, 7.5f + jitter)
            LudoTokenColor.GREEN -> BoardGridPoint(7.5f + jitter, 6.62f)
            LudoTokenColor.YELLOW -> BoardGridPoint(8.38f, 7.5f + jitter)
            LudoTokenColor.BLUE -> BoardGridPoint(7.5f + jitter, 8.38f)
        }
    }

    // ---- Validation helpers for Chat & Invitations (tested directly) ----

    fun validateChatMessageText(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return trimmed.take(MAX_CHAT_MESSAGE_LENGTH)
    }

    fun mergeAndDeduplicateMessages(
        existing: List<LudoChatMessage>,
        incoming: List<LudoChatMessage>
    ): List<LudoChatMessage> {
        val byId = LinkedHashMap<String, LudoChatMessage>()
        existing.forEach { byId[it.id] = it }
        incoming.forEach { byId[it.id] = it }
        return byId.values.sortedWith(
            compareBy<LudoChatMessage> { it.createdAt }.thenBy { it.id }
        )
    }

    fun isInvitationActionable(invitation: LudoInvitation, nowMillis: Long): Boolean {
        if (invitation.statusName != LudoInvitationStatus.PENDING.name) return false
        if (invitation.expiresAt > 0L && nowMillis > invitation.expiresAt) return false
        if (invitation.roomId.isBlank()) return false
        return true
    }

    fun buildTableSlots(
        hostProfile: LudoProfile?,
        hostColor: LudoTokenColor,
        capacity: LudoMatchCapacity,
        hostReady: Boolean
    ): List<LudoPlayer> {
        val orderedColors = listOf(
            hostColor,
            LudoTokenColor.RED,
            LudoTokenColor.GREEN,
            LudoTokenColor.YELLOW,
            LudoTokenColor.BLUE
        ).distinct()

        val selectedColors = if (capacity == LudoMatchCapacity.TWO_PLAYER) {
            listOf(hostColor, oppositeColorFor(hostColor))
        } else {
            orderedColors.take(4)
        }

        return selectedColors.mapIndexed { index, color ->
            if (index == 0) {
                LudoPlayer(
                    slotIndex = 0,
                    uid = hostProfile?.uid,
                    displayName = hostProfile?.displayName ?: "You (Host)",
                    photoUrl = hostProfile?.photoUrl,
                    playerIdLabel = hostProfile?.playerId?.displayCode ?: "KSH-•••••• (Pending)",
                    tokenColor = color,
                    isHost = true,
                    isOnline = hostProfile?.isOnline == true,
                    isReady = hostReady,
                    isEmptySlot = false
                )
            } else {
                LudoPlayer(
                    slotIndex = index,
                    uid = null,
                    displayName = "Open Seat ${index + 1}",
                    photoUrl = null,
                    playerIdLabel = "Waiting for player",
                    tokenColor = color,
                    isHost = false,
                    isOnline = false,
                    isReady = false,
                    isEmptySlot = true
                )
            }
        }
    }

    fun officialRules(): List<LudoRuleSection> = listOf(
        LudoRuleSection(
            id = "setup_dice",
            title = "1. Setup & Opening Dice Roll",
            badge = "CORE",
            summary = "Each player commands 4 royal tokens (Classic) or 1 vanguard token (Quick Blitz).",
            bulletPoints = listOf(
                "Roll a 6 on your turn to deploy a token from your home base onto your colored start square.",
                "Rolling a 6 grants one bonus roll. Three consecutive 6s forfeit the turn cleanly.",
                "Players may tap any eligible highlighted token to advance by the rolled value."
            )
        ),
        LudoRuleSection(
            id = "safe_zones",
            title = "2. Star Safe Zones & Captures",
            badge = "TACTICS",
            summary = "Landing on an opponent's unprotected token returns it to base and awards a bonus roll.",
            bulletPoints = listOf(
                "The 8 Star (★) tiles and colored start tiles are protected safe sanctuaries.",
                "Tokens resting on a Star safe square cannot be captured by opponents.",
                "Capturing an opponent token on an open path sends it back to base and grants +1 bonus roll."
            )
        ),
        LudoRuleSection(
            id = "home_stretch",
            title = "3. Home Stretch & Exact Roll Victory",
            badge = "VICTORY",
            summary = "Navigate the full outer circuit and enter your color-matched final home column.",
            bulletPoints = listOf(
                "Only tokens of your matching color may enter your final home corridor.",
                "An exact dice roll is required to land inside the center Royal Crown triangle.",
                "In Classic Royal, the first player to finish all 4 tokens wins. In Quick Blitz, 1 token finishes the match."
            )
        ),
        LudoRuleSection(
            id = "coin_fair_play",
            title = "4. Royal Gold Coins, Rewards & Cosmetics",
            badge = "ECONOMY",
            summary = "All matches are 100% free to enter (0 Coins). Earn Royal Gold Coins via completed matches for optional cosmetics.",
            bulletPoints = listOf(
                "Every registered Firebase account receives 1,000 Royal Gold Coins once on first sync.",
                "All Solo & Team matches cost 0 Coins to enter—even at 0 balance.",
                "Completed matches award fixed system-funded coins: 2P Solo 1st (100), 4P Solo 1st/2nd (150/75), 1v1 Team (100), 2v2 Team (200 split 100/100), plus up to +20 Skill Bonus for eligible winners.",
                "If your balance reaches 0, a 72-hour cooldown grants +500 recovery coins once per cycle. No ads, no real-money prizes, and no transfers."
            )
        )
    )
}
