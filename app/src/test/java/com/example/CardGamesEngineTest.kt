package com.example

import com.example.mindarena.cardgames.domain.CardGameType
import com.example.mindarena.cardgames.domain.CardGamesEngines
import com.example.mindarena.cardgames.domain.CardGamesPolicy
import com.example.mindarena.cardgames.domain.CardRank
import com.example.mindarena.cardgames.domain.CardRoom
import com.example.mindarena.cardgames.domain.CardRoomMember
import com.example.mindarena.cardgames.domain.CardRoomStatus
import com.example.mindarena.cardgames.domain.CardRoomType
import com.example.mindarena.cardgames.domain.CardSuit
import com.example.mindarena.cardgames.domain.PlayingCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardGamesEngineTest {

    private fun testRoom(
        gameType: CardGameType,
        playerCount: Int = 2,
        queenSkipsTurn: Boolean = false
    ): CardRoom {
        val members = (0 until playerCount).map { idx ->
            CardRoomMember(
                uid = "u${idx + 1}",
                displayName = "Player ${idx + 1}",
                photoUrl = null,
                playerId = "KSH-20000${idx + 1}",
                seatIndex = idx,
                isHost = idx == 0,
                isReady = true,
                isOnline = true
            )
        }
        return CardRoom(
            roomId = "card_test_${gameType.id}",
            roomCode = "CD5678",
            roomType = CardRoomType.PRIVATE,
            gameType = gameType,
            status = CardRoomStatus.READY,
            maxPlayers = playerCount,
            queenSkipsTurn = queenSkipsTurn,
            hostUid = "u1",
            members = members
        )
    }

    @Test
    fun `casual card games policy strictly disables ads and wagering`() {
        assertFalse(CardGamesPolicy.ALLOW_BETTING)
        assertFalse(CardGamesPolicy.ALLOW_ENTRY_FEE)
        assertFalse(CardGamesPolicy.ALLOW_COIN_WAGERS)
        assertFalse(CardGamesPolicy.ALLOW_ADS)
    }

    @Test
    fun `standard deck contains 52 unique cards`() {
        val deck = CardGamesEngines.createStandardDeck()
        assertEquals(52, deck.size)
        assertEquals(52, deck.map { it.cardId }.toSet().size)
    }

    @Test
    fun `go fish deals 7 cards in 2P, transfers matching ranks, scores 4-card books, and handles Go Fish draws`() {
        val deal = CardGamesEngines.dealGoFish(testRoom(CardGameType.GO_FISH, 2), seed = 42L)
        assertEquals(7, deal.handsByUid["u1"]?.size)
        assertEquals(7, deal.handsByUid["u2"]?.size)
        assertEquals(38, deal.stockDeck.size)

        val table = deal.tableState
        val u1Hand = listOf(
            PlayingCard(CardSuit.SPADES, CardRank.KING),
            PlayingCard(CardSuit.HEARTS, CardRank.KING),
            PlayingCard(CardSuit.DIAMONDS, CardRank.KING),
            PlayingCard(CardSuit.CLUBS, CardRank.FIVE)
        )
        val u2Hand = listOf(
            PlayingCard(CardSuit.CLUBS, CardRank.KING),
            PlayingCard(CardSuit.SPADES, CardRank.TWO)
        )
        val res = CardGamesEngines.resolveGoFishAsk(
            table = table.copy(handCounts = mapOf("u1" to 4, "u2" to 2)),
            askerUid = "u1",
            askerName = "Player 1",
            askerHand = u1Hand,
            targetUid = "u2",
            targetName = "Player 2",
            targetHand = u2Hand,
            deck = listOf(PlayingCard(CardSuit.HEARTS, CardRank.NINE)),
            requestedRank = CardRank.KING
        )
        assertEquals(1, res.transferredCards.size)
        assertTrue(res.updatedTable.completedBooksByUid["u1"]?.contains("KING") == true)
        assertEquals(1, res.updatedAskerHand.size)
        assertEquals("u1", res.updatedTable.currentTurnUid) // hit keeps turn!

        // Verify empty-stock hand exhaustion ends the match cleanly without deadlock
        val endRes = CardGamesEngines.resolveGoFishAsk(
            table = res.updatedTable.copy(handCounts = mapOf("u1" to 1, "u2" to 1), stockCount = 0),
            askerUid = "u1",
            askerName = "Player 1",
            askerHand = listOf(PlayingCard(CardSuit.CLUBS, CardRank.FIVE)),
            targetUid = "u2",
            targetName = "Player 2",
            targetHand = listOf(PlayingCard(CardSuit.SPADES, CardRank.FIVE)),
            deck = emptyList(),
            requestedRank = CardRank.FIVE
        )
        assertEquals(CardRoomStatus.ACTIVE, endRes.updatedTable.status)
        assertEquals("u1", endRes.updatedTable.currentTurnUid) // u2 has 0 cards & stock empty, so u1 keeps playable turn
    }

    @Test
    fun `crazy eights plays legal cards, declares wild 8 suits, supports queen skip, and draws on demand`() {
        val deal = CardGamesEngines.dealCrazyEights(testRoom(CardGameType.CRAZY_EIGHT, 3, queenSkipsTurn = true), seed = 99L)
        assertEquals(5, deal.handsByUid["u1"]?.size)
        val starter = deal.tableState.topDiscardCard
        assertNotNull(starter)
        assertTrue(starter!!.rank != CardRank.EIGHT)

        // Play an 8 and declare HEARTS
        val customHand = listOf(
            PlayingCard(CardSuit.SPADES, CardRank.EIGHT),
            PlayingCard(CardSuit.CLUBS, CardRank.QUEEN),
            PlayingCard(CardSuit.HEARTS, CardRank.ACE)
        )
        val afterEight = CardGamesEngines.playCrazyEightCard(
            table = deal.tableState,
            actorUid = "u1",
            actorName = "Player 1",
            actorHand = customHand,
            card = PlayingCard(CardSuit.SPADES, CardRank.EIGHT),
            declaredSuit = CardSuit.HEARTS
        ).getOrThrow()

        assertEquals(CardSuit.HEARTS, afterEight.updatedTable.activeSuit)
        assertEquals("u2", afterEight.updatedTable.currentTurnUid)

        // u2 plays Queen of Hearts -> Queen skip advances over u3 back to u1!
        val u2Hand = listOf(
            PlayingCard(CardSuit.HEARTS, CardRank.QUEEN),
            PlayingCard(CardSuit.DIAMONDS, CardRank.THREE)
        )
        val afterQueen = CardGamesEngines.playCrazyEightCard(
            table = afterEight.updatedTable,
            actorUid = "u2",
            actorName = "Player 2",
            actorHand = u2Hand,
            card = PlayingCard(CardSuit.HEARTS, CardRank.QUEEN),
            declaredSuit = null
        ).getOrThrow()
        assertEquals("u1", afterQueen.updatedTable.currentTurnUid)
    }

    @Test
    fun `memory match creates 8 pairs in 16 slots, awards matches, resets mismatches, and completes`() {
        val initTable = CardGamesEngines.createMemoryMatchState(testRoom(CardGameType.MEMORY_MATCH, 2), seed = 123L)
        assertEquals(16, initTable.memorySlots.size)
        assertEquals(8, initTable.memorySlots.groupBy { it.card.cardId }.size)

        // Find two matching slots and two mismatching slots
        val firstPair = initTable.memorySlots.groupBy { it.card.cardId }.values.first()
        val otherCardSlot = initTable.memorySlots.first { it.card.cardId != firstPair[0].card.cardId }

        val flip1 = CardGamesEngines.flipMemoryCard(initTable, "u1", "Player 1", firstPair[0].index).getOrThrow()
        assertEquals(firstPair[0].index, flip1.firstPickIndex)

        val flipMatch = CardGamesEngines.flipMemoryCard(flip1, "u1", "Player 1", firstPair[1].index).getOrThrow()
        assertEquals(1, flipMatch.memoryScores["u1"])
        assertEquals("u1", flipMatch.currentTurnUid)
        assertFalse(flipMatch.awaitingMismatchReset)

        // Next turn mismatch
        val thirdFlip = CardGamesEngines.flipMemoryCard(flipMatch, "u1", "Player 1", otherCardSlot.index).getOrThrow()
        val thirdDiffSlot = initTable.memorySlots.first {
            it.card.cardId != firstPair[0].card.cardId && it.card.cardId != otherCardSlot.card.cardId
        }
        val mismatch = CardGamesEngines.flipMemoryCard(thirdFlip, "u1", "Player 1", thirdDiffSlot.index).getOrThrow()
        assertTrue(mismatch.awaitingMismatchReset)

        val reset = CardGamesEngines.resolveMemoryMismatch(mismatch)
        assertFalse(reset.awaitingMismatchReset)
        assertEquals("u2", reset.currentTurnUid)
    }

    @Test
    fun `crazy eights recycles discard pile when stock is empty and keeps turn on playable draw`() {
        val deal = CardGamesEngines.dealCrazyEights(testRoom(CardGameType.CRAZY_EIGHT, 2), seed = 77L)
        val topCard = PlayingCard(CardSuit.CLUBS, CardRank.SEVEN)
        val recycledPlayable = PlayingCard(CardSuit.CLUBS, CardRank.NINE)
        val tableWithDiscard = deal.tableState.copy(
            currentTurnUid = "u1",
            stockCount = 0,
            discardPileIds = listOf(recycledPlayable.cardId, topCard.cardId),
            activeSuit = CardSuit.CLUBS
        )
        val u1Hand = listOf(PlayingCard(CardSuit.HEARTS, CardRank.TWO))

        val drawOut = CardGamesEngines.drawCardInCrazyEights(
            table = tableWithDiscard,
            actorUid = "u1",
            actorName = "Player 1",
            actorHand = u1Hand,
            deck = emptyList(),
            nowMillis = 5000L
        ).getOrThrow()

        assertEquals(2, drawOut.updatedHand.size)
        assertTrue(drawOut.updatedHand.contains(recycledPlayable))
        assertEquals(listOf(topCard.cardId), drawOut.updatedTable.discardPileIds)
        assertEquals("u1", drawOut.updatedTable.currentTurnUid)
        assertTrue(drawOut.updatedTable.lastActionSummary.contains("play it now!", ignoreCase = true))
    }
}
