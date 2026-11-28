package com.example.mindarena.cardgames.domain

import com.example.mindarena.ludo.domain.model.LudoRuleSection
import java.security.SecureRandom
import kotlin.random.Random

/**
 * Pure Kotlin engines for Go Fish, Crazy Eights, and Memory Match Cards.
 * Strict casual play only: zero betting, wagering, coins, or gambling logic.
 */
object CardGamesEngines {

    private val secureRandom = SecureRandom()

    fun createStandardDeck(): List<PlayingCard> = buildList {
        for (suit in CardSuit.entries) {
            for (rank in CardRank.entries) {
                add(PlayingCard(suit = suit, rank = rank))
            }
        }
    }

    fun createShuffledDeck(seed: Long? = null): List<PlayingCard> {
        val deck = createStandardDeck().toMutableList()
        if (seed != null) {
            deck.shuffle(Random(seed))
        } else {
            deck.shuffle(secureRandom)
        }
        return deck
    }

    fun nextUidAfter(order: List<String>, currentUid: String): String {
        if (order.isEmpty()) return currentUid
        val idx = order.indexOf(currentUid)
        if (idx < 0) return order.first()
        return order[(idx + 1) % order.size]
    }

    // -------------------------------------------------------------------------
    // 1. GO FISH ENGINE
    // -------------------------------------------------------------------------

    data class GoFishDealResult(
        val tableState: CardTableState,
        val handsByUid: Map<String, List<PlayingCard>>,
        val stockDeck: List<PlayingCard>
    )

    fun dealGoFish(
        room: CardRoom,
        nowMillis: Long = System.currentTimeMillis(),
        seed: Long? = null
    ): GoFishDealResult {
        val ordered = room.members.sortedBy { it.seatIndex }
        val uids = ordered.map { it.uid }
        val deck = createShuffledDeck(seed).toMutableList()
        val cardsPerPlayer = if (uids.size >= 4) 5 else 7

        val hands = linkedMapOf<String, List<PlayingCard>>()
        val books = linkedMapOf<String, List<String>>()

        uids.forEach { uid ->
            val rawHand = deck.take(cardsPerPlayer)
            repeat(cardsPerPlayer.coerceAtMost(deck.size)) { deck.removeAt(0) }
            val (remaining, newBooks) = extractFourOfAKindBooks(rawHand)
            hands[uid] = remaining.sortedBy { it.rank.orderValue }
            books[uid] = newBooks.map { it.name }
        }

        val state = CardTableState(
            roomId = room.roomId,
            gameType = CardGameType.GO_FISH,
            turnOrderUids = uids,
            currentTurnUid = uids.firstOrNull().orEmpty(),
            handCounts = hands.mapValues { it.value.size },
            stockCount = deck.size,
            completedBooksByUid = books,
            actionSequence = 1L,
            status = CardRoomStatus.ACTIVE,
            lastActionSummary = "Go Fish started! ${ordered.firstOrNull()?.displayName ?: "Player 1"} asks first.",
            turnUpdatedAt = nowMillis
        )
        return GoFishDealResult(tableState = state, handsByUid = hands, stockDeck = deck)
    }

    fun extractFourOfAKindBooks(hand: List<PlayingCard>): Pair<List<PlayingCard>, List<CardRank>> {
        val grouped = hand.groupBy { it.rank }
        val formedBooks = mutableListOf<CardRank>()
        val remaining = mutableListOf<PlayingCard>()
        grouped.forEach { (rank, cards) ->
            if (cards.size >= 4) {
                formedBooks.add(rank)
                if (cards.size > 4) {
                    remaining.addAll(cards.drop(4))
                }
            } else {
                remaining.addAll(cards)
            }
        }
        return remaining.sortedBy { it.rank.orderValue } to formedBooks
    }

    fun validateGoFishAsk(
        table: CardTableState,
        askerUid: String,
        askerHand: List<PlayingCard>,
        targetUid: String,
        requestedRank: CardRank
    ): String? {
        if (table.status != CardRoomStatus.ACTIVE) return "Match already finished."
        if (table.currentTurnUid != askerUid) return "Wait for your turn."
        if (table.pendingGoFishAsk != null) return "Waiting for previous ask to finish."
        if (targetUid == askerUid || targetUid !in table.turnOrderUids) return "Choose a valid opponent."
        if (askerHand.none { it.rank == requestedRank }) return "You must hold at least one ${requestedRank.displayName} to ask for it."
        return null
    }

    /**
     * Pure single-step resolution used both by unit tests and atomic RTDB target fulfillment.
     */
    data class GoFishTurnOutput(
        val updatedTable: CardTableState,
        val updatedAskerHand: List<PlayingCard>,
        val updatedTargetHand: List<PlayingCard>,
        val updatedDeck: List<PlayingCard>,
        val transferredCards: List<PlayingCard>
    )

    fun resolveGoFishAsk(
        table: CardTableState,
        askerUid: String,
        askerName: String,
        askerHand: List<PlayingCard>,
        targetUid: String,
        targetName: String,
        targetHand: List<PlayingCard>,
        deck: List<PlayingCard>,
        requestedRank: CardRank,
        nowMillis: Long = System.currentTimeMillis()
    ): GoFishTurnOutput {
        val mutableDeck = deck.toMutableList()
        val matching = targetHand.filter { it.rank == requestedRank }
        val newTargetRaw = targetHand.filter { it.rank != requestedRank }.toMutableList()
        val newAskerRaw = (askerHand + matching).toMutableList()
        var drewCard: PlayingCard? = null
        var keepTurn = matching.isNotEmpty()

        if (matching.isEmpty() && mutableDeck.isNotEmpty()) {
            drewCard = mutableDeck.removeAt(0)
            newAskerRaw.add(drewCard)
            if (drewCard.rank == requestedRank) {
                keepTurn = true
            }
        }

        // Refill empty hands if stock remains
        if (newAskerRaw.isEmpty() && mutableDeck.isNotEmpty()) {
            newAskerRaw.add(mutableDeck.removeAt(0))
        }
        if (newTargetRaw.isEmpty() && mutableDeck.isNotEmpty()) {
            newTargetRaw.add(mutableDeck.removeAt(0))
        }

        val (cleanAsker, newAskerBooks) = extractFourOfAKindBooks(newAskerRaw)
        val (cleanTarget, newTargetBooks) = extractFourOfAKindBooks(newTargetRaw)

        val updatedBooks = table.completedBooksByUid.toMutableMap()
        if (newAskerBooks.isNotEmpty()) {
            val prev = updatedBooks[askerUid].orEmpty()
            updatedBooks[askerUid] = (prev + newAskerBooks.map { it.name }).distinct()
        }
        if (newTargetBooks.isNotEmpty()) {
            val prev = updatedBooks[targetUid].orEmpty()
            updatedBooks[targetUid] = (prev + newTargetBooks.map { it.name }).distinct()
        }

        val updatedCounts = table.handCounts.toMutableMap().apply {
            this[askerUid] = cleanAsker.size
            this[targetUid] = cleanTarget.size
        }

        val totalBooks = updatedBooks.values.sumOf { it.size }
        val anyCardsLeft = updatedCounts.values.sum() > 0 || mutableDeck.isNotEmpty()
        val completed = totalBooks >= 13 || !anyCardsLeft

        val nextTurn = when {
            completed -> askerUid
            keepTurn && cleanAsker.isNotEmpty() -> askerUid
            else -> nextSelectableTurn(table.turnOrderUids, askerUid, updatedCounts, mutableDeck.size)
        }

        val ranked = if (completed) {
            table.turnOrderUids.sortedByDescending { updatedBooks[it]?.size ?: 0 }
        } else {
            emptyList()
        }
        val topBookCount = ranked.firstOrNull()?.let { updatedBooks[it]?.size ?: 0 } ?: 0
        val tiedLeaders = ranked.count { (updatedBooks[it]?.size ?: 0) == topBookCount }

        val summary = when {
            matching.isNotEmpty() ->
                "$askerName took ${matching.size}× ${requestedRank.shortLabel} from $targetName!" +
                    if (newAskerBooks.isNotEmpty()) " Book completed!" else ""
            drewCard?.rank == requestedRank ->
                "$targetName said Go Fish! $askerName drew ${drewCard.shortText} & keeps turn!"
            drewCard != null ->
                "$targetName said Go Fish! $askerName drew a card."
            else ->
                "$targetName had no ${requestedRank.shortLabel} (stock empty)."
        }

        return GoFishTurnOutput(
            updatedTable = table.copy(
                currentTurnUid = nextTurn,
                handCounts = updatedCounts,
                stockCount = mutableDeck.size,
                completedBooksByUid = updatedBooks,
                pendingGoFishAsk = null,
                actionSequence = table.actionSequence + 1L,
                status = if (completed) CardRoomStatus.COMPLETED else CardRoomStatus.ACTIVE,
                winnerUid = if (completed && tiedLeaders == 1) ranked.firstOrNull() else null,
                isTie = completed && tiedLeaders > 1,
                placements = ranked,
                lastActionSummary = summary,
                turnUpdatedAt = nowMillis
            ),
            updatedAskerHand = cleanAsker,
            updatedTargetHand = cleanTarget,
            updatedDeck = mutableDeck,
            transferredCards = matching
        )
    }

    private fun nextSelectableTurn(
        order: List<String>,
        currentUid: String,
        handCounts: Map<String, Int>,
        stockSize: Int
    ): String {
        if (order.isEmpty()) return currentUid
        val start = order.indexOf(currentUid).coerceAtLeast(0)
        for (offset in 1..order.size) {
            val uid = order[(start + offset) % order.size]
            if ((handCounts[uid] ?: 0) > 0 || stockSize > 0) return uid
        }
        return order.first()
    }

    // -------------------------------------------------------------------------
    // 2. CRAZY EIGHTS ENGINE
    // -------------------------------------------------------------------------

    data class CrazyEightsDealResult(
        val tableState: CardTableState,
        val handsByUid: Map<String, List<PlayingCard>>,
        val stockDeck: List<PlayingCard>
    )

    fun dealCrazyEights(
        room: CardRoom,
        nowMillis: Long = System.currentTimeMillis(),
        seed: Long? = null
    ): CrazyEightsDealResult {
        val ordered = room.members.sortedBy { it.seatIndex }
        val uids = ordered.map { it.uid }
        val deck = createShuffledDeck(seed).toMutableList()
        val cardsEach = if (uids.size == 2) 7 else 5

        val hands = linkedMapOf<String, List<PlayingCard>>()
        uids.forEach { uid ->
            val dealt = deck.take(cardsEach)
            repeat(cardsEach.coerceAtMost(deck.size)) { deck.removeAt(0) }
            hands[uid] = dealt.sortedWith(compareBy({ it.suit.ordinal }, { it.rank.orderValue }))
        }

        // Flip initial starter card (never start on an Eight; cycle back into deck if Eight)
        var starter = deck.removeAt(0)
        var guard = 0
        while (starter.rank == CardRank.EIGHT && guard < deck.size) {
            deck.add(starter)
            starter = deck.removeAt(0)
            guard++
        }

        val state = CardTableState(
            roomId = room.roomId,
            gameType = CardGameType.CRAZY_EIGHT,
            turnOrderUids = uids,
            currentTurnUid = uids.firstOrNull().orEmpty(),
            handCounts = hands.mapValues { it.value.size },
            stockCount = deck.size,
            discardPileIds = listOf(starter.cardId),
            activeSuit = starter.suit,
            queenSkipsTurn = room.queenSkipsTurn,
            actionSequence = 1L,
            status = CardRoomStatus.ACTIVE,
            lastActionSummary = "Crazy Eights started! Starter card: ${starter.shortText}.",
            turnUpdatedAt = nowMillis
        )
        return CrazyEightsDealResult(tableState = state, handsByUid = hands, stockDeck = deck)
    }

    fun isPlayableInCrazyEights(card: PlayingCard, table: CardTableState): Boolean {
        val top = table.topDiscardCard ?: return true
        return card.rank == CardRank.EIGHT ||
            card.suit == table.activeSuit ||
            card.rank == top.rank
    }

    data class CrazyEightsPlayOutput(
        val updatedTable: CardTableState,
        val updatedHand: List<PlayingCard>
    )

    fun playCrazyEightCard(
        table: CardTableState,
        actorUid: String,
        actorName: String,
        actorHand: List<PlayingCard>,
        card: PlayingCard,
        declaredSuit: CardSuit?,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<CrazyEightsPlayOutput> {
        if (table.status != CardRoomStatus.ACTIVE) return Result.failure(IllegalStateException("Match already ended."))
        if (table.currentTurnUid != actorUid) return Result.failure(IllegalStateException("Not your turn."))
        if (card !in actorHand) return Result.failure(IllegalArgumentException("Card not in hand."))
        if (!isPlayableInCrazyEights(card, table)) {
            return Result.failure(IllegalArgumentException("Card must match ${table.activeSuit.label}, ${table.topDiscardCard?.rank?.shortLabel}, or be an 8."))
        }

        val updatedHand = actorHand.toMutableList().apply { remove(card) }
        val nextSuit = if (card.rank == CardRank.EIGHT) declaredSuit ?: card.suit else card.suit
        val updatedDiscard = table.discardPileIds + card.cardId
        val updatedCounts = table.handCounts.toMutableMap().apply { this[actorUid] = updatedHand.size }
        val won = updatedHand.isEmpty()

        val skipNext = !won && table.queenSkipsTurn && card.rank == CardRank.QUEEN && table.turnOrderUids.size >= 2
        val nextUid = when {
            won -> actorUid
            skipNext -> {
                val skipped = nextUidAfter(table.turnOrderUids, actorUid)
                nextUidAfter(table.turnOrderUids, skipped)
            }
            else -> nextUidAfter(table.turnOrderUids, actorUid)
        }

        val summary = buildString {
            append("$actorName played ${card.shortText}")
            if (card.rank == CardRank.EIGHT) append(" & declared ${nextSuit.symbol} ${nextSuit.label}!")
            if (skipNext) append(" (Queen skips next!)")
            if (won) append(" — Winner!")
        }

        val placements = if (won) {
            listOf(actorUid) + table.turnOrderUids.filter { it != actorUid }.sortedBy { updatedCounts[it] ?: 99 }
        } else {
            emptyList()
        }

        return Result.success(
            CrazyEightsPlayOutput(
                updatedTable = table.copy(
                    currentTurnUid = nextUid,
                    handCounts = updatedCounts,
                    discardPileIds = updatedDiscard.takeLast(24),
                    activeSuit = nextSuit,
                    actionSequence = table.actionSequence + 1L,
                    status = if (won) CardRoomStatus.COMPLETED else CardRoomStatus.ACTIVE,
                    winnerUid = if (won) actorUid else null,
                    placements = placements,
                    lastActionSummary = summary,
                    turnUpdatedAt = nowMillis
                ),
                updatedHand = updatedHand
            )
        )
    }

    data class CrazyEightsDrawOutput(
        val updatedTable: CardTableState,
        val updatedHand: List<PlayingCard>,
        val updatedDeck: List<PlayingCard>
    )

    fun drawCardInCrazyEights(
        table: CardTableState,
        actorUid: String,
        actorName: String,
        actorHand: List<PlayingCard>,
        deck: List<PlayingCard>,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<CrazyEightsDrawOutput> {
        if (table.status != CardRoomStatus.ACTIVE) return Result.failure(IllegalStateException("Match finished."))
        if (table.currentTurnUid != actorUid) return Result.failure(IllegalStateException("Not your turn."))

        val mutableDeck = deck.toMutableList()
        var discardIds = table.discardPileIds
        if (mutableDeck.isEmpty() && discardIds.size > 1) {
            val recycled = discardIds.dropLast(1).mapNotNull { PlayingCard.fromId(it) }.shuffled(secureRandom)
            mutableDeck.addAll(recycled)
            discardIds = listOf(discardIds.last())
        }

        if (mutableDeck.isEmpty()) {
            val nextUid = nextUidAfter(table.turnOrderUids, actorUid)
            return Result.success(
                CrazyEightsDrawOutput(
                    updatedTable = table.copy(
                        currentTurnUid = nextUid,
                        actionSequence = table.actionSequence + 1L,
                        lastActionSummary = "$actorName had no legal play & stock is empty (pass).",
                        turnUpdatedAt = nowMillis
                    ),
                    updatedHand = actorHand,
                    updatedDeck = emptyList()
                )
            )
        }

        val drawn = mutableDeck.removeAt(0)
        val updatedHand = (actorHand + drawn).sortedWith(compareBy({ it.suit.ordinal }, { it.rank.orderValue }))
        val updatedCounts = table.handCounts.toMutableMap().apply { this[actorUid] = updatedHand.size }
        val playableNow = isPlayableInCrazyEights(drawn, table)
        val nextUid = if (playableNow) actorUid else nextUidAfter(table.turnOrderUids, actorUid)

        return Result.success(
            CrazyEightsDrawOutput(
                updatedTable = table.copy(
                    currentTurnUid = nextUid,
                    handCounts = updatedCounts,
                    stockCount = mutableDeck.size,
                    discardPileIds = discardIds,
                    actionSequence = table.actionSequence + 1L,
                    lastActionSummary = if (playableNow) {
                        "$actorName drew a playable card — play or pass turn."
                    } else {
                        "$actorName drew 1 card from stock."
                    },
                    turnUpdatedAt = nowMillis
                ),
                updatedHand = updatedHand,
                updatedDeck = mutableDeck
            )
        )
    }

    // -------------------------------------------------------------------------
    // 3. MEMORY MATCH CARDS ENGINE (2-Player 4x4 = 8 Pairs)
    // -------------------------------------------------------------------------

    fun createMemoryMatchState(
        room: CardRoom,
        nowMillis: Long = System.currentTimeMillis(),
        seed: Long? = null
    ): CardTableState {
        val ordered = room.members.sortedBy { it.seatIndex }.take(2)
        val uids = ordered.map { it.uid }
        val baseCards = createShuffledDeck(seed).take(8)
        val paired = (baseCards + baseCards).toMutableList().apply {
            if (seed != null) shuffle(Random(seed + 99L)) else shuffle(secureRandom)
        }
        val slots = paired.mapIndexed { idx, card -> MemoryMatchSlot(index = idx, card = card) }
        val scores = uids.associateWith { 0 }

        return CardTableState(
            roomId = room.roomId,
            gameType = CardGameType.MEMORY_MATCH,
            turnOrderUids = uids,
            currentTurnUid = uids.firstOrNull().orEmpty(),
            memorySlots = slots,
            memoryScores = scores,
            actionSequence = 1L,
            status = CardRoomStatus.ACTIVE,
            lastActionSummary = "Memory Match started! ${ordered.firstOrNull()?.displayName ?: "Player 1"} flips first.",
            turnUpdatedAt = nowMillis
        )
    }

    fun flipMemoryCard(
        table: CardTableState,
        actorUid: String,
        actorName: String,
        slotIndex: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<CardTableState> {
        if (table.status != CardRoomStatus.ACTIVE) return Result.failure(IllegalStateException("Match ended."))
        if (table.currentTurnUid != actorUid) return Result.failure(IllegalStateException("Wait for your turn."))
        if (table.awaitingMismatchReset) return Result.failure(IllegalStateException("Resetting mismatched pair..."))
        val slot = table.memorySlots.getOrNull(slotIndex)
            ?: return Result.failure(IllegalArgumentException("Invalid card index."))
        if (slot.isMatched || slot.isFaceUp) return Result.failure(IllegalArgumentException("Card already revealed."))

        val updatedSlots = table.memorySlots.map {
            if (it.index == slotIndex) it.copy(isFaceUp = true) else it
        }

        val firstIdx = table.firstPickIndex
        if (firstIdx == null) {
            return Result.success(
                table.copy(
                    memorySlots = updatedSlots,
                    firstPickIndex = slotIndex,
                    secondPickIndex = null,
                    actionSequence = table.actionSequence + 1L,
                    lastActionSummary = "$actorName flipped ${slot.card.shortText}. Pick a second card!",
                    turnUpdatedAt = nowMillis
                )
            )
        }

        val firstSlot = table.memorySlots.first { it.index == firstIdx }
        val isMatch = firstSlot.card.cardId == slot.card.cardId
        if (isMatch) {
            val matchedSlots = updatedSlots.map {
                if (it.index == firstIdx || it.index == slotIndex) {
                    it.copy(isFaceUp = true, isMatched = true, matchedByUid = actorUid)
                } else it
            }
            val updatedScores = table.memoryScores.toMutableMap().apply {
                this[actorUid] = (this[actorUid] ?: 0) + 1
            }
            val allMatched = matchedSlots.all { it.isMatched }
            val ranked = if (allMatched) {
                table.turnOrderUids.sortedByDescending { updatedScores[it] ?: 0 }
            } else emptyList()
            val topScore = ranked.firstOrNull()?.let { updatedScores[it] ?: 0 } ?: 0
            val tied = allMatched && ranked.count { (updatedScores[it] ?: 0) == topScore } > 1

            return Result.success(
                table.copy(
                    memorySlots = matchedSlots,
                    memoryScores = updatedScores,
                    firstPickIndex = null,
                    secondPickIndex = null,
                    awaitingMismatchReset = false,
                    actionSequence = table.actionSequence + 1L,
                    status = if (allMatched) CardRoomStatus.COMPLETED else CardRoomStatus.ACTIVE,
                    winnerUid = if (allMatched && !tied) ranked.firstOrNull() else null,
                    isTie = tied,
                    placements = ranked,
                    lastActionSummary = if (allMatched) {
                        "$actorName matched final pair ${slot.card.shortText}!"
                    } else {
                        "$actorName matched pair ${slot.card.shortText}! Flip again!"
                    },
                    turnUpdatedAt = nowMillis
                )
            )
        }

        return Result.success(
            table.copy(
                memorySlots = updatedSlots,
                secondPickIndex = slotIndex,
                awaitingMismatchReset = true,
                actionSequence = table.actionSequence + 1L,
                lastActionSummary = "${firstSlot.card.shortText} vs ${slot.card.shortText} — no match.",
                turnUpdatedAt = nowMillis
            )
        )
    }

    fun resolveMemoryMismatch(
        table: CardTableState,
        nowMillis: Long = System.currentTimeMillis()
    ): CardTableState {
        if (!table.awaitingMismatchReset) return table
        val hiddenSlots = table.memorySlots.map { slot ->
            if (slot.isMatched) slot else slot.copy(isFaceUp = false)
        }
        val nextUid = nextUidAfter(table.turnOrderUids, table.currentTurnUid)
        return table.copy(
            memorySlots = hiddenSlots,
            firstPickIndex = null,
            secondPickIndex = null,
            awaitingMismatchReset = false,
            currentTurnUid = nextUid,
            actionSequence = table.actionSequence + 1L,
            lastActionSummary = "Cards turned face-down. Next player's turn!",
            turnUpdatedAt = nowMillis
        )
    }

    fun officialRules(gameType: CardGameType): List<LudoRuleSection> = when (gameType) {
        CardGameType.GO_FISH -> listOf(
            LudoRuleSection("gf_1", "1. Collect 4-Card Books", "GO FISH", "Collect sets of all 4 suits of the same rank.", listOf(
                "2–3 players start with 7 cards; 4 players start with 5 cards.",
                "Select an opponent and a rank already in your hand to ask for matching cards."
            )),
            LudoRuleSection("gf_2", "2. Go Fish & Bonus Turns", "TURNS", "Matching asks & lucky catches continue your turn.", listOf(
                "If the opponent holds your rank, they hand over every matching card and you go again.",
                "Otherwise they say 'Go Fish!' and you draw 1 card from the stock deck."
            )),
            LudoRuleSection("gf_3", "3. Casual Fair Play", "NO WAGERS", "100% free casual multiplayer with zero betting or ads.", listOf(
                "Each player's private hand is stored at their own read-protected RTDB node."
            ))
        )
        CardGameType.CRAZY_EIGHT -> listOf(
            LudoRuleSection("ce_1", "1. Match Suit or Rank", "CRAZY 8s", "Empty your hand first by matching the top discard card.", listOf(
                "Play any card sharing the active suit or rank of the discard pile.",
                "Playing an 8 is wild and lets you declare any new active suit."
            )),
            LudoRuleSection("ce_2", "2. Drawing & House Rule", "STOCK", "Draw when blocked; optional Queen Skip.", listOf(
                "If you draw a playable card, play immediately on your turn.",
                "Host may toggle Queen Skips Next Player before starting."
            ))
        )
        CardGameType.MEMORY_MATCH -> listOf(
            LudoRuleSection("mm_1", "1. Live 4x4 Pair Duel", "2 PLAYERS", "Take turns flipping two hidden cards on the 16-card board.", listOf(
                "Matching pairs award +1 point and keep your turn.",
                "Mismatches pause briefly so both players can memorize locations before flipping back."
            ))
        )
    }
}
